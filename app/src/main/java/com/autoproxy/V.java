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
import java.io.Closeable;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.net.URL;
import java.nio.ByteBuffer;
import java.nio.channels.CancelledKeyException;
import java.nio.channels.SelectionKey;
import java.nio.channels.Selector;
import java.nio.channels.ServerSocketChannel;
import java.nio.channels.SocketChannel;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

public class V extends VpnService {

    static final String S = "s", X = "x";
    static volatile boolean on;
    static volatile Runnable ui;

    private static final String LIST_URL =
            "https://api.proxyscrape.com/v4/free-proxy-list/get?request=display_proxies&protocol=http&anonymity=elite&ssl=yes";
    private static final String PING_URL = "https://www.pornhub.com/";
    private static final String UA =
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36";

    private final Object lock = new Object();
    private final AtomicInteger gen = new AtomicInteger();
    private final Set<HttpURLConnection> probes = ConcurrentHashMap.newKeySet();

    private volatile boolean relayOn;
    private volatile ExecutorService pool;
    private volatile Selector selector;
    private volatile CompletableFuture<String> race;
    private ParcelFileDescriptor vpn;
    private Thread worker;

    @Override
    public int onStartCommand(Intent i, int f, int id) {
        if (i != null && X.equals(i.getAction())) {
            stopAll();
            stopSelf();
            return START_NOT_STICKY;
        }
        synchronized (lock) {
            if (!on) {
                int g = gen.incrementAndGet();
                setOn(true);
                fg();
                worker = new Thread(() -> runSearch(g));
                worker.setDaemon(true);
                worker.start();
            }
        }
        return START_STICKY;
    }

    @Override
    public void onRevoke() {
        stopAll();
        stopSelf();
    }

    @Override
    public void onDestroy() {
        stopAll();
        super.onDestroy();
    }

    private void runSearch(int g) {
        Set<String> list = fetch(g);
        if (gen.get() != g || list.isEmpty()) {
            exitIfCurrent(g);
            return;
        }

        final URL target;
        try {
            target = new URL(PING_URL);
        } catch (IOException e) {
            exitIfCurrent(g);
            return;
        }

        CompletableFuture<String> future = new CompletableFuture<>();
        race = future;
        AtomicInteger rem = new AtomicInteger(list.size());
        ExecutorService ex = Executors.newFixedThreadPool(list.size());
        pool = ex;

        for (String entry : list) {
            ex.execute(() -> {
                try {
                    if (gen.get() != g || future.isDone()) return;
                    if (probe(entry, target) && future.complete(entry)) {
                        abortProbes();
                    }
                } finally {
                    if (rem.decrementAndGet() == 0) future.complete(null);
                }
            });
        }

        String winner = null;
        try {
            winner = future.get();
        } catch (Exception ignored) {
            Thread.currentThread().interrupt();
        } finally {
            abortProbes();
            race = null;
        }

        synchronized (lock) {
            if (gen.get() != g) return;
            if (winner == null || !activateLocked(winner)) {
                stopAllLocked();
                stopSelf();
            }
        }
    }

