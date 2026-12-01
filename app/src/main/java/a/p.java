package a;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import rikka.shizuku.BinderContainer;

public class p extends ContentProvider {
    public boolean onCreate() {
        BinderContainer.app = getContext();
        return true;
    }

    public Bundle call(String m, String a, Bundle e) {
        if ("sendBinder".equals(m) && e != null) {
            e.setClassLoader(BinderContainer.class.getClassLoader());
            BinderContainer k = e.getParcelable("moe.shizuku.privileged.api.intent.extra.BINDER");
            if (k != null && k.b != null) BinderContainer.bind(getContext(), k.b);
        }
        return new Bundle();
    }

    public Cursor query(Uri u, String[] p, String s, String[] a, String o) { return null; }
    public String getType(Uri u) { return null; }
    public Uri insert(Uri u, ContentValues v) { return null; }
    public int delete(Uri u, String s, String[] a) { return 0; }
    public int update(Uri u, ContentValues v, String s, String[] a) { return 0; }
}
