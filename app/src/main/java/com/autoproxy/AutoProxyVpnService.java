package com.autoproxy;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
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
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

public class AutoProxyVpnService extends VpnService {

    public static final String ACTION_START = "com.autoproxy.START";
    public static final String ACTION_STOP = "com.autoproxy.STOP";

    private static final String PROXY_LIST_URL =
            "https://api.proxyscrape.com/v4/free-proxy-list/get?request=display_proxies&protocol=http&anonymity=elite&ssl=yes";
    private static final String PING_URL = "https://www.pornhub.com/";
    private static final String UA =
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36";

    private static final int FETCH_TIMEOUT_MS = 10000;
    private static final int PING_TIMEOUT_MS = 5000;
    private static final String CHANNEL_ID = "p";
    private static final int NOTIF_ID = 1;

    private final Object lock = new Object();
    private volatile boolean cancelled;
    private volatile ExecutorService testExecutor;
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
        if (!ProxyState.active) {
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
        updateState(true);
        startAsForeground();
        workerThread = new Thread(this::fetchAndRaceAll, "AP");
        workerThread.start();
    }

    private void fetchAndRaceAll() {
        List<String[]> proxies = fetchProxyList();
        if (cancelled || proxies.isEmpty()) {
            stopAndExit();
            return;
        }

        ExecutorService pool = Executors.newFixedThreadPool(proxies.size());
        testExecutor = pool;
        AtomicBoolean connected = new AtomicBoolean(false);
        CountDownLatch done = new CountDownLatch(proxies.size());

        for (String[] entry : proxies) {
            final String host = entry[0];
            final int port = Integer.parseInt(entry[1]);
            pool.execute(() -> {
                try {
                    if (cancelled || connected.get()) return;
                    if (pingProxy(host, port)) {
                        synchronized (lock) {
                            if (cancelled || connected.get()) return;
                            if (activateProxy(host, port)) {
                                connected.set(true);
                                pool.shutdownNow();
                            }
                        }
                    }
                } finally {
                    done.countDown();
                }
            });
        }

        try {
            done.await();
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        } finally {
            pool.shutdownNow();
            testExecutor = null;
        }

        if (!connected.get() && !cancelled) {
            stopAndExit();
        }
    }

    private void stopAndExit() {
        if (!cancelled) {
            updateState(false);
            stopForegroundCompat();
            stopSelf();
        }
    }

    private List<String[]> fetchProxyList() {
        List<String[]> result = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(PROXY_LIST_URL).openConnection();
            conn.setConnectTimeout(FETCH_TIMEOUT_MS);
            conn.setReadTimeout(FETCH_TIMEOUT_MS);
            conn.setUseCaches(false);
            conn.setRequestMethod("GET");
            conn.setRequestProperty("User-Agent", UA);

            if (conn.getResponseCode() == HttpURLConnection.HTTP_OK) {
                try (BufferedReader reader = new BufferedReader(
                        new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = reader.readLine()) != null && !cancelled) {
                        String[] entry = parseProxyLine(line);
                        if (entry != null && seen.add(entry[0] + ":" + entry[1])) {
                            result.add(entry);
                        }
                    }
                }
            }
        } catch (IOException ignored) {
        } finally {
            if (conn != null) conn.disconnect();
        }
        return result;
    }

    private static String[] parseProxyLine(String raw) {
        String line = raw.trim();
        if (line.isEmpty() || line.startsWith("#")) return null;

        int schemeIdx = line.indexOf("://");
        if (schemeIdx != -1) {
            String scheme = line.substring(0, schemeIdx).toLowerCase();
            if (!scheme.equals("http") && !scheme.equals("https")) return null;
            line = line.substring(schemeIdx + 3);
        }

        int slashIdx = line.indexOf('/');
        if (slashIdx != -1) line = line.substring(0, slashIdx);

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

    private boolean pingProxy(String host, int port) {
        HttpURLConnection conn = null;
        try {
            Proxy proxy = new Proxy(Proxy.Type.HTTP, new InetSocketAddress(host, port));
            conn = (HttpURLConnection) new URL(PING_URL).openConnection(proxy);
            conn.setConnectTimeout(PING_TIMEOUT_MS);
            conn.setReadTimeout(PING_TIMEOUT_MS);
            conn.setInstanceFollowRedirects(false);
            conn.setUseCaches(false);
            conn.setRequestMethod("GET");
            conn.setRequestProperty("User-Agent", UA);
            conn.setRequestProperty("Connection", "close");

            int code = conn.getResponseCode();
            return code >= 200 && code < 400;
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
            builder.setSession("P");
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
        ExecutorService pool = testExecutor;
        if (pool != null) {
            pool.shutdownNow();
            testExecutor = null;
        }
        if (workerThread != null) {
            workerThread.interrupt();
            workerThread = null;
        }
        synchronized (lock) {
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
        }
        updateState(false);
        stopForegroundCompat();
    }

    private void updateState(boolean active) {
        ProxyState.active = active;

        Intent i = new Intent(ProxyState.ACTION_STATE_CHANGED);
        i.setPackage(getPackageName());
        sendBroadcast(i);

        try {
            TileService.requestListeningState(this, new ComponentName(this, ProxyTileService.class));
        } catch (Exception ignored) {
        }
    }

    private void startAsForeground() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm != null && nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(
                    new NotificationChannel(CHANNEL_ID, CHANNEL_ID, NotificationManager.IMPORTANCE_MIN));
        }
        Notification n = new Notification.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_autoproxy)
                .setOngoing(true)
                .build();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(NOTIF_ID, n);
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
