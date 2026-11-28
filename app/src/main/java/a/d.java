package a;

import android.app.PendingIntent;
import android.content.Intent;
import android.net.VpnService;
import android.os.Build;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

public class d extends TileService {
    static volatile d t;

    public void onStartListening() {
        t = this;
        s();
    }

    public void onStopListening() {
        t = null;
    }

    public void onClick() {
        b k = b.v;
        if (k != null) {
            k.x();
        } else if (VpnService.prepare(this) != null) {
            a.q = true;
            Intent i = new Intent(this, a.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            if (Build.VERSION.SDK_INT >= 34) {
                startActivityAndCollapse(PendingIntent.getActivity(
                        this, 0, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
            } else {
                startActivityAndCollapse(i);
            }
        } else {
            startForegroundService(new Intent(this, b.class));
        }
        s();
    }

    void s() {
        try {
            Tile q = getQsTile();
            q.setState(b.v != null ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
            q.updateTile();
        } catch (Throwable ignored) {}
    }
}
