package rikka.shizuku;

import a.a;
import a.d;
import android.content.Context;
import android.os.Binder;
import android.os.Bundle;
import android.os.IBinder;
import android.os.Parcel;
import android.os.Parcelable;
import android.os.RemoteException;
import android.provider.Settings;
import android.widget.Toast;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.net.URL;
import java.net.URLConnection;

public class BinderContainer extends Binder implements Parcelable, Parcelable.Creator<BinderContainer>, Runnable {
    public static final BinderContainer CREATOR = new BinderContainer();
    static final String S = "moe.shizuku.server.IShizukuService";
    static volatile boolean v, f;
    static volatile int n, g;
    static volatile IBinder sb;
    static volatile String msg = "No perm";
    public static Context app;

    public IBinder b;
    int m, p, id;
    String h, px;

    public BinderContainer() {
        m = 4;
    }

    BinderContainer(int m, String h, int p, String px, int id) {
        this.m = m;
        this.h = h;
        this.p = p;
        this.px = px;
        this.id = id;
        if (m < 3) new Thread(this).start();
    }

    public int describeContents() { return 0; }
    public void writeToParcel(Parcel d, int fl) { d.writeStrongBinder(b); }
    public BinderContainer[] newArray(int s) { return new BinderContainer[s]; }

    public BinderContainer createFromParcel(Parcel p) {
        BinderContainer c = new BinderContainer();
        c.b = p.readStrongBinder();
        return c;
    }

    protected boolean onTransact(int code, Parcel d, Parcel r, int fl) throws RemoteException {
        if (code == 2) return true;
        if (code == 3) {
            d.enforceInterface("moe.shizuku.server.IShizukuApplication");
            d.readInt();
            if (d.readInt() != 0) {
                Bundle b = d.readBundle();
                if (b != null && b.getBoolean("shizuku:request-permission-reply-allowed") && app != null)
                    go(app, true);
            }
            return true;
        }
        return super.onTransact(code, d, r, fl);
    }

    static Parcel tx(IBinder b, int code, Parcel d) throws Throwable {
        Parcel r = Parcel.obtain();
        try {
            b.transact(code, d, r, 0);
            r.readException();
            return r;
        } catch (Throwable e) {
            r.recycle();
            throw e;
        } finally {
            d.recycle();
        }
    }

    public static void bind(Context x, IBinder b) {
        app = x;
        sb = b;
        Parcel d = Parcel.obtain();
        try {
            Bundle a = new Bundle();
            a.putInt("shizuku:attach-api-version", 13);
            a.putString("shizuku:attach-package-name", x.getPackageName());
            d.writeInterfaceToken(S);
            d.writeStrongBinder(CREATOR);
            d.writeInt(1);
            a.writeToParcel(d, 0);
            tx(b, 18, d).recycle();
        } catch (Throwable e) {
            Parcel d2 = Parcel.obtain();
            try {
                d2.writeInterfaceToken(S);
                d2.writeStrongBinder(CREATOR);
                d2.writeString(x.getPackageName());
                tx(b, 13, d2).recycle();
            } catch (Throwable ignored) {}
        }
    }

    public static boolean isOn(Context x) {
        if (v) return true;
        try {
            String s = Settings.Global.getString(x.getContentResolver(), "http_proxy");
            return s != null && s.length() > 2;
        } catch (Throwable t) {
            return false;
        }
    }

    public static void go(Context x, boolean on) {
        app = x.getApplicationContext();
        int id;
        synchronized (BinderContainer.class) {
            if (on && v) return;
            v = on;
            f = !on;
            if (on) n = 1;
            id = ++g;
        }
        u();
        new BinderContainer(on ? 0 : 2, null, 0, null, id);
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

    static void toast(String s) {
        msg = s;
        if (app != null) app.getMainExecutor().execute(new BinderContainer(3, null, 0, null, 0));
    }

    static boolean su(String cmd) {
        try {
            return Runtime.getRuntime().exec(new String[]{"su", "-c", cmd}).waitFor() == 0;
        } catch (Throwable ignored) {
            return false;
        }
    }

    static boolean shOk() {
        IBinder b = sb;
        if (b == null || !b.pingBinder()) return false;
        Parcel d = Parcel.obtain();
        try {
            d.writeInterfaceToken(S);
            Parcel r = tx(b, 15, d);
            boolean ok = r.readInt() != 0;
            r.recycle();
            return ok;
        } catch (Throwable t) {
            return false;
        }
    }

    static boolean exec(String arg) {
        String cmd = "settings put global http_proxy ".concat(arg);
        IBinder b = sb;
        if (shOk() && b != null) {
            Parcel d = Parcel.obtain();
            try {
                d.writeInterfaceToken(S);
                d.writeStringArray(new String[]{"sh", "-c", cmd});
                d.writeStringArray(null);
                d.writeString(null);
                Parcel r = tx(b, 8, d);
                IBinder pr = r.readStrongBinder();
                r.recycle();
                if (pr != null) {
                    Parcel d2 = Parcel.obtain();
                    d2.writeInterfaceToken("moe.shizuku.server.IRemoteProcess");
                    Parcel r2 = tx(pr, 4, d2);
                    int ec = r2.readInt();
                    r2.recycle();
                    if (ec == 0) return true;
                }
            } catch (Throwable ignored) {}
        }
        return su(cmd);
    }

    static boolean hasPerm() {
        if (shOk() || su("true")) return true;
        IBinder b = sb;
        if (b != null && b.pingBinder()) {
            Parcel d = Parcel.obtain();
            try {
                d.writeInterfaceToken(S);
                d.writeInt(0);
                tx(b, 14, d).recycle();
                toast("Allow Shizuku");
                return false;
            } catch (Throwable e) {
                toast("No perm:2");
                return false;
            }
        }
        toast("No perm:0");
        return false;
    }

    public void run() {
        if (m == 3) {
            Toast.makeText(app, msg, 0).show();
            return;
        }
        if (m == 2) {
            if (!exec(":0")) toast("No perm:3");
            u();
            return;
        }
        if (m == 0) {
            if (!hasPerm()) {
                synchronized (BinderContainer.class) {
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
                            synchronized (BinderContainer.class) { n++; }
                            new BinderContainer(1, new String(z, a, j - a), port, new String(z, a, k - a), id);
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
                synchronized (BinderContainer.class) {
                    if (v && !f && id == g) {
                        f = true;
                        if (!exec(px)) { v = false; toast("No perm:3"); }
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
