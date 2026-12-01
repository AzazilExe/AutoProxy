package a;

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
        c.go(this, !c.isOn(this));
    }

    void s() {
        try {
            Tile q = getQsTile();
            q.setState(c.isOn(this) ? 2 : 1);
            q.updateTile();
        } catch (Throwable ignored) {}
    }
}
