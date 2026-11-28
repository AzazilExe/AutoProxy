package a;

import android.app.Activity;
import android.content.Intent;
import android.net.VpnService;
import android.os.Bundle;
import android.widget.CompoundButton;
import android.widget.FrameLayout;
import android.widget.Switch;

public class a extends Activity implements CompoundButton.OnCheckedChangeListener, Runnable {
    static volatile a u;
    static boolean q;
    Switch s;

    protected void onCreate(Bundle d) {
        super.onCreate(d);
        s = new Switch(this);
        s.setScaleX(2f);
        s.setScaleY(2f);
        s.setOnCheckedChangeListener(this);
        setContentView(s, new FrameLayout.LayoutParams(-2, -2, 17));
    }

    protected void onResume() {
        super.onResume();
        u = this;
        run();
        if (q) {
            q = false;
            if (b.v == null) g();
        }
    }

    protected void onStop() {
        u = null;
        super.onStop();
    }

    public void onCheckedChanged(CompoundButton w, boolean on) {
        b k = b.v;
        if (on == (k != null)) return;
        if (on) g();
        else k.x();
    }

    void g() {
        Intent p = VpnService.prepare(this);
        if (p != null) startActivityForResult(p, 0);
        else startForegroundService(new Intent(this, b.class));
    }

    protected void onActivityResult(int c, int r, Intent d) {
        if (r == -1) startForegroundService(new Intent(this, b.class));
        else run();
    }

    public void run() {
        s.setChecked(b.v != null);
    }
}
