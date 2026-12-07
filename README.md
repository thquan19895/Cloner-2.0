# CloneX – nhân bản ứng dụng (kiểu App Cloner)

Cơ chế giống App Cloner: **đóng gói lại APK ngay trên máy**, không ảo hóa.

1. Trích APK (base + split) của app được chọn.
2. Vá `AndroidManifest.xml` nhị phân: đổi package thành `<gốc>.cloneN`, viết đầy đủ tên lớp,
   đổi `authorities` / permission tự khai báo, bỏ `sharedUserId`, đổi nhãn.
   Package mới ⇒ Android cấp **thư mục dữ liệu riêng** cho bản sao.
3. Chèn `payload.dex` (module `:payload`) làm `classes(N+1).dex` cùng `assets/cloner_config.json`.
   Provider `PayloadProvider` (initOrder cao nhất) chạy trước `Application.onCreate` và cài các hook.
4. Ký lại (APK Signature Scheme v2, zipalign tự làm) và cài bằng `PackageInstaller`.

## Tùy chọn hiển thị (giống màn hình App Cloner)
| Mục | Cách làm |
|---|---|
| Khóa xoay | `setRequestedOrientation` mỗi Activity |
| Ngôn ngữ | ép `Locale` + `updateConfiguration` |
| Giữ màn hình bật | `FLAG_KEEP_SCREEN_ON` |
| Thay thế văn bản | quét cây view 350 ms/lần, thay `TextView` (không dùng cho game/WebView) |
| Sửa đổi xem | ẩn/hiện/bật/tắt/tô sáng view theo id, văn bản, lớp |
| Ứng dụng nổi | tự mở lại Activity trong cửa sổ freeform |
| Cửa sổ tự do | `resizeableActivity=true`, bỏ min/maxAspectRatio |
| Hỗ trợ đa cửa sổ | metadata Samsung/LG + `resizeableActivity` |
| Đa cửa sổ không tạm dừng | `android.allow_multiple_resumed_activities` |
| Hỗ trợ ảnh-trong-ảnh | `supportsPictureInPicture` + thông báo vào PiP |
| Giả chữ ký gốc (thử nghiệm) | Proxy `IPackageManager` (có thể bị hidden-API chặn) |

## Cửa sổ nổi nhiều cửa sổ, thu phóng được
- **Dock nổi** (`DockService`): bong bóng kéo thả, chạm để chọn bản sao ⇒ mở thêm một cửa sổ tự do
  (mỗi lần là một task mới, xếp lệch nhau).
- Thu phóng/kéo thả do hệ thống freeform đảm nhiệm. Cần bật freeform:
  - Tùy chọn nhà phát triển: *Cho phép cửa sổ tự do* + *Buộc ứng dụng đổi kích thước được*, hoặc
  - `adb shell pm grant app.clonex android.permission.WRITE_SECURE_SETTINGS`
    rồi bấm "Bật" trong màn **Cài đặt cửa sổ nổi** của app, khởi động lại máy.
- `setLaunchWindowingMode` là API ẩn; bị chặn thì tự rơi về `setLaunchBounds` rồi mở thường.

## Build
1. Mở thư mục này bằng **Android Studio** (Koala trở lên, JDK 17). Studio tự tải Gradle/AGP.
2. Build `:app` (task `copyPayloadDex` tự build `:payload` và chép `payload.dex` vào assets).
3. Cài, vào **Cài đặt** cấp quyền cài app không rõ nguồn + hiển thị trên ứng dụng khác.

Khóa ký `app/src/main/assets/clonex.p12` là khóa **cục bộ tự sinh** (mật khẩu `clonex-local`),
dùng chung cho mọi bản sao. Đổi bằng `keytool` nếu muốn khóa riêng.

## Kiểm tra lõi trên JVM thường
```
javac -d out app/src/main/java/app/clonex/core/*.java core-test/CoreSelfTest.java
java -cp out CoreSelfTest        # chạy từ thư mục gốc dự án
```
Test: round-trip Axml, vá manifest, zip/zipalign, ghi lại APK, ký + xác minh chữ ký v2.

## Giới hạn (giống App Cloner)
- App kiểm tra chữ ký/Play Integrity (ngân hàng, game anti-cheat), đăng nhập Google/Facebook có thể lỗi.
- Android 14+ chặn cài app có `targetSdk` thấp và siết hidden API.
- App dùng `sharedUserId`, hoặc `android:process` riêng với native thư viện cứng theo package, có thể hỏng.
- Phần UI/payload chưa được biên dịch & chạy thử trên thiết bị thật trong môi trường tạo ra dự án.
