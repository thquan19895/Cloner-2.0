package app.clonex.payload;

import android.app.Activity;
import android.app.Application;
import android.os.Bundle;
import android.view.WindowManager;

import org.json.JSONObject;

/** Đăng ký vòng đời Activity và áp dụng các tùy chọn hiển thị cho bản sao. */
final class Hooks implements Application.ActivityLifecycleCallbacks {
    static final String TAG = "ClonePayload";

    private final int rotation;
    private final boolean keepOn, floating, pip;
    private final String lang;
    private final ViewHooks view;

    private Hooks(JSONObject cfg) {
        rotation = cfg.optInt("rot", -2);
        keepOn = cfg.optBoolean("keepOn");
        floating = cfg.optBoolean("floating");
        pip = cfg.optBoolean("pip");
        lang = cfg.optString("lang", "");
        view = new ViewHooks(cfg);
    }

    static void install(Application app, JSONObject cfg) {
        Hooks h = new Hooks(cfg);
        app.registerActivityLifecycleCallbacks(h);
        if (!h.lang.isEmpty()) Locales.apply(app, h.lang);
        if (h.pip) PipHelper.init(app);
        if (cfg.optBoolean("sigSpoof")) {
            SigSpoof.install(app, cfg.optString("sigB64"), cfg.optString("orig"), app.getPackageName());
        }
    }

    @Override public void onActivityPreCreated(Activity a, Bundle b) {
        if (!lang.isEmpty()) Locales.apply(a, lang);
    }

    @Override public void onActivityCreated(Activity a, Bundle b) {
        if (!lang.isEmpty()) Locales.apply(a, lang);
        if (rotation != -2) a.setRequestedOrientation(rotation);
        if (keepOn) a.getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (floating) FloatingSelf.maybeRelaunch(a);
    }

    @Override public void onActivityStarted(Activity a) {}

    @Override public void onActivityResumed(Activity a) {
        if (keepOn) a.getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        view.start(a);
        if (pip) PipHelper.onResume(a);
    }

    @Override public void onActivityPaused(Activity a) {
        view.stop(a);
    }

    @Override public void onActivityStopped(Activity a) {}
    @Override public void onActivitySaveInstanceState(Activity a, Bundle b) {}
    @Override public void onActivityDestroyed(Activity a) { view.stop(a); }
}
