package app.clonex.core;

import app.clonex.core.Axml.Attr;
import app.clonex.core.Axml.Elem;
import app.clonex.core.Axml.ElemEnd;
import app.clonex.core.Axml.Node;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Vá AndroidManifest.xml nhị phân để app chạy như một gói mới:
 * đổi package (=> Android cấp thư mục dữ liệu riêng), giữ nguyên tên lớp bằng cách
 * viết đầy đủ, đổi authorities/permission tự khai báo để không đụng bản gốc,
 * rồi bật các tùy chọn đa cửa sổ / PiP / chèn provider payload.
 */
public final class ManifestPatcher {
    public interface AttrIds { int id(String name); }

    public static final class Result {
        public final byte[] manifest;
        public final boolean base;
        Result(byte[] m, boolean b) { manifest = m; base = b; }
    }

    public static final String PAYLOAD_PROVIDER = "app.clonex.payload.PayloadProvider";

    private static final Set<String> COMPONENTS = new HashSet<>(Arrays.asList(
            "application", "activity", "activity-alias", "service", "receiver", "provider", "instrumentation"));
    private static final String[] CLASS_ATTRS = {
            "name", "targetActivity", "backupAgent", "manageSpaceActivity", "parentActivityName", "appComponentFactory"};

    /** Id framework chắc chắn; trên thiết bị ưu tiên tra qua Resources.getSystem(). */
    private static final Map<String, Integer> KNOWN = new HashMap<>();
    static {
        KNOWN.put("label", 0x01010001);
        KNOWN.put("icon", 0x01010002);
        KNOWN.put("name", 0x01010003);
        KNOWN.put("permission", 0x01010006);
        KNOWN.put("readPermission", 0x01010007);
        KNOWN.put("writePermission", 0x01010008);
        KNOWN.put("exported", 0x01010010);
        KNOWN.put("authorities", 0x01010018);
        KNOWN.put("initOrder", 0x0101001a);
        KNOWN.put("value", 0x01010024);
        KNOWN.put("required", 0x0101028e);
        KNOWN.put("resizeableActivity", 0x010104f6);
    }

