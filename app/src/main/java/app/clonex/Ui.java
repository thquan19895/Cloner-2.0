package app.clonex;

import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;

/** Tiện ích dựng giao diện bằng code, theo phong cách App Cloner (thanh xanh, hàng có công tắc). */
final class Ui {
    static final int BLUE = 0xFF03A9F4, TEXT = 0xFF212121, SUB = 0xFF757575, LINE = 0xFFE0E0E0;

    private Ui() {}

    static int dp(Context c, float v) { return Math.round(v * c.getResources().getDisplayMetrics().density); }

    static TextView text(Context c, String s, float sp, int color) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        return t;
    }

    /** Khung màn hình: thanh tiêu đề xanh (+ nút X nếu close) và phần thân. */
    static LinearLayout screen(final Activity a, String title, boolean close, View body) {
        LinearLayout root = new LinearLayout(a);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.WHITE);

        LinearLayout bar = new LinearLayout(a);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(BLUE);
        bar.setElevation(dp(a, 4));
        if (close) {
            TextView x = text(a, "✕", 22, Color.WHITE);
            x.setGravity(Gravity.CENTER);
            x.setOnClickListener(v -> a.finish());
            bar.addView(x, new LinearLayout.LayoutParams(dp(a, 72), dp(a, 56)));
        }
        TextView t = text(a, title, 20, Color.WHITE);
        t.setGravity(Gravity.CENTER_VERTICAL);
        if (!close) t.setPadding(dp(a, 16), 0, 0, 0);
        bar.addView(t, new LinearLayout.LayoutParams(0, dp(a, 56), 1));
        root.addView(bar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(a, 56)));
        root.addView(body, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        return root;
    }

    /** Thêm nút chữ vào bên phải thanh tiêu đề của màn hình dựng bởi screen(). */
    static void barAction(Activity a, LinearLayout screenRoot, String label, Runnable r) {
        LinearLayout bar = (LinearLayout) screenRoot.getChildAt(0);
        TextView b = text(a, label, 14, Color.WHITE);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(a, 12), 0, dp(a, 12), 0);
        b.setOnClickListener(v -> r.run());
        bar.addView(b, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(a, 56)));
    }

    static Button button(Context c, String label, Runnable r) {
        Button b = new Button(c);
        b.setText(label);
        b.setTextColor(Color.WHITE);
        GradientDrawable g = new GradientDrawable();
        g.setColor(BLUE);
        g.setCornerRadius(dp(c, 6));
        b.setBackground(g);
        b.setOnClickListener(v -> r.run());
        return b;
    }

    static final class Row {
        final LinearLayout view;
        final TextView title, summary;
        final Switch sw;

        Row(LinearLayout v, TextView t, TextView s, Switch sw) { view = v; title = t; summary = s; this.sw = sw; }
    }

    /** Một hàng tùy chọn: biểu tượng, tiêu đề, mô tả và công tắc (nếu withSwitch). */
    static Row row(Context c, String icon, String title, String summary, boolean withSwitch) {
        LinearLayout outer = new LinearLayout(c);
        outer.setOrientation(LinearLayout.VERTICAL);

        LinearLayout r = new LinearLayout(c);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(0, dp(c, 14), dp(c, 16), dp(c, 14));
        r.setBackgroundResource(android.R.drawable.list_selector_background);

        TextView ic = text(c, icon, 22, TEXT);
        ic.setGravity(Gravity.CENTER);
        r.addView(ic, new LinearLayout.LayoutParams(dp(c, 72), ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout mid = new LinearLayout(c);
        mid.setOrientation(LinearLayout.VERTICAL);
        TextView t = text(c, title, 17, TEXT);
        TextView s = text(c, summary == null ? "" : summary, 14, SUB);
        s.setVisibility(summary == null || summary.isEmpty() ? View.GONE : View.VISIBLE);
        mid.addView(t);
        mid.addView(s);
        r.addView(mid, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));

        Switch sw = null;
        if (withSwitch) {
            sw = new Switch(c);
            sw.setClickable(false);
            sw.setFocusable(false);
            r.addView(sw);
        }
        outer.addView(r);
        View line = new View(c);
        line.setBackgroundColor(LINE);
        outer.addView(line, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(c, 1)));
        return new Row(outer, t, s, sw);
    }
}
