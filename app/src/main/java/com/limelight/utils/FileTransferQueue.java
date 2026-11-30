package com.limelight.utils;

import android.annotation.TargetApi;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.ParcelFileDescriptor;
import android.provider.DocumentsContract;
import android.provider.MediaStore;
import android.provider.OpenableColumns;
import android.webkit.MimeTypeMap;

import com.limelight.LimeLog;
import com.limelight.R;
import com.limelight.nvstream.http.FileTransferConnectionException;
import com.limelight.nvstream.http.HostFileTransferException;
import com.limelight.log.StreamLogStore;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.io.OutputStream;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/** Runs one file transfer at a time for an active stream and remembers successful transfers per PC. */
public final class FileTransferQueue implements AutoCloseable {
    private static final int CHUNK_SIZE = 128 * 1024;
    private static final int RELAY_BYTES_PER_SECOND = 256 * 1024;
    private static final byte[] EMPTY_POST = new byte[0];
    private static final String MIME_BINARY = "application/octet-stream";
    private static final Object HISTORY_LOCK = new Object();

    private final Context context;
    private final ContentResolver resolver;
    private final Request request;
    private final Relay relay;
    private final SharedPreferences history;
    private final String hostId;
    private final List<Job> jobs = new ArrayList<>();
    private final ExecutorService executor = Executors.newSingleThreadExecutor(
            runnable -> new Thread(runnable, "StarCore file transfer"));
    private boolean closed;

    /** Sends a request to the paired PC. A null body denotes GET. */
    @FunctionalInterface
    public interface Request {
        byte[] request(String action, Map<String, String> arguments, byte[] postBody) throws IOException;
    }

    /** Reports whether the stream is currently using a relay. */
    @FunctionalInterface
    public interface Relay {
        boolean isRelay();
    }

    /** Transfer states visible to the file-transfer menu. */
    public enum State {
        QUEUED, TRANSFERRING, COMPLETED, FAILED, CANCELED
    }

    /** A queue row whose progress fields can be read from the UI thread. */
    public static final class Job {
        public volatile String name;
        public final boolean incoming;
        public volatile long size;
        public volatile long transferred;
        public volatile State state = State.QUEUED;
        public volatile String error;
        public volatile Uri receivedUri;
        /** Wall-clock completion timestamp, or zero when older history did not store it. */
        public volatile long completedAtMillis;

        private final Uri source;
        private final Uri destinationTree;
        private final long share;
        private final String path;
        private final String version;
        // Created and removed by the queue worker, including cleanup of abandoned jobs.
        private Uri partialDownload;
        private final String trace = UUID.randomUUID().toString();
        private String stage;
        private long attempt;
        private boolean cancelRequested;
        private boolean committing;

        private Job(String name, boolean incoming, long size, Uri source, Uri destinationTree,
                    long share, String path, String version) {
            this.name = name;
            this.incoming = incoming;
            this.size = size;
            this.source = source;
            this.destinationTree = destinationTree;
            this.share = share;
            this.path = path;
            this.version = version;
        }
    }

    /** Creates a session queue and loads its completed transfers from local storage. */
    public FileTransferQueue(Context context, Request request, Relay relay, String hostId) {
        this.context = context.getApplicationContext();
        this.resolver = this.context.getContentResolver();
        this.request = request;
        this.relay = relay;
        this.hostId = hostId;
        history = this.context.getSharedPreferences("starcore_file_transfer_history", Context.MODE_PRIVATE);
        JSONArray saved = readHistory();
        for (int i = 0; i < saved.length(); i++) {
            JSONObject row = saved.optJSONObject(i);
            if (row == null || !row.has("name")) {
                continue;
            }
            long size = row.optLong("size", -1);
            Job job = new Job(row.optString("name"), row.optBoolean("incoming"), size,
                    null, null, 0, null, null);
            String uri = row.optString("uri", "");
            if (!uri.isEmpty()) {
                job.receivedUri = Uri.parse(uri);
            }
            job.transferred = Math.max(0, size);
            job.completedAtMillis = row.optLong("completedAtMillis", 0);
            job.state = State.COMPLETED;
            jobs.add(job);
        }
    }

