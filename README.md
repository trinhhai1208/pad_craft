# PadCraft Studio

Ứng dụng Android cá nhân để tùy biến **Widget**, **Icon 1x1** và **Hình nền** cho máy tính bảng **Xiaomi Pad (HyperOS / MIUI Pad)** theo phong cách pastel "Sky Meadow & Chibi".

Mục tiêu: APK siêu nhẹ (~3–6 MB), không quảng cáo, chạy offline (trừ thời tiết), build và cài hoàn toàn bằng dòng lệnh — không cần Android Studio.

## Tính năng

- **Widget Studio** — thiết kế widget dạng WYSIWYG rồi ghim lên Home Screen:
  - Đồng hồ số (`TextClock`, 6 họ font hệ thống) và đồng hồ kim (`AnalogClock`), chạy trên Launcher gần như không tốn pin
  - Ảnh + trích dẫn, Thời tiết (Open-Meteo, không cần API key), Lịch / Pin
  - Đếm ngược, Thói quen hôm nay (chạm góc ＋ để +1, tự về 0 lúc nửa đêm), Tuần này, Nhạc mood, Khung Polaroid, Bong bóng phím tắt (mở Wi-Fi / âm lượng / độ sáng... trong Cài đặt)
  - 4 mood theo theme mẫu: Bầu Trời Hoa Cỏ, Dã Ngoại Dâu Tây, Đêm Sao Mộng Mơ, Gió Hoa Anh Đào
  - Tự đổi bố cục khi xoay màn hình hoặc resize widget
  - Chỉnh sửa lại widget đã ghim qua `WidgetConfigActivity`
- **Icon Studio** — tạo icon 1x1 không badge (24 icon Sky Meadow có sẵn, tự khớp icon theo app đã cài) và ghim hàng loạt theo hàng đợi tuần tự
- **Wallpaper Studio** — đặt hình nền 2 chiều (16:10 ngang & 10:16 dọc) với vùng an toàn, hoặc hình nền bầu trời sinh tự động
- **Backup** — xuất / nhập Theme Pack `.zip` (chống Zip Slip)
- **HyperOS** — checklist cấu hình quyền Autostart, ghim widget, shortcut…
- Tự khôi phục widget sau khi khởi động lại máy hoặc cập nhật APK

## Tech stack

| Thành phần | Công nghệ |
| --- | --- |
| Ngôn ngữ / SDK | Kotlin 2.0, `minSdk 31`, `compileSdk`/`targetSdk 35`, JDK 17 |
| UI | Jetpack Compose + Material 3 (giao diện 3 cột cho tablet) |
| Widget | `AppWidgetProvider` + `RemoteViews` + Canvas, ảnh truyền qua `RenderCacheProvider` (Content URI) |
| Lưu trữ | `kotlinx.serialization` JSON + `AtomicFile` (không dùng Room) |
| Chạy nền | `JobScheduler`, `AlarmManager`, `BroadcastReceiver` (không dùng WorkManager) |
| Mạng | `HttpsURLConnection` + Open-Meteo |
| Build | Gradle Wrapper + R8 (minify & shrink resources) |

## Cấu trúc thư mục

```
app/src/main/java/com/personal/padcraft/
├── data/        # model (JSON schema), network (Open-Meteo), storage (repository, asset store)
├── domain/      # pack (ThemePackManager), renderer (widget/icon/wallpaper renderers)
├── system/      # lifecycle (boot, day change, weather job), widget (providers, pin queue)
└── ui/          # Compose screens: studio/{widget,icon,wallpaper}, backup, hyperos, navigation
app/src/test/    # Unit test (JUnit 4, Robolectric)
assets/themes/   # Bản thiết kế gốc của 4 theme mẫu (sky_meadow_chibi, strawberry_picnic, starry_dream, sakura_breeze) + theme_pack.json
docs/            # Tài liệu kiến trúc, kế hoạch triển khai, credits
tools/           # slice_theme_assets.py — cắt design sheet thành drawable WebP
```

## Yêu cầu

- JDK 17
- Android SDK command-line tools (mặc định `C:\AndroidSDK` hoặc biến `ANDROID_HOME`) với:
  ```powershell
  sdkmanager "platforms;android-35" "build-tools;35.0.0" "platform-tools"
  ```
- File `local.properties` trỏ tới SDK (`sdk.dir=C\:\\AndroidSDK`) — file này không được commit
- Thiết bị Android 12+ đã bật USB Debugging (và *Install via USB* trên Xiaomi)

## Build & cài đặt

### Debug

Build, cài qua ADB và mở app (package `com.personal.padcraft.debug`):

```powershell
.\deploy.bat
```

Hoặc chỉ build:

```powershell
.\gradlew.bat assembleDebug
```

### Release

1. Tạo keystore một lần, đặt **ngoài** thư mục dự án và backup cẩn thận (mất keystore thì không thể cài đè bản mới):

   ```powershell
   keytool -genkeypair -v -keystore D:\keys\padcraft-release.jks -keyalg RSA -keysize 2048 -validity 10000 -alias padcraft
   ```

2. Khai báo thông tin ký trong `%USERPROFILE%\.gradle\gradle.properties`:

   ```properties
   PADCRAFT_STORE_FILE=D:\\keys\\padcraft-release.jks
   PADCRAFT_STORE_PASSWORD=...
   PADCRAFT_KEY_ALIAS=padcraft
   PADCRAFT_KEY_PASSWORD=...
   ```

3. Chạy test, build APK R8, kiểm tra chữ ký, cài và mở app:

   ```powershell
   .\deploy-release.bat
   ```

## Kiểm thử

```powershell
.\gradlew.bat testDebugUnitTest
```

Render ảnh snapshot của các widget trên JVM (tùy chọn, mặc định bị bỏ qua):

```powershell
$env:RENDER_WIDGETS = "1"; .\gradlew.bat testDebugUnitTest --tests WidgetRenderSnapshotTest
```

## Tài nguyên theme

Drawable trong `app/src/main/res/drawable-nodpi/` được cắt từ các design sheet trong `assets/themes/sky_meadow_chibi/` bằng:

```powershell
python tools/slice_theme_assets.py
```

(cần Pillow). Nguồn gốc và giấy phép tài nguyên xem tại [docs/asset_credits.md](docs/asset_credits.md).

## Tài liệu

- [Kiến trúc & đặc tả hệ thống](docs/padcraft_architecture_docs.md)
- [Kế hoạch triển khai](docs/padcraft_implementation_plan.md)
- [Review tài liệu](docs/padcraft_docs_review.md)
- [Asset credits](docs/asset_credits.md)

## Lưu ý

Đây là ứng dụng cá nhân, không phát hành công khai. Một số icon (`icon_sky_facebook`, `instagram`, `youtube`, `tiktok`) là bản vẽ lại logo thương hiệu bên thứ ba — cần gỡ bỏ trước khi phát hành công khai.
