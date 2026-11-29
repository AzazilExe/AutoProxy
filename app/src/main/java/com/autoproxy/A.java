package com.autoproxy;

import android.app.Activity;
import android.content.Intent;
import android.net.VpnService;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;

public class A extends Activity implements View.OnClickListener {
    private Button b;

    protected void onCreate(Bundle s) {
        super.onCreate(s);
        b = new Button(this);
        b.setText(V.s ? "ON" : "OFF");
        b.setOnClickListener(this);
        setContentView(b);
    }

    public void onClick(View v) {
        if (V.s) {
            stopService(new Intent(this, V.class));
            b.setText("OFF");
        } else {
            Intent i = VpnService.prepare(this);
            if (i != null) {
                startActivityForResult(i, 1);
            } else {
                startService(new Intent(this, V.class));
                b.setText("ON");
            }
        }
    }

    protected void onActivityResult(int q, int r, Intent d) {
        if (r < 0) onClick(null);
    }
}