    /** Queues documents selected with the Android file picker. */
    public synchronized void enqueueUploads(List<Uri> sources) {
        if (closed) {
            return;
        }
        for (Uri source : sources) {
            Job job = new Job(fallbackName(source), false, -1, source, null, 0, null, null);
            jobs.add(job);
            schedule(job);
        }
    }

    /** Queues the selected listing entries and an optional Storage Access Framework destination. */
    public synchronized void enqueueDownloads(List<JSONObject> items, Uri optionalDestinationTree) {
        if (closed) {
            return;
        }
        for (JSONObject item : items) {
            if (item.optBoolean("directory")) {
                continue;
            }
            Job job = new Job(item.optString("name"), true, item.optLong("size", -1), null,
                    optionalDestinationTree, item.optLong("share", 0),
                    item.optString("path"), item.optString("version"));
            jobs.add(job);
            schedule(job);
        }
    }

    /** Returns queue rows from newest to oldest. The individual rows expose live progress. */
    public synchronized List<Job> snapshot() {
        List<Job> result = new ArrayList<>(jobs);
        Collections.reverse(result);
        return result;
    }

    /** Clears finished rows for one direction without deleting the transferred files. */
    public synchronized void clearHistory(boolean incoming) {
        Iterator<Job> it = jobs.iterator();
        while (it.hasNext()) {
            Job job = it.next();
            if (job.incoming == incoming && job.state != State.QUEUED && job.state != State.TRANSFERRING) {
                it.remove();
                if (!closed && job.incoming && job.state == State.FAILED) {
                    executor.execute(() -> discardPartialDownload(job));
                }
            }
        }
        synchronized (HISTORY_LOCK) {
            JSONArray saved = readHistory();
            JSONArray kept = new JSONArray();
            for (int i = 0; i < saved.length(); i++) {
                JSONObject row = saved.optJSONObject(i);
                if (row != null && row.optBoolean("incoming") != incoming) {
                    kept.put(row);
                }
            }
            history.edit().putString(hostId, kept.toString()).apply();
        }
    }

    /** Cancels a queued or in-progress job, letting the worker clean up partial data. */
    public synchronized void cancel(Job job) {
        if (!closed && jobs.contains(job)) {
            requestCancellation(job);
        }
    }

    /** Queues a failed or canceled transfer, resuming a retained partial download when possible. */
    public synchronized void retry(Job job) {
        if (!closed && jobs.contains(job) && (job.state == State.FAILED || job.state == State.CANCELED)) {
            schedule(job);
        }
    }

    /** Cancels unfinished transfers and returns immediately. */
    @Override
    public synchronized void close() {
        if (closed) {
            return;
        }
        closed = true;
        for (Job job : jobs) {
            requestCancellation(job);
            if (job.incoming && job.state == State.FAILED) {
                executor.execute(() -> discardPartialDownload(job));
            }
        }
        executor.shutdown();
    }

    private void schedule(Job job) {
        long attempt = ++job.attempt;
        job.cancelRequested = false;
        job.committing = false;
        if (!job.incoming) {
            job.transferred = 0;
        }
        job.error = null;
        job.state = State.QUEUED;
        executor.execute(() -> run(job, attempt));
    }

    private void requestCancellation(Job job) {
        if (job.state == State.QUEUED) {
            job.state = State.CANCELED;
            job.stage = "queued";
            logJob(job, "canceled");
            if (job.incoming) {
                executor.execute(() -> discardPartialDownload(job));
            }
        } else if (job.state == State.TRANSFERRING && !job.committing) {
            job.cancelRequested = true;
            notifyAll();
        }
    }

