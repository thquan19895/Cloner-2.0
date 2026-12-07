package app.clonex;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/** Điều kiện để dùng cửa sổ nổi: quyền, bật freeform, dock. */
public class SetupActivity extends Activity {
    private LinearLayout col;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        ScrollView sv = new ScrollView(this);
        sv.addView(col);
        setContentView(Ui.screen(this, "Cài đặt cửa sổ nổi", true, sv));
    }

    @Override
    protected void onResume() {
        super.onResume();
        col.removeAllViews();
        boolean overlay = Settings.canDrawOverlays(this);
        boolean install = Installer.canInstall(this);
        boolean secure = checkSelfPermission("android.permission.WRITE_SECURE_SETTINGS") == PackageManager.PERMISSION_GRANTED;

        block("Cài ứng dụng không rõ nguồn", install ? "Đã cho phép" : "Chưa cho phép", "Mở cài đặt", () ->
                startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + getPackageName()))));

        block("Hiển thị trên ứng dụng khác (cho dock)", overlay ? "Đã cho phép" : "Chưa cho phép", "Mở cài đặt", () ->
                startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName()))));

        final String cmd = "adb shell pm grant " + getPackageName() + " android.permission.WRITE_SECURE_SETTINGS";
        block("Quyền ghi cài đặt bảo mật", secure ? "Đã cấp" : "Chưa cấp. Chạy lệnh sau trên máy tính (bật gỡ lỗi USB):\n" + cmd,
                "Sao chép lệnh", () -> {
                    ((ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("adb", cmd));
                    Toast.makeText(this, "Đã sao chép", Toast.LENGTH_SHORT).show();
                });

        block("Bật cửa sổ tự do của hệ thống", secure ? "Ghi enable_freeform_support, force_resizable_activities… Thường cần khởi động lại máy." : "Cần cấp quyền ở mục trên.",
                "Bật", () -> Toast.makeText(this, enableFreeform(), Toast.LENGTH_LONG).show());

        block("Tùy chọn nhà phát triển", "Có thể bật thủ công: \"Cho phép cửa sổ tự do\" và \"Buộc ứng dụng đổi kích thước được\".",
                "Mở", () -> startActivity(new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)));

        block("Dock cửa sổ nổi", overlay ? "Bong bóng nổi để mở nhanh các bản sao thành nhiều cửa sổ." : "Cần quyền hiển thị trên ứng dụng khác.",
                "Bật / tắt", () -> {
                    if (!Settings.canDrawOverlays(this)) { Toast.makeText(this, "Chưa có quyền hiển thị trên ứng dụng khác", Toast.LENGTH_SHORT).show(); return; }
                    Intent i = new Intent(this, DockService.class);
                    if (DockService.running) stopService(i);
                    else if (Build.VERSION.SDK_INT >= 26) startForegroundService(i);
                    else startService(i);
                });
    }

    private void block(String title, String status, String action, Runnable r) {
        int pad = Ui.dp(this, 16);
        LinearLayout b = new LinearLayout(this);
        b.setOrientation(LinearLayout.VERTICAL);
        b.setPadding(pad, pad, pad, pad);
        b.addView(Ui.text(this, title, 17, Ui.TEXT));
        TextView s = Ui.text(this, status, 13, Ui.SUB);
        s.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 8));
        b.addView(s);
        b.addView(Ui.button(this, action, r));
        col.addView(b);
        View line = new View(this);
        line.setBackgroundColor(Ui.LINE);
        col.addView(line, new LinearLayout.LayoutParams(-1, Ui.dp(this, 1)));
    }

    private String enableFreeform() {
        String[] keys = {"enable_freeform_support", "force_resizable_activities", "enable_non_resizable_multi_window", "freeform_window_management"};
        int ok = 0;
        for (String k : keys) {
            try { if (Settings.Global.putInt(getContentResolver(), k, 1)) ok++; } catch (Throwable ignored) { }
        }
        return ok > 0 ? "Đã bật " + ok + " thiết lập. Hãy khởi động lại máy." : "Không ghi được - hãy cấp quyền WRITE_SECURE_SETTINGS qua adb.";
    }
}
