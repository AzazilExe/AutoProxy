package a.a;

import android.app.Activity;
import android.content.Intent;
import android.net.VpnService;
import android.os.Bundle;
import android.widget.CompoundButton;
import android.widget.FrameLayout;
import android.widget.Switch;

public final class A extends Activity implements CompoundButton.OnCheckedChangeListener, Runnable {
    private Switch sw;
    private boolean auto;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        sw = new Switch(this);
        setContentView(sw, new FrameLayout.LayoutParams(-2, -2, 17));
        auto = getIntent().getBooleanExtra("a", false);
        if (auto) {
            if (S.st == 0) go();
            else finish();
        }
    }

    private void go() {
        Intent p = VpnService.prepare(this);
        if (p != null) {
            startActivityForResult(p, 1);
        } else {
            startForegroundService(new Intent(this, S.class));
            if (auto) finish();
        }
    }

    @Override
    public void onCheckedChanged(CompoundButton b, boolean on) {
        if (on) {
            auto = false;
            go();
        } else {
            stopService(new Intent(this, S.class));
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent d) {
        if (req == 1 && res == -1) {
            startForegroundService(new Intent(this, S.class));
        } else {
            run();
        }
        if (auto) finish();
    }

    @Override
    protected void onResume() {
        super.onResume();
        S.ui = this;
        run();
    }

    @Override
    protected void onPause() {
        S.ui = null;
        super.onPause();
    }

    @Override
    public void run() {
        sw.setOnCheckedChangeListener(null);
        sw.setChecked(S.st != 0);
        sw.setOnCheckedChangeListener(this);
    }
}
