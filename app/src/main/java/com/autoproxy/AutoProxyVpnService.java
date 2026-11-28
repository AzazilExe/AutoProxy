package com.autoproxy;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.net.ProxyInfo;
import android.net.VpnService;
import android.os.Build;
import android.os.ParcelFileDescriptor;
import android.service.quicksettings.TileService;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.net.URL;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class AutoProxyVpnService extends VpnService {

    public static final String ACTION_START = "com.autoproxy.START";
    public static final String ACTION_STOP = "com.autoproxy.STOP";

    private static final String API_BASE =
            "https://api.proxyscrape.com/v4/free-proxy-list/get?request=display_proxies&timeout=";
    // Menggunakan HTTPS agar wajib lolos HTTP CONNECT tunnel + TLS handshake (fix ERR_TUNNEL_CONNECTION_FAILED)
    private static final String TEST_URL =
            "https://connectivitycheck.gstatic.com/generate_204";
    private static final String CHANNEL_ID = "proxy_vpn";
    private static final int NOTIF_ID = 1;

    private volatile boolean cancelled;
    private Thread workerThread;
    private ParcelFileDescriptor vpnInterface;
    private LocalProxyRelay localRelay;

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent != null ? intent.getAction() : ACTION_START;
        if (ACTION_STOP.equals(action)) {
            stopProxy();
            stopSelf();
            return START_NOT_STICKY;
        }

        if (ProxyState.state == ProxyState.STATE_OFF) {
            startProxySearch();
        }
        return START_STICKY;
    }

    @Override
    public void onRevoke() {
        stopProxy();
        stopSelf();
    }

    @Override
    public void onDestroy() {
        stopProxy();
        super.onDestroy();
    }

    private void startProxySearch() {
        cancelled = false;
        createNotificationChannel();
        updateState(ProxyState.STATE_SEARCHING, "Mencari proxy...", "");
        startAsForeground("Mencari proxy tercepat...");

        workerThread = new Thread(this::findAndConnectLoop, "AutoProxyFinder");
        workerThread.start();
    }

    private void findAndConnectLoop() {
        Set<String> tested = new HashSet<>();

        // Timeout 1 sampai 1024 kenaikan 2x: 1, 2, 4, 8, 16, 32, 64, 128, 256, 512, 1024
        for (int timeout = 1; timeout <= 1024 && !cancelled; timeout *= 2) {
            updateState(ProxyState.STATE_SEARCHING, "Timeout " + timeout + "ms...", "");
            updateNotification("Cek daftar proxy (timeout " + timeout + "ms)...");

            List<String[]> proxies = fetchProxies(timeout);
            for (String[] entry : proxies) {
                if (cancelled) return;

                String host = entry[0];
                int port = Integer.parseInt(entry[1]);
                String key = host + ":" + port;

                if (!tested.add(key)) {
                    continue;
                }

                updateState(ProxyState.STATE_SEARCHING, "Test " + key + " (" + timeout + "ms)", "");
                if (testHttpsProxy(host, port)) {
                    if (cancelled) return;
                    // Test HTTPS CONNECT berhasil -> langsung pakai dan stop looping
                    if (activateProxy(host, port)) {
                        updateState(ProxyState.STATE_CONNECTED, "ON • " + key, key);
                        updateNotification("Aktif: " + key);
                        return;
                    }
                }
            }
        }

        if (!cancelled) {
            updateState(ProxyState.STATE_OFF, "Proxy tidak ditemukan", "");
            stopForegroundCompat();
            stopSelf();
        }
    }

    private List<String[]> fetchProxies(int timeout) {
        List<String[]> result = new ArrayList<>();
        HttpURLConnection conn = null;
        try {
            URL url = new URL(API_BASE + timeout);
            conn = (HttpURLConnection) url.openConnection();
            conn.setConnectTimeout(5000);
            conn.setReadTimeout(5000);
            conn.setRequestMethod("GET");

            if (conn.getResponseCode() == HttpURLConnection.HTTP_OK) {
                BufferedReader reader = new BufferedReader(
                        new InputStreamReader(conn.getInputStream()));
                String line;
                while ((line = reader.readLine()) != null && !cancelled) {
                    String[] parsed = parseProxyLine(line);
                    if (parsed != null) {
                        result.add(parsed);
                    }
                }
                reader.close();
            }
        } catch (IOException ignored) {
        } finally {
            if (conn != null) conn.disconnect();
        }
        return result;
    }

    private static String[] parseProxyLine(String raw) {
        String line = raw.trim();
        if (line.isEmpty()) return null;

        int schemeIdx = line.indexOf("://");
        if (schemeIdx != -1) {
            String scheme = line.substring(0, schemeIdx).toLowerCase();
            if (!scheme.equals("http") && !scheme.equals("https")) {
                return null;
            }
            line = line.substring(schemeIdx + 3);
        }

        int slashIdx = line.indexOf('/');
        if (slashIdx != -1) {
            line = line.substring(0, slashIdx);
        }

        int colonIdx = line.lastIndexOf(':');
        if (colonIdx <= 0 || colonIdx >= line.length() - 1) return null;

        String host = line.substring(0, colonIdx).trim();
        String portStr = line.substring(colonIdx + 1).trim();
        try {
            int port = Integer.parseInt(portStr);
            if (port < 1 || port > 65535 || host.isEmpty()) return null;
            return new String[]{host, String.valueOf(port)};
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private boolean testHttpsProxy(String host, int port) {
        HttpURLConnection conn = null;
        try {
            Proxy proxy = new Proxy(Proxy.Type.HTTP, new InetSocketAddress(host, port));
            conn = (HttpURLConnection) new URL(TEST_URL).openConnection(proxy);
            conn.setConnectTimeout(3000);
            conn.setReadTimeout(3000);
            conn.setInstanceFollowRedirects(false);
            conn.setRequestMethod("GET");
            int code = conn.getResponseCode();
            // Wajib 204 No Content via HTTPS CONNECT agar bebas ERR_TUNNEL_CONNECTION_FAILED
            return code == 204;
        } catch (Exception ignored) {
            return false;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private boolean activateProxy(String host, int port) {
        try {
            localRelay = new LocalProxyRelay(this, host, port);
            int localPort = localRelay.start();

            Builder builder = new Builder();
            builder.setSession("Proxy");
            builder.addAddress("10.0.0.2", 32);
            builder.addRoute("0.0.0.0", 0);
            try {
                builder.addDisallowedApplication(getPackageName());
            } catch (Exception ignored) {
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                builder.setMetered(false);
                builder.setHttpProxy(ProxyInfo.buildDirectProxy("127.0.0.1", localPort));
            }

            vpnInterface = builder.establish();
            if (vpnInterface == null) {
                localRelay.stop();
                localRelay = null;
                return false;
            }
            return true;
        } catch (Exception e) {
            if (localRelay != null) {
                localRelay.stop();
                localRelay = null;
            }
            return false;
        }
    }

    private void stopProxy() {
        cancelled = true;
        if (workerThread != null) {
            workerThread.interrupt();
            workerThread = null;
        }
        if (localRelay != null) {
            localRelay.stop();
            localRelay = null;
        }
        if (vpnInterface != null) {
            try {
                vpnInterface.close();
            } catch (IOException ignored) {
            }
            vpnInterface = null;
        }
        updateState(ProxyState.STATE_OFF, "OFF", "");
        stopForegroundCompat();
    }

    private void updateState(int state, String text, String proxy) {
        ProxyState.state = state;
        ProxyState.statusText = text;
        ProxyState.activeProxy = proxy;

        Intent i = new Intent(ProxyState.ACTION_STATE_CHANGED);
        i.setPackage(getPackageName());
        sendBroadcast(i);

        try {
            TileService.requestListeningState(this, new ComponentName(this, ProxyTileService.class));
        } catch (Exception ignored) {
        }
    }

    private void createNotificationChannel() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm != null && nm.getNotificationChannel(CHANNEL_ID) == null) {
            NotificationChannel ch = new NotificationChannel(
                    CHANNEL_ID, "Proxy", NotificationManager.IMPORTANCE_LOW);
            nm.createNotificationChannel(ch);
        }
    }

    private Notification buildNotification(String text) {
        Intent openIntent = new Intent(this, MainActivity.class);
        PendingIntent pi = PendingIntent.getActivity(
                this, 0, openIntent, PendingIntent.FLAG_IMMUTABLE);

        return new Notification.Builder(this, CHANNEL_ID)
                .setContentTitle("Proxy")
                .setContentText(text)
                .setSmallIcon(R.drawable.ic_autoproxy)
                .setContentIntent(pi)
                .setOngoing(true)
                .build();
    }

    private void startAsForeground(String text) {
        Notification n = buildNotification(text);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(NOTIF_ID, n);
        }
    }

    private void updateNotification(String text) {
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm != null) {
            nm.notify(NOTIF_ID, buildNotification(text));
        }
    }

    private void stopForegroundCompat() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE);
        } else {
            stopForeground(true);
        }
    }
}
