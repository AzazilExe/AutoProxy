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
import android.widget.FrameLayout;
import android.widget.Switch;

public class MainActivity extends Activity {

    public static final String EXTRA_AUTO_START = "auto_start";
    private static final int REQ_VPN = 100;

    private Switch toggleSwitch;
    private boolean updatingUi;

    private final BroadcastReceiver stateReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            syncUi();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        FrameLayout root = new FrameLayout(this);

        toggleSwitch = new Switch(this);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER);
        toggleSwitch.setLayoutParams(lp);
        toggleSwitch.setOnCheckedChangeListener((btn, isChecked) -> {
            if (updatingUi) return;
            if (isChecked) {
                requestStartVpn();
            } else {
                stopVpn();
            }
        });

        root.addView(toggleSwitch);
        setContentView(root);

        syncUi();
        handleAutoStart(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleAutoStart(intent);
    }

    private void handleAutoStart(Intent intent) {
        if (intent != null && intent.getBooleanExtra(EXTRA_AUTO_START, false)) {
            intent.removeExtra(EXTRA_AUTO_START);
            requestStartVpn();
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        IntentFilter filter = new IntentFilter(ProxyState.ACTION_STATE_CHANGED);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(stateReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(stateReceiver, filter);
        }
        syncUi();
    }

    @Override
    protected void onStop() {
        super.onStop();
        unregisterReceiver(stateReceiver);
    }

    private void requestStartVpn() {
        Intent prep = VpnService.prepare(this);
        if (prep != null) {
            startActivityForResult(prep, REQ_VPN);
        } else {
            startVpnService();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_VPN) {
            if (resultCode == RESULT_OK) {
                startVpnService();
            } else {
                syncUi();
            }
        }
    }

    private void startVpnService() {
        Intent i = new Intent(this, AutoProxyVpnService.class);
        i.setAction(AutoProxyVpnService.ACTION_START);
        startForegroundService(i);
    }

    private void stopVpn() {
        Intent i = new Intent(this, AutoProxyVpnService.class);
        i.setAction(AutoProxyVpnService.ACTION_STOP);
        startService(i);
    }

    private void syncUi() {
        updatingUi = true;
        toggleSwitch.setChecked(ProxyState.state != ProxyState.STATE_OFF);
        updatingUi = false;
    }
}
