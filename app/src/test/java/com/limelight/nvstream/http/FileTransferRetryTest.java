package com.limelight.nvstream.http;

import org.junit.Test;

import java.io.IOException;
import java.net.SocketException;
import java.util.concurrent.atomic.AtomicInteger;

import javax.net.ssl.SSLException;
import javax.net.ssl.SSLPeerUnverifiedException;

import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;
import okio.Buffer;
import okio.BufferedSource;
import okio.Okio;
import okio.Source;
import okio.Timeout;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

/** Checks that a failed read can be repeated without replaying requests that write files. */
public class FileTransferRetryTest {
    private static final MediaType BINARY = MediaType.get("application/octet-stream");
    private static final Request READ = new Request.Builder()
            .url("https://example.invalid/file-transfer?action=read&offset=131072")
            .build();

    @Test
    public void interruptedDownloadReadsTheSameOffsetAgain() throws IOException {
        byte[] expected = {1, 2, 3, 4};
        AtomicInteger calls = new AtomicInteger();
        OkHttpClient client = new OkHttpClient.Builder().addInterceptor(chain -> {
            assertEquals("131072", chain.request().url().queryParameter("offset"));
            ResponseBody body = calls.incrementAndGet() == 1
                    ? interruptAfterTwoBytes() : ResponseBody.create(expected, BINARY);
            return new Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                    .code(200).message("OK").body(body).build();
        }).build();

        AtomicInteger retries = new AtomicInteger();
        assertArrayEquals(expected, NvHTTP.executeFileTransferRequest(client, READ, "read", failure -> {
            assertEquals(SSLException.class, failure.getClass());
            assertEquals(1, calls.get());
            retries.incrementAndGet();
        }));
        assertEquals(2, calls.get());
        assertEquals(1, retries.get());
    }

    @Test
    public void persistentReadFailureGetsOnlyOneRetry() {
        AtomicInteger calls = new AtomicInteger();
        OkHttpClient client = new OkHttpClient.Builder().addInterceptor(chain -> {
            calls.incrementAndGet();
            throw new SocketException("Connection reset");
        }).build();

        AtomicInteger retries = new AtomicInteger();
        assertThrows(SocketException.class, () -> NvHTTP.executeFileTransferRequest(client, READ, "read",
                failure -> retries.incrementAndGet()));
        assertEquals(2, calls.get());
        assertEquals(1, retries.get());
    }

    @Test
    public void uploadCompletionIsNeverReplayedAfterConnectionFailure() {
        AtomicInteger calls = new AtomicInteger();
        OkHttpClient client = new OkHttpClient.Builder().addInterceptor(chain -> {
            calls.incrementAndGet();
            throw new SSLException("Read error");
        }).build();
        Request finish = new Request.Builder().url("https://example.invalid/file-transfer?action=finish")
                .post(RequestBody.create(new byte[0], BINARY)).build();

        assertThrows(SSLException.class, () -> NvHTTP.executeFileTransferRequest(client, finish, "finish",
                failure -> { throw new AssertionError("Upload completion was retried"); }));
        assertEquals(1, calls.get());
    }

    @Test
    public void certificateFailureDoesNotRetry() {
        AtomicInteger calls = new AtomicInteger();
        OkHttpClient client = new OkHttpClient.Builder().addInterceptor(chain -> {
            calls.incrementAndGet();
            throw new SSLPeerUnverifiedException("Certificate mismatch");
        }).build();

        assertThrows(SSLPeerUnverifiedException.class, () -> NvHTTP.executeFileTransferRequest(client, READ, "read",
                failure -> { throw new AssertionError("Certificate failure was retried"); }));
        assertEquals(1, calls.get());
    }

    private static ResponseBody interruptAfterTwoBytes() {
        BufferedSource source = Okio.buffer(new Source() {
            private final Buffer first = new Buffer().write(new byte[]{1, 2});

            @Override public long read(Buffer sink, long byteCount) throws IOException {
                if (first.size() == 0) {
                    throw new SSLException("Read error");
                }
                return first.read(sink, Math.min(first.size(), byteCount));
            }

            @Override public Timeout timeout() { return Timeout.NONE; }
            @Override public void close() {}
        });
        return new ResponseBody() {
            @Override public MediaType contentType() { return BINARY; }
            @Override public long contentLength() { return 4; }
            @Override public BufferedSource source() { return source; }
        };
    }
}
