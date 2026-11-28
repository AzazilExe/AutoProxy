package com.autoproxy;

import android.app.PendingIntent;
import android.content.Intent;
import android.net.VpnService;
import android.os.Build;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

public class T extends TileService {

    @Override
    public void onStartListening() {
        sync();
    }

    @SuppressWarnings("deprecation")
    @Override
    public void onClick() {
        if (!V.on) {
            if (VpnService.prepare(this) != null) {
                Intent a = new Intent(this, A.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        .putExtra(A.E, true);
                if (Build.VERSION.SDK_INT >= 34) {
                    startActivityAndCollapse(PendingIntent.getActivity(
                            this, 1, a, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
                } else {
                    startActivityAndCollapse(a);
                }
            } else {
                startForegroundService(new Intent(this, V.class).setAction(V.S));
            }
        } else {
            startService(new Intent(this, V.class).setAction(V.X));
        }
        sync();
    }

    private void sync() {
        Tile t = getQsTile();
        if (t == null) return;
        t.setState(V.on ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
        t.updateTile();
    }
}
