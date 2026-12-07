package app.clonex.payload;

import android.content.Context;
import android.content.res.Configuration;
import android.content.res.Resources;

import java.util.Locale;

/** Ép ngôn ngữ riêng cho bản sao. */
final class Locales {
    private Locales() {}

    @SuppressWarnings("deprecation")
    static void apply(Context c, String tag) {
        try {
            Locale l = Locale.forLanguageTag(tag);
            Locale.setDefault(l);
            Resources r = c.getResources();
            Configuration cfg = new Configuration(r.getConfiguration());
            cfg.setLocale(l);
            r.updateConfiguration(cfg, r.getDisplayMetrics());
        } catch (Throwable t) {
            android.util.Log.w(Hooks.TAG, "locale", t);
        }
    }
}
