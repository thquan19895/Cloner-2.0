package app.clonex;

import android.app.ActivityOptions;
import android.content.Context;
import android.content.Intent;
import android.graphics.Rect;
import android.os.Build;
import android.util.DisplayMetrics;

/**
 * Mở app trong cửa sổ tự do (freeform) với kích thước/vị trí chọn trước; mỗi lần mở là một task mới
 * nên chạy được nhiều cửa sổ cùng lúc. Thu phóng/kéo thả do hệ thống freeform đảm nhiệm.
 */
final class FreeformLauncher {
    private static final int WINDOWING_MODE_FREEFORM = 5;

    private FreeformLauncher() {}

    /** @return false nếu không tìm thấy activity khởi chạy hoặc hệ thống từ chối. */
    static boolean launch(Context c, String pkg, int slot) {
        Intent li = c.getPackageManager().getLaunchIntentForPackage(pkg);
        if (li == null) return false;
        li.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NEW_DOCUMENT | Intent.FLAG_ACTIVITY_MULTIPLE_TASK);
        li.putExtra("clonex.float", true); // payload không tự mở lại thêm lần nữa

        DisplayMetrics dm = c.getResources().getDisplayMetrics();
        int w = (int) (dm.widthPixels * 0.62f), h = (int) (dm.heightPixels * 0.55f);
        int step = Math.round(56 * dm.density) * (slot % 6);
        int l = Math.min((int) (dm.widthPixels * 0.06f) + step, dm.widthPixels - w);
        int t = Math.min((int) (dm.heightPixels * 0.06f) + step, dm.heightPixels - h);
        Rect bounds = new Rect(l, t, l + w, t + h);

        // 1) bounds + windowing mode freeform (API ẩn, có thể bị chặn)
        try {
            ActivityOptions o = ActivityOptions.makeBasic();
            if (Build.VERSION.SDK_INT >= 24) o.setLaunchBounds(bounds);
            ActivityOptions.class.getMethod("setLaunchWindowingMode", int.class).invoke(o, WINDOWING_MODE_FREEFORM);
            c.startActivity(li, o.toBundle());
            return true;
        } catch (Throwable ignored) { /* thử cách khác */ }

        // 2) chỉ bounds (hoạt động khi thiết bị đã bật freeform trong Tùy chọn nhà phát triển)
        try {
            ActivityOptions o = ActivityOptions.makeBasic();
            if (Build.VERSION.SDK_INT >= 24) o.setLaunchBounds(bounds);
            c.startActivity(li, o.toBundle());
            return true;
        } catch (Throwable ignored) { /* thử cách khác */ }

        // 3) mở bình thường
        try {
            c.startActivity(li);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }
}
