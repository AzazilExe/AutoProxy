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
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.InetSocketAddress;
import java.net.Socket;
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
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

public class AutoProxyVpnService extends VpnService {

    public static final String ACTION_START = "com.autoproxy.START";
    public static final String ACTION_STOP = "com.autoproxy.STOP";

    private static final String API_URL =
            "https://api.proxyscrape.com/v4/free-proxy-list/get?request=display_proxies";
    private static final byte[] CONNECT_REQ =
            "CONNECT google.com:443 HTTP/1.1\r\nHost: google.com:443\r\n\r\n"
                    .getBytes(StandardCharsets.US_ASCII);
    private static final String CHANNEL_ID = "proxy_vpn";
    private static final int NOTIF_ID = 1;

    private volatile boolean cancelled;
    private Thread workerThread;
    private volatile ExecutorService raceExecutor;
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
        updateState(ProxyState.STATE_SEARCHING, "");
        startAsForeground("Mengambil daftar proxy...");

        workerThread = new Thread(this::raceProxiesAndConnect, "ProxyRace");
        workerThread.start();
    }

    private void raceProxiesAndConnect() {
        List<String[]> proxies = fetchAllProxies();
        if (cancelled) return;

        if (proxies.isEmpty()) {
            stopOnFailure();
            return;
        }

        updateNotification("Ping google.com via " + proxies.size() + " proxy...");

        // Tanpa limit thread: semua proxy langsung lomba 1x CONNECT google.com:443 bersamaan
        ExecutorService executor = Executors.newCachedThreadPool();
        raceExecutor = executor;

        AtomicBoolean winnerFound = new AtomicBoolean(false);
        AtomicReference<String[]> winner = new AtomicReference<>(null);
        AtomicInteger winnerPingMs = new AtomicInteger(-1);
        AtomicInteger remaining = new AtomicInteger(proxies.size());
        CountDownLatch doneLatch = new CountDownLatch(1);

        for (final String[] entry : proxies) {
            if (cancelled || winnerFound.get()) break;

            try {
                executor.execute(() -> {
                    try {
                        if (cancelled || winnerFound.get()) return;

                        String host = entry[0];
                        int port = Integer.parseInt(entry[1]);

                        int pingMs = pingGoogleViaProxy(host, port);
                        if (pingMs >= 0) {
                            if (!cancelled && winnerFound.compareAndSet(false, true)) {
                                winner.set(entry);
                                winnerPingMs.set(pingMs);
                                doneLatch.countDown();
                            }
                        }
                    } finally {
                        if (remaining.decrementAndGet() == 0) {
                            doneLatch.countDown();
                        }
                    }
                });
            } catch (Throwable ignored) {
                if (remaining.decrementAndGet() == 0) {
                    doneLatch.countDown();
                }
            }
        }

        try {
            doneLatch.await();
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        } finally {
            executor.shutdownNow();
            raceExecutor = null;
        }

        if (cancelled) return;

        String[] fastest = winner.get();
        if (fastest != null) {
            String host = fastest[0];
            int port = Integer.parseInt(fastest[1]);
            String key = host + ":" + port;
            int ms = winnerPingMs.get();
            if (activateProxy(host, port)) {
                updateState(ProxyState.STATE_CONNECTED, key);
                updateNotification("Aktif: " + key + " (" + ms + "ms)");
                return;
            }
        }

        stopOnFailure();
    }

    private void stopOnFailure() {
        if (!cancelled) {
            updateState(ProxyState.STATE_OFF, "");
            stopForegroundCompat();
            stopSelf();
        }
    }

    private List<String[]> fetchAllProxies() {
        List<String[]> result = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        HttpURLConnection conn = null;
        try {
            URL url = new URL(API_URL);
            conn = (HttpURLConnection) url.openConnection();
            conn.setConnectTimeout(6000);
            conn.setReadTimeout(6000);
            conn.setRequestMethod("GET");

            if (conn.getResponseCode() == HttpURLConnection.HTTP_OK) {
                BufferedReader reader = new BufferedReader(
                        new InputStreamReader(conn.getInputStream()));
                String line;
                while ((line = reader.readLine()) != null && !cancelled) {
                    String[] parsed = parseProxyLine(line);
                    if (parsed != null && seen.add(parsed[0] + ":" + parsed[1])) {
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

    // 1x CONNECT google.com:443 lewat socket mentah (tanpa root), mengembalikan RTT (ms) atau -1 jika gagal
    private int pingGoogleViaProxy(String host, int port) {
        Socket socket = null;
        try {
            long start = System.nanoTime();
            socket = new Socket();
            socket.setTcpNoDelay(true);
            socket.connect(new InetSocketAddress(host, port), 2500);
            socket.setSoTimeout(2500);

            OutputStream out = socket.getOutputStream();
            out.write(CONNECT_REQ);
            out.flush();

            BufferedReader reader = new BufferedReader(
                    new InputStreamReader(socket.getInputStream(), StandardCharsets.US_ASCII));
            String statusLine = reader.readLine();
            if (statusLine != null && statusLine.startsWith("HTTP/") && statusLine.contains(" 200")) {
                long elapsedMs = (System.nanoTime() - start) / 1_000_000L;
                return (int) Math.max(1L, elapsedMs);
            }
            return -1;
        } catch (Exception ignored) {
            return -1;
        } finally {
            if (socket != null) {
                try { socket.close(); } catch (IOException ignored) {}
            }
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
        ExecutorService exec = raceExecutor;
        if (exec != null) {
            exec.shutdownNow();
            raceExecutor = null;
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
