package a;

import android.app.Activity;
import android.content.Intent;
import android.net.VpnService;
import android.os.Bundle;

public class a extends Activity {
    protected void onCreate(Bundle s) {
        super.onCreate(s);
        if (b.v != null) {
            b.v.x();
        } else {
            Intent p = VpnService.prepare(this);
            if (p != null) {
                startActivityForResult(p, 0);
                return;
            }
            startForegroundService(new Intent(this, b.class));
        }
        finish();
    }

    protected void onActivityResult(int q, int r, Intent d) {
        if (r == -1) startForegroundService(new Intent(this, b.class));
        finish();
    }
}
