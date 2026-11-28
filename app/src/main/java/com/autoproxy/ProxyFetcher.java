package com.autoproxy;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.Proxy;
import java.net.URL;

public class ProxyFetcher {
    public static String fetch() {
        String px = null;
        for (int t = 10; t <= 1000 && px == null; t += 10) {
            HttpURLConnection c = null;
            try {
                c = (HttpURLConnection) new URL(
                    "https://api.proxyscrape.com/v4/free-proxy-list/get?request=display_proxies&ssl=yes&timeout=" + t
                ).openConnection(Proxy.NO_PROXY);
                c.setConnectTimeout(3000);
                c.setReadTimeout(3000);
                BufferedReader r = new BufferedReader(new InputStreamReader(c.getInputStream()));
                for (String l; (l = r.readLine()) != null; ) {
                    l = l.trim().replaceFirst("^https?://", "");
                    if (l.matches("\\d+(\\.\\d+){3}:\\d+")) {
                        px = l;
                        break;
                    }
                }
                r.close();
            } catch (Exception ignored) {
            }
            if (c != null) c.disconnect();
        }
        return px;
    }
}
