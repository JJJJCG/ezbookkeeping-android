package io.github.jjjjcg.ezbookkeeping;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import java.util.function.Consumer;

/** Listen only while visible. Never request scans or background location. */
final class WifiMonitor {
    private final Context app;
    private final ConnectivityManager manager;
    private final Handler main = new Handler(Looper.getMainLooper());
    private ConnectivityManager.NetworkCallback callback;
    private int generation;
    private String next;

    WifiMonitor(Context context) {
        app = context.getApplicationContext();
        manager = app.getSystemService(ConnectivityManager.class);
    }

    static boolean granted(Context c) {
        return c.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    void stop() {
        generation++;
        main.removeCallbacksAndMessages(null);
        if (callback != null) {
            try { manager.unregisterNetworkCallback(callback); }
            catch (IllegalArgumentException ignored) {}
            callback = null;
        }
    }

    void start(Consumer<String> sink) {
        stop();
        if (!granted(app) || manager == null) { sink.accept(""); return; }
        int id = generation;
        next = "";
        Runnable deliver = () -> { if (id == generation) sink.accept(next); };
        main.postDelayed(deliver, 1300);
        Consumer<NetworkCapabilities> changed = caps -> {
            if (generation != id) return;
            next = read(caps);
            main.removeCallbacks(deliver);
            main.postDelayed(deliver, next.isEmpty() ? 600 : 120);
        };
        if (Build.VERSION.SDK_INT >= 31) {
            callback = new ConnectivityManager.NetworkCallback(ConnectivityManager.NetworkCallback.FLAG_INCLUDE_LOCATION_INFO) {
                @Override public void onCapabilitiesChanged(Network network, NetworkCapabilities caps) { changed.accept(caps); }
                @Override public void onLost(Network network) { changed.accept(null); }
            };
        } else {
            callback = new ConnectivityManager.NetworkCallback() {
                @Override public void onCapabilitiesChanged(Network network, NetworkCapabilities caps) { changed.accept(caps); }
                @Override public void onLost(Network network) { changed.accept(null); }
            };
        }
        try { manager.registerDefaultNetworkCallback(callback, main); }
        catch (RuntimeException e) { stop(); sink.accept(""); }
    }

    @SuppressWarnings("deprecation")
    private String read(NetworkCapabilities caps) {
        if (caps == null || !caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                || caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
                || caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL)) return "";
        try {
            WifiInfo info = null;
            if (Build.VERSION.SDK_INT >= 31) {
                if (caps.getTransportInfo() instanceof WifiInfo) info = (WifiInfo) caps.getTransportInfo();
            } else {
                WifiManager wm = app.getSystemService(WifiManager.class);
                if (wm != null) info = wm.getConnectionInfo();
            }
            return info == null ? "" : Routes.ssid(info.getSSID());
        } catch (SecurityException denied) { return ""; }
    }
}