    private Set<String> fetch(int g) {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(LIST_URL).openConnection();
            c.setConnectTimeout(5000);
            c.setReadTimeout(8000);
            c.setUseCaches(false);
            c.setRequestProperty("User-Agent", UA);
            if (c.getResponseCode() != 200) return Collections.emptySet();

            Set<String> set = new HashSet<>();
            try (BufferedReader r = new BufferedReader(new InputStreamReader(c.getInputStream(), StandardCharsets.UTF_8), 8192)) {
                String line;
                while ((line = r.readLine()) != null) {
                    if (gen.get() != g) return Collections.emptySet();
                    line = line.trim();
                    int idx = line.indexOf("://");
                    if (idx >= 0) line = line.substring(idx + 3);
                    int col = line.lastIndexOf(':');
                    if (col > 0 && col < line.length() - 1) {
                        try {
                            int p = Integer.parseInt(line.substring(col + 1));
                            if (p > 0 && p < 65536) set.add(line.substring(0, col) + ':' + p);
                        } catch (NumberFormatException ignored) {
                        }
                    }
                }
            }
            return set;
        } catch (IOException e) {
            return Collections.emptySet();
        } finally {
            if (c != null) c.disconnect();
        }
    }

    private boolean probe(String entry, URL target) {
        int col = entry.lastIndexOf(':');
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) target.openConnection(new Proxy(
                    Proxy.Type.HTTP,
                    new InetSocketAddress(entry.substring(0, col), Integer.parseInt(entry.substring(col + 1)))));
            probes.add(c);
            c.setRequestMethod("HEAD");
            c.setConnectTimeout(5000);
            c.setReadTimeout(5000);
            c.setInstanceFollowRedirects(false);
            c.setUseCaches(false);
            c.setRequestProperty("User-Agent", UA);
            c.setRequestProperty("Connection", "close");
            int code = c.getResponseCode();
            return (code >= 200 && code < 400) || code == 405;
        } catch (Exception ignored) {
            return false;
        } finally {
            if (c != null) {
                probes.remove(c);
                c.disconnect();
            }
        }
    }

    private void abortProbes() {
        for (HttpURLConnection c : probes) {
            try { c.disconnect(); } catch (Exception ignored) {}
        }
        probes.clear();
        ExecutorService ex = pool;
        if (ex != null) {
            ex.shutdownNow();
            pool = null;
        }
    }

    private boolean activateLocked(String entry) {
        int col = entry.lastIndexOf(':');
        InetSocketAddress upstream = new InetSocketAddress(entry.substring(0, col), Integer.parseInt(entry.substring(col + 1)));
        Selector sel = null;
        ServerSocketChannel srv = null;
        try {
            sel = Selector.open();
            srv = ServerSocketChannel.open();
            srv.configureBlocking(false);
            srv.socket().setReuseAddress(true);
            srv.bind(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 128);
            srv.register(sel, SelectionKey.OP_ACCEPT);

            Builder b = new Builder()
                    .setSession("AutoProxy")
                    .addAddress("10.0.0.2", 32)
                    .addRoute("0.0.0.0", 0)
                    .setMetered(false)
                    .setHttpProxy(ProxyInfo.buildDirectProxy("127.0.0.1", srv.socket().getLocalPort()));
            try { b.addDisallowedApplication(getPackageName()); } catch (Exception ignored) {}

            ParcelFileDescriptor tun = b.establish();
            if (tun == null) {
                close(srv);
                close(sel);
                return false;
            }

            vpn = tun;
            selector = sel;
            relayOn = true;
            Selector sRef = sel;
            ServerSocketChannel cRef = srv;
            Thread t = new Thread(() -> relayLoop(sRef, cRef, upstream));
            t.setDaemon(true);
            t.start();
            return true;
        } catch (Exception e) {
            close(srv);
            close(sel);
            return false;
        }
    }

    private void relayLoop(Selector sel, ServerSocketChannel srv, InetSocketAddress upstream) {
        Set<C> sessions = new HashSet<>();
        long lastSweep = System.nanoTime();
        try {
            while (relayOn) {
                sel.select(5000L);
                if (!relayOn) break;
                Iterator<SelectionKey> it = sel.selectedKeys().iterator();
                while (it.hasNext()) {
                    SelectionKey k = it.next();
                    it.remove();
                    if (!k.isValid()) continue;
                    try {
                        if (k.isAcceptable()) {
                            SocketChannel cl = srv.accept();
                            if (cl == null) continue;
                            cl.configureBlocking(false);
                            cl.socket().setTcpNoDelay(true);
                            SocketChannel up = SocketChannel.open();
                            up.configureBlocking(false);
                            up.socket().setTcpNoDelay(true);
                            try { protect(up.socket()); } catch (RuntimeException ignored) {}
                            boolean connNow = up.connect(upstream);
                            C s = new C(cl, up, connNow);
                            s.ck = cl.register(sel, SelectionKey.OP_READ, s);
                            s.uk = up.register(sel, connNow ? SelectionKey.OP_READ : SelectionKey.OP_CONNECT, s);
                            sessions.add(s);
                            s.ops();
                        } else {
                            C s = (C) k.attachment();
                            if (s != null) step(s, k, sessions);
                        }
                    } catch (CancelledKeyException ignored) {
                    } catch (IOException e) {
                        Object a = k.attachment();
                        if (a instanceof C s && sessions.remove(s)) s.close();
                    }
                }
                long now = System.nanoTime();
                if (now - lastSweep >= 5_000_000_000L) {
                    Iterator<C> sit = sessions.iterator();
                    while (sit.hasNext()) {
                        C s = sit.next();
                        if ((!s.ok && now - s.t0 > 10_000_000_000L) || now - s.ts > 120_000_000_000L) {
                            sit.remove();
                            s.close();
                        }
                    }
                    lastSweep = now;
                }
            }
        } catch (IOException ignored) {
        } finally {
            for (C s : sessions) s.close();
            sessions.clear();
            close(srv);
            close(sel);
        }
    }

    private static void step(C s, SelectionKey k, Set<C> all) throws IOException {
        if (k.isConnectable()) {
            if (!s.u.finishConnect()) { if (all.remove(s)) s.close(); return; }
            s.ok = true;
            s.ts = System.nanoTime();
        }
        if (k.isValid() && k.isReadable()) {
            boolean fromC = (k == s.ck);
            int n = (fromC ? s.c : s.u).read(fromC ? s.c2u : s.u2c);
            if (n > 0) s.ts = System.nanoTime();
            else if (n == -1) { if (fromC) s.ce = true; else s.ue = true; }
        }
        if (k.isValid() && k.isWritable()) {
            boolean toC = (k == s.ck);
            ByteBuffer b = toC ? s.u2c : s.c2u;
            b.flip();
            try {
                if ((toC ? s.c : s.u).write(b) > 0) s.ts = System.nanoTime();
            } finally {
                b.compact();
            }
        }
        if (s.ok) {
            if (s.ce && s.c2u.position() == 0 && !s.uo) { s.u.shutdownOutput(); s.uo = true; }
            if (s.ue && s.u2c.position() == 0 && !s.co) { s.c.shutdownOutput(); s.co = true; }
            if (s.uo && s.co) { if (all.remove(s)) s.close(); return; }
        } else if (s.ce && s.c2u.position() == 0) {
            if (all.remove(s)) s.close();
            return;
        }
        s.ops();
    }

    private void exitIfCurrent(int g) {
        synchronized (lock) {
            if (gen.get() == g) {
                stopAllLocked();
                stopSelf();
            }
        }
    }

    private void stopAll() {
        synchronized (lock) {
            stopAllLocked();
        }
    }

    private void stopAllLocked() {
        gen.incrementAndGet();
        relayOn = false;
        CompletableFuture<String> r = race;
        if (r != null) r.complete(null);
        abortProbes();
        if (worker != null) { worker.interrupt(); worker = null; }
        Selector sel = selector;
        if (sel != null) { sel.wakeup(); selector = null; }
        close(vpn);
        vpn = null;
        stopForeground(STOP_FOREGROUND_REMOVE);
        setOn(false);
    }

    private void fg() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm != null && nm.getNotificationChannel("p") == null) {
            nm.createNotificationChannel(new NotificationChannel("p", "AutoProxy", NotificationManager.IMPORTANCE_LOW));
        }
        Notification n = new Notification.Builder(this, "p")
                .setSmallIcon(android.R.drawable.ic_lock_lock)
                .setContentTitle("AutoProxy")
                .setOngoing(true)
                .build();
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(1, n);
        }
    }

    private void setOn(boolean v) {
        on = v;
        Runnable r = ui;
        if (r != null) r.run();
        try {
            TileService.requestListeningState(this, new ComponentName(this, T.class));
        } catch (Exception ignored) {
        }
    }

    private static void close(Closeable c) {
        if (c != null) try { c.close(); } catch (IOException ignored) {}
    }

    private static final class C {
        final SocketChannel c, u;
        final ByteBuffer c2u = ByteBuffer.allocate(16384), u2c = ByteBuffer.allocate(16384);
        final long t0 = System.nanoTime();
        SelectionKey ck, uk;
        boolean ok, ce, ue, co, uo;
        long ts = t0;

        C(SocketChannel c, SocketChannel u, boolean ok) {
            this.c = c;
            this.u = u;
            this.ok = ok;
        }

        void ops() {
            int co = (!ce && c2u.hasRemaining() ? SelectionKey.OP_READ : 0)
                    | (ok && u2c.position() > 0 ? SelectionKey.OP_WRITE : 0);
            int uo = !ok ? SelectionKey.OP_CONNECT
                    : ((!ue && u2c.hasRemaining() ? SelectionKey.OP_READ : 0)
                    | (c2u.position() > 0 ? SelectionKey.OP_WRITE : 0));
            if (ck != null && ck.isValid()) ck.interestOps(co);
            if (uk != null && uk.isValid()) uk.interestOps(uo);
        }

        void close() {
            if (ck != null) ck.cancel();
            if (uk != null) uk.cancel();
            V.close(c);
            V.close(u);
        }
    }
}
