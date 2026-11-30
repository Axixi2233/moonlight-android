package com.limelight.nvstream;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.IpPrefix;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.RouteInfo;
import android.os.Build;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.net.InetAddress;
import java.net.UnknownHostException;

/** Classifies the endpoint actually selected by the streaming connection. */
public enum StreamNetworkPath {
    UNKNOWN, LAN, PUBLIC, PRIVATE, VPN, P2P, RELAY;

    public static InetAddress decodeEndpoint(byte[] address) {
        if (address == null) {
            return null;
        }
        try {
            return InetAddress.getByAddress(address);
        } catch (UnknownHostException invalid) {
            return null;
        }
    }

    public static StreamNetworkPath forEndpoint(Context context, InetAddress endpoint) {
        if (endpoint == null) {
            return UNKNOWN;
        }
        try {
            if (endpoint.isLoopbackAddress() || endpoint.isLinkLocalAddress()) {
                return LAN;
            }
            ConnectivityManager manager = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (manager != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                Network active = manager.getActiveNetwork();
                NetworkCapabilities caps = active == null ? null : manager.getNetworkCapabilities(active);
                if (caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) {
                    return VPN;
                }
                LinkProperties link = active == null ? null : manager.getLinkProperties(active);
                if (link != null) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        IpPrefix nat64 = link.getNat64Prefix();
                        if (nat64 != null && nat64.contains(endpoint)) {
                            return PUBLIC;
                        }
                    }
                    RouteInfo best = null;
                    for (RouteInfo route : link.getRoutes()) {
                        if (route.matches(endpoint) && (best == null ||
                                route.getDestination().getPrefixLength() > best.getDestination().getPrefixLength())) {
                            best = route;
                        }
                    }
                    if (best != null && best.getDestination().getPrefixLength() > 0 &&
                            (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || best.getType() == RouteInfo.RTN_UNICAST) &&
                            (best.getGateway() == null || best.getGateway().isAnyLocalAddress())) {
                        return LAN;
                    }
                }
            }
            return isPrivateEndpoint(endpoint) ? PRIVATE : PUBLIC;
        } catch (SecurityException unavailable) {
            return UNKNOWN;
        }
    }

    static boolean isPrivateEndpoint(InetAddress endpoint) {
        byte[] raw = endpoint.getAddress();
        return endpoint.isSiteLocalAddress() ||
                (raw.length == 16 && (raw[0] & 0xfe) == 0xfc) ||
                (raw.length == 4 && raw[0] == 100 && (raw[1] & 0xc0) == 0x40);
    }

    /** A single observation keeps the reported route, address and relay identity in sync. */
    public static final class Observation {
        public static final Observation UNAVAILABLE = new Observation(UNKNOWN, "", 0, "", 0);
        public final StreamNetworkPath path;
        public final String address;
        public final long relayRegionId;
        public final String relayRegionCode;
        final long observedAt;

        private Observation(StreamNetworkPath path, String address, long relayRegionId,
                            String relayRegionCode, long observedAt) {
            this.path = path;
            this.address = address;
            this.relayRegionId = relayRegionId;
            this.relayRegionCode = relayRegionCode;
            this.observedAt = observedAt;
        }

        static Observation fromTailcatProbe(String result, JSONArray regions, long observedAt) {
            if (result != null) {
                try {
                    JSONObject probe = new JSONObject(result);
                    String endpoint = probe.optString("endpoint", "");
                    if (!probe.isNull("endpoint") && !endpoint.isEmpty()) {
                        return new Observation(P2P, endpoint, 0, "", observedAt);
                    }
                    long regionId = probe.optLong("derp_region_id");
                    if (regionId > 0) {
                        String code = probe.optString("derp_region_code", "");
                        return new Observation(RELAY, relayAddress(regions, regionId), regionId, code, observedAt);
                    }
                } catch (JSONException malformed) {
                    return UNAVAILABLE;
                }
            }
            return UNAVAILABLE;
        }

        private static String relayAddress(JSONArray regions, long regionId) {
            if (regions != null) {
                for (int i = 0; i < regions.length(); i++) {
                    JSONObject region = regions.optJSONObject(i);
                    if (region != null && region.optLong("RegionID") == regionId) {
                        return uniqueRelayAddress(region.optJSONArray("Nodes"));
                    }
                }
            }
            return "";
        }

        private static String uniqueRelayAddress(JSONArray nodes) {
            if (nodes == null) {
                return "";
            }
            String address = "";
            for (int i = 0; i < nodes.length(); i++) {
                JSONObject node = nodes.optJSONObject(i);
                if (node == null || node.optBoolean("STUNOnly")) {
                    continue;
                }
                String host = node.optString("HostName").trim();
                int port = node.optInt("DERPPort");
                if (host.isEmpty()) {
                    return "";
                }
                String candidate = port > 0 && port != 443 ? hostWithPort(host, port) : host;
                if (!address.isEmpty() && !address.equalsIgnoreCase(candidate)) {
                    // A disco result identifies the region, not a particular node in it.
                    return "";
                }
                address = candidate;
            }
            return address;
        }

        private static String hostWithPort(String host, int port) {
            return (host.contains(":") && !host.startsWith("[") ? "[" + host + "]" : host) + ":" + port;
        }
    }
}