    private void run(Job job, long attempt) {
        synchronized (this) {
            if (job.state != State.QUEUED || job.attempt != attempt) {
                return;
            }
            job.state = State.TRANSFERRING;
        }
        job.stage = job.incoming ? "destination" : "source";
        logJob(job, attempt == 1 ? "start" : "retry");
        try {
            if (job.incoming) {
                download(job);
            } else {
                upload(job);
            }
            long completedAtMillis = System.currentTimeMillis();
            synchronized (this) {
                job.completedAtMillis = completedAtMillis;
                try {
                    saveCompleted(job);
                } catch (JSONException e) {
                    LimeLog.warning("Could not save StarCore transfer history");
                }
                job.state = State.COMPLETED;
            }
            logJob(job, "complete");
        } catch (IOException | RuntimeException e) {
            boolean discard;
            synchronized (this) {
                discard = job.incoming && (closed || job.cancelRequested || job.transferred == 0
                        || !(e instanceof FileTransferConnectionException) || e.getSuppressed().length != 0);
                if (job.cancelRequested) {
                    job.state = State.CANCELED;
                } else {
                    LimeLog.warning("StarCore file " + (job.incoming ? "download" : "upload") +
                            " failed after " + job.transferred + " bytes: " + e.getClass().getSimpleName());
                    String message = e.getLocalizedMessage();
                    job.error = e instanceof FileTransferConnectionException
                            ? context.getString(R.string.file_transfer_connection_interrupted)
                            : message == null ? e.getClass().getSimpleName() : message;
                    job.state = State.FAILED;
                }
                logJob(job, job.state == State.CANCELED ? "canceled" : "failed:" + diagnosticError(e));
            }
            if (discard) {
                discardPartialDownload(job);
            }
        }
    }

    /** Formats only safe error categories from exceptions and the file transfer protocol. */
    public static String diagnosticError(Throwable error) {
        if (error instanceof HostFileTransferException) {
            HostFileTransferException host = (HostFileTransferException) error;
            String reason = host.getReason();
            switch (reason) {
                case "disabled":
                case "no_stream":
                case "invalid_file":
                case "storage_unavailable":
                case "missing_upload":
                case "busy":
                case "invalid_request":
                case "unsupported":
                case "unpaired":
                    return "http_" + host.getStatusCode() + ":" + reason;
                default:
                    return "http_" + host.getStatusCode();
            }
        }
        return error.getClass().getSimpleName() + (error.getCause() == null ? ""
                : ":" + error.getCause().getClass().getSimpleName());
    }

    private void logJob(Job job, String result) {
        StreamLogStore.recordFeatureEvent(context, "FILE_TRANSFER", "trace=" + job.trace
                + " direction=" + (job.incoming ? "download" : "upload") + " stage=" + job.stage
                + " attempt=" + job.attempt + " bytes=" + job.transferred + " total=" + job.size
                + " result=" + result);
    }

    private void upload(Job job) throws IOException {
        String[] columns = {OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE};
        job.size = -1;
        try (Cursor cursor = resolver.query(job.source, columns, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int name = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (name >= 0 && !cursor.isNull(name)) {
                    job.name = cursor.getString(name);
                }
                int size = cursor.getColumnIndex(OpenableColumns.SIZE);
                if (size >= 0 && !cursor.isNull(size)) {
                    job.size = cursor.getLong(size);
                }
            }
        }
        checkName(job.name);
        checkActive(job);

        if (job.size >= 0) {
            sendUpload(job, null);
            return;
        }

        // Some cloud or virtual documents have no advertised size. Stage only those inputs.
        File staged = File.createTempFile("starcore-upload-", ".part", context.getCacheDir());
        try {
            try (InputStream input = openSource(job.source);
                 OutputStream output = new FileOutputStream(staged)) {
                byte[] buffer = new byte[CHUNK_SIZE];
                int count;
                while ((count = readBytes(input, buffer, 0, buffer.length)) != -1) {
                    checkActive(job);
                    output.write(buffer, 0, count);
                }
            }
            job.size = staged.length();
            sendUpload(job, staged);
        } finally {
            if (!staged.delete()) {
                LimeLog.warning("Could not remove staged StarCore upload");
            }
        }
    }

