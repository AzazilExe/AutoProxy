package com.autoproxy;

import android.app.PendingIntent;
import android.content.Intent;
import android.net.VpnService;
import android.os.Build;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

public class ProxyTile extends TileService {
    @Override
    public void onStartListening() {
        sync();
    }

    @Override
    public void onClick() {
        if (ProxyVpn.state == 0) {
            if (VpnService.prepare(this) != null) {
                Intent i = new Intent(this, MainActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        .putExtra(MainActivity.EXTRA_AUTO, true);
                if (Build.VERSION.SDK_INT >= 34) {
                    startActivityAndCollapse(PendingIntent.getActivity(
                            this, 1, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
                } else {
                    startActivityAndCollapse(i);
                }
            } else {
                ProxyVpn.cmd(this, true);
            }
        } else {
            ProxyVpn.cmd(this, false);
        }
        sync();
    }

    private void sync() {
        Tile t = getQsTile();
        if (t == null) return;
        int s = ProxyVpn.state;
        t.setState(s == 0 ? Tile.STATE_INACTIVE : Tile.STATE_ACTIVE);
        if (Build.VERSION.SDK_INT >= 29) {
            t.setSubtitle(s == 2 ? ProxyVpn.active : s == 1 ? "..." : "OFF");
        }
        t.updateTile();
    }
}
