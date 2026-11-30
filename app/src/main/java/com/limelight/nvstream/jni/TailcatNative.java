package com.limelight.nvstream.jni;

import java.nio.ByteBuffer;

/** Low-level access to the optional libtailcat ABI. Call blocking methods on a worker thread. */
public final class TailcatNative {
    public static final int TCP = 1;
    public static final int UDP = 2;
    public static final int MAX_UDP_PAYLOAD = 1232;

    static {
        System.loadLibrary("moonlight-core");
    }

    private TailcatNative() {}

    public static native boolean isAvailable();

    /** Returns a positive client handle or a negative Tailcat status code. */
    public static native long openClient(String configJson);

    /** Returns a positive connection handle or a negative Tailcat status code. */
    public static native long dial(long client, int port, int protocol, long timeoutNanos);

    /** Probes the current path and starts direct discovery. JSON may contain a peer address. */
    public static native String discoPing(long client, long timeoutNanos);

    /** Reads relay metadata from an invite without exposing its pre-shared key. */
    public static native String describeAddress(String address);

    /** Updates the interface snapshot when supported by the Android Tailcat runtime. */
    static native boolean updateAndroidNetwork(String snapshot);

    /**
     * Transfers bytes using a direct buffer. For reads, provide a writable buffer.
     * A UDP transfer handles one datagram. Status and byte count can both be significant on error.
     */
    public static long transfer(long connection, ByteBuffer buffer, int offset, int length,
                                boolean write, long timeoutNanos) {
        if (buffer == null || !buffer.isDirect() || (!write && buffer.isReadOnly()) ||
                offset < 0 || length < 0 || offset > buffer.limit() || length > buffer.limit() - offset) {
            throw new IllegalArgumentException("Invalid Tailcat I/O buffer range");
        }
        return transferDirect(connection, buffer, offset, length, write, timeoutNanos);
    }

    private static native long transferDirect(long connection, ByteBuffer buffer, int offset,
                                              int length, boolean write, long timeoutNanos);

    public static int status(long result) {
        return (int) (result >>> 32);
    }

    public static int byteCount(long result) {
        return (int) result;
    }

    /** Interrupts pending I/O and releases this handle and any child handles. */
    public static native int close(long handle);

    /** Sends TCP EOF while keeping the read side open. */
    public static native int closeWrite(long handle);

    /** Generates the client identity locally. The returned JSON contains secret material. */
    public static native String generateIdentity();
}
