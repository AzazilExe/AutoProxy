package com.autoproxy;

import android.app.Activity;
import android.content.Intent;
import android.net.VpnService;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.Switch;

public class A extends Activity {

    static final String E = "a";

    private Switch sw;
    private boolean u;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);

        FrameLayout r = new FrameLayout(this);
        sw = new Switch(this);
        sw.setScaleX(2f);
        sw.setScaleY(2f);
        sw.setLayoutParams(new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER));
        sw.setOnCheckedChangeListener((v, c) -> {
            if (u) return;
            if (c) req(); else stopSvc();
        });

        r.addView(sw);
        setContentView(r);
        sync();
        auto(getIntent());
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        setIntent(i);
        auto(i);
    }

    private void auto(Intent i) {
        if (i != null && i.getBooleanExtra(E, false)) {
            i.removeExtra(E);
            req();
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        V.ui = () -> runOnUiThread(this::sync);
        sync();
    }

    @Override
    protected void onStop() {
        V.ui = null;
        super.onStop();
    }

    private void req() {
        Intent p = VpnService.prepare(this);
        if (p != null) startActivityForResult(p, 1);
        else startSvc();
    }

    @Override
    protected void onActivityResult(int rc, int res, Intent d) {
        if (rc == 1) {
            if (res == RESULT_OK) startSvc();
            else sync();
        }
    }

    private void startSvc() {
        startForegroundService(new Intent(this, V.class).setAction(V.S));
    }

    private void stopSvc() {
        startService(new Intent(this, V.class).setAction(V.X));
    }

    private void sync() {
        u = true;
        sw.setChecked(V.on);
        u = false;
    }
}
