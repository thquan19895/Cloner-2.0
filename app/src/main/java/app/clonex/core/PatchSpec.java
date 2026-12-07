package app.clonex.core;

/** Thông số vá manifest cho một bản sao. */
public final class PatchSpec {
    public String origPackage, newPackage, suffix, label;
    /** Ép mọi activity đổi kích thước được (cửa sổ tự do), bỏ giới hạn tỉ lệ khung hình. */
    public boolean resizable;
    /** Metadata đa cửa sổ của Samsung/LG. */
    public boolean multiWindow;
    /** Nhiều activity cùng ở trạng thái resumed (Android 10+). */
    public boolean multiResume;
    /** supportsPictureInPicture=true cho mọi activity. */
    public boolean pip;
    /** Chèn provider khởi tạo payload (chỉ áp dụng cho APK gốc, không phải split). */
    public boolean injectPayload = true;
}
