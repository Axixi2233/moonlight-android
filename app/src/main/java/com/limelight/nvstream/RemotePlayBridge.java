package com.limelight.nvstream;

import com.limelight.nvstream.jni.TailcatNative;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketAddress;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/** Routes one experimental GameStream session through the paired Tailcat host. */
public final class RemotePlayBridge implements Closeable {
    public static final String HOST = "127.0.0.1";
    private static final long DIAL_TIMEOUT_NS = 15_000_000_000L;
    private static final int STATUS_OK = 0;
    private static final int STATUS_EOF = 6;
    private static final int TCP_BUFFER_SIZE = 16 * 1024;
    private static final long PATH_REFRESH_NS = TimeUnit.SECONDS.toNanos(5);
    private static final long PATH_STALE_NS = TimeUnit.SECONDS.toNanos(15);

    private final long client;
    private final JSONArray relayRegions;
    private final List<Closeable> listeners = new ArrayList<>();
    private final Set<Socket> tcpSockets = ConcurrentHashMap.newKeySet();
    private final Semaphore tcpSlots = new Semaphore(12);
    private final AtomicBoolean closed = new AtomicBoolean();
    private final AtomicBoolean probing = new AtomicBoolean();
    private volatile StreamNetworkPath.Observation lastPath = StreamNetworkPath.Observation.UNAVAILABLE;
    private long nextProbeAt;
    private Runnable closeListener;
    private boolean clientClosed;
    private final ExecutorService workers = Executors.newCachedThreadPool(r -> new Thread(r, "Tailcat bridge"));

    public RemotePlayBridge(String clientConfig, int basePort) throws IOException {
        if (basePort < 1029 || basePort > 65514 || !TailcatNative.isAvailable()) {
            throw new IOException("Invalid remote play configuration or missing Tailcat library");
        }
        client = TailcatNative.openClient(clientConfig);
        if (client <= 0) {
            throw new IOException("Could not open Tailcat client (status " + -client + ")");
        }
        relayRegions = readRelayRegions(clientConfig);
        List<Runnable> loops = new ArrayList<>();
        try {
            InetAddress loopback = InetAddress.getByAddress(new byte[] {127, 0, 0, 1});
            // Keep the negotiated ports identical on both sides, including custom base ports.
            for (int offset : new int[] {-5, 0, 21}) {
                int port = basePort + offset;
                ServerSocket listener = new ServerSocket();
                listeners.add(listener);
                listener.setReuseAddress(true);
                listener.bind(new InetSocketAddress(loopback, port));
                loops.add(() -> listenTcp(listener, port));
            }
            for (int offset : new int[] {9, 10, 11, 12}) {
                int port = basePort + offset;
                DatagramSocket listener = new DatagramSocket(null);
                listeners.add(listener);
                listener.bind(new InetSocketAddress(loopback, port));
                loops.add(() -> listenUdp(listener, port));
            }
            for (Runnable loop : loops) {
                workers.execute(loop);
            }
        } catch (IOException | RuntimeException failure) {
            close();
            throw failure;
        }
    }

    private void listenTcp(ServerSocket listener, int port) {
        try {
            while (!closed.get()) {
                Socket socket = listener.accept();
                if (!tcpSlots.tryAcquire()) {
                    closeQuietly(socket);
                    continue;
                }
                tcpSockets.add(socket);
                try {
                    workers.execute(() -> proxyTcp(socket, port));
                } catch (RejectedExecutionException stopped) {
                    releaseTcp(socket);
                    return;
                }
            }
        } catch (IOException stopped) {
            closeQuietly(listener);
        }
    }

