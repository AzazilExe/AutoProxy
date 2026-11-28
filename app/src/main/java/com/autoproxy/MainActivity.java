package com.autoproxy;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.VpnService;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.Switch;

public class MainActivity extends Activity {
    private Switch toggle;
    private boolean updatingUi = false;

    private final BroadcastReceiver stateReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            syncUi();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout root = new LinearLayout(this);
        root.setGravity(Gravity.CENTER);

        toggle = new Switch(this);
        toggle.setScaleX(1.5f);
        toggle.setScaleY(1.5f);
        toggle.setOnCheckedChangeListener((btn, isChecked) -> {
            if (updatingUi) return;
            if (isChecked) {
                requestAndStart();
            } else {
                startService(new Intent(this, ProxyVpnService.class).setAction(ProxyVpnService.ACTION_STOP));
            }
        });

        root.addView(toggle);
        setContentView(root);

        if (getIntent().getBooleanExtra("AUTO_START", false)) {
            requestAndStart();
        }
    }

    private void requestAndStart() {
        Intent prep = VpnService.prepare(this);
        if (prep != null) {
            startActivityForResult(prep, 100);
        } else {
            startForegroundService(new Intent(this, ProxyVpnService.class).setAction(ProxyVpnService.ACTION_START));
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        if (req == 100 && res == RESULT_OK) {
            startForegroundService(new Intent(this, ProxyVpnService.class).setAction(ProxyVpnService.ACTION_START));
        } else {
            syncUi();
        }
    }

    private void syncUi() {
        updatingUi = true;
        toggle.setChecked(ProxyVpnService.isRunning || ProxyVpnService.isConnecting);
        updatingUi = false;
    }

    @Override
    protected void onResume() {
        super.onResume();
        syncUi();
        IntentFilter f = new IntentFilter(ProxyVpnService.ACTION_STATE);
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(stateReceiver, f, RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(stateReceiver, f);
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        unregisterReceiver(stateReceiver);
    }
}