    private InputStream openSource(Uri source) throws IOException {
        InputStream input = resolver.openInputStream(source);
        if (input == null) {
            throw new IOException("Unable to open selected file");
        }
        return input;
    }

    private void sendUpload(Job job, File staged) throws IOException {
        String id = UUID.randomUUID().toString();
        Map<String, String> args = new HashMap<>();
        args.put("id", id);
        args.put("trace", job.trace);
        args.put("name", job.name);
        args.put("size", Long.toString(job.size));
        Map<String, String> idOnly = new HashMap<>();
        idOnly.put("id", id);
        idOnly.put("trace", job.trace);
        boolean began = false;
        boolean completed = false;
        try {
            try (InputStream input = staged == null ? openSource(job.source) : new FileInputStream(staged)) {
                checkActive(job);
                began = true;
                job.stage = "begin";
                request.request("begin", args, EMPTY_POST);
                sendChunks(job, idOnly, input);
            }
            startCommit(job);
            job.stage = "finish";
            byte[] response = request.request("finish", idOnly, EMPTY_POST);
            completed = true;
            try {
                job.name = new JSONObject(new String(response, StandardCharsets.UTF_8)).optString("name", job.name);
            } catch (JSONException e) {
                LimeLog.warning("Could not read the saved StarCore upload name");
            }
        } finally {
            if (began && !completed) {
                try {
                    request.request("abort", idOnly, EMPTY_POST);
                } catch (IOException | RuntimeException ignored) {
                    // The host also expires abandoned uploads, including a lost connection.
                }
            }
        }
    }

    private void sendChunks(Job job, Map<String, String> id, InputStream input) throws IOException {
        byte[] buffer = new byte[CHUNK_SIZE];
        Map<String, String> args = new HashMap<>(id);
        while (job.transferred < job.size) {
            checkActive(job);
            job.stage = "source";
            int bytes = (int) Math.min(buffer.length, job.size - job.transferred);
            int filled = 0;
            while (filled < bytes) {
                int read = readBytes(input, buffer, filled, bytes - filled);
                if (read < 0) {
                    throw new IOException("Selected file shrank during upload");
                }
                filled += read;
                checkActive(job);
            }
            args.put("offset", Long.toString(job.transferred));
            long started = System.nanoTime();
            job.stage = "write";
            request.request("write", args, bytes == buffer.length ? buffer : Arrays.copyOf(buffer, bytes));
            job.transferred += bytes;
            pace(job, started, bytes);
        }
        checkActive(job);
        job.stage = "source";
        if (input.read() != -1) {
            throw new IOException("Selected file grew during upload");
        }
    }

    private void download(Job job) throws IOException {
        checkName(job.name);
        if (job.size < 0 || job.share <= 0 || job.path.isEmpty() || job.version.isEmpty()) {
            throw new IOException("Invalid shared file");
        }
        checkActive(job);
        try (OutputStream output = openDownload(job)) {
            receiveChunks(job, output);
        }
        startCommit(job);
        job.stage = "publish";
        Uri destination = job.partialDownload;
        if (usesMediaStore(job)) {
            publishMediaDownload(destination);
        }
        job.receivedUri = destination;
        job.partialDownload = null;
        job.name = displayName(destination, job.name);
    }

    private OutputStream openDownload(Job job) throws IOException {
        if (job.partialDownload != null) {
            try {
                OutputStream output = reopenPartialDownload(job);
                logJob(job, "resume");
                return output;
            } catch (IOException | RuntimeException e) {
                // Some document providers do not support reopening a file for random access.
                LimeLog.warning("Restarting StarCore download: " + e.getClass().getSimpleName());
                logJob(job, "restart_from_zero:" + diagnosticError(e));
                discardPartialDownload(job);
            }
        }
        job.transferred = 0;
        checkActive(job);
        job.partialDownload = usesMediaStore(job) ? reserveMediaDownload(job.name)
                : reserveDocument(job.destinationTree, job.name);
        if (job.partialDownload == null) {
            throw new IOException("Unable to create the destination file");
        }
        OutputStream output = resolver.openOutputStream(job.partialDownload, "w");
        if (output == null) {
            throw new IOException("Unable to write to the destination file");
        }
        return output;
    }

