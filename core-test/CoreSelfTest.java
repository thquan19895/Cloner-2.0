import app.clonex.core.*;
import app.clonex.core.Axml.*;

import java.io.*;
import java.nio.file.*;
import java.security.*;
import java.security.cert.X509Certificate;
import java.util.*;

/** Chạy trên JVM thường: kiểm tra Axml round-trip, ManifestPatcher, Zip, ApkRewriter, ApkSigner. */
public class CoreSelfTest {
    static final String NS = Axml.ANDROID_NS;

    static Elem el(String name, Attr... attrs) {
        Elem e = new Elem();
        e.name = name;
        for (Attr a : attrs) e.add(a);
        return e;
    }
    static Attr s(String n, int id, String v) { return new Attr(NS, n, id).setString(v); }
    static void open(Axml x, Elem e) { x.nodes.add(e); }
    static void close(Axml x, String name) { ElemEnd c = new ElemEnd(); c.name = name; x.nodes.add(c); }
    static void leaf(Axml x, Elem e) { open(x, e); close(x, e.name); }
    static void check(boolean c, String m) { if (!c) throw new AssertionError(m); System.out.println("  ok: " + m); }

    static byte[] sampleManifest() {
        Axml x = new Axml();
        NsStart ns = new NsStart(); ns.prefix = "android"; ns.uri = NS; x.nodes.add(ns);
        Elem man = el("manifest");
        man.add(new Attr(null, "package", 0).setString("com.foo.bar"));
        man.add(new Attr(NS, "versionCode", 0x0101021b).setInt(7));
        man.add(s("sharedUserId", 0x0101000b, "com.foo.shared"));
        open(x, man);
        leaf(x, el("permission", s("name", 0x01010003, "com.foo.bar.permission.PRIV")));
        leaf(x, el("uses-permission", s("name", 0x01010003, "com.foo.bar.permission.PRIV")));
        leaf(x, el("uses-permission", s("name", 0x01010003, "android.permission.INTERNET")));
        Elem app = el("application", s("name", 0x01010003, ".App"), s("label", 0x01010001, "Foo"));
        app.add(new Attr(NS, "icon", 0x01010002).setInt(0x7f010000));
        open(x, app);
        Elem act = el("activity", s("name", 0x01010003, ".Main"));
        act.add(new Attr(NS, "resizeableActivity", 0x010104f6).setBool(false));
        open(x, act);
        open(x, el("intent-filter"));
        leaf(x, el("action", s("name", 0x01010003, "android.intent.action.MAIN")));
        leaf(x, el("category", s("name", 0x01010003, "android.intent.category.LAUNCHER")));
        close(x, "intent-filter");
        close(x, "activity");
        leaf(x, el("provider", s("name", 0x01010003, "Files"), s("authorities", 0x01010018, "com.foo.bar.files;other.auth"),
                s("permission", 0x01010006, "com.foo.bar.permission.PRIV")));
        close(x, "application");
        close(x, "manifest");
        NsEnd ne = new NsEnd(); ne.prefix = "android"; ne.uri = NS; x.nodes.add(ne);
        return x.toBytes();
    }

