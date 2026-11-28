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
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

public class V extends VpnService {

    static final String S = "s";
    static final String X = "x";
    static volatile boolean on;
    static volatile Runnable ui;

    private static final String LIST_URL =
            "https://api.proxyscrape.com/v4/free-proxy-list/get?request=display_proxies&protocol=http&anonymity=elite&ssl=yes";
    private static final String PING_URL = "https://www.pornhub.com/";
    private static final String UA =
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36";

    private final Object lock = new Object();
    private volatile boolean cancelled;
    private volatile boolean relayOn;
    private volatile ExecutorService pool;
    private Thread worker;
    private ServerSocket relay;
    private ParcelFileDescriptor vpn;

    @Override
    public int onStartCommand(Intent i, int f, int id) {
        if (i != null && X.equals(i.getAction())) {
            stop();
            stopSelf();
            return START_NOT_STICKY;
        }
        if (!on) {
            cancelled = false;
            setOn(true);
            fg();
            worker = new Thread(this::runSearch);
            worker.start();
        }
        return START_STICKY;
    }

    @Override
    public void onRevoke() {
        stop();
        stopSelf();
    }

    @Override
    public void onDestroy() {
        stop();
        super.onDestroy();
    }

    private void runSearch() {
        List<String[]> list = fetch();
        if (cancelled || list.isEmpty()) {
            exitOff();
            return;
        }

        ExecutorService ex = Executors.newFixedThreadPool(list.size());
        pool = ex;
        AtomicBoolean ok = new AtomicBoolean();
        CountDownLatch latch = new CountDownLatch(list.size());

        for (String[] e : list) {
            final String h = e[0];
            final int p = Integer.parseInt(e[1]);
            ex.execute(() -> {
                try {
                    if (cancelled || ok.get()) return;
                    if (ping(h, p)) {
                        synchronized (lock) {
                            if (cancelled || ok.get()) return;
                            if (activate(h, p)) {
                                ok.set(true);
                                ex.shutdownNow();
                            }
                        }
                    }
                } finally {
                    latch.countDown();
                }
            });
        }

        try {
            latch.await();
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        } finally {
            ex.shutdownNow();
            pool = null;
        }

        if (!ok.get() && !cancelled) exitOff();
    }

    private void exitOff() {
        if (!cancelled) {
            setOn(false);
            stopFg();
            stopSelf();
        }
    }

