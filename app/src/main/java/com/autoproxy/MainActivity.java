package com.autoproxy;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.VpnService;
import android.os.Build;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.Switch;

public class MainActivity extends Activity {

    public static final String EXTRA_AUTO_START = "auto_start";
    private static final int REQ_VPN = 100;

    private Switch toggleSwitch;
    private Spinner regionSpinner;
    private Spinner subregionSpinner;
    private boolean updatingUi;
    private boolean initializingSpinners = true;

    private final BroadcastReceiver stateReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            syncUi();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        int pad = (int) TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, 24, getResources().getDisplayMetrics());
        int gap = (int) TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, 16, getResources().getDisplayMetrics());

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setPadding(pad, pad, pad, pad);

        toggleSwitch = new Switch(this);
        toggleSwitch.setOnCheckedChangeListener((btn, isChecked) -> {
            if (updatingUi) return;
            if (isChecked) {
                requestStartVpn();
            } else {
                stopVpn();
            }
        });

        regionSpinner = new Spinner(this);
        LinearLayout.LayoutParams spLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        spLp.topMargin = pad;
        regionSpinner.setLayoutParams(spLp);

        ArrayAdapter<String> regionAdapter = new ArrayAdapter<>(
                this, android.R.layout.simple_spinner_item, ProxyRegions.REGIONS);
        regionAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        regionSpinner.setAdapter(regionAdapter);

        subregionSpinner = new Spinner(this);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = gap;
        subregionSpinner.setLayoutParams(subLp);

        int savedRegion = ProxyRegions.getRegionIndex(this);
        int savedSubregion = ProxyRegions.getSubregionIndex(this, savedRegion);

        regionSpinner.setSelection(savedRegion, false);
        updateSubregionSpinner(savedRegion, savedSubregion);

        regionSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int pos, long id) {
                if (initializingSpinners) return;
                ProxyRegions.saveSelection(MainActivity.this, pos, 0);
                updateSubregionSpinner(pos, 0);
                restartIfActive();
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });

        subregionSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int pos, long id) {
                if (initializingSpinners) return;
                int regionPos = regionSpinner.getSelectedItemPosition();
                ProxyRegions.saveSelection(MainActivity.this, regionPos, pos);
                restartIfActive();
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });

        root.addView(toggleSwitch);
        root.addView(regionSpinner);
        root.addView(subregionSpinner);
        setContentView(root);

        root.post(() -> initializingSpinners = false);

        syncUi();
        handleAutoStart(getIntent());
    }

    private void updateSubregionSpinner(int regionIdx, int selectSubIdx) {
        String[] subs = ProxyRegions.getSubregions(regionIdx);
        if (subs.length == 0) {
            subregionSpinner.setVisibility(View.GONE);
        } else {
            ArrayAdapter<String> subAdapter = new ArrayAdapter<>(
                    this, android.R.layout.simple_spinner_item, subs);
            subAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
            boolean prevInit = initializingSpinners;
            initializingSpinners = true;
            subregionSpinner.setAdapter(subAdapter);
            int safeIdx = (selectSubIdx >= 0 && selectSubIdx < subs.length) ? selectSubIdx : 0;
            subregionSpinner.setSelection(safeIdx, false);
            subregionSpinner.setVisibility(View.VISIBLE);
            subregionSpinner.post(() -> initializingSpinners = prevInit);
        }
    }

    private void restartIfActive() {
        if (ProxyState.state != ProxyState.STATE_OFF) {
            Intent i = new Intent(this, AutoProxyVpnService.class);
            i.setAction(AutoProxyVpnService.ACTION_RESTART);
            startForegroundService(i);
        }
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