    public static void main(String[] a) throws Exception {
        System.out.println("[Axml]");
        byte[] raw = sampleManifest();
        Axml re = Axml.parse(raw);
        check(Arrays.equals(raw, re.toBytes()), "round-trip nhị phân giống hệt");

        System.out.println("[ManifestPatcher]");
        PatchSpec sp = new PatchSpec();
        sp.origPackage = "com.foo.bar"; sp.newPackage = "com.foo.bar.clone1"; sp.suffix = "clone1";
        sp.label = "Foo 1"; sp.resizable = true; sp.multiWindow = true; sp.multiResume = true; sp.pip = false;
        ManifestPatcher.Result r = ManifestPatcher.patch(raw, sp, null);
        Axml p = Axml.parse(r.manifest);
        System.out.println(p.dump());
        String d = p.dump();
        check(r.base, "nhận ra APK gốc");
        check(d.contains("package=\"com.foo.bar.clone1\""), "đổi package");
        check(!d.contains("sharedUserId"), "bỏ sharedUserId");
        check(d.contains("name=\"com.foo.bar.App\"") && d.contains("name=\"com.foo.bar.Main\"") && d.contains("name=\"com.foo.bar.Files\""),
                "tên lớp được viết đầy đủ theo package gốc");
        check(d.contains("authorities=\"com.foo.bar.clone1.files;other.auth.clone1\""), "đổi authorities");
        check(d.contains("name=\"com.foo.bar.clone1.permission.PRIV\""), "đổi permission tự khai báo");
        check(d.contains("name=\"android.permission.INTERNET\""), "giữ permission hệ thống");
        check(d.contains("label=\"Foo 1\""), "đổi nhãn");
        check(d.contains("authorities=\"com.foo.bar.clone1.clonexpayload\""), "chèn provider payload");
        check(d.contains("android.allow_multiple_resumed_activities") && d.contains("com.lge.support.SPLIT_WINDOW"), "metadata đa cửa sổ");
        check(d.contains("resizeableActivity=true") && !d.contains("resizeableActivity=false"), "ép resizeable");
        // thứ tự thuộc tính phải tăng theo id
        for (Node n : p.nodes) if (n instanceof Elem) {
            long prev = -1;
            for (Attr at : ((Elem) n).attrs) if (at.resId != 0) {
                check2(Integer.toUnsignedLong(at.resId) >= prev, "thứ tự id " + at.name);
                prev = Integer.toUnsignedLong(at.resId);
            }
        }
        byte[] again = p.toBytes();
        check(Arrays.equals(again, Axml.parse(again).toBytes()), "bản vá ghi/đọc lại ổn định");

        System.out.println("[Zip + ApkRewriter + ApkSigner]");
        Path tmp = Files.createTempDirectory("clonex");
        File src = tmp.resolve("src.apk").toFile(), dst = tmp.resolve("dst.apk").toFile(), signed = tmp.resolve("signed.apk").toFile();
        byte[] big = new byte[3_000_000];
        new Random(1).nextBytes(big);
        try (Zip.Out o = new Zip.Out(new FileOutputStream(src))) {
            o.addBytes("AndroidManifest.xml", raw, true);
            o.addBytes("classes.dex", new byte[5000], true);
            o.addBytes("classes2.dex", new byte[5000], true);
            o.addBytes("resources.arsc", "ARSC-DATA-12345".getBytes(), false);
            o.addBytes("lib/arm64-v8a/libx.so", big, false);
            o.addBytes("assets/readme.txt", "hello".getBytes(), true);
            o.addBytes("META-INF/MANIFEST.MF", "x".getBytes(), true);
            o.addBytes("META-INF/CERT.RSA", "x".getBytes(), true);
            o.finish();
        }
        ApkRewriter.rewrite(src, dst, r.manifest, new byte[]{1, 2, 3, 4, 5}, "{\"k\":1}".getBytes());
        try (Zip.In in = new Zip.In(dst)) {
            List<String> names = new ArrayList<>();
            for (Zip.Entry e : in.entries) names.add(e.name);
            System.out.println("  entries: " + names);
            check(names.contains("classes3.dex") && !names.contains("META-INF/CERT.RSA"), "dex payload = classes3.dex, bỏ chữ ký cũ");
            check(Arrays.equals(in.read("resources.arsc"), "ARSC-DATA-12345".getBytes()), "resources.arsc nguyên vẹn");
            check(Arrays.equals(in.read("lib/arm64-v8a/libx.so"), big), "lib nguyên vẹn");
            check(Arrays.equals(in.read("AndroidManifest.xml"), r.manifest), "manifest mới đọc lại đúng (inflate)");
        }

        KeyStore ks = KeyStore.getInstance("PKCS12");
        try (InputStream is = new FileInputStream("app/src/main/assets/clonex.p12")) { ks.load(is, "clonex-local".toCharArray()); }
        PrivateKey key = (PrivateKey) ks.getKey("clonex", "clonex-local".toCharArray());
        X509Certificate cert = (X509Certificate) ks.getCertificate("clonex");
        ApkSigner.sign(dst, signed, key, cert);
        check(ApkSigner.verify(signed), "chữ ký v2 tự xác minh được");
        // sửa 1 byte -> phải hỏng
        byte[] sb = Files.readAllBytes(signed.toPath());
        sb[100] ^= 1;
        File bad = tmp.resolve("bad.apk").toFile();
        Files.write(bad.toPath(), sb);
        check(!ApkSigner.verify(bad), "sửa 1 byte -> chữ ký fail");
        Files.copy(signed.toPath(), Paths.get("/tmp/clonex_signed.apk"), StandardCopyOption.REPLACE_EXISTING);
        System.out.println("TẤT CẢ OK");
    }

    static void check2(boolean c, String m) { if (!c) throw new AssertionError(m); }
}
