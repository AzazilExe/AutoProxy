package com.autoproxy;

import android.content.Intent;
import android.net.VpnService;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

public class T extends TileService {
    public void onStartListening() {
        Tile t = getQsTile();
        if (t != null) {
            t.setState(V.s ? 2 : 1);
            t.updateTile();
        }
    }

    @SuppressWarnings("deprecation")
    public void onClick() {
        if (V.s) {
            stopService(new Intent(this, V.class));
        } else if (VpnService.prepare(this) == null) {
            startService(new Intent(this, V.class));
        } else {
            startActivityAndCollapse(new Intent(this, A.class).addFlags(268435456));
            return;
        }
        V.s = !V.s;
        onStartListening();
    }
}
