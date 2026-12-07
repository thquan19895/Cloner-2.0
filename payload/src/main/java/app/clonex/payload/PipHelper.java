package app.clonex.payload;

import android.app.Activity;
import android.app.Application;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.PictureInPictureParams;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.os.Build;

import java.lang.ref.WeakReference;

/** "Hỗ trợ ảnh-trong-ảnh": thông báo có nút vào chế độ PiP cho activity đang mở. */
final class PipHelper {
    private static final String CHANNEL = "clonex_pip";
    private static String action;
    private static boolean posted;
    private static WeakReference<Activity> last = new WeakReference<>(null);

    private PipHelper() {}

    static void init(Application app) {
        action = app.getPackageName() + ".CLONEX_PIP";
        BroadcastReceiver r = new BroadcastReceiver() {
            @Override public void onReceive(Context c, Intent i) {
                Activity a = last.get();
                if (a != null) enter(a);
            }
        };
        IntentFilter f = new IntentFilter(action);
        if (Build.VERSION.SDK_INT >= 33) app.registerReceiver(r, f, Context.RECEIVER_NOT_EXPORTED);
        else app.registerReceiver(r, f);
    }

    static void onResume(Activity a) {
        last = new WeakReference<>(a);
        if (posted) return;
        if (Build.VERSION.SDK_INT >= 33
                && a.checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED) {
            a.requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 7101);
            return; // sẽ đăng thông báo ở lần resume kế tiếp
        }
        post(a);
    }

    @SuppressWarnings("deprecation")
    private static void post(Context c) {
        try {
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            Notification.Builder b;
            if (Build.VERSION.SDK_INT >= 26) {
                nm.createNotificationChannel(new NotificationChannel(CHANNEL, "PiP", NotificationManager.IMPORTANCE_LOW));
                b = new Notification.Builder(c, CHANNEL);
            } else {
                b = new Notification.Builder(c);
            }
            PendingIntent pi = PendingIntent.getBroadcast(c, 0,
                    new Intent(action).setPackage(c.getPackageName()),
                    PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            b.setSmallIcon(android.R.drawable.ic_menu_view)
                    .setContentTitle("Ảnh-trong-ảnh")
                    .setContentText("Chạm để thu nhỏ ứng dụng thành cửa sổ PiP")
                    .setContentIntent(pi)
                    .setOngoing(true);
            nm.notify(7102, b.build());
            posted = true;
        } catch (Throwable t) {
            android.util.Log.w(Hooks.TAG, "pip notification", t);
        }
    }

    static void enter(Activity a) {
        try {
            if (Build.VERSION.SDK_INT >= 26) a.enterPictureInPictureMode(new PictureInPictureParams.Builder().build());
            else if (Build.VERSION.SDK_INT >= 24) a.enterPictureInPictureMode();
        } catch (Throwable t) {
            android.util.Log.w(Hooks.TAG, "enter pip", t);
        }
    }
}
