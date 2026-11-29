package com.autoproxy;

import android.app.PendingIntent;
import android.content.Intent;
import android.net.VpnService;
import android.os.Build;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

public class ProxyTileService extends TileService {

    @Override
    public void onStartListening() {
        updateTile();
    }

    @SuppressWarnings("deprecation")
    @Override
    public void onClick() {
        if (ProxyVpnService.state != ProxyVpnService.STATE_OFF) {
            ProxyVpnService.stop(this);
            updateTile();
            return;
        }
        Intent prep = VpnService.prepare(this);
        if (prep == null) {
            ProxyVpnService.start(this);
            updateTile();
        } else {
            Intent open = new Intent(this, MainActivity.class)
                    .putExtra(MainActivity.EXTRA_AUTO_START, true)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            if (Build.VERSION.SDK_INT >= 34) {
                PendingIntent pi = PendingIntent.getActivity(
                        this, 0, open, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
                startActivityAndCollapse(pi);
            } else {
                startActivityAndCollapse(open);
            }
        }
    }

    private void updateTile() {
        Tile tile = getQsTile();
        if (tile == null) {
            return;
        }
        int s = ProxyVpnService.state;
        tile.setLabel("AutoProxy");
        if (s == ProxyVpnService.STATE_ON) {
            tile.setState(Tile.STATE_ACTIVE);
            tile.setSubtitle(ProxyVpnService.activeProxy);
        } else if (s == ProxyVpnService.STATE_CONNECTING) {
            tile.setState(Tile.STATE_ACTIVE);
            tile.setSubtitle("...");
        } else {
            tile.setState(Tile.STATE_INACTIVE);
            tile.setSubtitle("OFF");
        }
        tile.updateTile();
    }
}