    private void proxyTcp(Socket socket, int port) {
        long handle = TailcatNative.dial(client, port, TailcatNative.TCP, DIAL_TIMEOUT_NS);
        if (handle <= 0 || closed.get()) {
            if (handle > 0) {
                TailcatNative.close(handle);
            }
            releaseTcp(socket);
            return;
        }
        try {
            workers.execute(() -> {
                try {
                    copyTcpToSocket(handle, socket.getOutputStream());
                } catch (IOException stopped) {
                    // Closing both directions causes the upload worker to exit too.
                } finally {
                    releaseTcp(socket);
                    TailcatNative.close(handle);
                }
            });
            copyTcpFromSocket(socket.getInputStream(), handle);
            if (TailcatNative.closeWrite(handle) != STATUS_OK) {
                closeQuietly(socket);
                TailcatNative.close(handle);
            }
            // The download worker owns the socket after a successful half-close.
        } catch (IOException | RejectedExecutionException stopped) {
            closeQuietly(socket);
            TailcatNative.close(handle);
        } finally {
            if (socket.isClosed()) {
                releaseTcp(socket);
            }
        }
    }

    private void copyTcpToSocket(long handle, OutputStream output) throws IOException {
        byte[] bytes = new byte[TCP_BUFFER_SIZE];
        ByteBuffer direct = ByteBuffer.allocateDirect(bytes.length);
        for (;;) {
            long result = TailcatNative.transfer(handle, direct, 0, bytes.length, false, -1);
            int count = TailcatNative.byteCount(result);
            if (count > 0) {
                direct.position(0);
                direct.get(bytes, 0, count);
                output.write(bytes, 0, count);
            }
            int status = TailcatNative.status(result);
            if (status == STATUS_EOF) {
                return;
            }
            if (status != STATUS_OK || count == 0) {
                throw new IOException("Tailcat TCP read failed");
            }
        }
    }

    private void copyTcpFromSocket(InputStream input, long handle) throws IOException {
        byte[] bytes = new byte[TCP_BUFFER_SIZE];
        ByteBuffer direct = ByteBuffer.allocateDirect(bytes.length);
        for (int count; (count = input.read(bytes)) != -1; ) {
            direct.clear();
            direct.put(bytes, 0, count);
            int offset = 0;
            while (offset < count) {
                long result = TailcatNative.transfer(handle, direct, offset, count - offset, true, -1);
                if (TailcatNative.status(result) != STATUS_OK || TailcatNative.byteCount(result) == 0) {
                    throw new IOException("Tailcat TCP write failed");
                }
                offset += TailcatNative.byteCount(result);
            }
        }
    }

    private void releaseTcp(Socket socket) {
        closeQuietly(socket);
        if (tcpSockets.remove(socket)) {
            tcpSlots.release();
        }
    }

    private void listenUdp(DatagramSocket socket, int port) {
        int mtu = TailcatNative.MAX_UDP_PAYLOAD;
        byte[] bytes = new byte[mtu + 1];
        DatagramPacket packet = new DatagramPacket(bytes, bytes.length);
        ByteBuffer direct = ByteBuffer.allocateDirect(mtu);
        long handle = 0;
        SocketAddress peer = null;
        try {
            while (!closed.get()) {
                packet.setLength(bytes.length);
                socket.receive(packet);
                int count = packet.getLength();
                if (count > mtu) {
                    continue;
                }
                if (peer != null && !peer.equals(packet.getSocketAddress())) {
                    // Each GameStream channel has one peer for the lifetime of this session.
                    continue;
                }
                if (handle == 0) {
                    long opened = TailcatNative.dial(client, port, TailcatNative.UDP, DIAL_TIMEOUT_NS);
                    if (opened <= 0) {
                        continue;
                    }
                    handle = opened;
                    peer = packet.getSocketAddress();
                    SocketAddress replyTo = peer;
                    workers.execute(() -> copyUdpToSocket(opened, socket, replyTo));
                }
                direct.clear();
                direct.put(bytes, 0, count);
                long result = TailcatNative.transfer(handle, direct, 0, count, true, -1);
                if (TailcatNative.status(result) != STATUS_OK || TailcatNative.byteCount(result) != count) {
                    return;
                }
            }
        } catch (IOException | RejectedExecutionException stopped) {
            // Session closed.
        } finally {
            if (handle != 0) {
                TailcatNative.close(handle);
            }
            socket.close();
        }
    }