    public static Result patch(byte[] manifest, PatchSpec s, AttrIds ids) {
        Axml x = Axml.parse(manifest);
        Elem root = null;
        for (Node n : x.nodes) if (n instanceof Elem) { root = (Elem) n; break; }
        if (root == null || !"manifest".equals(root.name)) throw new IllegalArgumentException("Thiếu <manifest>");
        final boolean base = root.get(null, "split") == null;
        final String orig = s.origPackage, np = s.newPackage;

        // 1. Permission do app tự khai báo -> đổi tên để cài song song với bản gốc
        Map<String, String> perm = new HashMap<>();
        for (Node n : x.nodes) {
            if (!(n instanceof Elem)) continue;
            Elem e = (Elem) n;
            if (e.name.equals("permission") || e.name.equals("permission-group")) {
                String d = e.androidStr("name");
                if (d != null) perm.put(d, d.contains(orig) ? d.replace(orig, np) : d + "." + s.suffix);
            }
        }

        // 2. Activity có intent-filter MAIN+LAUNCHER (để đổi nhãn)
        Set<Elem> launchers = Collections.newSetFromMap(new IdentityHashMap<>());
        for (int i = 0; i < x.nodes.size(); i++) {
            Node n = x.nodes.get(i);
            if (!(n instanceof Elem)) continue;
            Elem e = (Elem) n;
            if (!e.name.equals("activity") && !e.name.equals("activity-alias")) continue;
            boolean main = false, launcher = false;
            int end = x.matchEnd(i);
            for (int j = i; j < end; j++) {
                Node m = x.nodes.get(j);
                if (!(m instanceof Elem)) continue;
                Elem f = (Elem) m;
                String nm = f.androidStr("name");
                if (f.name.equals("action") && "android.intent.action.MAIN".equals(nm)) main = true;
                if (f.name.equals("category") && "android.intent.category.LAUNCHER".equals(nm)) launcher = true;
            }
            if (main && launcher) launchers.add(e);
        }

        // 3. Vá từng phần tử
        for (Node n : new ArrayList<>(x.nodes)) {
            if (!(n instanceof Elem)) continue;
            Elem e = (Elem) n;
            String en = e.name;

            if (en.equals("manifest")) {
                root.get(null, "package").setString(np);
                root.removeAndroid("sharedUserId");
                root.removeAndroid("sharedUserLabel");
                root.removeAndroid("sharedUserMaxSdkVersion");
            }

            if (COMPONENTS.contains(en)) {
                for (String ca : CLASS_ATTRS) {
                    Attr a = e.android(ca);
                    if (a != null && a.type == Axml.T_STRING) a.setString(qualify(a.str, orig));
                }
                for (String pa : new String[]{"process", "taskAffinity"}) {
                    Attr a = e.android(pa);
                    if (a != null && a.type == Axml.T_STRING && a.str.startsWith(orig))
                        a.setString(np + a.str.substring(orig.length()));
                }
                if (en.equals("instrumentation") && orig.equals(e.androidStr("targetPackage")))
                    e.android("targetPackage").setString(np);
            }

            for (String pa : new String[]{"permission", "readPermission", "writePermission", "permissionGroup"}) {
                Attr a = e.android(pa);
                if (a != null && a.type == Axml.T_STRING && perm.containsKey(a.str)) a.setString(perm.get(a.str));
            }
            if (en.equals("permission") || en.equals("permission-group")
                    || en.equals("uses-permission") || en.equals("uses-permission-sdk-23")) {
                Attr a = e.android("name");
                if (a != null && a.type == Axml.T_STRING && perm.containsKey(a.str)) a.setString(perm.get(a.str));
            }

            if (en.equals("provider")) {
                Attr a = e.android("authorities");
                if (a != null && a.type == Axml.T_STRING) {
                    StringBuilder sb = new StringBuilder();
                    for (String p : a.str.split(";")) {
                        if (sb.length() > 0) sb.append(';');
                        sb.append(p.contains(orig) ? p.replace(orig, np) : p + "." + s.suffix);
                    }
                    a.setString(sb.toString());
                }
            }

            if (s.label != null && (en.equals("application") || launchers.contains(e)))
                put(e, "label", ids).setString(s.label);

            if (s.resizable) {
                if (en.equals("application") || en.equals("activity")) put(e, "resizeableActivity", ids).setBool(true);
                e.removeAndroid("maxAspectRatio");
                e.removeAndroid("minAspectRatio");
            }
            if (s.pip && en.equals("activity")) put(e, "supportsPictureInPicture", ids).setBool(true);
        }

        // 4. Chèn thành phần mới (chỉ APK gốc)
        if (base) {
            Set<String> ownMeta = new HashSet<>(Arrays.asList(
                    "android.allow_multiple_resumed_activities",
                    "com.sec.android.support.multiwindow",
                    "com.samsung.android.sdk.multiwindow.enable",
                    "com.samsung.android.sdk.multiwindow.multiinstance.enable",
                    "com.samsung.android.sdk.multiwindow.penwindow.enable",
                    "com.lge.support.SPLIT_WINDOW",
                    "com.sec.android.app.multiwindow"));
            for (int i = x.nodes.size() - 1; i >= 0; i--) {
                Node n = x.nodes.get(i);
                if (n instanceof Elem && (((Elem) n).name.equals("meta-data") || ((Elem) n).name.equals("uses-library"))
                        && ownMeta.contains(((Elem) n).androidStr("name"))) {
                    int end = x.matchEnd(i);
                    x.nodes.subList(i, end + 1).clear();
                }
            }
            int appIdx = -1;
            for (int i = 0; i < x.nodes.size(); i++) {
                Node n = x.nodes.get(i);
                if (n instanceof Elem && ((Elem) n).name.equals("application")) { appIdx = i; break; }
            }
            if (appIdx >= 0) {
                List<Node> add = new ArrayList<>();
                if (s.injectPayload) {
                    add.addAll(element("provider", ids,
                            attr("name", ids).setString(PAYLOAD_PROVIDER),
                            attr("authorities", ids).setString(np + ".clonexpayload"),
                            attr("exported", ids).setBool(false),
                            attr("initOrder", ids).setInt(Integer.MAX_VALUE)));
                }
                if (s.multiResume) add.addAll(meta("android.allow_multiple_resumed_activities", ids));
                if (s.multiWindow) {
                    add.addAll(meta("com.sec.android.support.multiwindow", ids));
                    add.addAll(meta("com.samsung.android.sdk.multiwindow.enable", ids));
                    add.addAll(meta("com.samsung.android.sdk.multiwindow.multiinstance.enable", ids));
                    add.addAll(meta("com.samsung.android.sdk.multiwindow.penwindow.enable", ids));
                    add.addAll(meta("com.lge.support.SPLIT_WINDOW", ids));
                    add.addAll(element("uses-library", ids,
                            attr("name", ids).setString("com.sec.android.app.multiwindow"),
                            attr("required", ids).setBool(false)));
                }
                x.nodes.addAll(x.matchEnd(appIdx), add);
                if (s.pip) {
                    x.nodes.addAll(appIdx, element("uses-permission", ids,
                            attr("name", ids).setString("android.permission.POST_NOTIFICATIONS")));
                }
            }
        }
        return new Result(x.toBytes(), base);
    }

    // ---------------------------------------------------------------- helpers

    static String qualify(String n, String pkg) {
        if (n == null || n.isEmpty()) return n;
        if (n.startsWith(".")) return pkg + n;
        if (!n.contains(".")) return pkg + "." + n;
        return n;
    }

    private static int resolve(AttrIds ids, String name) {
        int id = ids != null ? ids.id(name) : 0;
        if (id == 0) { Integer k = KNOWN.get(name); if (k != null) id = k; }
        if (id == 0) throw new IllegalStateException("Không biết resource id của android:" + name);
        return id;
    }

    private static Attr attr(String name, AttrIds ids) {
        return new Attr(Axml.ANDROID_NS, name, resolve(ids, name));
    }

    private static Attr put(Elem e, String name, AttrIds ids) {
        Attr a = e.android(name);
        if (a == null) { a = attr(name, ids); e.add(a); }
        return a;
    }

    private static List<Node> element(String name, AttrIds ids, Attr... attrs) {
        Elem e = new Elem();
        e.name = name;
        for (Attr a : attrs) e.add(a);
        ElemEnd end = new ElemEnd();
        end.name = name;
        return new ArrayList<>(Arrays.asList(e, end));
    }

    private static List<Node> meta(String key, AttrIds ids) {
        return element("meta-data", ids,
                attr("name", ids).setString(key),
                attr("value", ids).setBool(true));
    }
}
