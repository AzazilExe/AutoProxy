package com.autoproxy;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.VpnService;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;

public class MainActivity extends Activity {
    static final String EXTRA_AUTO = "a";
    private Button btn;
    private GradientDrawable bg;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        float d = getResources().getDisplayMetrics().density;
        int pad = (int) (16 * d);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setWeightSum(4f);
        root.setPadding(pad, 0, pad, 0);

        bg = new GradientDrawable();
        bg.setCornerRadius(28 * d);

        btn = new Button(this);
        btn.setAllCaps(false);
        btn.setGravity(Gravity.CENTER);
        btn.setTextColor(Color.WHITE);
        btn.setTypeface(Typeface.DEFAULT_BOLD);
        btn.setTextSize(36f);
        btn.setBackground(bg);
        btn.setOnClickListener(v -> {
            if (ProxyVpn.state == 0) startReq();
            else ProxyVpn.cmd(this, false);
        });

        root.addView(new View(this), new LinearLayout.LayoutParams(-1, 0, 1f));
        root.addView(btn, new LinearLayout.LayoutParams(-1, 0, 2f));
        root.addView(new View(this), new LinearLayout.LayoutParams(-1, 0, 1f));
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
        int s = ProxyVpn.state;
        bg.setColor(s == 2 ? 0xFF16A34A : s == 1 ? 0xFFD97706 : 0xFF27272A);
        btn.setText(s == 2 ? "ON\n" + ProxyVpn.active : s == 1 ? "..." : "OFF");
    }
}
