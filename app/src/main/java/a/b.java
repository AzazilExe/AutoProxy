package a;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.ProxyInfo;
import android.net.VpnService;
import android.os.ParcelFileDescriptor;
import java.net.ServerSocket;
import java.util.HashSet;
import java.util.Set;

public class b extends VpnService {
    static volatile b v;
    ServerSocket r;
    volatile ParcelFileDescriptor f;
    String h;
    int p, n;

    public int onStartCommand(Intent i, int fl, int id) {
        if (v == null) {
            v = this;
            u();
            getSystemService(NotificationManager.class)
                    .createNotificationChannel(new NotificationChannel("a", "a", 1));
            startForeground(1, new Notification.Builder(this, "a")
                    .setSmallIcon(R.drawable.i)
                    .build());
            new c(0, null, null, 0);
        }
        return 1;
    }

    public void onRevoke() {
        x();
    }

    public void onDestroy() {
        x();
        super.onDestroy();
    }

    synchronized boolean e() {
        if (v != this || r == null || r.isClosed()) return false;
        Builder bd = new Builder()
                .addAddress("10.0.0.2", 32)
                .addRoute("0.0.0.0", 0)
                .setHttpProxy(ProxyInfo.buildDirectProxy("127.0.0.1", r.getLocalPort()));
        Set<String> sel = p(this);
        String self = getPackageName();
        int added = 0;
        for (String pkg : sel) {
            if (pkg != null && !pkg.equals(self)) {
                try {
                    bd.addAllowedApplication(pkg);
                    added++;
                } catch (PackageManager.NameNotFoundException ignored) {}
            }
        }
        if (added == 0) {
            try {
                bd.addDisallowedApplication(self);
            } catch (PackageManager.NameNotFoundException ignored) {}
        }
        ParcelFileDescriptor old = f;
        ParcelFileDescriptor nf = bd.establish();
        if (nf == null) return false;
        f = nf;
        if (old != null) {
            try { old.close(); } catch (Throwable ignored) {}
        }
        return true;
    }

    void a() {
        if (v == this && f != null) {
            new Thread(() -> e()).start();
        }
    }

    synchronized void x() {
        v = null;
        try { r.close(); } catch (Throwable ignored) {}
        try { f.close(); } catch (Throwable ignored) {}
        r = null;
        f = null;
        u();
        stopSelf();
    }

    static Set<String> p(Context c) {
        Set<String> s = c.getSharedPreferences("p", 0).getStringSet("a", null);
        return s == null ? new HashSet<>() : new HashSet<>(s);
    }

    static void p(Context c, Set<String> s) {
        c.getSharedPreferences("p", 0).edit().putStringSet("a", new HashSet<>(s)).apply();
    }

    static void u() {
        a k = a.u;
        if (k != null) k.runOnUiThread(k);
        d t = d.t;
        if (t != null) t.s();
    }
}
