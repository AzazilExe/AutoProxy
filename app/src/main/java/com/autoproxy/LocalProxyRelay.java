package com.autoproxy;

import android.net.VpnService;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;

final class LocalProxyRelay {
    private final VpnService vpnService;
    private final String remoteHost;
    private final int remotePort;
    private ServerSocket serverSocket;
    private volatile boolean running;

    LocalProxyRelay(VpnService vpnService, String remoteHost, int remotePort) {
        this.vpnService = vpnService;
        this.remoteHost = remoteHost;
        this.remotePort = remotePort;
    }

    int start() throws IOException {
        serverSocket = new ServerSocket(0, 64, InetAddress.getByName("127.0.0.1"));
        running = true;
        Thread acceptThread = new Thread(this::acceptLoop, "ProxyRelayAccept");
        acceptThread.setDaemon(true);
        acceptThread.start();
        return serverSocket.getLocalPort();
    }

    void stop() {
        running = false;
        closeQuietly(serverSocket);
    }

    private void acceptLoop() {
        while (running) {
            try {
                final Socket client = serverSocket.accept();
                Thread worker = new Thread(() -> handleClient(client), "ProxyRelayConn");
                worker.setDaemon(true);
                worker.start();
            } catch (IOException e) {
                if (!running) break;
            }
        }
    }

    private void handleClient(Socket client) {
        Socket upstream = null;
        try {
            client.setTcpNoDelay(true);
            client.setKeepAlive(true);
            upstream = new Socket();
            vpnService.protect(upstream);
            upstream.setTcpNoDelay(true);
            upstream.setKeepAlive(true);
            upstream.connect(new InetSocketAddress(remoteHost, remotePort), 8000);

            final Socket u = upstream;
            Thread t1 = new Thread(() -> pipe(client, u), "PipeC2U");
            t1.setDaemon(true);
            t1.start();
            pipe(u, client);
        } catch (IOException ignored) {
        } finally {
            closeQuietly(client);
            closeQuietly(upstream);
        }
    }

    private static void pipe(Socket inSock, Socket outSock) {
        byte[] buf = new byte[16384];
        try {
            InputStream in = inSock.getInputStream();
            OutputStream out = outSock.getOutputStream();
            int len;
            while ((len = in.read(buf)) != -1) {
                out.write(buf, 0, len);
                out.flush();
            }
        } catch (IOException ignored) {
        } finally {
            try { outSock.shutdownOutput(); } catch (IOException ignored) {}
        }
    }

    private static void closeQuietly(AutoCloseable c) {
        if (c != null) {
            try { c.close(); } catch (Exception ignored) {}
        }
    }
}
