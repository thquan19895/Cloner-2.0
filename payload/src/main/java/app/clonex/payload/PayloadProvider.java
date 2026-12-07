package app.clonex.payload;

import android.app.Application;
import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.util.Log;

import org.json.JSONObject;

/**
 * Điểm vào của payload. ContentProvider được hệ thống khởi tạo (initOrder cao nhất)
 * trước Application.onCreate, nên mọi hook được cài trước khi app gốc chạy.
 */
public final class PayloadProvider extends ContentProvider {
    @Override
    public boolean onCreate() {
        try {
            Context c = getContext();
            if (c == null) return true;
            Context ac = c.getApplicationContext();
            if (!(ac instanceof Application)) return true;
            JSONObject cfg = Config.load(c);
            if (cfg != null) Hooks.install((Application) ac, cfg);
        } catch (Throwable t) {
            Log.e(Hooks.TAG, "payload init failed", t);
        }
        return true;
    }

    @Override public Cursor query(Uri u, String[] p, String s, String[] a, String o) { return null; }
    @Override public String getType(Uri u) { return null; }
    @Override public Uri insert(Uri u, ContentValues v) { return null; }
    @Override public int delete(Uri u, String s, String[] a) { return 0; }
    @Override public int update(Uri u, ContentValues v, String s, String[] a) { return 0; }
}
