package a;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.net.VpnService;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.Switch;
import java.util.List;

public class a extends Activity implements CompoundButton.OnCheckedChangeListener,
        View.OnClickListener, DialogInterface.OnMultiChoiceClickListener,
        DialogInterface.OnClickListener, Runnable {
    static volatile a u;
    static boolean q;
    Switch s;
    Button t;
    String[] p;
    boolean[] k;

    protected void onCreate(Bundle d) {
        super.onCreate(d);
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(1);
        l.setGravity(17);
        s = new Switch(this);
        s.setScaleX(2f);
        s.setScaleY(2f);
        s.setOnCheckedChangeListener(this);
        l.addView(s, new LinearLayout.LayoutParams(-2, -2));
        t = new Button(this);
        t.setOnClickListener(this);
        LinearLayout.LayoutParams m = new LinearLayout.LayoutParams(-2, -2);
        m.topMargin = (int) (48 * getResources().getDisplayMetrics().density);
        l.addView(t, m);
        setContentView(l);
    }

    protected void onResume() {
        super.onResume();
        u = this;
        run();
        if (q) {
            q = false;
            if (b.v == null) g();
        }
    }

    protected void onStop() {
        u = null;
        super.onStop();
    }

    public void onCheckedChanged(CompoundButton w, boolean on) {
        b v = b.v;
        if (on == (v != null)) return;
        if (on) g();
        else v.x();
    }

    public void onClick(View v) {
        PackageManager pm = getPackageManager();
        String self = getPackageName(), sel = ":" + getSharedPreferences("p", 0).getString("s", "");
        List<ApplicationInfo> all = pm.getInstalledApplications(0);
        int n = all.size(), c = 0;
        String[] pkgs = new String[n], names = new String[n];
        boolean[] chk = new boolean[n];
        for (int i = 0; i < n; i++) {
            ApplicationInfo ai = all.get(i);
            String pkg = ai.packageName;
            if (pkg.equals(self)) continue;
            boolean on = sel.contains(":" + pkg + ":");
            if (!on && (ai.flags & 1) != 0 && pm.getLaunchIntentForPackage(pkg) == null) continue;
            pkgs[c] = pkg;
            names[c] = String.valueOf(ai.loadLabel(pm));
            chk[c] = on;
            c++;
        }
        for (int i = 1; i < c; i++) {
            String tp = pkgs[i], tn = names[i];
            boolean tk = chk[i];
            int j = i - 1;
            while (j >= 0 && (chk[j] != tk ? tk : names[j].compareToIgnoreCase(tn) > 0)) {
                pkgs[j + 1] = pkgs[j];
                names[j + 1] = names[j];
                chk[j + 1] = chk[j];
                j--;
            }
            pkgs[j + 1] = tp;
            names[j + 1] = tn;
            chk[j + 1] = tk;
        }
        p = new String[c];
        k = new boolean[c];
        String[] lbl = new String[c];
        System.arraycopy(pkgs, 0, p, 0, c);
        System.arraycopy(names, 0, lbl, 0, c);
        System.arraycopy(chk, 0, k, 0, c);
        new AlertDialog.Builder(this)
                .setTitle("Apps")
                .setMultiChoiceItems(lbl, k, this)
                .setPositiveButton("OK", this)
                .setNeutralButton("All", this)
                .setNegativeButton("Cancel", null)
                .show();
    }

    public void onClick(DialogInterface d, int w, boolean c) {
        if (k != null) k[w] = c;
    }

    public void onClick(DialogInterface d, int w) {
        StringBuilder sb = new StringBuilder();
        if (w == -1 && p != null) {
            for (int i = 0; i < p.length; i++) {
                if (k[i]) sb.append(p[i]).append(':');
            }
        }
        getSharedPreferences("p", 0).edit().putString("s", sb.toString()).apply();
        run();
        if (b.v != null) new c(4, null, null, 0);
    }

    void g() {
        Intent i = VpnService.prepare(this);
        if (i != null) startActivityForResult(i, 0);
        else startForegroundService(new Intent(this, b.class));
    }

    protected void onActivityResult(int c, int r, Intent d) {
        if (r == -1) startForegroundService(new Intent(this, b.class));
        else run();
    }

    public void run() {
        s.setChecked(b.v != null);
        String a = getSharedPreferences("p", 0).getString("s", "");
        int n = 0;
        for (int i = 0; i < a.length(); i++) if (a.charAt(i) == ':') n++;
        t.setText(n == 0 ? "Apps: All" : "Apps: " + n);
    }
}
