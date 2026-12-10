# Debloat – gỡ app hệ thống Android 9 trở xuống

App gỡ (disable cho user 0) các app hệ thống, có thể khôi phục lại. **Cần root.**

## Tải APK
- Vào tab **Actions** → chọn lần build mới nhất → tải artifact `Debloat-apk`.
- Hoặc vào **Releases** (khi đã tạo tag `v1.0`, ...).

## Build
Chạy tự động bằng GitHub Actions. Build local: mở bằng Android Studio → Build APK.

## Tính năng
- Liệt kê & tìm app hệ thống
- Gỡ: `pm uninstall -k --user 0`
- Khôi phục: `pm install-existing`
- Chặn gỡ các gói lõi (SystemUI, Phone, Settings, Play Services...)

## Cảnh báo
Gỡ nhầm app hệ thống có thể gây lỗi máy. Dùng có trách nhiệm.
