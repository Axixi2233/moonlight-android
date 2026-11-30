package com.limelight.nvstream.http;

import org.junit.Test;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/** Exercises file transfer against a host that closes idle connections after five seconds. */
public class FileTransferConnectionPoolTest {
    @Test(timeout = 15000)
    public void firstUploadAfterHostIdleTimeoutUsesFreshConnection() throws Exception {
        OkHttpClient client = new OkHttpClient.Builder()
                .connectionPool(NvHTTP.newFileTransferConnectionPool())
                .retryOnConnectionFailure(false)
                .callTimeout(5, TimeUnit.SECONDS)
                .build();
        try (ServerSocket listener = new ServerSocket(0, 2, InetAddress.getByName("127.0.0.1"))) {
            listener.setSoTimeout(12000);
            CountDownLatch firstConnectionClosed = new CountDownLatch(1);
            FutureTask<Void> host = new FutureTask<>(() -> {
                try (Socket first = listener.accept()) {
                    reply(first);
                    Thread.sleep(TimeUnit.SECONDS.toMillis(5));
                    first.shutdownOutput();
                }
                firstConnectionClosed.countDown();
                try (Socket next = listener.accept()) {
                    reply(next);
                }
                return null;
            });
            Thread worker = new Thread(host, "File transfer test host");
            worker.setDaemon(true);
            worker.start();

            String address = "http://" + listener.getInetAddress().getHostAddress() + ":" + listener.getLocalPort();
            Request info = new Request.Builder().url(address + "/file-transfer?action=info").build();
            assertResponse(client, info);
            assertTrue(firstConnectionClosed.await(8, TimeUnit.SECONDS));

            Request upload = new Request.Builder().url(address + "/file-transfer?action=begin")
                    .post(RequestBody.create(new byte[0], null)).build();
            assertResponse(client, upload);
            host.get(2, TimeUnit.SECONDS);
        } finally {
            client.connectionPool().evictAll();
        }
    }

    private static void reply(Socket socket) throws IOException {
        socket.setSoTimeout(2000);
        BufferedReader request = new BufferedReader(
                new InputStreamReader(socket.getInputStream(), StandardCharsets.US_ASCII));
        while (true) {
            String line = request.readLine();
            if (line == null) throw new IOException("Request headers ended early");
            if (line.isEmpty()) break;
        }
        byte[] response = ("HTTP/1.1 200 OK\r\nContent-Length: 2\r\n"
                + "Content-Type: application/json\r\n\r\n{}").getBytes(StandardCharsets.US_ASCII);
        socket.getOutputStream().write(response);
        socket.getOutputStream().flush();
    }

    private static void assertResponse(OkHttpClient client, Request request) throws IOException {
        try (Response response = client.newCall(request).execute()) {
            assertEquals(200, response.code());
            assertEquals("{}", response.body().string());
        }
    }
}
