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
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

public class AutoProxyVpnService extends VpnService {

    public static final String ACTION_START = "com.autoproxy.START";
    public static final String ACTION_STOP = "com.autoproxy.STOP";

    private static final String PROXY_LIST_URL =
            "https://api.proxyscrape.com/v4/free-proxy-list/get?request=display_proxies&protocol=http&anonymity=elite&ssl=yes";
    private static final String PING_TEST_URL = "https://www.pornhub.com/";
    private static final String USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36";

    private static final int FETCH_TIMEOUT_MS = 10000;
    private static final int PING_TIMEOUT_MS = 5000;
    private static final int MAX_CONCURRENT_TESTS = 24;
    private static final long NOTIF_THROTTLE_MS = 500L;

    private static final String CHANNEL_ID = "proxy_vpn";
    private static final int NOTIF_ID = 1;

    private volatile boolean cancelled;
    private volatile ExecutorService testExecutor;
    private Thread workerThread;
    private ParcelFileDescriptor vpnInterface;
    private LocalProxyRelay localRelay;

    private static final class ProxyEntry {
        final String host;
        final int port;

        ProxyEntry(String host, int port) {
            this.host = host;
            this.port = port;
        }
    }

    private static final class ProxyResult {
        final String host;
        final int port;
        final long pingMs;

        ProxyResult(String host, int port, long pingMs) {
            this.host = host;
            this.port = port;
            this.pingMs = pingMs;
        }
    }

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
        updateState(ProxyState.STATE_SEARCHING, "");
        startAsForeground("Mengambil daftar proxy...");

        workerThread = new Thread(this::fetchTestAndConnect, "AutoProxyPingFinder");
        workerThread.start();
    }

    private void fetchTestAndConnect() {
        List<ProxyEntry> proxies = fetchProxyList();
        if (cancelled || proxies.isEmpty()) {
            finishWithoutConnection();
            return;
        }

        updateNotification("Tes ping " + proxies.size() + " proxy ke www.pornhub.com...");
        List<ProxyResult> ranked = testAllProxiesByPing(proxies);
        if (cancelled || ranked.isEmpty()) {
            finishWithoutConnection();
            return;
        }

        for (ProxyResult best : ranked) {
            if (cancelled) return;
            if (activateProxy(best.host, best.port)) {
                String label = best.host + ":" + best.port + " (" + best.pingMs + "ms)";
                updateState(ProxyState.STATE_CONNECTED, label);
                updateNotification("Aktif: " + label);
                return;
            }
        }

        finishWithoutConnection();
    }

    private void finishWithoutConnection() {
        if (!cancelled) {
            updateState(ProxyState.STATE_OFF, "");
            stopForegroundCompat();
            stopSelf();
        }
    }

    private List<ProxyEntry> fetchProxyList() {
        List<ProxyEntry> result = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        HttpURLConnection conn = null;
        try {
            URL url = new URL(PROXY_LIST_URL);
            conn = (HttpURLConnection) url.openConnection();
            conn.setConnectTimeout(FETCH_TIMEOUT_MS);
            conn.setReadTimeout(FETCH_TIMEOUT_MS);
            conn.setUseCaches(false);
            conn.setRequestMethod("GET");
            conn.setRequestProperty("User-Agent", USER_AGENT);

            if (conn.getResponseCode() == HttpURLConnection.HTTP_OK) {
                try (BufferedReader reader = new BufferedReader(
                        new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = reader.readLine()) != null && !cancelled) {
                        ProxyEntry entry = parseProxyLine(line);
                        if (entry != null && seen.add(entry.host + ":" + entry.port)) {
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

    private static ProxyEntry parseProxyLine(String raw) {
        String line = raw.trim();
        if (line.isEmpty() || line.startsWith("#")) return null;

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
            return new ProxyEntry(host, port);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private List<ProxyResult> testAllProxiesByPing(List<ProxyEntry> proxies) {
        int total = proxies.size();
        int threads = Math.min(MAX_CONCURRENT_TESTS, total);
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        testExecutor = pool;

        List<ProxyResult> passed = Collections.synchronizedList(new ArrayList<>());
        AtomicInteger completed = new AtomicInteger(0);
        AtomicReference<ProxyResult> fastest = new AtomicReference<>(null);
        AtomicLong lastNotifTime = new AtomicLong(0L);
        CountDownLatch latch = new CountDownLatch(total);

        for (ProxyEntry entry : proxies) {
            if (cancelled) {
                latch.countDown();
                continue;
            }
            pool.execute(() -> {
                try {
                    if (cancelled) return;
                    long pingMs = pingTargetThroughProxy(entry.host, entry.port);
                    if (pingMs >= 0 && !cancelled) {
                        ProxyResult res = new ProxyResult(entry.host, entry.port, pingMs);
                        passed.add(res);
                        updateFastest(fastest, res);
                    }
                } finally {
                    int done = completed.incrementAndGet();
                    latch.countDown();
                    if (!cancelled) {
                        maybeUpdateProgress(done, total, fastest.get(), lastNotifTime);
                    }
                }
            });
        }

        try {
            latch.await();
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        } finally {
            pool.shutdownNow();
            testExecutor = null;
        }

        List<ProxyResult> sorted;
        synchronized (passed) {
            sorted = new ArrayList<>(passed);
        }
        sorted.sort(Comparator.comparingLong(r -> r.pingMs));
        return sorted;
    }

    private static void updateFastest(AtomicReference<ProxyResult> ref, ProxyResult candidate) {
        while (true) {
            ProxyResult prev = ref.get();
            if (prev != null && prev.pingMs <= candidate.pingMs) {
                return;
            }
            if (ref.compareAndSet(prev, candidate)) {
                return;
            }
        }
    }

    private void maybeUpdateProgress(
            int done, int total, ProxyResult best, AtomicLong lastNotifTime) {
        long now = System.currentTimeMillis();
        long prev = lastNotifTime.get();
        if (done == total || (now - prev >= NOTIF_THROTTLE_MS && lastNotifTime.compareAndSet(prev, now))) {
            String msg = "Tes ping (" + done + "/" + total + ")";
            if (best != null) {
                msg += " • Tercepat: " + best.pingMs + "ms";
            }
            updateNotification(msg);
        }
    }

    private long pingTargetThroughProxy(String host, int port) {
        HttpURLConnection conn = null;
        try {
            Proxy proxy = new Proxy(Proxy.Type.HTTP, new InetSocketAddress(host, port));
            conn = (HttpURLConnection) new URL(PING_TEST_URL).openConnection(proxy);
            conn.setConnectTimeout(PING_TIMEOUT_MS);
            conn.setReadTimeout(PING_TIMEOUT_MS);
            conn.setInstanceFollowRedirects(false);
            conn.setUseCaches(false);
            conn.setRequestMethod("GET");
            conn.setRequestProperty("User-Agent", USER_AGENT);
            conn.setRequestProperty("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8");
            conn.setRequestProperty("Connection", "close");

            long startNs = System.nanoTime();
            int code = conn.getResponseCode();
            long elapsedMs = (System.nanoTime() - startNs) / 1_000_000L;

            if (code >= 200 && code < 400) {
                return elapsedMs;
            }
            return -1L;
        } catch (Exception ignored) {
            return -1L;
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
        ExecutorService pool = testExecutor;
        if (pool != null) {
            pool.shutdownNow();
            testExecutor = null;
        }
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
        updateState(ProxyState.STATE_OFF, "");
        stopForegroundCompat();
    }

    private void updateState(int state, String proxy) {
        ProxyState.state = state;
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
