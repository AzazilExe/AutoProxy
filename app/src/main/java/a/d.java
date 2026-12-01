package a;

import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;
import rikka.shizuku.BinderContainer;

public class d extends TileService {
    public static volatile d t;

    public void onStartListening() {
        t = this;
        s();
    }

    public void onStopListening() {
        t = null;
    }

    public void onClick() {
        BinderContainer.go(this, !BinderContainer.isOn(this));
    }

    public void s() {
        try {
            Tile q = getQsTile();
            q.setState(BinderContainer.isOn(this) ? 2 : 1);
            q.updateTile();
        } catch (Throwable ignored) {}
    }
}
