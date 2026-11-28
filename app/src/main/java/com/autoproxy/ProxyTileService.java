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
        super.onStartListening();
        syncTile();
    }

    @Override
    public void onClick() {
        super.onClick();
        if (ProxyState.state == ProxyState.STATE_OFF) {
            Intent prep = VpnService.prepare(this);
            if (prep != null) {
                Intent act = new Intent(this, MainActivity.class);
                act.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                act.putExtra(MainActivity.EXTRA_AUTO_START, true);
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    PendingIntent pi = PendingIntent.getActivity(
                            this, 1, act, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
                    startActivityAndCollapse(pi);
                } else {
                    startActivityAndCollapse(act);
                }
            } else {
                Intent svc = new Intent(this, AutoProxyVpnService.class);
                svc.setAction(AutoProxyVpnService.ACTION_START);
                startForegroundService(svc);
            }
        } else {
            Intent svc = new Intent(this, AutoProxyVpnService.class);
            svc.setAction(AutoProxyVpnService.ACTION_STOP);
            startService(svc);
        }
        syncTile();
    }

    private void syncTile() {
        Tile tile = getQsTile();
        if (tile == null) return;

        if (ProxyState.state == ProxyState.STATE_CONNECTED) {
            tile.setState(Tile.STATE_ACTIVE);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                tile.setSubtitle(ProxyState.activeProxy);
            }
        } else if (ProxyState.state == ProxyState.STATE_SEARCHING) {
            tile.setState(Tile.STATE_ACTIVE);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                tile.setSubtitle("Mencari...");
            }
        } else {
            tile.setState(Tile.STATE_INACTIVE);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                tile.setSubtitle("OFF");
            }
        }
        tile.updateTile();
    }
}
