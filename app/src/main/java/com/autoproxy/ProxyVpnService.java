package com.autoproxy;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.net.ProxyInfo;
import android.net.VpnService;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.service.quicksettings.TileService;

import java.io.BufferedReader;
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
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

public class ProxyVpnService extends VpnService {

    static final String ACTION_START = "com.autoproxy.START";
    static final String ACTION_STOP = "com.autoproxy.STOP";

    static final int STATE_OFF = 0;
    static final int STATE_CONNECTING = 1;
    static final int STATE_ON = 2;

    private static final String PROXY_API =
            "https://api.proxyscrape.com/v4/free-proxy-list/get?request=display_proxies&protocol=http&anonymity=elite&ssl=yes";
    private static final String TARGET_HOST = "www.pornhub.com";
    private static final int TARGET_PORT = 443;
    private static final String CHANNEL_ID = "ap";
    private static final int NOTIF_ID = 1;

    static volatile int state = STATE_OFF;
    static volatile String activeProxy = "";
    static volatile Runnable uiListener;

    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private final AtomicBoolean cancelled = new AtomicBoolean(false);
    private final Set<Socket> activeSockets = ConcurrentHashMap.newKeySet();
    private volatile ExecutorService racePool;
    private volatile Thread workerThread;
    private ParcelFileDescriptor tun;

    static void start(Context ctx) {
        Intent i = new Intent(ctx, ProxyVpnService.class).setAction(ACTION_START);
        ctx.startForegroundService(i);
    }

    static void stop(Context ctx) {
        Intent i = new Intent(ctx, ProxyVpnService.class).setAction(ACTION_STOP);
        ctx.startService(i);
    }