    private void copyUdpToSocket(long handle, DatagramSocket socket, SocketAddress peer) {
        byte[] bytes = new byte[TailcatNative.MAX_UDP_PAYLOAD + 1];
        ByteBuffer direct = ByteBuffer.allocateDirect(bytes.length);
        try {
            while (!closed.get()) {
                long result = TailcatNative.transfer(handle, direct, 0, bytes.length, false, -1);
                if (TailcatNative.status(result) != STATUS_OK) {
                    return;
                }
                int count = TailcatNative.byteCount(result);
                if (count < bytes.length) {
                    direct.position(0);
                    direct.get(bytes, 0, count);
                    socket.send(new DatagramPacket(bytes, count, peer));
                }
            }
        } catch (IOException stopped) {
            // Session closed.
        } finally {
            socket.close();
        }
    }

    /** Runs path discovery on the client that also owns the GameStream channels. */
    public long openBindingChannel() {
        return closed.get() ? -1 : TailcatNative.dial(client, 1, TailcatNative.TCP, 8_000_000_000L);
    }

    /** Runs path discovery on the client that also owns the GameStream channels. */
    public StreamNetworkPath probeNetworkPath(long timeoutNanos) {
        String result = closed.get() ? null : TailcatNative.discoPing(client, timeoutNanos);
        StreamNetworkPath.Observation observed =
                StreamNetworkPath.Observation.fromTailcatProbe(result, relayRegions, System.nanoTime());
        if (observed.path != StreamNetworkPath.UNKNOWN) {
            lastPath = observed;
        }
        return observed.path;
    }

    /** Returns the most recent observation and schedules a bounded refresh off the caller thread. */
    public StreamNetworkPath.Observation getNetworkPath() {
        long now = System.nanoTime();
        if (!closed.get() && probing.compareAndSet(false, true)) {
            if (nextProbeAt == 0 || now - nextProbeAt >= 0) {
                nextProbeAt = now + PATH_REFRESH_NS;
                try {
                    workers.execute(() -> {
                        try {
                            probeNetworkPath(TimeUnit.SECONDS.toNanos(2));
                        } finally {
                            probing.set(false);
                        }
                    });
                } catch (RejectedExecutionException stopped) {
                    probing.set(false);
                }
            } else {
                probing.set(false);
            }
        }
        StreamNetworkPath.Observation observed = lastPath;
        return now - observed.observedAt <= PATH_STALE_NS ? observed : StreamNetworkPath.Observation.UNAVAILABLE;
    }

    private static JSONArray readRelayRegions(String clientConfig) {
        try {
            String address = new JSONObject(clientConfig).getString("address");
            String metadata = TailcatNative.describeAddress(address);
            return metadata == null ? null : new JSONObject(metadata).optJSONArray("regions");
        } catch (JSONException unavailable) {
            return null;
        }
    }

    /** Registers the previous owner to be notified after the native client has closed. */
    public void setCloseListener(Runnable listener) {
        synchronized (this) {
            if (!clientClosed) {
                closeListener = listener;
                return;
            }
        }
        listener.run();
    }

    /** Releases the loopback ports immediately and closes the native client on a worker. */
    public void closeAsync() {
        if (closeSockets()) {
            new Thread(this::closeClient, "Tailcat teardown").start();
        }
    }

    @Override
    public void close() {
        if (closeSockets()) {
            closeClient();
        }
    }

    private void closeClient() {
        try {
            TailcatNative.close(client);
        } finally {
            Runnable listener;
            synchronized (this) {
                clientClosed = true;
                listener = closeListener;
                closeListener = null;
            }
            if (listener != null) {
                listener.run();
            }
        }
    }

    private boolean closeSockets() {
        if (!closed.compareAndSet(false, true)) {
            return false;
        }
        for (Closeable listener : listeners) {
            closeQuietly(listener);
        }
        workers.shutdown();
        for (Socket socket : tcpSockets) {
            releaseTcp(socket);
        }
        return true;
    }

    private static void closeQuietly(Closeable resource) {
        try {
            resource.close();
        } catch (IOException ignored) {
            // The resource is being retired.
        }
    }
}
