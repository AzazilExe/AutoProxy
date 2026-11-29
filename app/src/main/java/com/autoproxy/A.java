package com.autoproxy;

import android.app.Activity;
import android.content.Intent;
import android.net.VpnService;
import android.os.Bundle;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.Switch;

public class A extends Activity implements View.OnClickListener {
    protected void onCreate(Bundle s) {
        super.onCreate(s);
        Switch b = new Switch(this);
        b.setChecked(V.s);
        b.setOnClickListener(this);
        setContentView(b, new FrameLayout.LayoutParams(-2, -2, 17));
    }

    public void onClick(View v) {
        if (V.s) {
            stopService(new Intent(this, V.class));
        } else {
            Intent i = VpnService.prepare(this);
            if (i != null) startActivityForResult(i, 1);
            else startService(new Intent(this, V.class));
        }
    }

    protected void onActivityResult(int q, int r, Intent d) {
        if (r < 0) onClick(null);
    }
}
