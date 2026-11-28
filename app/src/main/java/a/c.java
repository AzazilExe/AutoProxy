package a;

import android.net.ProxyInfo;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URL;
import java.net.URLConnection;

class c extends Thread {
    int m, p;
    Object x, y;

    c(int m, Object x, Object y, int p) {
        this.m = m;
        this.x = x;
        this.y = y;
        this.p = p;
        start();
    }

    public void run() {
        b s = b.v;
        if (m == 0) {
            if (s == null) return;
            synchronized (s) { s.n = 1; }
            try {
                InputStream i = new URL("https://api.proxyscrape.com/v4/free-proxy-list/get?request=display_proxies&protocol=http&anonymity=elite&ssl=yes").openStream();
                byte[] z = new byte[65536];
                int t = 0, k;
                while (t < 65536 && (k = i.read(z, t, 65536 - t)) > 0) t += k;
                i.close();
                int a = 0, j = -1, p = 0;
                for (k = 0; k <= t && b.v == s && s.d == null; k++) {
                    int ch = k < t ? z[k] : 10;
                    if (ch == 58) {
                        j = k;
                        p = 0;
                    } else if (ch == 47) {
                        a = k + 1;
                        j = -1;
                    } else if (ch < 33) {
                        if (j > a && p > 0 && p < 65536) {
                            synchronized (s) { s.n++; }
                            new c(1, new String(z, a, j - a), null, p);
                        }
                        a = k + 1;
                        j = -1;
                    } else if (j > 0) {
                        p = p * 10 + ch - 48;
                    }
                }
            } catch (Throwable ignored) {}
            synchronized (s) {
                if (--s.n == 0 && s.d == null && b.v == s) s.x();
            }
        } else if (m == 1) {
            boolean w = false;
            try {
                if (s == null || s.d != null) return;
                URLConnection u = new URL("https://www.pornhub.com/")
                        .openConnection(new Proxy(Proxy.Type.HTTP, new InetSocketAddress((String) x, p)));
                u.setConnectTimeout(5000);
                u.setReadTimeout(5000);
                u.getInputStream().close();
                synchronized (s) {
                    if (b.v == s && s.d == null) {
                        s.h = (String) x;
                        s.p = p;
                        s.r = new ServerSocket(0);
                        s.d = s.new Builder()
                                .addAddress("10.0.0.2", 32)
                                .addRoute("0.0.0.0", 0)
                                .addDisallowedApplication("com.autoproxy")
                                .setHttpProxy(ProxyInfo.buildDirectProxy("127.0.0.1", s.r.getLocalPort()))
                                .establish();
                        if (s.d != null) w = true;
                        else s.r.close();
                    }
                }
            } catch (Throwable ignored) {
            } finally {
                if (s != null) synchronized (s) {
                    if (--s.n == 0 && s.d == null && b.v == s) s.x();
                }
            }
            if (w) {
                while (b.v == s) {
                    try {
                        new c(2, s.r.accept(), null, 0);
                    } catch (Throwable ignored) {}
                }
            }
        } else if (m == 2) {
            Socket k = (Socket) x, u = null;
            try {
                u = new Socket();
                s.protect(u);
                u.connect(new InetSocketAddress(s.h, s.p), 5000);
                new c(3, k, u, 0);
                q(u, k);
            } catch (Throwable ignored) {
            } finally {
                try { k.close(); } catch (Throwable ignored) {}
                try { u.close(); } catch (Throwable ignored) {}
            }
        } else {
            q((Socket) x, (Socket) y);
        }
    }

    static void q(Socket a, Socket b) {
        byte[] z = new byte[16384];
        try {
            InputStream i = a.getInputStream();
            OutputStream o = b.getOutputStream();
            int n;
            while ((n = i.read(z, 0, 16384)) > 0) o.write(z, 0, n);
        } catch (Throwable ignored) {
        } finally {
            try { b.shutdownOutput(); } catch (Throwable ignored) {}
        }
    }
}
