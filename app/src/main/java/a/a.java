package a;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import android.net.VpnService;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.Switch;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class a extends Activity implements CompoundButton.OnCheckedChangeListener, Runnable {
    static volatile a u;
    static boolean q;
    Switch s;
    Button bBtn;
    TextView info;
    boolean loading;

    static class e {
        final ApplicationInfo i;
        final String n;
        final String p;
        final boolean y;
        Drawable d;

        e(ApplicationInfo i, String n, String p, boolean y) {
            this.i = i;
            this.n = n;
            this.p = p;
            this.y = y;
        }
    }

    protected void onCreate(Bundle d) {
        super.onCreate(d);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setFitsSystemWindows(true);
        int pad = dp(24);
        root.setPadding(pad, pad, pad, pad);

        s = new Switch(this);
        s.setScaleX(2f);
        s.setScaleY(2f);
        s.setOnCheckedChangeListener(this);
        root.addView(s, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        bBtn = new Button(this);
        bBtn.setOnClickListener(v -> o());
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        bp.topMargin = dp(44);
        root.addView(bBtn, bp);

        info = new TextView(this);
        info.setTextSize(13f);
        info.setAlpha(0.7f);
        info.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        ip.topMargin = dp(10);
        root.addView(info, ip);

        l();
        setContentView(root);
    }

    protected void onResume() {
        super.onResume();
        u = this;
        run();
        l();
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
        b k = b.v;
        if (on == (k != null)) return;
        if (on) g();
        else k.x();
    }

    void g() {
        Intent p = VpnService.prepare(this);
        if (p != null) startActivityForResult(p, 0);
        else startForegroundService(new Intent(this, b.class));
    }

    protected void onActivityResult(int c, int r, Intent d) {
        if (r == -1) startForegroundService(new Intent(this, b.class));
        else run();
    }

    public void run() {
        s.setChecked(b.v != null);
    }

    void l() {
        int c = b.p(this).size();
        if (c == 0) {
            bBtn.setText("Pilih Aplikasi (Semua)");
            info.setText("Semua aplikasi memakai proxy");
        } else {
            bBtn.setText("Pilih Aplikasi (" + c + " dipilih)");
            info.setText("Hanya aplikasi terpilih yang memakai proxy");
        }
    }

    void o() {
        if (loading) return;
        loading = true;
        bBtn.setEnabled(false);
        new Thread(() -> {
            PackageManager pm = getPackageManager();
            String self = getPackageName();
            Set<String> cur = b.p(this);
            List<ApplicationInfo> installed = pm.getInstalledApplications(0);
            List<e> all = new ArrayList<>();
            for (ApplicationInfo ai : installed) {
                if (ai.packageName.equals(self)) continue;
                boolean sys = (ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0
                        && pm.getLaunchIntentForPackage(ai.packageName) == null;
                CharSequence cs = ai.loadLabel(pm);
                String name = cs != null && cs.length() > 0 ? cs.toString() : ai.packageName;
                all.add(new e(ai, name, ai.packageName, sys));
            }
            Collections.sort(all, (x, y) -> {
                boolean sx = cur.contains(x.p);
                boolean sy = cur.contains(y.p);
                if (sx != sy) return sx ? -1 : 1;
                return x.n.compareToIgnoreCase(y.n);
            });
            runOnUiThread(() -> {
                loading = false;
                bBtn.setEnabled(true);
                if (!isFinishing() && !isDestroyed()) {
                    m(all, cur, pm);
                }
            });
        }).start();
    }

    void m(List<e> all, Set<String> cur, PackageManager pm) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(8), dp(16), 0);

        EditText search = new EditText(this);
        search.setHint("Cari aplikasi...");
        search.setSingleLine(true);
        box.addView(search, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        CheckBox showSys = new CheckBox(this);
        showSys.setText("Tampilkan aplikasi sistem");
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        sp.topMargin = dp(4);
        sp.bottomMargin = dp(4);
        box.addView(showSys, sp);

        List<e> visible = new ArrayList<>();
        BaseAdapter adapter = new BaseAdapter() {
            public int getCount() { return visible.size(); }
            public Object getItem(int pos) { return visible.get(pos); }
            public long getItemId(int pos) { return pos; }

            public View getView(int pos, View cv, ViewGroup parent) {
                LinearLayout row;
                ImageView iv;
                TextView tvName;
                TextView tvPkg;
                CheckBox cb;
                if (cv == null) {
                    row = new LinearLayout(a.this);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    row.setGravity(Gravity.CENTER_VERTICAL);
                    row.setPadding(dp(4), dp(8), dp(4), dp(8));

                    iv = new ImageView(a.this);
                    LinearLayout.LayoutParams ivp = new LinearLayout.LayoutParams(dp(36), dp(36));
                    ivp.rightMargin = dp(12);
                    row.addView(iv, ivp);

                    LinearLayout col = new LinearLayout(a.this);
                    col.setOrientation(LinearLayout.VERTICAL);
                    LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(
                            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                    cp.rightMargin = dp(8);

                    tvName = new TextView(a.this);
                    tvName.setTextSize(15f);
                    tvName.setSingleLine(true);
                    tvName.setEllipsize(TextUtils.TruncateAt.END);
                    col.addView(tvName);

                    tvPkg = new TextView(a.this);
                    tvPkg.setTextSize(11f);
                    tvPkg.setAlpha(0.65f);
                    tvPkg.setSingleLine(true);
                    tvPkg.setEllipsize(TextUtils.TruncateAt.END);
                    col.addView(tvPkg);

                    row.addView(col, cp);

                    cb = new CheckBox(a.this);
                    cb.setClickable(false);
                    cb.setFocusable(false);
                    row.addView(cb);

                    row.setTag(new Object[]{iv, tvName, tvPkg, cb});
                } else {
                    row = (LinearLayout) cv;
                    Object[] tag = (Object[]) row.getTag();
                    iv = (ImageView) tag[0];
                    tvName = (TextView) tag[1];
                    tvPkg = (TextView) tag[2];
                    cb = (CheckBox) tag[3];
                }
                e item = visible.get(pos);
                if (item.d == null) {
                    try { item.d = item.i.loadIcon(pm); } catch (Throwable ignored) {}
                }
                iv.setImageDrawable(item.d);
                tvName.setText(item.n);
                tvPkg.setText(item.p);
                cb.setChecked(cur.contains(item.p));
                return row;
            }
        };

        Runnable filter = () -> {
            String qStr = search.getText().toString().trim().toLowerCase(Locale.ROOT);
            boolean incSys = showSys.isChecked();
            visible.clear();
            for (e item : all) {
                if (item.y && !incSys && !cur.contains(item.p)) continue;
                if (qStr.isEmpty()
                        || item.n.toLowerCase(Locale.ROOT).contains(qStr)
                        || item.p.toLowerCase(Locale.ROOT).contains(qStr)) {
                    visible.add(item);
                }
            }
            adapter.notifyDataSetChanged();
        };

        ListView list = new ListView(this);
        list.setAdapter(adapter);
        box.addView(list, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(380)));

        AlertDialog dlg = new AlertDialog.Builder(this)
                .setTitle(t(cur))
                .setView(box)
                .setPositiveButton("Simpan", (di, w) -> {
                    b.p(this, cur);
                    l();
                    b k = b.v;
                    if (k != null) k.a();
                })
                .setNeutralButton("Reset (Semua)", (di, w) -> {
                    b.p(this, new HashSet<>());
                    l();
                    b k = b.v;
                    if (k != null) k.a();
                })
                .setNegativeButton("Batal", null)
                .create();

        list.setOnItemClickListener((parent, view, pos, id) -> {
            e item = visible.get(pos);
            if (!cur.remove(item.p)) cur.add(item.p);
            adapter.notifyDataSetChanged();
            dlg.setTitle(t(cur));
        });

        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int st, int c, int a) {}
            public void onTextChanged(CharSequence s, int st, int b, int c) { filter.run(); }
            public void afterTextChanged(Editable s) {}
        });

        showSys.setOnCheckedChangeListener((btn, checked) -> filter.run());

        filter.run();
        dlg.show();
    }

    String t(Set<String> cur) {
        return cur.isEmpty() ? "Pilih Aplikasi (Semua)" : "Pilih Aplikasi (" + cur.size() + ")";
    }

    int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
