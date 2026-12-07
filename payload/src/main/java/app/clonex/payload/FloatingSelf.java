package app.clonex.payload;

import android.app.Activity;
import android.app.ActivityOptions;
import android.content.Intent;
import android.graphics.Rect;
import android.os.Build;
import android.util.DisplayMetrics;

/**
 * "Ứng dụng nổi": khi mở từ icon, bản sao tự mở lại trong một cửa sổ tự do (freeform).
 * Cần thiết bị bật cửa sổ tự do (Tùy chọn nhà phát triển hoặc cài đặt của hãng).
 */
final class FloatingSelf {
    static final String EXTRA = "clonex.float";
    private static final int WINDOWING_MODE_FREEFORM = 5;

    private FloatingSelf() {}

    static void maybeRelaunch(Activity a) {
        try {
            Intent in = a.getIntent();
            if (in == null || in.getBooleanExtra(EXTRA, false)) return;
            if (!Intent.ACTION_MAIN.equals(in.getAction()) || !in.hasCategory(Intent.CATEGORY_LAUNCHER)) return;
            if (Build.VERSION.SDK_INT >= 24 && a.isInMultiWindowMode()) return;

            Intent n = new Intent(in);
            n.putExtra(EXTRA, true);
            n.addFlags(Intent.FLAG_ACTIVITY_NEW_DOCUMENT | Intent.FLAG_ACTIVITY_MULTIPLE_TASK);

            DisplayMetrics dm = a.getResources().getDisplayMetrics();
            int w = (int) (dm.widthPixels * 0.7f), h = (int) (dm.heightPixels * 0.6f);
            int l = (dm.widthPixels - w) / 2, t = (dm.heightPixels - h) / 3;
            ActivityOptions o = ActivityOptions.makeBasic();
            if (Build.VERSION.SDK_INT >= 24) o.setLaunchBounds(new Rect(l, t, l + w, t + h));
            try {
                ActivityOptions.class.getMethod("setLaunchWindowingMode", int.class).invoke(o, WINDOWING_MODE_FREEFORM);
            } catch (Throwable ignored) { /* API ẩn: bỏ qua nếu bị chặn */ }

            a.startActivity(n, o.toBundle());
            a.overridePendingTransition(0, 0);
            a.finish();
        } catch (Throwable t) {
            android.util.Log.w(Hooks.TAG, "floating relaunch", t);
        }
    }
}
