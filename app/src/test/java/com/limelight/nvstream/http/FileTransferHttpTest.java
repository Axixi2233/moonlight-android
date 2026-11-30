package com.limelight.nvstream.http;

import com.limelight.utils.FileTransferQueue;

import org.junit.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import okio.Buffer;
import okio.BufferedSource;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;

/** Verifies file-transfer request encoding and the bounded binary response contract. */
public class FileTransferHttpTest {
    private static final HttpUrl URL = HttpUrl.get("https://example.com/file-transfer?uniqueid=paired");

    @Test
    public void diagnosticsOmitServerSuppliedTextAndExceptionMessages() {
        assertEquals("http_500:storage_unavailable", FileTransferQueue.diagnosticError(
                new HostFileTransferException(500, "storage_unavailable")));
        assertEquals("http_400", FileTransferQueue.diagnosticError(
                new HostFileTransferException(400, "C:\\private\\document.pdf")));
        assertEquals("FileTransferConnectionException:IOException", FileTransferQueue.diagnosticError(
                new FileTransferConnectionException(new IOException("https://private.example/file"))));
    }

    @Test
    public void queryValuesRoundTripWithoutAddingParameters() throws IOException {
        Map<String, String> args = new LinkedHashMap<>();
        args.put("share", "3");
        args.put("path", "目录/资料 & cache+100%.zip");
        Request request = NvHTTP.buildFileTransferRequest(URL, "list", args, null);

        assertEquals("GET", request.method());
        assertEquals("paired", request.url().queryParameter("uniqueid"));
        assertEquals("list", request.url().queryParameter("action"));
        assertEquals("3", request.url().queryParameter("share"));
        assertEquals("目录/资料 & cache+100%.zip", request.url().queryParameter("path"));
        assertEquals(4, request.url().querySize());
        assertNull(request.body());
    }

    @Test
    public void zeroLengthBodyStillUsesPost() throws IOException {
        Request request = NvHTTP.buildFileTransferRequest(URL, "abort",
                Collections.singletonMap("id", "upload-a"), new byte[0]);

        Buffer buffer = new Buffer();
        request.body().writeTo(buffer);
        assertEquals("POST", request.method());
        assertEquals(0, buffer.size());
    }

    @Test
    public void readKeepsFileBytesThatLookLikeXml() throws IOException {
        byte[] file = {'<', '?', 'x', 'm', 'l', 0, (byte) 0xff};
        try (Response response = response(200, "application/octet-stream", file)) {
            assertArrayEquals(file, NvHTTP.readFileTransferResponse(response, "read"));
        }
    }

    @Test
    public void readRejectsOversizedFileChunks() {
        try (Response response = response(200, "application/octet-stream", new byte[131073])) {
            assertThrows(IOException.class, () -> NvHTTP.readFileTransferResponse(response, "read"));
        }
    }

    @Test
    public void readRejectsOversizedStreamWithoutADeclaredLength() {
        ResponseBody body = new ResponseBody() {
            private final Buffer payload = new Buffer().write(new byte[131073]);

            @Override
            public MediaType contentType() {
                return MediaType.get("application/octet-stream");
            }

            @Override
            public long contentLength() {
                return -1;
            }

            @Override
            public BufferedSource source() {
                return payload;
            }
        };
        try (Response response = response(200, "application/octet-stream", new byte[0]).newBuilder().body(body).build()) {
            assertThrows(IOException.class, () -> NvHTTP.readFileTransferResponse(response, "read"));
        }
    }

    @Test
    public void hostErrorExplainsWhyARequestWasForbidden() {
        try (Response response = response(403, "application/json", "{\"error\":\"disabled\"}".getBytes(StandardCharsets.UTF_8))) {
            HostFileTransferException error = assertThrows(HostFileTransferException.class,
                    () -> NvHTTP.readFileTransferResponse(response, "info"));

            assertEquals("disabled", error.getReason());
            assertEquals(403, error.getStatusCode());
        }
    }

    @Test
    public void missingUploadIsDistinctFromMissingEndpoint() {
        try (Response response = response(404, "application/json", "{\"error\":\"missing_upload\"}".getBytes(StandardCharsets.UTF_8))) {
            HostFileTransferException error = assertThrows(HostFileTransferException.class,
                    () -> NvHTTP.readFileTransferResponse(response, "finish"));

            assertEquals("missing_upload", error.getReason());
        }
    }

    private static Response response(int code, String contentType, byte[] body) {
        return new Response.Builder()
                .request(new Request.Builder().url(URL).build())
                .protocol(Protocol.HTTP_1_1)
                .code(code)
                .message("host response")
                .body(ResponseBody.create(body, MediaType.get(contentType)))
                .build();
    }
}
