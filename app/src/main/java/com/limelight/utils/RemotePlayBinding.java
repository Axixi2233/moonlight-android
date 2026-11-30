package com.limelight.utils;

import android.content.Context;
import android.os.Build;
import android.util.AtomicFile;

import com.limelight.nvstream.jni.TailcatNative;
import com.limelight.nvstream.jni.TailcatNetwork;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

/** A private, non-backed-up remote authorization for one paired GameStream host. */
final class RemotePlayBinding {
    private static final long TIMEOUT = 8_000_000_000L;
    private static final int BINDING_PORT = 1;
    final String address;
    final String key;
    final int port;
    final boolean revoked;

    RemotePlayBinding(String address, String key, int port, boolean revoked) {
        this.address = address;
        this.key = key;
        this.port = port;
        this.revoked = revoked;
    }

    private static AtomicFile file(Context context, String host) {
        return new AtomicFile(new File(context.getNoBackupFilesDir(), "remote-play-" + UUID.fromString(host) + ".json"));
    }

    static boolean exists(Context context, String host) {
        try {
            return file(context, host).getBaseFile().isFile();
        } catch (IllegalArgumentException invalidHost) {
            return false;
        }
    }

    static RemotePlayBinding load(Context context, String host) throws IOException, JSONException {
        AtomicFile file = file(context, host);
        if (!file.getBaseFile().exists()) {
            return null;
        }
        JSONObject value = new JSONObject(new String(file.readFully(), StandardCharsets.UTF_8));
        return new RemotePlayBinding(value.getString("address"), value.getString("key"),
                value.getInt("port"), value.optBoolean("revoked"));
    }

    void save(Context context, String host) throws IOException, JSONException {
        AtomicFile file = file(context, host);
        byte[] data = new JSONObject().put("address", address).put("key", key)
                .put("port", port).put("revoked", revoked).toString().getBytes(StandardCharsets.UTF_8);
        FileOutputStream output = file.startWrite();
        try {
            output.write(data);
            file.finishWrite(output);
        } catch (IOException e) {
            file.failWrite(output);
            throw e;
        }
    }

    static void delete(Context context, String host) {
        file(context, host).delete();
        pendingFile(context, host).delete();
    }

    static RemotePlayBinding redeem(Context context, String host, String invite, RemotePlayBinding previous)
            throws IOException, JSONException {
        String[] parts = invite.split(":", 3);
        if (parts.length != 3 || !parts[0].equals("mpr1") || !parts[1].matches("[0-9a-f]{64}") ||
                !parts[2].matches("tc[A-Za-z0-9_-]{1,8190}")) {
            throw new Rejected("invalid_invite");
        }
        // Retrying a consumed invite with the same key is safe if the response was lost.
        String privateKey = previous != null ? previous.key : pendingKey(context, host);
        JSONObject reply = request(context, parts[2], privateKey, new JSONObject().put("op", "bind")
                .put("host", host).put("token", parts[1]).put("name", Build.MANUFACTURER + " " + Build.MODEL));
        check(reply);
        RemotePlayBinding binding = new RemotePlayBinding(reply.getString("address"), privateKey,
                reply.getInt("base"), false);
        binding.save(context, host);
        pendingFile(context, host).delete();
        return binding;
    }

    static void check(JSONObject reply) throws IOException {
        String status = reply.optString("status");
        if (!status.equals("bound")) {
            throw new Rejected(status);
        }
    }

    private static AtomicFile pendingFile(Context context, String host) {
        return new AtomicFile(new File(context.getNoBackupFilesDir(), "remote-play-" + UUID.fromString(host) + ".pending"));
    }

    private static synchronized String pendingKey(Context context, String host) throws IOException, JSONException {
        AtomicFile file = pendingFile(context, host);
        if (file.getBaseFile().exists()) {
            return new String(file.readFully(), StandardCharsets.UTF_8);
        }
        String identity = TailcatNative.generateIdentity();
        if (identity == null) {
            throw new IOException("Tailcat could not create a device identity");
        }
        String value = new JSONObject(identity).getString("private_key");
        FileOutputStream output = file.startWrite();
        try {
            output.write(value.getBytes(StandardCharsets.UTF_8));
            file.finishWrite(output);
        } catch (IOException e) {
            file.failWrite(output);
            throw e;
        }
        return value;
    }

    JSONObject config() throws JSONException {
        return config(address, key);
    }

    private static JSONObject config(String address, String key) throws JSONException {
        return new JSONObject().put("address", address).put("key", key);
    }

    static JSONObject status(long connection, String host) throws IOException, JSONException {
        JSONObject result = exchange(connection, new JSONObject().put("op", "status").put("host", host));
        check(result);
        return result;
    }

    private static JSONObject request(Context context, String address, String key, JSONObject payload)
            throws IOException, JSONException {
        TailcatNetwork.initialize(context);
        long client = TailcatNative.openClient(config(address, key).toString());
        if (client <= 0) {
            throw new IOException("Tailcat client unavailable");
        }
        try {
            return exchange(TailcatNative.dial(client, BINDING_PORT, TailcatNative.TCP, TIMEOUT), payload);
        } finally {
            TailcatNative.close(client);
        }
    }

    private static JSONObject exchange(long connection, JSONObject payload) throws IOException, JSONException {
        if (connection <= 0) {
            throw new IOException("Remote play management unavailable");
        }
        try {
            byte[] bytes = payload.toString().getBytes(StandardCharsets.UTF_8);
            ByteBuffer buffer = ByteBuffer.allocateDirect(2048);
            int sent = 0;
            buffer.put(bytes);
            while (sent < bytes.length) {
                long result = TailcatNative.transfer(connection, buffer, sent, bytes.length - sent, true, TIMEOUT);
                if (TailcatNative.status(result) != 0 || TailcatNative.byteCount(result) <= 0) {
                    throw new IOException("Remote play management write failed");
                }
                sent += TailcatNative.byteCount(result);
            }
            ByteArrayOutputStream reply = new ByteArrayOutputStream();
            while (reply.size() < 16_384) {
                long result = TailcatNative.transfer(connection, buffer, 0, buffer.capacity(), false, TIMEOUT);
                int count = TailcatNative.byteCount(result);
                for (int i = 0; i < count; i++) {
                    int next = buffer.get(i);
                    if (next == '\n') {
                        return new JSONObject(new String(reply.toByteArray(), StandardCharsets.UTF_8));
                    }
                    reply.write(next);
                }
                if (TailcatNative.status(result) != 0 || count == 0) {
                    break;
                }
            }
            throw new IOException("Remote play management reply was incomplete");
        } finally {
            TailcatNative.close(connection);
        }
    }

    static final class Rejected extends IOException {
        final String status;

        Rejected(String status) {
            super("Remote play request was rejected");
            this.status = status;
        }
    }
}