    private List<String[]> fetch() {
        List<String[]> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(LIST_URL).openConnection();
            c.setConnectTimeout(10000);
            c.setReadTimeout(10000);
            c.setUseCaches(false);
            c.setRequestProperty("User-Agent", UA);
            if (c.getResponseCode() == 200) {
                try (BufferedReader r = new BufferedReader(new InputStreamReader(c.getInputStream()))) {
                    String l;
                    while ((l = r.readLine()) != null && !cancelled) {
                        String[] e = parse(l);
                        if (e != null && seen.add(e[0] + ":" + e[1])) out.add(e);
                    }
                }
            }
        } catch (IOException ignored) {
        } finally {
            if (c != null) c.disconnect();
        }
        return out;
    }

    private static String[] parse(String raw) {
        String l = raw.trim();
        if (l.isEmpty() || l.startsWith("#")) return null;
        int s = l.indexOf("://");
        if (s != -1) {
            String sc = l.substring(0, s).toLowerCase();
            if (!sc.equals("http") && !sc.equals("https")) return null;
            l = l.substring(s + 3);
        }
        int sl = l.indexOf('/');
        if (sl != -1) l = l.substring(0, sl);
        int col = l.lastIndexOf(':');
        if (col <= 0 || col >= l.length() - 1) return null;
        String h = l.substring(0, col).trim();
        try {
            int p = Integer.parseInt(l.substring(col + 1).trim());
            if (p < 1 || p > 65535 || h.isEmpty()) return null;
            return new String[]{h, String.valueOf(p)};
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private boolean ping(String h, int p) {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(PING_URL)
                    .openConnection(new Proxy(Proxy.Type.HTTP, new InetSocketAddress(h, p)));
            c.setConnectTimeout(5000);
            c.setReadTimeout(5000);
            c.setInstanceFollowRedirects(false);
            c.setUseCaches(false);
            c.setRequestProperty("User-Agent", UA);
            c.setRequestProperty("Connection", "close");
            int code = c.getResponseCode();
            return code >= 200 && code < 400;
        } catch (Exception ignored) {
            return false;
        } finally {
            if (c != null) c.disconnect();
        }
    }

    private boolean activate(String h, int p) {
        try {
            int lp = startRelay(h, p);
            Builder b = new Builder()
                    .setSession("P")
                    .addAddress("10.0.0.2", 32)
                    .addRoute("0.0.0.0", 0);
            try {
                b.addDisallowedApplication(getPackageName());
            } catch (Exception ignored) {
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                b.setMetered(false);
                b.setHttpProxy(ProxyInfo.buildDirectProxy("127.0.0.1", lp));
            }
            vpn = b.establish();
            if (vpn == null) {
                stopRelay();
                return false;
            }
            return true;
        } catch (Exception e) {
            stopRelay();
            return false;
        }
    }

    private int startRelay(String h, int p) throws IOException {
        relay = new ServerSocket(0, 64, InetAddress.getByName("127.0.0.1"));
        relayOn = true;
        Thread t = new Thread(() -> {
            while (relayOn) {
                try {
                    Socket c = relay.accept();
                    Thread w = new Thread(() -> handle(c, h, p));
                    w.setDaemon(true);
                    w.start();
                } catch (IOException e) {
                    if (!relayOn) break;
                }
            }
        });
        t.setDaemon(true);
        t.start();
        return relay.getLocalPort();
    }

    private void stopRelay() {
        relayOn = false;
        close(relay);
        relay = null;
    }

    private void handle(Socket c, String h, int p) {
        Socket u = null;
        try {
            c.setTcpNoDelay(true);
            c.setKeepAlive(true);
            u = new Socket();
            protect(u);
            u.setTcpNoDelay(true);
            u.setKeepAlive(true);
            u.connect(new InetSocketAddress(h, p), 8000);
            Socket up = u;
            Thread t = new Thread(() -> pipe(c, up));
            t.setDaemon(true);
            t.start();
            pipe(up, c);
        } catch (IOException ignored) {
        } finally {
            close(c);
            close(u);
        }
    }

    private static void pipe(Socket inS, Socket outS) {
        byte[] b = new byte[16384];
        try {
            InputStream in = inS.getInputStream();
            OutputStream out = outS.getOutputStream();
            int n;
            while ((n = in.read(b)) != -1) {
                out.write(b, 0, n);
                out.flush();
            }
        } catch (IOException ignored) {
        } finally {
            try { outS.shutdownOutput(); } catch (IOException ignored) {}
        }
    }

    private static void close(AutoCloseable c) {
        if (c != null) {
            try { c.close(); } catch (Exception ignored) {}
        }
    }

    private void stop() {
        cancelled = true;
        ExecutorService ex = pool;
        if (ex != null) {
            ex.shutdownNow();
            pool = null;
        }
        if (worker != null) {
            worker.interrupt();
            worker = null;
        }
        synchronized (lock) {
            stopRelay();
            close(vpn);
            vpn = null;
        }
        setOn(false);
        stopFg();
    }

    private void setOn(boolean a) {
        on = a;
        Runnable r = ui;
        if (r != null) r.run();
        try {
            TileService.requestListeningState(this, new ComponentName(this, T.class));
        } catch (Exception ignored) {
        }
    }

    private void fg() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm != null && nm.getNotificationChannel("p") == null) {
            nm.createNotificationChannel(new NotificationChannel("p", "p", NotificationManager.IMPORTANCE_MIN));
        }
        Notification n = new Notification.Builder(this, "p")
                .setSmallIcon(R.drawable.i)
                .setOngoing(true)
                .build();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(1, n);
        }
    }

    private void stopFg() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE);
        } else {
            stopForeground(true);
        }
    }
}
