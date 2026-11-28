package com.autoproxy;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.net.ProxyInfo;
import android.net.VpnService;
import android.os.Build;
import android.os.ParcelFileDescriptor;
import android.service.quicksettings.TileService;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URL;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

public class ProxyVpn extends VpnService {
    private static final String API = "https://api.proxyscrape.com/v4/free-proxy-list/get?request=display_proxies&protocol=http";
    private static final String TARGET = "https://www.pornhub.com/";
    private static final String CH = "p";
    private static final String ACT_STOP = "0";
    private static final int TOP_N = 5;

    static volatile int state;
    static volatile String active = "";
    static volatile Runnable onChange;

    private volatile boolean dead;
    private Thread worker;
    private volatile ExecutorService racePool, relayPool;
    private volatile ServerSocket relaySock;
    private ParcelFileDescriptor vpn;

    static void cmd(Context c, boolean start) {
        Intent i = new Intent(c, ProxyVpn.class);
        if (start) c.startForegroundService(i);
        else c.startService(i.setAction(ACT_STOP));
    }

    @Override
    public int onStartCommand(Intent i, int f, int id) {
        if (i != null && ACT_STOP.equals(i.getAction())) {
            halt();
            stopSelf();
            return START_NOT_STICKY;
        }
        initNotif();
        if (state == 0) {
            dead = false;
            emit(1, "");
            fg("...");
            worker = new Thread(this::race);
            worker.start();
        } else {
            fg(state == 2 ? active : "...");
        }
        return START_STICKY;
    }

    @Override public void onRevoke() { halt(); stopSelf(); }
    @Override public void onDestroy() { halt(); super.onDestroy(); }

    private void race() {
        List<String> list = fetch();
        if (dead || list.isEmpty()) { fail(); return; }

        List<String> top = new ArrayList<>(TOP_N);
        AtomicInteger hits = new AtomicInteger();
        AtomicInteger left = new AtomicInteger(list.size());
        CountDownLatch done = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(Math.min(list.size(), 96));
        racePool = pool;

        for (String hp : list) {
            pool.execute(() -> {
                try {
                    if (!dead && hits.get() < TOP_N && probe(hp) && !dead) {
                        synchronized (top) {
                            if (top.size() < TOP_N) {
                                top.add(hp);
                                if (hits.incrementAndGet() >= TOP_N) done.countDown();
                            }
                        }
                    }
                } finally {
                    if (left.decrementAndGet() == 0) done.countDown();
                }
            });
        }

        try { done.await(); } catch (InterruptedException ignored) { Thread.currentThread().interrupt(); }
        finally { pool.shutdownNow(); racePool = null; }

        if (dead || top.isEmpty()) { fail(); return; }

        AtomicReference<String> win = new AtomicReference<>();
        AtomicInteger left2 = new AtomicInteger(top.size());
        CountDownLatch done2 = new CountDownLatch(1);
        ExecutorService pool2 = Executors.newFixedThreadPool(top.size());
        racePool = pool2;

        for (String hp : top) {
            pool2.execute(() -> {
                try {
                    if (!dead && win.get() == null && probe1k(hp) && !dead && win.compareAndSet(null, hp))
                        done2.countDown();
                } finally {
                    if (left2.decrementAndGet() == 0) done2.countDown();
                }
            });
        }

        try { done2.await(); } catch (InterruptedException ignored) { Thread.currentThread().interrupt(); }
        finally { pool2.shutdownNow(); racePool = null; }

        String best = win.get();
        if (!dead && best != null && up(best)) {
            emit(2, best);
            updNotif(best);
        } else {
            fail();
        }
    }

