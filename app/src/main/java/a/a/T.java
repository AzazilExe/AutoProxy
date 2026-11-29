package a.a;

import android.content.Intent;
import android.net.VpnService;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

public final class T extends TileService {
    @Override
    public void onStartListening() {
        Tile t = getQsTile();
        if (t == null) return;
        int s = S.st;
        t.setState(s == 0 ? 1 : 2);
        t.setSubtitle(s == 2 ? S.px : s == 1 ? "..." : "OFF");
        t.updateTile();
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onClick() {
        if (S.st != 0) {
            stopService(new Intent(this, S.class));
        } else if (VpnService.prepare(this) == null) {
            startForegroundService(new Intent(this, S.class));
        } else {
            startActivityAndCollapse(new Intent(this, A.class)
                    .putExtra("a", true)
                    .addFlags(0x10000000));
        }
    }
}
