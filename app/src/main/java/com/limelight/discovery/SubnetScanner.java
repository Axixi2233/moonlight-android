package com.limelight.discovery;

import com.limelight.LimeLog;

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
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** mDNS 跨不了路由，所以逐个请求 /serverinfo；不需要配对证书。 */
public final class SubnetScanner {
    public static final int NVHTTP_PORT = 47989;

    public static final int MAX_ADDRESSES = 65534;

    private static final int MAX_THREAD_COUNT = 256;
    private static final int CONNECT_TIMEOUT_MS = 350;
    private static final int READ_TIMEOUT_MS = 700;
    private static final int MAX_RESPONSE_BYTES = 8192;

    private static final Pattern HOSTNAME = Pattern.compile("<hostname>(.*?)</hostname>");
    private static final Pattern UNIQUE_ID = Pattern.compile("<uniqueid>(.*?)</uniqueid>");

    // 100.64.0.0/10（Tailscale）当备用路由，排在局域网地址之后
    private static final long TAILSCALE_PREFIX = (100L << 24) | (64L << 16);

    /** 一台应答了 /serverinfo 的主机。 */
    public static final class Probe {
        public final String address;
        public final int port;
        public final String hostname;
        public final String uuid;

        Probe(String address, int port, String hostname, String uuid) {
            this.address = address;
            this.port = port;
            this.hostname = hostname;
            this.uuid = uuid;
        }
    }

    /** 把 "172.20.80.16/28, 172.20.81.23" 这样的配置展开成具体地址，非法片段跳过。 */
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

    public static List<Probe> scan(List<String> targets) {
        final List<Probe> found = Collections.synchronizedList(new ArrayList<Probe>());
        if (targets == null || targets.isEmpty()) {
            return found;
        }

        final List<String> queue = targets;
        final int count = queue.size();
        final AtomicInteger next = new AtomicInteger();
        final int threads = Math.min(MAX_THREAD_COUNT, count);
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        for (int i = 0; i < threads; i++) {
            pool.execute(() -> {
                int index;
                while ((index = next.getAndIncrement()) < count) {
                    Probe probe = probe(queue.get(index));
                    if (probe != null) {
                        found.add(probe);
                    }
                }
            });
        }
        pool.shutdown();

        int rounds = (count + threads - 1) / threads;
        long budgetMs = (long) rounds * (CONNECT_TIMEOUT_MS + READ_TIMEOUT_MS + 250) + 2000;
        try {
            if (!pool.awaitTermination(budgetMs, TimeUnit.MILLISECONDS)) {
                pool.shutdownNow();
            }
        } catch (InterruptedException e) {
            pool.shutdownNow();
            Thread.currentThread().interrupt();
        }

        synchronized (found) {
            Collections.sort(found, PROBE_ORDER);
            return new ArrayList<>(found);
        }
    }

    private static final Comparator<Probe> PROBE_ORDER = new Comparator<Probe>() {
        @Override
        public int compare(Probe left, Probe right) {
            boolean leftFallback = isTailscaleRange(left.address);
            boolean rightFallback = isTailscaleRange(right.address);
            if (leftFallback != rightFallback) {
                return leftFallback ? 1 : -1;
            }
            return Long.compare(parseIpv4(left.address), parseIpv4(right.address));
        }
    };

    private static boolean isTailscaleRange(String address) {
        return (parseIpv4(address) & 0xFFC00000L) == TAILSCALE_PREFIX;
    }

    private static Probe probe(String ip) {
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
                return null;
            }
            String body = readLimited(connection.getInputStream());
            if (body == null) {
                return null;
            }
            Matcher hostname = HOSTNAME.matcher(body);
            if (!hostname.find()) {
                return null;
            }
            Matcher uniqueId = UNIQUE_ID.matcher(body);
            return new Probe(ip, NVHTTP_PORT, hostname.group(1), uniqueId.find() ? uniqueId.group(1) : null);
        } catch (IOException e) {
            return null;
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
        long ip = first;
        for (; ip <= last && out.size() < MAX_ADDRESSES; ip++) {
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
