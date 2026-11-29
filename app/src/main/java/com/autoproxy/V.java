package com.autoproxy;

import android.content.Intent;
import android.net.ProxyInfo;
import android.net.VpnService;
import android.os.ParcelFileDescriptor;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.net.URL;

public class V extends VpnService implements Runnable {
    static volatile boolean s;
    private volatile int g;
    private int idx, rem;
    private String[] ps;
    private HttpURLConnection[] cs;
    private ParcelFileDescriptor tun;

    public int onStartCommand(Intent i, int f, int id) {
        end(true);
        s = true;
        idx = -1;
        new Thread(this).start();
        return 2;
    }

    private synchronized int step(int op, int my, HttpURLConnection c) {
        if (op == 0) return idx++;
        if (op == 1) {
            if (my != g || cs == null) return 0;
            cs[rem] = c;
            return 1;
        }
        if (op == 2) {
            if (my != g) return 0;
            g++;
            return 1;
        }
        if (--rem == 0 && my == g) stopSelf();
        return 0;
    }

    public void run() {
        int my = g;
        int i = step(0, my, null);
        if (i < 0) {
            try {
                InputStream in = new URL(
                        "https://api.proxyscrape.com/v4/free-proxy-list/get?request=display_proxies&protocol=http&anonymity=elite&ssl=yes"
                ).openStream();
                byte[] b = new byte[65536];
                int n, t = 0;
                while (my == g && t < b.length && (n = in.read(b, t, b.length - t)) > 0) t += n;
                in.close();
                String[] a = new String(b, 0, t).split("\\s+");
                int len = a.length > 256 ? 256 : a.length;
                if (my != g || t == 0 || len == 0) {
                    if (my == g) stopSelf();
                    return;
                }
                ps = a;
                cs = new HttpURLConnection[len];
                rem = len;
                idx = 0;
                for (int k = 0; k < len && my == g; k++) new Thread(this).start();
            } catch (Throwable e) {
                if (my == g) stopSelf();
            }
            return;
        }
        HttpURLConnection c = null;
        try {
            HttpURLConnection[] arr = cs;
            if (my != g || arr == null || i >= arr.length) return;
            String[] q = ps[i].split(":");
            if (q.length != 2) return;
            int p = Integer.parseInt(q[1]);
            c = (HttpURLConnection) new URL("https://www.pornhub.com/").openConnection(
                    new Proxy(Proxy.Type.HTTP, new InetSocketAddress(q[0], p)));
            if (my != g) return;
            arr[i] = c;
            c.setConnectTimeout(4000);
            c.setReadTimeout(4000);
            if (c.getResponseCode() > 0 && step(2, my, null) != 0) {
                end(false);
                tun = new Builder()
                        .addAddress("10.0.0.2", 32)
                        .setHttpProxy(ProxyInfo.buildDirectProxy(q[0], p))
                        .establish();
                if (tun == null) stopSelf();
            }
        } catch (Throwable ignored) {
        } finally {
            if (c != null) c.disconnect();
            step(3, my, null);
        }
    }

    private void end(boolean closeTun) {
        if (closeTun) g++;
        HttpURLConnection[] a = cs;
        cs = null;
        if (a != null) {
            for (HttpURLConnection c : a) {
                if (c != null) try { c.disconnect(); } catch (Throwable ignored) {}
            }
        }
        if (closeTun && tun != null) {
            try { tun.close(); } catch (Throwable ignored) {}
            tun = null;
        }
    }

    public void onDestroy() {
        end(true);
        s = false;
    }
}
