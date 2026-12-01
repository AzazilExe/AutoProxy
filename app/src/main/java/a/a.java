package a;

import android.app.Activity;
import android.os.Bundle;
import android.widget.CompoundButton;
import android.widget.FrameLayout;
import android.widget.Switch;
import rikka.shizuku.Shizuku;

public class a extends Activity implements CompoundButton.OnCheckedChangeListener, Runnable, Shizuku.OnRequestPermissionResultListener {
    static volatile a u;
    Switch s;

    protected void onCreate(Bundle d) {
        super.onCreate(d);
        s = new Switch(this);
        s.setScaleX(2f);
        s.setScaleY(2f);
        s.setOnCheckedChangeListener(this);
        setContentView(s, new FrameLayout.LayoutParams(-2, -2, 17));
        Shizuku.addRequestPermissionResultListener(this);
    }

    protected void onDestroy() {
        Shizuku.removeRequestPermissionResultListener(this);
        super.onDestroy();
    }

    protected void onResume() {
        super.onResume();
        u = this;
        run();
    }

    protected void onStop() {
        u = null;
        super.onStop();
    }

    public void onCheckedChanged(CompoundButton w, boolean on) {
        if (on == c.isOn(this)) return;
        if (on) c.start(this);
        else c.stop(this);
    }

    public void onRequestPermissionResult(int r, int g) {
        if (g == 0) c.start(this);
    }

    public void run() {
        s.setChecked(c.isOn(this));
    }
}
