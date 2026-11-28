package com.autoproxy;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.ComponentName;
import android.content.Intent;
import android.net.ProxyInfo;
import android.net.VpnService;
import android.os.ParcelFileDescriptor;
import android.service.quicksettings.TileService;

public class ProxyVpnService extends VpnService {
    public static final String ACTION_START = "START";
    public static final String ACTION_STOP = "STOP";
    public static final String ACTION_STATE = "com.autoproxy.STATE";

    public static volatile boolean isRunning = false;
    public static volatile boolean isConnecting = false;
    public static volatile String currentProxy = "";

    private ParcelFileDescriptor vpnInterface;

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            stopVpn();
            return START_NOT_STICKY;
        }
        if (isRunning || isConnecting) return START_STICKY;

        isConnecting = true;
        notifyState();
        startForeground(1, buildNotification("Mencari proxy..."));

        new Thread(() -> {
            String fp = ProxyFetcher.fetch();
            if (!isConnecting) return;

            if (fp == null) {
                stopVpn();
                return;
            }

            try {
                String[] p = fp.split(":");
                Builder b = new Builder();
                b.setSession("AutoProxy");
                b.addAddress("10.0.0.2", 32);
                b.setHttpProxy(ProxyInfo.buildDirectProxy(p[0], Integer.parseInt(p[1])));
                vpnInterface = b.establish();

                if (vpnInterface != null) {
                    isRunning = true;
                    isConnecting = false;
                    currentProxy = fp;
                    NotificationManager nm = getSystemService(NotificationManager.class);
                    if (nm != null) nm.notify(1, buildNotification("Aktif: " + fp));
                    notifyState();
                } else {
                    stopVpn();
                }
            } catch (Throwable e) {
                stopVpn();
            }
        }).start();

        return START_STICKY;
    }

    private void stopVpn() {
        isRunning = false;
        isConnecting = false;
        currentProxy = "";
        try {
            if (vpnInterface != null) {
                vpnInterface.close();
                vpnInterface = null;
            }
        } catch (Exception ignored) {
        }
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
        notifyState();
    }

    private Notification buildNotification(String text) {
        String chId = "autoproxy_ch";
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm != null && nm.getNotificationChannel(chId) == null) {
            nm.createNotificationChannel(new NotificationChannel(chId, "AutoProxy", NotificationManager.IMPORTANCE_LOW));
        }
        return new Notification.Builder(this, chId)
            .setContentTitle("AutoProxy")
            .setContentText(text)
            .setSmallIcon(R.drawable.ic_autoproxy)
            .setOngoing(true)
            .build();
    }

    private void notifyState() {
        sendBroadcast(new Intent(ACTION_STATE).setPackage(getPackageName()));
        TileService.requestListeningState(this, new ComponentName(this, ProxyTileService.class));
    }

    @Override
    public void onRevoke() {
        stopVpn();
        super.onRevoke();
    }
}
