package app.clonex;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.IBinder;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;

/**
 * Dock nổi: một bong bóng kéo thả được; chạm vào sẽ hiện danh sách bản sao, chọn để mở
 * thêm một cửa sổ tự do mới (xếp chồng lệch nhau). Cần quyền "Hiển thị trên ứng dụng khác".
 */
public final class DockService extends Service {
    static volatile boolean running;
    private static final String CHANNEL = "dock", ACTION_STOP = "app.clonex.DOCK_STOP";

    private WindowManager wm;
    private TextView bubble;
    private LinearLayout panel;
    private WindowManager.LayoutParams bubbleLp;
    private int slot;

    @Override public IBinder onBind(Intent i) { return null; }

    @Override
    public void onCreate() {
        super.onCreate();
        running = true;
        startForegroundCompat();
        wm = (WindowManager) getSystemService(Context.WINDOW_SERVICE);
        buildBubble();
    }

    @Override
    public int onStartCommand(Intent i, int flags, int id) {
        if (i != null && ACTION_STOP.equals(i.getAction())) stopSelf();
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        running = false;
        hidePanel();
        if (bubble != null) try { wm.removeView(bubble); } catch (Throwable ignored) { }
        super.onDestroy();
    }

    private void startForegroundCompat() {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        Notification.Builder nb;
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(new NotificationChannel(CHANNEL, "Dock cửa sổ nổi", NotificationManager.IMPORTANCE_LOW));
            nb = new Notification.Builder(this, CHANNEL);
        } else {
            nb = new Notification.Builder(this);
        }
        PendingIntent stop = PendingIntent.getService(this, 0, new Intent(this, DockService.class).setAction(ACTION_STOP),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification n = nb.setSmallIcon(android.R.drawable.ic_menu_more)
                .setContentTitle("Dock cửa sổ nổi đang chạy")
                .setContentText("Chạm để tắt")
                .setContentIntent(stop)
                .setOngoing(true).build();
        if (Build.VERSION.SDK_INT >= 34) startForeground(41, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        else startForeground(41, n);
    }

    private int overlayType() {
        return Build.VERSION.SDK_INT >= 26 ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY : WindowManager.LayoutParams.TYPE_PHONE;
    }

    private void buildBubble() {
        bubble = Ui.text(this, "⧉", 24, Color.WHITE);
        bubble.setGravity(Gravity.CENTER);
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(Ui.BLUE);
        bubble.setBackground(g);
        bubble.setElevation(Ui.dp(this, 6));

        int size = Ui.dp(this, 52);
        bubbleLp = new WindowManager.LayoutParams(size, size, overlayType(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
        bubbleLp.gravity = Gravity.TOP | Gravity.START;
        bubbleLp.x = 0;
        bubbleLp.y = Ui.dp(this, 160);

        bubble.setOnTouchListener(new View.OnTouchListener() {
            private int sx, sy;
            private float tx, ty;
            private boolean moved;

            @Override public boolean onTouch(View v, MotionEvent e) {
                switch (e.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        sx = bubbleLp.x; sy = bubbleLp.y; tx = e.getRawX(); ty = e.getRawY(); moved = false;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        if (Math.abs(e.getRawX() - tx) > 12 || Math.abs(e.getRawY() - ty) > 12) moved = true;
                        if (moved) {
                            bubbleLp.x = sx + (int) (e.getRawX() - tx);
                            bubbleLp.y = sy + (int) (e.getRawY() - ty);
                            wm.updateViewLayout(bubble, bubbleLp);
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                        if (!moved) togglePanel();
                        return true;
                    default:
                        return false;
                }
            }
        });
        wm.addView(bubble, bubbleLp);
    }

    private void togglePanel() {
        if (panel != null) { hidePanel(); return; }
        panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.WHITE);
        bg.setCornerRadius(Ui.dp(this, 12));
        bg.setStroke(Ui.dp(this, 1), Ui.LINE);
        panel.setBackground(bg);
        panel.setElevation(Ui.dp(this, 8));
        int pad = Ui.dp(this, 8);
        panel.setPadding(pad, pad, pad, pad);

        List<CloneOptions> clones = CloneRegistry.installedClones(this);
        if (clones.isEmpty()) panel.addView(Ui.text(this, "Chưa có bản sao nào", 14, Ui.SUB));
        for (CloneOptions o : clones) {
            TextView t = Ui.text(this, o.label, 16, Ui.TEXT);
            t.setPadding(pad * 2, pad * 2, pad * 2, pad * 2);
            t.setOnClickListener(v -> { FreeformLauncher.launch(this, o.newPackage(), slot++); hidePanel(); });
            panel.addView(t);
        }
        TextView close = Ui.text(this, "Tắt dock", 14, 0xFFD32F2F);
        close.setPadding(pad * 2, pad * 2, pad * 2, pad * 2);
        close.setOnClickListener(v -> stopSelf());
        panel.addView(close);

        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT, overlayType(), WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.x = bubbleLp.x + Ui.dp(this, 60);
        lp.y = bubbleLp.y;
        wm.addView(panel, lp);
    }

    private void hidePanel() {
        if (panel != null) {
            try { wm.removeView(panel); } catch (Throwable ignored) { }
            panel = null;
        }
    }
}
