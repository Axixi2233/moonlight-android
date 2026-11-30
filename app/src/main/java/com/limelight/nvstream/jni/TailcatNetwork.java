package com.limelight.nvstream.jni;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.LinkAddress;
import android.net.LinkProperties;
import android.net.Network;
import android.os.Build;

import com.limelight.LimeLog;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Supplies the app's default network to the optional Android Tailcat runtime. */
public final class TailcatNetwork extends ConnectivityManager.NetworkCallback {
    private static boolean initialized;
    private Network current;

    private TailcatNetwork() {}

    public static synchronized void initialize(Context context) {
        if (initialized || Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
            return;
        }
        ConnectivityManager manager =
                (ConnectivityManager) context.getApplicationContext().getSystemService(Context.CONNECTIVITY_SERVICE);
        if (manager == null) {
            return;
        }
        try {
            TailcatNetwork observer = new TailcatNetwork();
            Network active = manager.getActiveNetwork();
            if (!observer.update(active, active == null ? null : manager.getLinkProperties(active))) {
                return;
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                manager.registerDefaultNetworkCallback(observer);
                initialized = true;
            }
            LimeLog.info("Tailcat Android network snapshot initialized");
        } catch (RuntimeException unavailable) {
            LimeLog.warning("Tailcat could not observe the Android default network");
        }
    }

    @Override
    public void onLinkPropertiesChanged(Network network, LinkProperties properties) {
        update(network, properties);
    }

    @Override
    public synchronized void onLost(Network network) {
        if (network.equals(current)) {
            update(null, null);
        }
    }

    private synchronized boolean update(Network network, LinkProperties properties) {
        JSONObject snapshot = new JSONObject();
        try {
            if (properties != null && properties.getInterfaceName() != null) {
                JSONArray addresses = new JSONArray();
                for (LinkAddress link : properties.getLinkAddresses()) {
                    String address = link.getAddress().getHostAddress();
                    int scope = address.indexOf('%');
                    addresses.put((scope >= 0 ? address.substring(0, scope) : address) + "/" + link.getPrefixLength());
                }
                snapshot.put("name", properties.getInterfaceName()).put("addresses", addresses);
            }
        } catch (JSONException invalid) {
            return false;
        }
        if (!TailcatNative.updateAndroidNetwork(snapshot.toString())) {
            return false;
        }
        current = network;
        return true;
    }
}
