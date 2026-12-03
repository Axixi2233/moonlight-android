package com.limelight.discovery;

import com.limelight.LimeLog;
import com.limelight.nvstream.http.ComputerDetails;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/** mDNS 跨不了路由，所以逐个请求 /serverinfo；不需要配对证书。 */
public final class SubnetScanner {
    public static final int NVHTTP_PORT = 47989;

    // 防误填 /16 把整个校园网扫一遍
    public static final int MAX_ADDRESSES = 1024;

    // 高并发是为了压住上限 1024 个地址的最坏耗时：实测 762 个全不通约 4.9 秒
    private static final int THREAD_COUNT = 128;
    private static final int CONNECT_TIMEOUT_MS = 350;
    private static final int READ_TIMEOUT_MS = 700;
    private static final int MAX_RESPONSE_BYTES = 8192;
    private static final String SERVERINFO_MARKER = "<hostname>";

    public static List<String> resolveTargets(String raw) {
        Set<String> addresses = new LinkedHashSet<>();
        if (raw == null) {
            return new ArrayList<>();
        }
        for (String token : raw.split("[,\\s]+")) {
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

    public static List<ComputerDetails.AddressTuple> scan(List<String> targets) {
        final List<ComputerDetails.AddressTuple> found = Collections.synchronizedList(new ArrayList<>());
        if (targets == null || targets.isEmpty()) {
            return found;
        }

        ExecutorService pool = Executors.newFixedThreadPool(Math.min(THREAD_COUNT, targets.size()));
        for (final String ip : targets) {
            pool.execute(() -> {
                if (probe(ip)) {
                    found.add(new ComputerDetails.AddressTuple(ip, NVHTTP_PORT));
                }
            });
        }
        pool.shutdown();

        int rounds = (targets.size() + THREAD_COUNT - 1) / THREAD_COUNT;
        long budgetMs = (long) rounds * (CONNECT_TIMEOUT_MS + READ_TIMEOUT_MS) + 2000;
        try {
            if (!pool.awaitTermination(budgetMs, TimeUnit.MILLISECONDS)) {
                pool.shutdownNow();
            }
        } catch (InterruptedException e) {
            pool.shutdownNow();
            Thread.currentThread().interrupt();
        }

        synchronized (found) {
            Collections.sort(found, new Comparator<ComputerDetails.AddressTuple>() {
                @Override
                public int compare(ComputerDetails.AddressTuple left, ComputerDetails.AddressTuple right) {
                    return Long.compare(parseIpv4(left.address), parseIpv4(right.address));
                }
            });
            return new ArrayList<>(found);
        }
    }

    private static boolean probe(String ip) {
        HttpURLConnection connection = null;
        try {
            URL url = new URL("http://" + ip + ":" + NVHTTP_PORT + "/serverinfo");
            connection = (HttpURLConnection) url.openConnection();
            connection.setConnectTimeout(CONNECT_TIMEOUT_MS);
            connection.setReadTimeout(READ_TIMEOUT_MS);
            connection.setUseCaches(false);
            connection.setInstanceFollowRedirects(false);
            connection.setRequestProperty("Accept", "application/xml");
            if (connection.getResponseCode() != HttpURLConnection.HTTP_OK) {
                return false;
            }
            String body = readLimited(connection.getInputStream());
            return body != null && body.contains(SERVERINFO_MARKER);
        } catch (IOException e) {
            return false;
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private static String readLimited(InputStream in) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        byte[] chunk = new byte[1024];
        try {
            int read;
            while (buffer.size() < MAX_RESPONSE_BYTES && (read = in.read(chunk)) != -1) {
                buffer.write(chunk, 0, Math.min(read, MAX_RESPONSE_BYTES - buffer.size()));
            }
        } finally {
            in.close();
        }
        return new String(buffer.toByteArray(), "UTF-8");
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
        for (long ip = first; ip <= last && out.size() < MAX_ADDRESSES; ip++) {
            out.add(formatIpv4(ip));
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
