package app.clonex.payload;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.util.Base64;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

/**
 * THỬ NGHIỆM - giả chữ ký gốc: bọc IPackageManager bằng Proxy để getPackageInfo(...)
 * của chính app trả về chữ ký của APK gốc. Dựa vào field ẩn nên có thể bị Android chặn
 * (hidden API); khi đó hook tự bỏ qua và app chạy như thường.
 */
final class SigSpoof {
    private SigSpoof() {}

    static void install(Context ctx, String sigB64, final String origPkg, final String newPkg) {
        if (sigB64 == null || sigB64.isEmpty()) return;
        try {
            final byte[] sig = Base64.decode(sigB64, Base64.DEFAULT);
            PackageManager pm = ctx.getPackageManager(); // đảm bảo sPackageManager đã khởi tạo

            Class<?> at = Class.forName("android.app.ActivityThread");
            Field sf = at.getDeclaredField("sPackageManager");
            sf.setAccessible(true);
            final Object real = sf.get(null);
            Class<?> ipm = Class.forName("android.content.pm.IPackageManager");

            Object proxy = Proxy.newProxyInstance(SigSpoof.class.getClassLoader(), new Class<?>[]{ipm},
                    (p, m, args) -> {
                        Object res;
                        try {
                            res = m.invoke(real, args);
                        } catch (InvocationTargetException e) {
                            throw e.getCause();
                        }
                        if (m.getName().equals("getPackageInfo") && res instanceof PackageInfo
                                && args != null && args.length > 0 && args[0] instanceof String
                                && (args[0].equals(newPkg) || args[0].equals(origPkg))) {
                            ((PackageInfo) res).signatures = new Signature[]{new Signature(sig)};
                        }
                        return res;
                    });
            sf.set(null, proxy);

            Field mpm = pm.getClass().getDeclaredField("mPM");
            mpm.setAccessible(true);
            mpm.set(pm, proxy);
        } catch (Throwable t) {
            android.util.Log.w(Hooks.TAG, "sigspoof unavailable: " + t);
        }
    }
}