    static void notifyState(Context ctx, int newState, String proxy) {
        state = newState;
        activeProxy = proxy;
        TileService.requestListeningState(ctx, new ComponentName(ctx, ProxyTileService.class));
        Runnable r = uiListener;
        if (r != null) {
            MAIN.post(r);
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent != null ? intent.getAction() : ACTION_START;
        if (ACTION_STOP.equals(action)) {
            stopProxy();
            return START_NOT_STICKY;
        }
        startProxyRace();
        return START_NOT_STICKY;
    }

    private void startProxyRace() {
        abortActiveWork();
        closeTun();
        cancelled.set(false);
        startFg("Searching...");
        notifyState(this, STATE_CONNECTING, "");

        Thread t = new Thread(() -> {
            List<String> proxies = fetchProxies();
            if (cancelled.get() || proxies.isEmpty()) {
                stopProxy();
                return;
            }
            String fastest = raceFastestProxy(proxies);
            if (cancelled.get() || fastest == null) {
                stopProxy();
                return;
            }
            if (!applyProxy(fastest)) {
                stopProxy();
            }
        });
        workerThread = t;
        t.start();
    }

    private List<String> fetchProxies() {
        Set<String> result = new LinkedHashSet<>();
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(PROXY_API).openConnection();
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(8000);
            conn.setRequestProperty("User-Agent", "Mozilla/5.0");
            if (conn.getResponseCode() == 200) {
                try (BufferedReader br = new BufferedReader(
                        new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                    String line;
                    while (!cancelled.get() && (line = br.readLine()) != null) {
                        String s = line.trim();
                        if (s.startsWith("http://")) {
                            s = s.substring(7);
                        } else if (s.startsWith("https://")) {
                            s = s.substring(8);
                        }
                        int colon = s.lastIndexOf(':');
                        if (colon > 0 && colon < s.length() - 1) {
                            String host = s.substring(0, colon).trim();
                            try {
                                int port = Integer.parseInt(s.substring(colon + 1).trim());
                                if (!host.isEmpty() && port > 0 && port <= 65535) {
                                    result.add(host + ":" + port);
                                }
                            } catch (NumberFormatException ignored) {
                            }
                        }
                    }
                }
            }
        } catch (Throwable ignored) {
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
        return new ArrayList<>(result);
    }

    private String raceFastestProxy(List<String> proxies) {
        AtomicBoolean won = new AtomicBoolean(false);
        AtomicReference<String> winner = new AtomicReference<>(null);
        AtomicInteger remaining = new AtomicInteger(proxies.size());
        CountDownLatch done = new CountDownLatch(1);

        int threads = Math.min(proxies.size(), 256);
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        racePool = pool;

        for (String ipPort : proxies) {
            pool.execute(() -> {
                if (won.get() || cancelled.get()) {
                    if (remaining.decrementAndGet() == 0) {
                        done.countDown();
                    }
                    return;
                }
                int colon = ipPort.lastIndexOf(':');
                String host = ipPort.substring(0, colon);
                int port = Integer.parseInt(ipPort.substring(colon + 1));

                Socket raw = new Socket();
                SSLSocket tls = null;
                activeSockets.add(raw);
                try {
                    raw.connect(new InetSocketAddress(host, port), 4000);
                    raw.setSoTimeout(4000);
                    if (won.get() || cancelled.get()) {
                        return;
                    }

                    OutputStream out = raw.getOutputStream();
                    String connectReq = "CONNECT " + TARGET_HOST + ":" + TARGET_PORT + " HTTP/1.1\r\n"
                            + "Host: " + TARGET_HOST + ":" + TARGET_PORT + "\r\n"
                            + "Proxy-Connection: Keep-Alive\r\n\r\n";
                    out.write(connectReq.getBytes(StandardCharsets.US_ASCII));
                    out.flush();

                    BufferedReader br = new BufferedReader(
                            new InputStreamReader(raw.getInputStream(), StandardCharsets.US_ASCII));
                    String status = br.readLine();
                    if (status == null || !status.contains(" 200")) {
                        return;
                    }
                    String header;
                    while ((header = br.readLine()) != null && !header.isEmpty()) {
                        if (won.get() || cancelled.get()) {
                            return;
                        }
                    }
                    if (won.get() || cancelled.get()) {
                        return;
                    }

                    SSLSocketFactory sf = (SSLSocketFactory) SSLSocketFactory.getDefault();
                    tls = (SSLSocket) sf.createSocket(raw, TARGET_HOST, TARGET_PORT, true);
                    activeSockets.add(tls);
                    tls.setSoTimeout(4000);
                    tls.startHandshake();
                    if (won.get() || cancelled.get()) {
                        return;
                    }

                    OutputStream tlsOut = tls.getOutputStream();
                    String headReq = "HEAD / HTTP/1.1\r\n"
                            + "Host: " + TARGET_HOST + "\r\n"
                            + "User-Agent: Mozilla/5.0\r\n"
                            + "Connection: close\r\n\r\n";
                    tlsOut.write(headReq.getBytes(StandardCharsets.US_ASCII));
                    tlsOut.flush();

                    BufferedReader tlsBr = new BufferedReader(
                            new InputStreamReader(tls.getInputStream(), StandardCharsets.US_ASCII));
                    String resp = tlsBr.readLine();
                    if (resp != null && resp.startsWith("HTTP/")) {
                        if (!cancelled.get() && won.compareAndSet(false, true)) {
                            winner.set(ipPort);
                            done.countDown();
                        }
                    }
                } catch (Throwable ignored) {
                } finally {
                    if (tls != null) {
                        activeSockets.remove(tls);
                        closeQuietly(tls);
                    }
                    activeSockets.remove(raw);
                    closeQuietly(raw);
                    if (remaining.decrementAndGet() == 0) {
                        done.countDown();
                    }
                }
            });
        }

        try {
            done.await(15, TimeUnit.SECONDS);
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        }

        won.set(true);
        pool.shutdownNow();
        racePool = null;
        closeAllSockets();
        return winner.get();
    }

    private boolean applyProxy(String ipPort) {
        int colon = ipPort.lastIndexOf(':');
        String host = ipPort.substring(0, colon);
        int port = Integer.parseInt(ipPort.substring(colon + 1));

        VpnService.Builder b = new VpnService.Builder();
        b.setSession("AutoProxy");
        b.addAddress("10.0.0.2", 32);
        b.setHttpProxy(ProxyInfo.buildDirectProxy(host, port));
        b.setMetered(false);
        try {
            b.addDisallowedApplication(getPackageName());
        } catch (PackageManager.NameNotFoundException ignored) {
        }

        ParcelFileDescriptor pfd = b.establish();
        if (pfd == null) {
            return false;
        }
        tun = pfd;
        startFg(ipPort);
        notifyState(this, STATE_ON, ipPort);
        return true;
    }

    private void startFg(String text) {
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm != null && nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(new NotificationChannel(
                    CHANNEL_ID, "AutoProxy", NotificationManager.IMPORTANCE_LOW));
        }
        Notification n = new Notification.Builder(this, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_lock_lock)
                .setContentTitle("AutoProxy")
                .setContentText(text)
                .setOngoing(true)
                .build();
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(NOTIF_ID, n);
        }
    }

    private void abortActiveWork() {
        cancelled.set(true);
        ExecutorService pool = racePool;
        racePool = null;
        if (pool != null) {
            pool.shutdownNow();
        }
        closeAllSockets();
        Thread t = workerThread;
        workerThread = null;
        if (t != null && t != Thread.currentThread()) {
            t.interrupt();
        }
    }

    private void closeAllSockets() {
        for (Socket s : activeSockets) {
            closeQuietly(s);
        }
        activeSockets.clear();
    }

    private void closeTun() {
        ParcelFileDescriptor pfd = tun;
        tun = null;
        if (pfd != null) {
            try {
                pfd.close();
            } catch (Throwable ignored) {
            }
        }
    }

    private static void closeQuietly(Socket s) {
        try {
            s.close();
        } catch (Throwable ignored) {
        }
    }

    private void stopProxy() {
        abortActiveWork();
        closeTun();
        notifyState(this, STATE_OFF, "");
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
    }

    @Override
    public void onRevoke() {
        stopProxy();
    }

    @Override
    public void onDestroy() {
        abortActiveWork();
        closeTun();
        notifyState(this, STATE_OFF, "");
        super.onDestroy();
    }
}
