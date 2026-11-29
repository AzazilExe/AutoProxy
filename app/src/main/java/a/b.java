package a;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Intent;
import android.net.ProxyInfo;
import android.net.VpnService;
import android.os.ParcelFileDescriptor;
import java.net.ServerSocket;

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
        if (v != this || r == null) return false;
        Builder d = new Builder()
                .addAddress("10.0.0.2", 32)
                .addRoute("0.0.0.0", 0)
                .setHttpProxy(ProxyInfo.buildDirectProxy("127.0.0.1", r.getLocalPort()));
        String a = getSharedPreferences("p", 0).getString("s", "");
        int i = 0, j, c = 0;
        while ((j = a.indexOf(':', i)) >= 0) {
            if (j > i) {
                try {
                    d.addAllowedApplication(a.substring(i, j));
                    c++;
                } catch (Throwable ignored) {}
            }
            i = j + 1;
        }
        if (c == 0) {
            try {
                d.addDisallowedApplication(getPackageName());
            } catch (Throwable ignored) {}
        }
        ParcelFileDescriptor o = f, t = d.establish();
        if (t == null) return false;
        f = t;
        try { o.close(); } catch (Throwable ignored) {}
        return true;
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

    static void u() {
        a k = a.u;
        if (k != null) k.runOnUiThread(k);
        d t = d.t;
        if (t != null) t.s();
    }
}
