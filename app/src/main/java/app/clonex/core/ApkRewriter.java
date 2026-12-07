package app.clonex.core;

import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Đóng gói lại APK: thay manifest, bỏ chữ ký cũ, chèn dex payload và file cấu hình. */
public final class ApkRewriter {
    private static final Pattern DEX = Pattern.compile("classes(\\d*)\\.dex");
    private static final Pattern OLD_SIG = Pattern.compile("META-INF/[^/]+\\.(SF|RSA|DSA|EC)", Pattern.CASE_INSENSITIVE);

    private ApkRewriter() {}

    public static final String CONFIG_ENTRY = "assets/cloner_config.json";

    /**
     * @param payloadDex dex payload (null nếu không chèn)
     * @param config     JSON cấu hình cho payload (null nếu không chèn)
     */
    public static void rewrite(File src, File dst, byte[] manifest, byte[] payloadDex, byte[] config) throws IOException {
        try (Zip.In in = new Zip.In(src);
             Zip.Out out = new Zip.Out(new BufferedOutputStream(new FileOutputStream(dst), 1 << 16))) {
            int dexCount = 0;
            for (Zip.Entry e : in.entries) {
                Matcher m = DEX.matcher(e.name);
                if (m.matches()) dexCount = Math.max(dexCount, m.group(1).isEmpty() ? 1 : Integer.parseInt(m.group(1)));
            }
            for (Zip.Entry e : in.entries) {
                String n = e.name;
                if (n.endsWith("/") || n.equals("META-INF/MANIFEST.MF") || OLD_SIG.matcher(n).matches()) continue;
                if (n.equals(CONFIG_ENTRY)) continue;
                if (n.equals("AndroidManifest.xml")) { out.addBytes(n, manifest, true); continue; }
                out.addRaw(e, in);
            }
            if (payloadDex != null) out.addBytes("classes" + (dexCount + 1) + ".dex", payloadDex, true);
            if (config != null) out.addBytes(CONFIG_ENTRY, config, true);
            out.finish();
        }
    }
}
