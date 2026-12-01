package a;

import android.app.Activity;
import android.os.Bundle;
import android.widget.CompoundButton;
import android.widget.FrameLayout;
import android.widget.Switch;
import rikka.shizuku.BinderContainer;

public class a extends Activity implements CompoundButton.OnCheckedChangeListener, Runnable {
    public static volatile a u;
    Switch s;

    protected void onCreate(Bundle d) {
        super.onCreate(d);
        s = new Switch(this);
        s.setScaleX(2f);
        s.setScaleY(2f);
        s.setOnCheckedChangeListener(this);
        setContentView(s, new FrameLayout.LayoutParams(-2, -2, 17));
    }

    protected void onResume() {
        super.onResume();
        u = this;
        run();
    }

    protected void onStop() {
        u = null;
        super.onStop();
    }

    public void onCheckedChanged(CompoundButton w, boolean on) {
        if (on != BinderContainer.isOn(this)) BinderContainer.go(this, on);
    }

    public void run() {
        s.setChecked(BinderContainer.isOn(this));
    }
}