    private OutputStream reopenPartialDownload(Job job) throws IOException {
        ParcelFileDescriptor descriptor = resolver.openFileDescriptor(job.partialDownload, "rw");
        if (descriptor == null) {
            throw new IOException("Unable to reopen the partial download");
        }
        FileOutputStream output = new ParcelFileDescriptor.AutoCloseOutputStream(descriptor);
        try {
            seekToDownloadOffset(output.getChannel(), job.transferred);
            return output;
        } catch (IOException | RuntimeException e) {
            try {
                output.close();
            } catch (IOException closeError) {
                e.addSuppressed(closeError);
            }
            throw e;
        }
    }

    static void seekToDownloadOffset(FileChannel channel, long offset) throws IOException {
        if (channel.size() != offset) {
            throw new IOException("Partial download length changed");
        }
        channel.position(offset);
    }

    private static boolean usesMediaStore(Job job) {
        return job.destinationTree == null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q;
    }

    private void receiveChunks(Job job, OutputStream output) throws IOException {
        Map<String, String> query = new HashMap<>();
        query.put("trace", job.trace);
        query.put("share", Long.toString(job.share));
        query.put("path", job.path);
        query.put("size", Long.toString(job.size));
        query.put("version", job.version);
        do {
            checkActive(job);
            query.put("offset", Long.toString(job.transferred));
            long started = System.nanoTime();
            job.stage = "read";
            byte[] chunk = request.request("read", query, null);
            int expected = (int) Math.min(CHUNK_SIZE, job.size - job.transferred);
            if (chunk == null || chunk.length != expected) {
                throw new IOException("Host returned an incomplete file");
            }
            checkActive(job);
            job.stage = "destination";
            output.write(chunk);
            job.transferred += chunk.length;
            pace(job, started, chunk.length);
        } while (job.transferred < job.size);
    }

