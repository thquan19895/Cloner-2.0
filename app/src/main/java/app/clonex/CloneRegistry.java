package app.clonex;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Danh sách các bản sao đã tạo (để mở, sửa & cập nhật, gỡ). */
final class CloneRegistry {
    private CloneRegistry() {}

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("registry", Context.MODE_PRIVATE);
    }

    static List<CloneOptions> all(Context c) {
        List<CloneOptions> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(prefs(c).getString("clones", "[]"));
            for (int i = 0; i < a.length(); i++) out.add(CloneOptions.fromJson(a.getJSONObject(i)));
        } catch (Throwable ignored) {
        }
        return out;
    }

    static void save(Context c, CloneOptions o) {
        List<CloneOptions> l = all(c);
        l.removeIf(x -> x.newPackage().equals(o.newPackage()));
        l.add(o);
        write(c, l);
    }

    static void remove(Context c, String newPackage) {
        List<CloneOptions> l = all(c);
        l.removeIf(x -> x.newPackage().equals(newPackage));
        write(c, l);
    }

    private static void write(Context c, List<CloneOptions> l) {
        JSONArray a = new JSONArray();
        for (CloneOptions o : l) a.put(o.toJson());
        prefs(c).edit().putString("clones", a.toString()).apply();
    }

    static boolean installed(Context c, String pkg) {
        try {
            c.getPackageManager().getPackageInfo(pkg, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    static int nextIndex(Context c, String pkg) {
        int i = 1;
        while (installed(c, pkg + ".clone" + i)) i++;
        return i;
    }

    /** Số thứ tự kế tiếp chưa cài, bắt đầu từ sau current (vòng lại về 1). */
    static int nextIndexAfter(Context c, String pkg, int current) {
        for (int k = 1; k <= 50; k++) {
            int i = (current - 1 + k) % 50 + 1;
            if (!installed(c, pkg + ".clone" + i)) return i;
        }
        return current;
    }

    /** Chỉ lấy các bản sao còn đang được cài. */
    static List<CloneOptions> installedClones(Context c) {
        List<CloneOptions> out = new ArrayList<>();
        for (CloneOptions o : all(c)) if (installed(c, o.newPackage())) out.add(o);
        return out;
    }
}
