package com.autoproxy;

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

    @Override
    public void onClick() {
        if (ProxyVpnService.isRunning || ProxyVpnService.isConnecting) {
            Intent stop = new Intent(this, ProxyVpnService.class).setAction(ProxyVpnService.ACTION_STOP);
            startService(stop);
        } else {
            Intent prep = VpnService.prepare(this);
            if (prep != null) {
                Intent act = new Intent(this, MainActivity.class)
                    .putExtra("AUTO_START", true)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivityAndCollapse(act);
            } else {
                Intent start = new Intent(this, ProxyVpnService.class).setAction(ProxyVpnService.ACTION_START);
                startForegroundService(start);
            }
        }
        updateTile();
    }

    private void updateTile() {
        Tile tile = getQsTile();
        if (tile == null) return;
        if (ProxyVpnService.isRunning) {
            tile.setState(Tile.STATE_ACTIVE);
            if (Build.VERSION.SDK_INT >= 29) tile.setSubtitle(ProxyVpnService.currentProxy);
        } else if (ProxyVpnService.isConnecting) {
            tile.setState(Tile.STATE_ACTIVE);
            if (Build.VERSION.SDK_INT >= 29) tile.setSubtitle("Mencari...");
        } else {
            tile.setState(Tile.STATE_INACTIVE);
            if (Build.VERSION.SDK_INT >= 29) tile.setSubtitle("Off");
        }
        tile.updateTile();
    }
}