    @TargetApi(Build.VERSION_CODES.Q)
    private Uri reserveMediaDownload(String name) {
        ContentValues values = new ContentValues();
        values.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
        values.put(MediaStore.MediaColumns.MIME_TYPE, mimeType(name));
        values.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/StarCore");
        values.put(MediaStore.MediaColumns.IS_PENDING, 1);
        // MediaStore generates a unique backing path for each new entry.
        return resolver.insert(MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), values);
    }

    @TargetApi(Build.VERSION_CODES.Q)
    private void publishMediaDownload(Uri destination) throws IOException {
        ContentValues values = new ContentValues();
        values.put(MediaStore.MediaColumns.IS_PENDING, 0);
        if (resolver.update(destination, values, null, null) != 1) {
            throw new IOException("Unable to publish the downloaded file");
        }
    }

    private Uri reserveDocument(Uri tree, String name) throws IOException {
        if (tree == null) {
            throw new IOException("Select a download folder before receiving files");
        }
        String id = DocumentsContract.getTreeDocumentId(tree);
        Uri parent = DocumentsContract.buildDocumentUriUsingTree(tree, id);
        Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, id);
        String[] columns = {DocumentsContract.Document.COLUMN_DISPLAY_NAME};
        Set<String> names = new HashSet<>();
        try (Cursor cursor = resolver.query(children, columns, null, null, null)) {
            if (cursor == null) {
                throw new IOException("Unable to list the selected download folder");
            }
            while (cursor.moveToNext()) {
                String existing = cursor.getString(0);
                if (existing != null) {
                    names.add(existing.toLowerCase(Locale.ROOT));
                }
            }
        }

        int dot = name.lastIndexOf('.');
        String base = dot > 0 ? name.substring(0, dot) : name;
        String extension = dot > 0 ? name.substring(dot) : "";
        String candidate = name;
        for (int suffix = 1; names.contains(candidate.toLowerCase(Locale.ROOT)); suffix++) {
            candidate = base + " (" + suffix + ")" + extension;
        }
        // Create a fresh document and write only to the URI returned by the provider.
        return DocumentsContract.createDocument(resolver, parent, mimeType(name), candidate);
    }

    private void discardPartialDownload(Job job) {
        Uri destination = job.partialDownload;
        if (destination == null) {
            return;
        }
        job.partialDownload = null;
        try {
            boolean deleted = usesMediaStore(job) ? resolver.delete(destination, null, null) == 1
                    : DocumentsContract.deleteDocument(resolver, destination);
            if (!deleted) {
                LimeLog.warning("Could not remove partial StarCore download");
            }
        } catch (IOException | RuntimeException e) {
            LimeLog.warning("Could not remove partial StarCore download: " + e.getClass().getSimpleName());
        }
    }

    private String displayName(Uri uri, String fallback) {
        String[] columns = {OpenableColumns.DISPLAY_NAME};
        try (Cursor cursor = resolver.query(uri, columns, null, null, null)) {
            if (cursor != null && cursor.moveToFirst() && !cursor.isNull(0)) {
                return cursor.getString(0);
            }
        } catch (RuntimeException ignored) {
            // Some providers do not expose metadata after publishing.
        }
        return fallback;
    }

    private synchronized void startCommit(Job job) throws InterruptedIOException {
        checkActive(job);
        job.committing = true;
    }

    private synchronized void checkActive(Job job) throws InterruptedIOException {
        if (job.cancelRequested) {
            throw new InterruptedIOException("File transfer canceled");
        }
    }

    private synchronized void pace(Job job, long started, int bytes) throws IOException {
        if (relay.isRelay()) {
            long duration = TimeUnit.SECONDS.toNanos(1) * bytes / RELAY_BYTES_PER_SECOND;
            long remaining;
            while (!job.cancelRequested && (remaining = duration - (System.nanoTime() - started)) > 0) {
                try {
                    TimeUnit.NANOSECONDS.timedWait(this, remaining);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new InterruptedIOException("File transfer interrupted");
                }
            }
        }
        checkActive(job);
    }

    private static int readBytes(InputStream input, byte[] buffer, int offset, int count) throws IOException {
        int read = input.read(buffer, offset, count);
        if (read != 0) {
            return read;
        }
        int value = input.read();
        if (value == -1) {
            return -1;
        }
        buffer[offset] = (byte) value;
        return 1;
    }

    private static void checkName(String name) throws IOException {
        if (name == null || name.trim().isEmpty() || ".".equals(name) || "..".equals(name)
                || name.indexOf('/') >= 0 || name.indexOf('\\') >= 0 || name.indexOf('\0') >= 0) {
            throw new IOException("Invalid file name");
        }
    }

    private static String fallbackName(Uri uri) {
        String segment = uri.getLastPathSegment();
        return segment == null ? "file" : segment.substring(segment.lastIndexOf('/') + 1);
    }

    private static String mimeType(String name) {
        int dot = name.lastIndexOf('.');
        String extension = dot < 0 ? "" : name.substring(dot + 1).toLowerCase(Locale.ROOT);
        String mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension);
        return mime == null ? MIME_BINARY : mime;
    }

    private JSONArray readHistory() {
        try {
            return new JSONArray(history.getString(hostId, "[]"));
        } catch (JSONException e) {
            return new JSONArray();
        }
    }

    private void saveCompleted(Job job) throws JSONException {
        JSONObject row = new JSONObject();
        row.put("name", job.name);
        row.put("incoming", job.incoming);
        row.put("size", job.size);
        row.put("completedAtMillis", job.completedAtMillis);
        if (job.receivedUri != null) {
            row.put("uri", job.receivedUri.toString());
        }
        synchronized (HISTORY_LOCK) {
            JSONArray saved = readHistory();
            saved.put(row);
            history.edit().putString(hostId, saved.toString()).apply();
        }
    }
}
