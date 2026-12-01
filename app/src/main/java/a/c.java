package a;

import android.content.Context;
import android.provider.Settings;
import android.widget.Toast;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.net.URL;
import java.net.URLConnection;
import rikka.shizuku.Shizuku;

class c implements Runnable {
    static volatile boolean v, f;
    static volatile int n, g;
    static Context app;
    static Method np;

    final int m, p, id;
    final String h, px;

    c(int m, String h, int p, String px, int id) {
        this.m = m;
        this.h = h;
        this.p = p;
        this.px = px;
        this.id = id;
        if (m < 3) new Thread(this).start();
    }

    static boolean isOn(Context x) {
        if (v) return true;
        try {
            String s = Settings.Global.getString(x.getContentResolver(), "http_proxy");
            return s != null && s.length() > 2;
        } catch (Throwable t) {
            return false;
        }
    }

    static void go(Context x, boolean on) {
        app = x.getApplicationContext();
        int id;
        synchronized (c.class) {
            if (on && v) return;
            v = on;
            f = !on;
            if (on) n = 1;
            id = ++g;
        }
        u();
        new c(on ? 0 : 2, null, 0, null, id);
    }

    static synchronized void done(int id) {
        if (id == g && --n == 0 && !f && v) {
            v = false;
            u();
        }
    }

    static void u() {
        a k = a.u;
        if (k != null && app != null) app.getMainExecutor().execute(k);
        d t = d.t;
        if (t != null) t.s();
    }

    static void toast() {
        if (app != null) app.getMainExecutor().execute(new c(3, null, 0, null, 0));
    }

    static boolean shOk() {
        try {
            return Shizuku.pingBinder() && Shizuku.checkSelfPermission() == 0;
        } catch (Throwable t) {
            return false;
        }
    }

    static boolean su(String cmd) {
        try {
            return Runtime.getRuntime().exec(new String[]{"su", "-c", cmd}).waitFor() == 0;
        } catch (Throwable ignored) {
            return false;
        }
    }

    static boolean exec(String arg) {
        String cmd = "settings put global http_proxy ".concat(arg);
        if (shOk()) {
            try {
                if (np == null) {
                    np = Shizuku.class.getDeclaredMethod("newProcess", String[].class, String[].class, String.class);
                    np.setAccessible(true);
                }
                Process p = (Process) np.invoke(null, new String[]{"sh", "-c", cmd}, null, null);
                if (p != null && p.waitFor() == 0) return true;
            } catch (Throwable ignored) {}
        }
        return su(cmd);
    }

    static boolean hasPerm() {
        if (shOk() || su("true")) return true;
        try {
            if (Shizuku.pingBinder() && !Shizuku.shouldShowRequestPermissionRationale()) {
                Shizuku.requestPermission(0);
            }
        } catch (Throwable ignored) {}
        toast();
        return false;
    }

    public void run() {
        if (m == 3) {
            Toast.makeText(app, "No perm", 0).show();
            return;
        }
        if (m == 2) {
            if (!exec(":0")) toast();
            u();
            return;
        }
        if (m == 0) {
            if (!hasPerm()) {
                synchronized (c.class) {
                    if (id == g) { v = false; n = 0; }
                }
                u();
                return;
            }
            try {
                InputStream i = new URL("https://api.proxyscrape.com/v4/free-proxy-list/get?request=display_proxies&protocol=http&anonymity=elite&ssl=yes").openStream();
                byte[] z = new byte[65536];
                int t = 0, k;
                while (t < 65536 && (k = i.read(z, t, 65536 - t)) > 0) t += k;
                i.close();
                int a = 0, j = -1, port = 0;
                for (k = 0; k <= t && v && !f && id == g; k++) {
                    int ch = k < t ? z[k] : 10;
                    if (ch == 58) { j = k; port = 0; }
                    else if (ch == 47) { a = k + 1; j = -1; }
                    else if (ch < 33) {
                        if (j > a && port > 0 && port < 65536) {
                            synchronized (c.class) { n++; }
                            new c(1, new String(z, a, j - a), port, new String(z, a, k - a), id);
                        }
                        a = k + 1;
                        j = -1;
                    } else if (j > 0) port = port * 10 + ch - 48;
                }
            } catch (Throwable ignored) {}
            done(id);
        } else {
            try {
                if (!v || f || id != g) return;
                URLConnection u = new URL("https://www.pornhub.com/")
                        .openConnection(new Proxy(Proxy.Type.HTTP, new InetSocketAddress(h, p)));
                u.setConnectTimeout(5000);
                u.setReadTimeout(5000);
                u.getInputStream().close();
                synchronized (c.class) {
                    if (v && !f && id == g) {
                        f = true;
                        if (!exec(px)) { v = false; toast(); }
                        u();
                    }
                }
            } catch (Throwable ignored) {
            } finally {
                done(id);
            }
        }
    }
}
