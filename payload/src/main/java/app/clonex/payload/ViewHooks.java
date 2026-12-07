package app.clonex.payload;

import android.app.Activity;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Thay thế văn bản và sửa đổi view bằng cách quét cây view định kỳ.
 * Giống App Cloner: không hoạt động với game (SurfaceView/OpenGL) hoặc WebView.
 *
 * textRules: [khớp, thay thế, chế độ 0=toàn bộ 1=chứa 2=regex]
 * viewRules: [giá trị, theo 0=id 1=văn bản 2=lớp, hành động 0=ẩn(GONE) 1=ẩn(INVISIBLE) 2=hiện 3=bật 4=tắt 5=tô sáng]
 */
final class ViewHooks {
    private static final int KEY = 0x7f0f0001; // khóa tag riêng, tránh đụng tag của app

    private static final class TextRule { String match, repl; int mode; Pattern p; }
    private static final class ViewRule { String value; int by, action; }

    private final List<TextRule> text = new ArrayList<>();
    private final List<ViewRule> views = new ArrayList<>();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Map<Activity, Runnable> running = new HashMap<>();

    ViewHooks(JSONObject cfg) {
        try {
            JSONArray t = cfg.optJSONArray("textRules");
            for (int i = 0; t != null && i < t.length(); i++) {
                JSONArray r = t.getJSONArray(i);
                TextRule tr = new TextRule();
                tr.match = r.getString(0); tr.repl = r.getString(1); tr.mode = r.optInt(2);
                if (tr.mode == 2) tr.p = Pattern.compile(tr.match);
                if (!tr.match.isEmpty()) text.add(tr);
            }
            JSONArray v = cfg.optJSONArray("viewRules");
            for (int i = 0; v != null && i < v.length(); i++) {
                JSONArray r = v.getJSONArray(i);
                ViewRule vr = new ViewRule();
                vr.value = r.getString(0); vr.by = r.optInt(1); vr.action = r.optInt(2);
                if (!vr.value.isEmpty()) views.add(vr);
            }
        } catch (Throwable ignored) {
        }
    }

    void start(final Activity a) {
        if ((text.isEmpty() && views.isEmpty()) || running.containsKey(a)) return;
        Runnable r = new Runnable() {
            @Override public void run() {
                try { scan(a.getWindow().getDecorView()); } catch (Throwable ignored) {}
                handler.postDelayed(this, 350);
            }
        };
        running.put(a, r);
        handler.post(r);
    }

    void stop(Activity a) {
        Runnable r = running.remove(a);
        if (r != null) handler.removeCallbacks(r);
    }

    private void scan(View v) {
        if (v instanceof TextView && !(v instanceof EditText) && !text.isEmpty()) replaceText((TextView) v);
        if (!views.isEmpty()) modify(v);
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) scan(g.getChildAt(i));
        }
    }

    private void replaceText(TextView tv) {
        CharSequence cs = tv.getText();
        if (cs == null) return;
        String t = cs.toString();
        if (t.equals(tv.getTag(KEY))) return; // đây là chuỗi do mình đặt, không thay lại
        for (TextRule r : text) {
            String out = null;
            switch (r.mode) {
                case 0: if (t.equals(r.match)) out = r.repl; break;
                case 1: if (t.contains(r.match)) out = t.replace(r.match, r.repl); break;
                default: if (r.p != null && r.p.matcher(t).find()) out = r.p.matcher(t).replaceAll(r.repl);
            }
            if (out != null && !out.equals(t)) {
                tv.setText(out);
                tv.setTag(KEY, out);
                return;
            }
        }
    }

    private void modify(View v) {
        for (ViewRule r : views) {
            if (!matches(v, r)) continue;
            switch (r.action) {
                case 0: if (v.getVisibility() != View.GONE) v.setVisibility(View.GONE); break;
                case 1: if (v.getVisibility() != View.INVISIBLE) v.setVisibility(View.INVISIBLE); break;
                case 2: if (v.getVisibility() != View.VISIBLE) v.setVisibility(View.VISIBLE); break;
                case 3: if (!v.isEnabled()) v.setEnabled(true); break;
                case 4: if (v.isEnabled()) v.setEnabled(false); break;
                default:
                    if (android.os.Build.VERSION.SDK_INT >= 23) v.setForeground(new android.graphics.drawable.ColorDrawable(Color.argb(70, 255, 0, 0)));
                    else v.setBackgroundColor(Color.argb(70, 255, 0, 0));
            }
        }
    }

    private boolean matches(View v, ViewRule r) {
        switch (r.by) {
            case 0: {
                int id = v.getId();
                if (id == View.NO_ID || (id >>> 24) == 0) return false;
                try {
                    String want = r.value.startsWith("id/") ? r.value.substring(3) : r.value;
                    return want.equals(v.getResources().getResourceEntryName(id));
                } catch (Throwable t) { return false; }
            }
            case 1:
                return v instanceof TextView && ((TextView) v).getText() != null
                        && ((TextView) v).getText().toString().contains(r.value);
            default:
                return v.getClass().getName().contains(r.value);
        }
    }
}
