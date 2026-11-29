package a.a;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.ComponentName;
import android.content.Intent;
import android.net.ProxyInfo;
import android.net.VpnService;
import android.os.ParcelFileDescriptor;
import android.service.quicksettings.TileService;

import java.io.Closeable;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URL;

import javax.net.ssl.SSLSocketFactory;

public final class S extends VpnService implements Runnable {
    private static final String API = "https://api.proxyscrape.com/v4/free-proxy-list/get?request=display_proxies&protocol=http&anonymity=elite&ssl=yes";
    private static final String HOST = "www.pornhub.com";

    static volatile int st;
    static volatile String px = "";
    static volatile A ui;

    private final Socket[] socks = new Socket[1024];
    private int sc;
    private int gen;
    private int rem;
    private String win;
    private ParcelFileDescriptor tun;

    private void upd(int s, String p) {
        st = s;
        px = p;
        TileService.requestListeningState(this, new ComponentName(this, T.class));
        A a = ui;
        if (a != null) a.runOnUiThread(a);
    }

    private void fg(String txt) {
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm != null) nm.createNotificationChannel(new NotificationChannel("a", "AutoProxy", 2));
        startForeground(1, new Notification.Builder(this, "a")
                .setSmallIcon(android.R.drawable.ic_lock_lock)
                .setContentText(txt)
                .build());
    }

    @Override
    public int onStartCommand(Intent i, int f, int id) {
        synchronized (this) {
            gen++;
            win = null;
            rem = 1;
            closeSocks();
            notifyAll();
        }
        close(tun);
        tun = null;
        fg("...");
        upd(1, "");
        new Thread(this, "").start();
        return 2;
    }

    @Override
    public void run() {
        String n = Thread.currentThread().getName();
        int sp = n.lastIndexOf(' ');
        if (sp >= 0) {
            race(Integer.parseInt(n.substring(0, sp)), n.substring(sp + 1));
            return;
        }

        final int g;
        synchronized (this) {
            g = gen;
        }
        InputStream in = null;
        try {
            in = new URL(API).openStream();
            byte[] buf = new byte[64];
            int len = 0;
            for (;;) {
                int ch = in.read();
                if (ch > 32) {
                    if (len < 64) buf[len++] = (byte) ch;
                    continue;
                }
                if (len > 0) {
                    synchronized (this) {
                        if (g != gen || win != null) break;
                    }
                    String l = new String(buf, 0, len);
                    len = 0;
                    int sl = l.lastIndexOf('/');
                    if (sl >= 0) l = l.substring(sl + 1);
                    int col = l.lastIndexOf(':');
                    if (col > 0 && col < l.length() - 1) {
                        try {
                            int p = Integer.parseInt(l.substring(col + 1));
                            if (p > 0 && p <= 65535) {
                                synchronized (this) {
                                    if (g != gen || win != null) break;
                                    rem++;
                                }
                                try {
                                    new Thread(this, g + " " + l).start();
                                } catch (Throwable e) {
                                    synchronized (this) {
                                        if (g == gen) rem--;
                                    }
                                }
                            }
                        } catch (Throwable ignored) {
                        }
                    }
                }
                if (ch < 0) break;
            }
        } catch (Throwable ignored) {
        } finally {
            close(in);
        }

        String w;
        synchronized (this) {
            if (g != gen) return;
            rem--;
            if (win == null && rem > 0) {
                try {
                    wait(15000L);
                } catch (InterruptedException ignored) {
                }
            }
            w = g == gen ? win : null;
            if (g == gen) closeSocks();
        }

        if (w == null) {
            synchronized (this) {
                if (g == gen) stopSelf();
            }
            return;
        }

        int col = w.lastIndexOf(':');
        VpnService.Builder b = new VpnService.Builder()
                .addAddress("10.0.0.2", 32)
                .setHttpProxy(ProxyInfo.buildDirectProxy(w.substring(0, col), Integer.parseInt(w.substring(col + 1))));
        try {
            b.addDisallowedApplication(getPackageName());
        } catch (Throwable ignored) {
        }

        synchronized (this) {
            if (g != gen) return;
            tun = b.establish();
            if (tun == null) {
                stopSelf();
                return;
            }
        }
        fg(w);
        upd(2, w);
    }

    private void race(int g, String ip) {
        Socket raw = null;
        Socket tls = null;
        try {
            int col = ip.lastIndexOf(':');
            raw = new Socket();
            synchronized (this) {
                if (g != gen || win != null) return;
                if (sc < 1024) socks[sc++] = raw;
            }
            raw.connect(new InetSocketAddress(ip.substring(0, col), Integer.parseInt(ip.substring(col + 1))), 4000);
            raw.setSoTimeout(4000);
            synchronized (this) {
                if (g != gen || win != null) return;
            }
            raw.getOutputStream().write(("CONNECT " + HOST + ":443 HTTP/1.1\r\nHost: " + HOST + ":443\r\n\r\n").getBytes());
            byte[] b = new byte[512];
            int k = raw.getInputStream().read(b);
            if (k < 12 || b[9] != '2' || b[10] != '0' || b[11] != '0') return;
            while (new String(b, 0, k).indexOf("\r\n\r\n") < 0) {
                int m = raw.getInputStream().read(b, k, b.length - k);
                if (m <= 0) return;
                k += m;
            }
            tls = ((SSLSocketFactory) SSLSocketFactory.getDefault()).createSocket(raw, HOST, 443, true);
            synchronized (this) {
                if (g != gen || win != null) return;
                if (sc < 1024) socks[sc++] = tls;
            }
            tls.setSoTimeout(4000);
            tls.getOutputStream().write(("HEAD / HTTP/1.1\r\nHost: " + HOST + "\r\nConnection: close\r\n\r\n").getBytes());
            if (tls.getInputStream().read(b) > 4 && b[0] == 'H' && b[1] == 'T' && b[2] == 'T' && b[3] == 'P') {
                synchronized (this) {
                    if (g == gen && win == null) {
                        win = ip;
                        notifyAll();
                    }
                }
            }
        } catch (Throwable ignored) {
        } finally {
            close(tls);
            close(raw);
            synchronized (this) {
                if (g == gen && --rem == 0) notifyAll();
            }
        }
    }

    private void closeSocks() {
        while (sc > 0) {
            close(socks[--sc]);
            socks[sc] = null;
        }
    }

    private static void close(Closeable c) {
        if (c != null) {
            try {
                c.close();
            } catch (Throwable ignored) {
            }
        }
    }

    private void down() {
        synchronized (this) {
            gen++;
            closeSocks();
            notifyAll();
        }
        close(tun);
        tun = null;
        upd(0, "");
    }

    @Override
    public void onRevoke() {
        down();
        stopSelf();
    }

    @Override
    public void onDestroy() {
        down();
        super.onDestroy();
    }
}
