package app.clonex;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Toàn bộ tùy chọn của một bản sao. Lưu vào registry và gửi cho payload dưới dạng JSON. */
public final class CloneOptions {
    /** Tùy chọn đang chỉnh (chia sẻ giữa các màn hình). */
    public static CloneOptions current;

    public String pkg, label;
    public int index = 1;

    public int rotation = -2;          // -2 = không thay đổi, còn lại là ActivityInfo.SCREEN_ORIENTATION_*
    public String language = "";       // "" = không thay đổi, ngược lại là language tag
    public boolean keepScreenOn, floatingApp, freeform, multiWindow, multiResume, pip, sigSpoof;
    public boolean textReplace, viewModify;
    public final List<String[]> textRules = new ArrayList<>();  // {khớp, thay thế, chế độ}
    public final List<String[]> viewRules = new ArrayList<>();  // {giá trị, theo, hành động}

    public String newPackage() { return pkg + ".clone" + index; }
    public String suffix() { return "clone" + index; }
    public boolean resizable() { return freeform || multiWindow || floatingApp; }

    private static JSONArray rules(List<String[]> l) {
        JSONArray a = new JSONArray();
        for (String[] r : l) {
            JSONArray x = new JSONArray();
            for (String s : r) x.put(s);
            a.put(x);
        }
        return a;
    }

    private static void readRules(JSONArray a, List<String[]> out) {
        for (int i = 0; a != null && i < a.length(); i++) {
            JSONArray x = a.optJSONArray(i);
            if (x == null) continue;
            String[] r = new String[x.length()];
            for (int j = 0; j < r.length; j++) r[j] = x.optString(j);
            out.add(r);
        }
    }

    /** Dạng đầy đủ để lưu vào registry và sửa lại sau. */
    public JSONObject toJson() {
        try {
            JSONObject o = new JSONObject();
            o.put("pkg", pkg).put("label", label).put("index", index);
            o.put("rotation", rotation).put("language", language);
            o.put("keepScreenOn", keepScreenOn).put("floatingApp", floatingApp).put("freeform", freeform);
            o.put("multiWindow", multiWindow).put("multiResume", multiResume).put("pip", pip).put("sigSpoof", sigSpoof);
            o.put("textReplace", textReplace).put("viewModify", viewModify);
            o.put("textRules", rules(textRules)).put("viewRules", rules(viewRules));
            return o;
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    public static CloneOptions fromJson(JSONObject o) {
        CloneOptions c = new CloneOptions();
        c.pkg = o.optString("pkg");
        c.label = o.optString("label");
        c.index = o.optInt("index", 1);
        c.rotation = o.optInt("rotation", -2);
        c.language = o.optString("language", "");
        c.keepScreenOn = o.optBoolean("keepScreenOn");
        c.floatingApp = o.optBoolean("floatingApp");
        c.freeform = o.optBoolean("freeform");
        c.multiWindow = o.optBoolean("multiWindow");
        c.multiResume = o.optBoolean("multiResume");
        c.pip = o.optBoolean("pip");
        c.sigSpoof = o.optBoolean("sigSpoof");
        c.textReplace = o.optBoolean("textReplace");
        c.viewModify = o.optBoolean("viewModify");
        readRules(o.optJSONArray("textRules"), c.textRules);
        readRules(o.optJSONArray("viewRules"), c.viewRules);
        return c;
    }

    /** Cấu hình ghi vào assets/cloner_config.json của bản sao (khóa khớp với payload). */
    public JSONObject payloadJson(String sigB64) {
        try {
            JSONObject o = new JSONObject();
            o.put("orig", pkg).put("rot", rotation).put("lang", language);
            o.put("keepOn", keepScreenOn).put("floating", floatingApp).put("pip", pip);
            o.put("sigSpoof", sigSpoof).put("sigB64", sigB64 == null ? "" : sigB64);
            if (textReplace) o.put("textRules", rules(textRules));
            if (viewModify) o.put("viewRules", rules(viewRules));
            return o;
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }
}
