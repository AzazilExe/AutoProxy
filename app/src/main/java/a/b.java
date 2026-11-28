package a;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Intent;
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