    private List<String> fetch() {
        Set<String> set = new LinkedHashSet<>();
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(API).openConnection();
            c.setConnectTimeout(6000);
            c.setReadTimeout(6000);
            if (c.getResponseCode() == 200) {
                try (BufferedReader r = new BufferedReader(new InputStreamReader(c.getInputStream()))) {
                    for (String s; (s = r.readLine()) != null && !dead; ) {
                        String p = parse(s);
                        if (p != null) set.add(p);
                    }
                }
            }
        } catch (IOException ignored) {
        } finally {
            if (c != null) c.disconnect();
        }
        return new ArrayList<>(set);
    }

    private static String parse(String s) {
        s = s.trim();
        int idx = s.indexOf("://");
        if (idx != -1) {
            String sch = s.substring(0, idx).toLowerCase(Locale.US);
            if (!sch.equals("http") && !sch.equals("https")) return null;
            s = s.substring(idx + 3);
        }
        int sl = s.indexOf('/');
        if (sl != -1) s = s.substring(0, sl);
        int col = s.lastIndexOf(':');
        if (col <= 0 || col >= s.length() - 1) return null;
        String h = s.substring(0, col).trim();
        try {
            int p = Integer.parseInt(s.substring(col + 1).trim());
            return (p > 0 && p < 65536 && !h.isEmpty()) ? h + ":" + p : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static HttpURLConnection open(String hp, int ms) throws IOException {
        int col = hp.lastIndexOf(':');
        Proxy px = new Proxy(Proxy.Type.HTTP, new InetSocketAddress(hp.substring(0, col), Integer.parseInt(hp.substring(col + 1))));
        HttpURLConnection c = (HttpURLConnection) new URL(TARGET).openConnection(px);
        c.setConnectTimeout(ms);
        c.setReadTimeout(ms);
        c.setRequestProperty("User-Agent", "Mozilla/5.0");
        return c;
    }

    private static boolean probe(String hp) {
        HttpURLConnection c = null;
        try {
            c = open(hp, 3000);
            c.setInstanceFollowRedirects(false);
            c.setRequestMethod("HEAD");
            int code = c.getResponseCode();
            return code >= 200 && code < 400;
        } catch (Exception ignored) {
            return false;
        } finally {
            if (c != null) c.disconnect();
        }
    }

    private static boolean probe1k(String hp) {
        HttpURLConnection c = null;
        try {
            c = open(hp, 4000);
            c.setInstanceFollowRedirects(true);
            int code = c.getResponseCode();
            if (code < 200 || code >= 400) return false;
            InputStream in = c.getInputStream();
            byte[] b = new byte[1024];
            int got = 0;
            for (int n; got < 1024 && (n = in.read(b, 0, 1024 - got)) != -1; ) got += n;
            return got >= 1024;
        } catch (Exception ignored) {
            return false;
        } finally {
            if (c != null) c.disconnect();
        }
    }

    private boolean up(String hp) {
        try {
            int col = hp.lastIndexOf(':');
            String host = hp.substring(0, col);
            int port = Integer.parseInt(hp.substring(col + 1));

            ServerSocket ss = new ServerSocket(0, 64, InetAddress.getByName("127.0.0.1"));
            relaySock = ss;
            ExecutorService rp = Executors.newCachedThreadPool();
            relayPool = rp;
            rp.execute(() -> {
                while (!dead && !ss.isClosed()) {
                    Socket cli = null;
                    try {
                        cli = ss.accept();
                        Socket c = cli;
                        rp.execute(() -> relay(c, host, port, rp));
                    } catch (Exception e) {
                        close(cli);
                        if (dead) break;
                    }
                }
            });

            Builder b = new Builder().setSession("AutoProxy").addAddress("10.0.0.2", 32).addRoute("0.0.0.0", 0);
            try { b.addDisallowedApplication(getPackageName()); } catch (Exception ignored) {}
            if (Build.VERSION.SDK_INT >= 29) {
                b.setMetered(false);
                b.setHttpProxy(ProxyInfo.buildDirectProxy("127.0.0.1", ss.getLocalPort()));
            }
            vpn = b.establish();
            if (vpn != null) return true;
        } catch (Exception ignored) {}
        stopRelay();
        return false;
    }

    private void relay(Socket cli, String host, int port, ExecutorService rp) {
        Socket up = null;
        try {
            cli.setTcpNoDelay(true);
            up = new Socket();
            protect(up);
            up.setTcpNoDelay(true);
            up.connect(new InetSocketAddress(host, port), 8000);
            Socket u = up;
            Future<?> f = rp.submit(() -> pipe(cli, u));
            pipe(u, cli);
            try { f.get(); } catch (Exception ignored) {}
        } catch (IOException ignored) {
        } finally {
            close(cli);
            close(up);
        }
    }

    private static void pipe(Socket a, Socket b) {
        try {
            InputStream in = a.getInputStream();
            OutputStream out = b.getOutputStream();
            byte[] buf = new byte[32768];
            for (int n; (n = in.read(buf)) != -1; ) out.write(buf, 0, n);
        } catch (IOException ignored) {
        } finally {
            try { b.shutdownOutput(); } catch (IOException ignored) {}
        }
    }

    private void stopRelay() {
        close(relaySock);
        relaySock = null;
        ExecutorService rp = relayPool;
        if (rp != null) { rp.shutdownNow(); relayPool = null; }
    }

    private void fail() {
        if (!dead) {
            emit(0, "");
            stopForeground(STOP_FOREGROUND_REMOVE);
            stopSelf();
        }
    }

    private void halt() {
        dead = true;
        ExecutorService p = racePool;
        if (p != null) { p.shutdownNow(); racePool = null; }
        if (worker != null) { worker.interrupt(); worker = null; }
        stopRelay();
        close(vpn);
        vpn = null;
        emit(0, "");
        stopForeground(STOP_FOREGROUND_REMOVE);
    }

    private void emit(int s, String p) {
        state = s;
        active = p;
        Runnable r = onChange;
        if (r != null) r.run();
        try { TileService.requestListeningState(this, new ComponentName(this, ProxyTile.class)); } catch (Exception ignored) {}
    }

    private void initNotif() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm != null && nm.getNotificationChannel(CH) == null)
            nm.createNotificationChannel(new NotificationChannel(CH, "AutoProxy", NotificationManager.IMPORTANCE_LOW));
    }

    private Notification notif(String t) {
        PendingIntent pi = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this, CH)
                .setContentTitle("AutoProxy")
                .setContentText(t)
                .setSmallIcon(R.drawable.ic_autoproxy)
                .setContentIntent(pi)
                .setOngoing(true)
                .build();
    }

    private void fg(String t) {
        Notification n = notif(t);
        if (Build.VERSION.SDK_INT >= 34) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        else startForeground(1, n);
    }

    private void updNotif(String t) {
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm != null) nm.notify(1, notif(t));
    }

    private static void close(AutoCloseable c) {
        if (c != null) try { c.close(); } catch (Exception ignored) {}
    }
}
