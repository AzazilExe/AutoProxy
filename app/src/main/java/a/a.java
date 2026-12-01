package a;

import android.app.Activity;
import android.content.Context;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.CompoundButton;
import android.widget.Switch;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.net.URL;
import java.net.URLConnection;

public class a extends Activity implements CompoundButton.OnCheckedChangeListener, Runnable {
    static volatile boolean on, win;
    static final a R = new a();
    Switch s;

    protected void onCreate(Bundle b) {
        super.onCreate(b);
        s = new Switch(this);
        s.setGravity(17);
        s.setOnCheckedChangeListener(this);
        setContentView(s);
    }

    protected void onResume() {
        super.onResume();
        s.setChecked(isOn(this));
    }

    public void onCheckedChanged(CompoundButton v, boolean c) {
        if (c != isOn(this)) t(c);
    }

    static boolean isOn(Context x) {
        if (on) return true;
        String p = Settings.Global.getString(x.getContentResolver(), "http_proxy");
        return p != null && p.length() > 2;
    }

    static void t(boolean c) {
        on = c;
        win = !c;
        new Thread(R, c ? "" : ":0").start();
    }

    public void run() {
        String p = Thread.currentThread().getName();
        if (":0".equals(p)) {
            sh(p);
            return;
        }
        if (p.isEmpty()) {
            try {
                InputStream i = new URL("https://api.proxyscrape.com/v4/free-proxy-list/get?request=display_proxies&protocol=http&anonymity=elite&ssl=yes").openStream();
                byte[] z = new byte[65536];
                int t = 0, k;
                while (t < 65536 && (k = i.read(z, t, 65536 - t)) > 0) t += k;
                i.close();
                for (int a = 0, j = -1, c = 0; c <= t && on && !win; c++) {
                    int ch = c < t ? z[c] : 10;
                    if (ch == 58) j = c;
                    else if (ch == 47) {
                        a = c + 1;
                        j = -1;
                    } else if (ch < 33) {
                        if (j > a && c > j + 1) new Thread(R, new String(z, a, c - a)).start();
                        a = c + 1;
                        j = -1;
                    }
                }
            } catch (Throwable ignored) {}
            return;
        }
        if (!on || win) return;
        try {
            int i = p.indexOf(58);
            URLConnection u = new URL("https://www.pornhub.com/")
                    .openConnection(new Proxy(Proxy.Type.HTTP, new InetSocketAddress(p.substring(0, i), Integer.parseInt(p.substring(i + 1)))));
            u.setConnectTimeout(5000);
            u.setReadTimeout(5000);
            u.getInputStream().close();
            synchronized (a.class) {
                if (on && !win) {
                    win = true;
                    sh(p);
                }
            }
        } catch (Throwable ignored) {}
    }

    static void sh(String arg) {
        try {
            Runtime.getRuntime().exec(new String[]{"su", "-c", "settings put global http_proxy " + arg});
        } catch (Throwable ignored) {}
    }
}
