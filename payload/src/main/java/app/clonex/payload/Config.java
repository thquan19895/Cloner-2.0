package app.clonex.payload;

import android.content.Context;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;

/** Đọc assets/cloner_config.json do app nhân bản ghi vào APK. */
final class Config {
    private Config() {}

    static JSONObject load(Context c) {
        try (InputStream is = c.getAssets().open("cloner_config.json")) {
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = is.read(buf)) > 0) bo.write(buf, 0, n);
            return new JSONObject(new String(bo.toByteArray(), "UTF-8"));
        } catch (Throwable t) {
            return null;
        }
    }
}
