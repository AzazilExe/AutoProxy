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
        if (c.isOn(this)) c.stop(this);
        else c.start(this);
        s();
    }

    void s() {
        try {
            Tile q = getQsTile();
            q.setState(c.isOn(this) ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
            q.updateTile();
        } catch (Throwable ignored) {}
    }
}
