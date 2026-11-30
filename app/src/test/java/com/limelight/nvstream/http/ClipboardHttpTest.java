package com.limelight.nvstream.http;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import okio.Buffer;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;

public class ClipboardHttpTest {
    private static final HttpUrl URL = HttpUrl.get("https://example.invalid/clipboard?uniqueid=paired");
    private static final String TEXT = " 中文\r\n🙂\nhttps://example.invalid/ä ";

    @Test
    public void sendsTextOnlyInThePostBody() throws IOException {
        Request request = NvHTTP.buildClipboardRequest(URL, TEXT);
        Buffer buffer = new Buffer();
        request.body().writeTo(buffer);

        assertEquals(URL, request.url());
        assertEquals("POST", request.method());
        assertEquals(TEXT, buffer.readUtf8());
        assertEquals("text/plain; charset=utf-8", request.body().contentType().toString());

        Request read = NvHTTP.buildClipboardRequest(URL, null);
        assertEquals("GET", read.method());
        assertNull(read.body());
    }

    @Test
    public void acceptsUnicodePlainTextAndNoContentWriteAcknowledgement() throws IOException {
        assertEquals(TEXT, NvHTTP.readClipboardResponse(response(200, "text/plain; charset=utf-8",
                TEXT.getBytes(StandardCharsets.UTF_8)), false));
        assertNull(NvHTTP.readClipboardResponse(response(204, "text/plain", new byte[0]), true));
    }

    @Test
    public void rejectsBadEncodingAndOversizedText() {
        assertThrows(IOException.class, () -> NvHTTP.buildClipboardRequest(URL, "x\0y"));
        assertThrows(IOException.class, () -> NvHTTP.buildClipboardRequest(URL, "\uD800"));
        char[] wide = new char[25_000];
        java.util.Arrays.fill(wide, '中');
        HostFileTransferException size = assertThrows(HostFileTransferException.class,
                () -> NvHTTP.buildClipboardRequest(URL, new String(wide)));
        assertEquals("clipboard_too_large", size.getReason());

        assertThrows(IOException.class, () -> NvHTTP.readClipboardResponse(
                response(200, "text/plain", new byte[64 * 1024 + 1]), false));
        assertThrows(IOException.class, () -> NvHTTP.readClipboardResponse(
                response(200, "text/plain", new byte[] {(byte) 0xc0, (byte) 0x80}), false));
    }

    @Test
    public void distinguishesAnOldHostFromAnEmptyClipboard() {
        HostFileTransferException missing = assertThrows(HostFileTransferException.class,
                () -> NvHTTP.readClipboardResponse(response(404, "text/plain", new byte[0]), true));
        assertEquals("unsupported", missing.getReason());

        byte[] legacyXml = "<root status_code=\"404\" status_message=\"Not Found\"/>".getBytes(StandardCharsets.UTF_8);
        HostFileTransferException old = assertThrows(HostFileTransferException.class,
                () -> NvHTTP.readClipboardResponse(response(200, "application/xml", legacyXml), false));
        assertEquals("unsupported", old.getReason());

        byte[] error = "{\"error\":\"clipboard_empty\"}".getBytes(StandardCharsets.UTF_8);
        HostFileTransferException empty = assertThrows(HostFileTransferException.class,
                () -> NvHTTP.readClipboardResponse(response(409, "application/json", error), false));
        assertEquals("clipboard_empty", empty.getReason());
    }

    private static Response response(int status, String contentType, byte[] bytes) {
        return new Response.Builder()
                .request(new Request.Builder().url(URL).build())
                .protocol(Protocol.HTTP_1_1)
                .code(status).message("host response")
                .body(ResponseBody.create(bytes, MediaType.get(contentType)))
                .build();
    }
}
