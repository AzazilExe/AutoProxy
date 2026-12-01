package a;

import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

public class b extends TileService {
    public void onStartListening() {
        u();
    }

    public void onClick() {
        a.t(!a.isOn(this));
        u();
    }

    void u() {
        Tile q = getQsTile();
        if (q != null) {
            q.setState(a.isOn(this) ? 2 : 1);
            q.updateTile();
        }
    }
}
