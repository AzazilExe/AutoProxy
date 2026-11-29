package com.autoproxy.app;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.VpnService;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.Button;
import android.widget.FrameLayout;

public class MainActivity extends Activity {

    static final String EXTRA_AUTO_START = "auto";
    private static final int REQ_VPN = 1;

    private Button toggleBtn;
    private boolean finishAfterStart;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.parseColor("#0F172A"));

        int size = (int) TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, 180, getResources().getDisplayMetrics());

        toggleBtn = new Button(this);
        toggleBtn.setTextColor(Color.WHITE);
        toggleBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 28);
        toggleBtn.setAllCaps(true);
        toggleBtn.setOnClickListener(v -> onToggleClick());

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(size, size, Gravity.CENTER);
        root.addView(toggleBtn, lp);
        setContentView(root);

        handleAutoStart(getIntent());
        updateButton();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        handleAutoStart(intent);
    }

    private void handleAutoStart(Intent intent) {
        if (intent != null && intent.getBooleanExtra(EXTRA_AUTO_START, false)) {
            finishAfterStart = true;
            if (ProxyVpnService.state == ProxyVpnService.STATE_OFF) {
                requestAndStart();
            } else {
                finish();
            }
        }
    }

    private void onToggleClick() {
        if (ProxyVpnService.state != ProxyVpnService.STATE_OFF) {
            ProxyVpnService.stop(this);
        } else {
            finishAfterStart = false;
            requestAndStart();
        }
    }

    private void requestAndStart() {
        Intent prep = VpnService.prepare(this);
        if (prep != null) {
            startActivityForResult(prep, REQ_VPN);
        } else {
            ProxyVpnService.start(this);
            if (finishAfterStart) {
                finish();
            }
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode == REQ_VPN && resultCode == RESULT_OK) {
            ProxyVpnService.start(this);
        }
        if (finishAfterStart) {
            finish();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        ProxyVpnService.uiListener = this::updateButton;
        updateButton();
    }

    @Override
    protected void onPause() {
        ProxyVpnService.uiListener = null;
        super.onPause();
    }

    private void updateButton() {
        int s = ProxyVpnService.state;
        int color;
        String label;
        if (s == ProxyVpnService.STATE_ON) {
            color = Color.parseColor("#10B981");
            label = "ON";
        } else if (s == ProxyVpnService.STATE_CONNECTING) {
            color = Color.parseColor("#F59E0B");
            label = "...";
        } else {
            color = Color.parseColor("#334155");
            label = "OFF";
        }
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(color);
        toggleBtn.setBackground(bg);
        toggleBtn.setText(label);
    }
}
