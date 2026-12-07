package com.limelight.discovery;

import com.limelight.LimeLog;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReferenceArray;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/** mDNS 跨不了路由，所以逐个请求 /serverinfo；不需要配对证书。 */
public final class SubnetScanner {
    public static final int NVHTTP_PORT = 47989;

    public static final int MAX_ADDRESSES = 65534;

    private static final int MAX_THREAD_COUNT = 256;
    private static final int CONNECT_TIMEOUT_MS = 350;
    private static final int READ_TIMEOUT_MS = 700;
    private static final int CALL_TIMEOUT_MS = CONNECT_TIMEOUT_MS + READ_TIMEOUT_MS + 250;
    private static final int MAX_RESPONSE_BYTES = 8192;

    private static final Pattern HOSTNAME = Pattern.compile("<hostname>(.*?)</hostname>");
    private static final Pattern UNIQUE_ID = Pattern.compile("<uniqueid>(.*?)</uniqueid>");

    /** 一台应答了 /serverinfo 的主机。 */
    public static final class Probe {
        public final String address;
        public final int port;
        public final String uuid;

        Probe(String address, int port, String uuid) {
            this.address = address;
            this.port = port;
            this.uuid = uuid;
        }
    }

    interface ProbeRequest {
        Probe probe(String address);
    }

    /** 把 "172.20.80.16/28, 172.20.81.23" 这样的配置展开成具体地址，非法片段跳过。 */
    public static List<String> resolveTargets(String raw) {
        Set<String> addresses = new LinkedHashSet<>();
        if (raw == null) {
            return new ArrayList<>();
        }
        for (String token : raw.split("[,\\s]+")) {
            if (Thread.currentThread().isInterrupted()) {
                return Collections.emptyList();
            }
            if (token.isEmpty()) {
                continue;
            }
            if (addresses.size() >= MAX_ADDRESSES) {
                LimeLog.warning("Scan targets truncated at " + MAX_ADDRESSES + " addresses");
                break;
            }
            try {
                if (token.indexOf('/') >= 0) {
                    addCidr(token, addresses);
                } else {
                    addresses.add(formatIpv4(parseIpv4(token)));
                }
            } catch (RuntimeException e) {
                LimeLog.warning("Ignoring invalid scan target '" + token + "': " + e.getMessage());
            }
        }
        return new ArrayList<>(addresses);
    }

    public static List<Probe> scan(List<String> targets) throws InterruptedException {
        if (targets.isEmpty() || Thread.currentThread().isInterrupted()) {
            return Collections.emptyList();
        }
        OkHttpClient client = new OkHttpClient.Builder()
                .connectTimeout(CONNECT_TIMEOUT_MS, TimeUnit.MILLISECONDS)
                .readTimeout(READ_TIMEOUT_MS, TimeUnit.MILLISECONDS)
                .callTimeout(CALL_TIMEOUT_MS, TimeUnit.MILLISECONDS)
                .followRedirects(false)
                .retryOnConnectionFailure(false)
                .build();
        try {
            return scan(targets, address -> probe(client, address), client.dispatcher()::cancelAll);
        } finally {
            client.connectionPool().evictAll();
        }
    }

    static List<Probe> scan(List<String> targets, ProbeRequest request, Runnable cancelRequests)
            throws InterruptedException {
        final int count = targets.size();
        final AtomicInteger next = new AtomicInteger();
        final int threads = Math.min(MAX_THREAD_COUNT, count);
        final AtomicReferenceArray<Probe> responses = new AtomicReferenceArray<>(count);
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        try {
            for (int i = 0; i < threads && !Thread.currentThread().isInterrupted(); i++) {
                pool.execute(() -> {
                    int index;
                    while (!Thread.currentThread().isInterrupted() && (index = next.getAndIncrement()) < count) {
                        responses.set(index, request.probe(targets.get(index)));
                    }
                });
            }
            pool.shutdown();
            int rounds = (count + threads - 1) / threads;
            pool.awaitTermination((long) rounds * CALL_TIMEOUT_MS + 2000, TimeUnit.MILLISECONDS);
        } finally {
            if (!pool.isTerminated()) {
                pool.shutdownNow();
                cancelRequests.run();
                pool.awaitTermination(CALL_TIMEOUT_MS, TimeUnit.MILLISECONDS);
            }
        }

        // Prefer the configured target order, regardless of when each host replied.
        List<Probe> found = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            Probe response = responses.get(i);
            if (response != null) {
                found.add(response);
            }
        }
        return found;
    }

    private static Probe probe(OkHttpClient client, String ip) {
        if (Thread.currentThread().isInterrupted()) {
            return null;
        }
        Request request = new Request.Builder()
                .url("http://" + ip + ":" + NVHTTP_PORT + "/serverinfo")
                .header("Accept", "application/xml")
                .build();
        try (Response response = client.newCall(request).execute()) {
            ResponseBody body = response.body();
            if (response.code() != 200 || body == null) {
                return null;
            }
            String xml = readLimited(body.byteStream());
            Matcher uniqueId = UNIQUE_ID.matcher(xml);
            if (HOSTNAME.matcher(xml).find() && uniqueId.find()) {
                String uuid = uniqueId.group(1).trim();
                if (!uuid.isEmpty()) {
                    return new Probe(ip, NVHTTP_PORT, uuid);
                }
            }
            return null;
        } catch (IOException e) {
            return null;
        }
    }

    private static String readLimited(InputStream in) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        byte[] chunk = new byte[1024];
        int read;
        while (buffer.size() < MAX_RESPONSE_BYTES
                && (read = in.read(chunk, 0, Math.min(chunk.length, MAX_RESPONSE_BYTES - buffer.size()))) != -1) {
            buffer.write(chunk, 0, read);
        }
        return new String(buffer.toByteArray(), StandardCharsets.UTF_8);
    }

    private static void addCidr(String token, Set<String> out) {
        int slash = token.indexOf('/');
        long base = parseIpv4(token.substring(0, slash));
        int prefix = Integer.parseInt(token.substring(slash + 1));
        if (prefix < 0 || prefix > 32) {
            throw new IllegalArgumentException("prefix out of range");
        }
        long mask = prefix == 0 ? 0L : (0xFFFFFFFFL << (32 - prefix)) & 0xFFFFFFFFL;
        long network = base & mask;
        long broadcast = network | (~mask & 0xFFFFFFFFL);
        // /31 和 /32 没有网络号/广播地址的概念，整段都可用
        long first = prefix >= 31 ? network : network + 1;
        long last = prefix >= 31 ? broadcast : broadcast - 1;
        long ip = first;
        for (; ip <= last && out.size() < MAX_ADDRESSES; ip++) {
            if (Thread.currentThread().isInterrupted()) {
                return;
            }
            out.add(formatIpv4(ip));
        }
        if (ip <= last) {
            LimeLog.warning("Scan targets truncated at " + MAX_ADDRESSES + " addresses");
        }
    }

    static long parseIpv4(String text) {
        String[] parts = text.trim().split("\\.");
        if (parts.length != 4) {
            throw new IllegalArgumentException("expected a.b.c.d");
        }
        long value = 0;
        for (String part : parts) {
            int octet = Integer.parseInt(part);
            if (octet < 0 || octet > 255) {
                throw new IllegalArgumentException("octet out of range");
            }
            value = (value << 8) | octet;
        }
        return value;
    }

    private static String formatIpv4(long value) {
        return ((value >> 24) & 0xFF) + "." + ((value >> 16) & 0xFF) + "."
                + ((value >> 8) & 0xFF) + "." + (value & 0xFF);
    }

    private SubnetScanner() {}
}
