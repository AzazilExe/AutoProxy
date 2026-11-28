package com.autoproxy;

import android.app.Activity;
import android.content.Intent;
import android.net.VpnService;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.Switch;

public class MainActivity extends Activity {
    static final String EXTRA_AUTO = "a";
    private Switch sw;
    private boolean lock;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        FrameLayout root = new FrameLayout(this);
        sw = new Switch(this);
        sw.setOnCheckedChangeListener((v, on) -> {
            if (lock) return;
            if (on) startReq();
            else ProxyVpn.cmd(this, false);
        });
        root.addView(sw, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        root.addOnLayoutChangeListener((v, l, t, r, bt, ol, ot, or, ob) -> {
            int w = sw.getWidth(), h = sw.getHeight();
            if (w > 0 && h > 0) {
                float s = Math.min((r - l) * 0.5f / w, (bt - t) * 0.5f / h);
                sw.setScaleX(s);
                sw.setScaleY(s);
            }
        });
        setContentView(root);
        sync();
        checkAuto(getIntent());
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        setIntent(i);
        checkAuto(i);
    }

    @Override
    protected void onStart() {
        super.onStart();
        ProxyVpn.onChange = () -> runOnUiThread(this::sync);
        sync();
    }

    @Override
    protected void onStop() {
        ProxyVpn.onChange = null;
        super.onStop();
    }

    private void checkAuto(Intent i) {
        if (i != null && i.getBooleanExtra(EXTRA_AUTO, false)) {
            i.removeExtra(EXTRA_AUTO);
            startReq();
        }
    }

    private void startReq() {
        Intent p = VpnService.prepare(this);
        if (p != null) startActivityForResult(p, 1);
        else ProxyVpn.cmd(this, true);
    }

    @Override
    protected void onActivityResult(int req, int res, Intent d) {
        if (req == 1 && res == RESULT_OK) ProxyVpn.cmd(this, true);
        else sync();
    }

    private void sync() {
        lock = true;
        sw.setChecked(ProxyVpn.state != 0);
        lock = false;
    }
}
