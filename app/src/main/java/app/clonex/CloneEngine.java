package app.clonex;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.content.pm.SigningInfo;
import android.content.res.Resources;
import android.os.Build;
import android.util.Base64;

import app.clonex.core.ApkRewriter;
import app.clonex.core.ApkSigner;
import app.clonex.core.ManifestPatcher;
import app.clonex.core.PatchSpec;
import app.clonex.core.Zip;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Bước 1-3: trích APK -> vá manifest + đổi package -> chèn payload -> ký lại. */
final class CloneEngine {
    interface Progress { void onStep(String msg); }

    private static final String KS_PASS = "clonex-local";

    private CloneEngine() {}

    static List<File> build(Context ctx, CloneOptions o, Progress p) throws Exception {
        PackageManager pm = ctx.getPackageManager();
        ApplicationInfo ai = pm.getApplicationInfo(o.pkg, 0);
        List<String> srcs = new ArrayList<>();
        srcs.add(ai.sourceDir);
        if (ai.splitSourceDirs != null) srcs.addAll(Arrays.asList(ai.splitSourceDirs));

        File dir = new File(ctx.getCacheDir(), "build/" + o.newPackage());
        deleteRecursive(dir);
        if (!dir.mkdirs()) throw new IllegalStateException("Không tạo được thư mục build");

        p.onStep("Đọc khóa ký…");
        KeyStore ks = KeyStore.getInstance("PKCS12");
        try (InputStream is = ctx.getAssets().open("clonex.p12")) { ks.load(is, KS_PASS.toCharArray()); }
        PrivateKey key = (PrivateKey) ks.getKey("clonex", KS_PASS.toCharArray());
        X509Certificate cert = (X509Certificate) ks.getCertificate("clonex");

        byte[] payload = readAsset(ctx, "payload.dex");
        String sigB64 = o.sigSpoof ? originalSignature(pm, o.pkg) : "";
        byte[] cfg = o.payloadJson(sigB64).toString().getBytes(StandardCharsets.UTF_8);

        PatchSpec spec = new PatchSpec();
        spec.origPackage = o.pkg;
        spec.newPackage = o.newPackage();
        spec.suffix = o.suffix();
        spec.label = o.label;
        spec.resizable = o.resizable();
        spec.multiWindow = o.multiWindow;
        spec.multiResume = o.multiResume;
        spec.pip = o.pip;

        ManifestPatcher.AttrIds ids = name -> Resources.getSystem().getIdentifier(name, "attr", "android");

        List<File> out = new ArrayList<>();
        for (int i = 0; i < srcs.size(); i++) {
            String tag = (i + 1) + "/" + srcs.size();
            p.onStep("Vá manifest & đóng gói " + tag + "…");
            File src = new File(srcs.get(i));
            byte[] manifest;
            try (Zip.In z = new Zip.In(src)) { manifest = z.read("AndroidManifest.xml"); }
            if (manifest == null) throw new IllegalStateException("APK thiếu AndroidManifest.xml: " + src.getName());
            ManifestPatcher.Result r = ManifestPatcher.patch(manifest, spec, ids);

            File unsigned = new File(dir, "u" + i + ".apk");
            File signed = new File(dir, i == 0 ? "base.apk" : "split" + i + ".apk");
            ApkRewriter.rewrite(src, unsigned, r.manifest, r.base ? payload : null, r.base ? cfg : null);

            p.onStep("Ký APK " + tag + "…");
            ApkSigner.sign(unsigned, signed, key, cert);
            if (!unsigned.delete()) unsigned.deleteOnExit();
            if (!ApkSigner.verify(signed)) throw new IllegalStateException("Chữ ký không hợp lệ: " + signed.getName());
            out.add(signed);
        }
        return out;
    }

    @SuppressWarnings("deprecation")
    private static String originalSignature(PackageManager pm, String pkg) {
        try {
            Signature[] sigs;
            if (Build.VERSION.SDK_INT >= 28) {
                PackageInfo pi = pm.getPackageInfo(pkg, PackageManager.GET_SIGNING_CERTIFICATES);
                SigningInfo si = pi.signingInfo;
                sigs = si == null ? null : si.getApkContentsSigners();
            } else {
                sigs = pm.getPackageInfo(pkg, PackageManager.GET_SIGNATURES).signatures;
            }
            if (sigs == null || sigs.length == 0) return "";
            return Base64.encodeToString(sigs[0].toByteArray(), Base64.NO_WRAP);
        } catch (Throwable t) {
            return "";
        }
    }

    private static byte[] readAsset(Context c, String name) throws Exception {
        try (InputStream is = c.getAssets().open(name)) {
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = is.read(buf)) > 0) bo.write(buf, 0, n);
            return bo.toByteArray();
        }
    }

    private static void deleteRecursive(File f) {
        File[] kids = f.listFiles();
        if (kids != null) for (File k : kids) deleteRecursive(k);
        //noinspection ResultOfMethodCallIgnored
        f.delete();
    }
}
