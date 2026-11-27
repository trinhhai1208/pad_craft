# Kế hoạch Triển khai & Cấu trúc Dự án — PadCraft Studio

> [!NOTE]
> Tài liệu này cụ thể hóa lộ trình xây dựng **PadCraft Studio** dựa trên đặc tả tại [padcraft_architecture_docs.md](padcraft_architecture_docs.md). Toàn bộ quá trình phát triển được chia thành **6 Phase** (kèm một bước **Spike kiểm chứng HyperOS** ngay sau Phase 1), biên dịch và kiểm thử hoàn toàn bằng dòng lệnh (**Gradle Wrapper + JDK 17 + `C:\AndroidSDK`**) mà không cần cài đặt Android Studio.

---

## 1. Mục tiêu & Nguyên tắc Triển khai

1. **Thiết bị mục tiêu**: Xiaomi Pad chạy HyperOS / MIUI Pad (`minSdk = 31` / Android 12+, `compileSdk = 35`, `targetSdk = 35`).
2. **Cam kết dung lượng**: File `app-release.apk` sau khi nén R8 nằm gọn trong ngưỡng **3.0 – 6.0 MB**.
3. **Zero-IDE Workflow**: Mọi bước từ khởi tạo project, tải dependency, build Debug/Release, ký số `.jks` đến cài đặt và đọc log trên Xiaomi Pad đều chạy qua PowerShell CLI.
4. **Kiểm chứng từng bước (Incremental Delivery)**: Kết thúc mỗi Phase đều xuất được APK chạy ổn định và **unit test xanh** trước khi sang Phase tiếp theo.
5. **Rủi ro lớn kiểm chứng trước**: Những giả định phụ thuộc HyperOS Launcher (widget 1x1, `requestPinAppWidget`, Content URI, `AnalogClock.setDial`) được thử trên máy thật ngay ở Spike sau Phase 1, không để đến Phase 5.

---

## 2. Cấu trúc Thư mục Mã nguồn Dự kiến

```text
d:\HaiTNDev\theme_custom\
├── docs/
│   ├── padcraft_architecture_docs.md      # Tài liệu Kiến trúc & Đặc tả Hệ thống
│   ├── padcraft_implementation_plan.md    # Kế hoạch Triển khai & Cấu trúc Dự án (file này)
│   ├── hyperos_spike_results.md           # Kết quả bước Spike trên máy thật (tạo sau Spike)
│   └── asset_credits.md                   # Nguồn & giấy phép của font và sticker đóng gói
├── tools/
│   └── slice_theme_assets.py              # Cắt sheet thiết kế assets/themes/* thành WebP trong suốt + launcher icon (Pillow)
├── gradle/
│   ├── libs.versions.toml                 # Quản lý tập trung phiên bản thư viện tối giản
│   └── wrapper/                           # Gradle Wrapper 8.11.1 (sinh bằng bản Gradle 8.5 có sẵn của cam-hud)
├── gradlew.bat                            # Script build trên Windows PowerShell
├── deploy.bat                             # Script 1 chạm Build Debug + adb install -r + Launch (package .debug)
├── deploy-release.bat                     # Script Test + Build Release R8 + Kiểm tra size/chữ ký + adb install -r + Launch
├── settings.gradle.kts
├── build.gradle.kts
├── gradle.properties                      # Cấu hình -Xmx1536m, Non-transitive R (không chứa mật khẩu ký)
├── local.properties                       # sdk.dir=C\:\\AndroidSDK (git-ignored)
├── .gitignore                             # local.properties, *.jks, *.keystore, build/, .gradle/
└── app/
    ├── build.gradle.kts                   # AGP 8.7.x, compileSdk 35, minSdk 31, R8, debug applicationIdSuffix ".debug"
    ├── proguard-rules.pro                 # Gần như trống (serialization đã kèm consumer rules)
    └── src/
      ├── test/java/com/personal/padcraft/ # Unit test JVM, Kotlin thuần (SizeResolver, Serialization, Zip Slip, ColorHex, AssetRef, Queue)
      ├── debug/res/values/strings.xml     # app_name = "PadCraft (Debug)"
      └── main/
        ├── AndroidManifest.xml            # Khai báo <queries>, Activities, WidgetProviders, Receivers, RenderCacheProvider, JobService
        ├── java/com/personal/padcraft/
        │   ├── PadCraftApp.kt             # Application class nhẹ (singleton Repository + CoroutineScope dùng chung)
        │   ├── data/
        │   │   ├── model/
        │   │   │   ├── WidgetConfig.kt    # Model cấu hình chung của Widget
        │   │   │   ├── WidgetSpec.kt      # Sealed interface đa hình (Clock, Quote, Weather, Calendar...)
        │   │   │   ├── CustomIconConfig.kt# Model Icon 1x1 (targetPackage + targetActivity)
        │   │   │   ├── PlacedWidget.kt    # Mapping appWidgetId <-> targetId + kích thước 2 chiều
        │   │   │   ├── WeatherCache.kt    # Model cache thời tiết offline
        │   │   │   └── ThemeManifest.kt   # Metadata phiên bản gói backup .zip
        │   │   ├── storage/
        │   │   │   ├── ConfigJsonRepository.kt # Đọc/ghi JSON an toàn với Mutex + AtomicFile
        │   │   │   ├── AssetFileStore.kt  # Nén ảnh .webp/.png bằng ImageDecoder, lưu .ttf, dọn rác
        │   │   │   ├── AssetRef.kt        # Quy ước ref "builtin:<tên>" / "media/<file>" (Kotlin thuần)
        │   │   │   └── ColorHexParser.kt  # "#AARRGGBB" <-> Int bằng Kotlin thuần (không gọi android.graphics.Color)
        │   │   └── network/
        │   │       └── OpenMeteoClient.kt # Gọi Geocoding & Forecast bằng HttpsURLConnection thuần
        │   ├── domain/
        │   │   ├── renderer/
        │   │   │   ├── WidgetSizeResolver.kt         # Đọc options (MIN/MAX, OPTION_APPWIDGET_SIZES) -> kích thước px ngang/dọc
        │   │   │   ├── BotanicalDecorationDrawer.kt  # Vẽ mây, đồi cỏ, lá, sao, viền sticker bằng Canvas/Path (0 KB)
        │   │   │   ├── WidgetBitmapRenderer.kt       # Vẽ Canvas nền/chữ, ghi render cache & tạo Dual-Orientation RemoteViews
        │   │   │   ├── AnalogClockIconFactory.kt     # Sinh ảnh mặt hoa/vòng lá & kim cho AnalogClock API 31+
        │   │   │   ├── IconBitmapRenderer.kt         # Render Icon 1x1 Chibi / Auto-Frame Pastel (256x256px)
        │   │   │   ├── ProceduralWallpaperGenerator.kt # Sinh hình nền bầu trời mây cỏ đồng bộ bảng màu
        │   │   │   └── WallpaperCropEngine.kt        # Ảnh nền vuông theo độ phân giải thật + khung 16:10 & 10:16, setStream
        │   │   └── pack/
        │   │       └── ThemePackManager.kt     # Đóng gói & giải nén .zip an toàn (chống Zip Slip)
        │   ├── system/
        │   │   ├── widget/
        │   │   │   ├── PadCraftWidgetProvider.kt # Quản lý vòng đời Widget chính (goAsync + IO)
        │   │   │   ├── IconWidgetProvider.kt     # Quản lý vòng đời Icon 1x1 mở thẳng Activity đích
        │   │   │   ├── PinSuccessReceiver.kt     # Xử lý callback ghim chống Race Condition (FLAG_MUTABLE, requestCode riêng)
        │   │   │   ├── BatchPinCoordinator.kt    # Hàng đợi ghim tuần tự (token + SharedFlow, chống tiến 2 lần)
        │   │   │   └── RenderCacheProvider.kt    # ContentProvider chỉ đọc phục vụ ảnh render cho Launcher
        │   │   └── lifecycle/
        │   │       ├── BootReceiver.kt           # Dự phòng sau Reboot / Update APK + đồng bộ lại placed.json
        │   │       ├── WeatherSyncJob.kt         # JobService thời tiết 60 phút/lần (schedule/cancel theo placed.json)
        │   │       ├── DayChangeReceiver.kt      # Alarm 0h + TIME_SET/TIMEZONE_CHANGED vẽ lại widget Lịch
        │   │       └── HyperOsHelper.kt          # Mở nhanh màn hình quyền của com.miui.securitycenter
        │   └── ui/
        │       ├── MainActivity.kt               # Màn hình chính Adaptive 3-cột cho Xiaomi Pad
        │       ├── WidgetConfigActivity.kt       # Màn hình chọn/sửa lại mẫu khi nhấn giữ Widget
        │       ├── theme/                        # Material 3 Theme tối ưu cho màn hình lớn Tablet
        │       ├── navigation/
        │       │   └── PadCraftShell.kt          # Bố cục Navigation Rail + Live Canvas + Inspector
        │       ├── studio/
        │       │   ├── widget/                   # UI thiết kế Widget & quản lý thư viện mẫu
        │       │   ├── icon/                     # UI chọn App, đổi Icon 1x1 & chạy Batch Queue
        │       │   └── wallpaper/                # UI căn chỉnh Hình nền Safe-Zone ngang/dọc
        │       ├── backup/
        │       │   └── BackupPackScreen.kt       # UI Xuất / Nhập gói giao diện .zip
        │       └── hyperos/
        │           └── HyperOsChecklistScreen.kt # UI hướng dẫn bật Autostart, Pin & Shortcut
        └── res/
            ├── drawable/                  # Vector XML: huy hiệu góc, sticker thời tiết, placeholder
            ├── drawable-nodpi/            # WebP cắt từ sheet thiết kế: 6 sticker Chibi, 24 icon Sky Meadow, layer launcher icon (~380 KB)
            ├── mipmap-anydpi-v26/         # ic_launcher / ic_launcher_round (adaptive icon)
            ├── layout/                    # XML RemoteViews (1 layout/font TextClock, AnalogClock, Canvas, Icon 1x1, Placeholder)
            ├── values/                    # strings.xml, themes.xml (Warm Cream #FFFBF4 / Dreamy Night #171C2B)
            └── xml/                       # padcraft_widget_info.xml, icon_widget_info.xml
```

---

## 3. Lộ trình Triển khai Chi tiết (6 Phases)

```mermaid
flowchart LR
    P1["Phase 1\nKhung Gradle CLI\n& R8 Skeleton"] --> S1["Spike\nKiểm chứng\nHyperOS Launcher"]
    S1 --> P2["Phase 2\nData Layer, JSON\n& Asset Store"]
    P2 --> P3["Phase 3\nWidget Engine\n& HyperOS Provider"]
    P3 --> P4["Phase 4\nUI Studio 3-Cột\n& Widget Editor"]
    P4 --> P5["Phase 5\nIcon 1x1 Queue\n& Wallpaper 2 Chiều"]
    P5 --> P6["Phase 6\nThời tiết, Backup .zip\n& Tinh chỉnh APK"]
```

---

### Phase 1: Khởi tạo Khung Dự án Gradle CLI, Keystore & R8 Skeleton
* **Mục tiêu**: Dựng bộ khung Android chuẩn chỉ bằng CLI, kết nối với `C:\AndroidSDK` và JDK 17 sẵn có trên máy.
* **Hạng mục thực hiện**:
  1. Cài thêm `platforms;android-35` + `build-tools;35.0.0` bằng `sdkmanager` (xem mục 8.1 tài liệu kiến trúc).
  2. **Bootstrap Gradle Wrapper**: dùng bản Gradle 8.5 có sẵn trong `%USERPROFILE%\.gradle\wrapper\dists\gradle-8.5-bin\` (do `cam-hud` đã tải) **chỉ để sinh wrapper** cho bản mới: `gradle wrapper --gradle-version 8.11.1` (xem mục 8.1 tài liệu kiến trúc). **Không** dùng lại bộ Gradle 8.5 + AGP 8.2.2 + Kotlin 1.9 của `cam-hud` vì không hỗ trợ `compileSdk 35` và plugin Compose của Kotlin 2.x. Sau đó tạo `deploy.bat` và `deploy-release.bat` theo mẫu `cam-hud\deploy.bat` (đã chỉnh package `.debug`).
  3. Tạo `settings.gradle.kts`, `gradle.properties` (`-Xmx1536m`, không chứa mật khẩu), `local.properties` (`sdk.dir=C\:\\AndroidSDK`) và `.gitignore` (`local.properties`, `*.jks`, `*.keystore`, `build/`, `.gradle/`).
  4. Cấu hình `gradle/libs.versions.toml` với tập thư viện tối giản nhất: AGP 8.7.x, Kotlin 2.x, plugin `kotlin.plugin.compose` + `kotlin.plugin.serialization`, Compose BOM (chỉ lấy `ui`, `foundation`, `material3`), `activity-compose`, `core-ktx`, `kotlinx-serialization-json`, `kotlinx-coroutines-android`, `junit` (test). **Không** thêm `work-runtime`.
  5. Thiết lập `app/build.gradle.kts` (`minSdk = 31`, `compileSdk = 35`, `targetSdk = 35`, R8 + shrinkResources, `debug { applicationIdSuffix = ".debug" }`) với `signingConfigs.release` đọc thông tin ký từ `%USERPROFILE%\.gradle\gradle.properties` và **báo lỗi dừng build** nếu thiếu thuộc tính khi build release.
  6. Tạo keystore ngoài thư mục dự án (`D:\keys\padcraft-release.jks`) và **backup ngay** ra nơi thứ hai.
  7. Dựng `MainActivity` tối giản ("PadCraft Studio Skeleton") để kiểm tra luồng build & đóng gói.
* **Tiêu chí nghiệm thu**:
  * Chạy `.\gradlew.bat assembleDebug assembleRelease testDebugUnitTest` thành công 100% từ PowerShell.
  * `git status` không hiển thị `local.properties`, `.jks` hay mật khẩu.
  * Chạy `.\deploy.bat` rồi `.\deploy-release.bat` liên tiếp trên cùng Xiaomi Pad: cả hai đều cài được (2 app riêng "PadCraft" và "PadCraft (Debug)"), không cần gỡ app.
  * Tạm đổi tên `PADCRAFT_STORE_FILE` → `assembleRelease` dừng với thông báo lỗi rõ ràng.
  * Kiểm tra dung lượng `app-release.apk` nền đạt khoảng **~1.5 – 3.0 MB**.

---

### Spike: Kiểm chứng giả định HyperOS Launcher (1–2 ngày, code thử có thể bỏ đi)
* **Mục tiêu**: Kiểm chứng trên Xiaomi Pad thật những giả định mà toàn bộ kiến trúc dựa vào, **trước khi** đầu tư vào Data Layer và UI.
* **Hạng mục thử nghiệm** (mỗi mục là một provider/nút bấm tối giản trong app Skeleton):
  1. `isRequestPinAppWidgetSupported()` trả về gì; `requestPinAppWidget` có hiện popup không; callback `PinSuccessReceiver` (explicit + `FLAG_MUTABLE`) có nhận đủ `EXTRA_APPWIDGET_ID` + extras riêng hay bị HyperOS nuốt callback (kiểm chứng luôn cơ chế fallback diff `afterIds - beforeIds`); thứ tự `onUpdate` vs callback thực tế.
  2. Launcher HyperOS có cho widget kích thước **1x1** (`minWidth/minHeight` ~ 40dp, `targetCellWidth/Height = 1`), ghim liên tiếp 3 lần có bị nuốt popup không, **độ lệch padding / kích thước hiển thị thực tế của ô Widget 1x1 khi đặt cạnh một App Icon gốc** (cả khi có nhãn chữ và ẩn nhãn bên trong ô 1x1), và bán kính bo góc tối đa của `AppWidgetHostView`.
  3. `setImageViewUri` với `RenderCacheProvider` (`${applicationId}.rendercache`, exported, chỉ đọc): Launcher có hiển thị ảnh ~1.5 triệu px sắc nét không; đổi `version`/`token` trong URI có làm Launcher cập nhật ảnh ngay không.
  4. `AnalogClock` + `setIcon(..., "setDial" / "setHourHand" / "setMinuteHand", Icon.createWithContentUri(...))` với các `slot` URI riêng biệt và kim vẽ trong khung vuông tâm `(size/2, size/2)` hướng 12h có hiển thị và quay đúng tâm không.
  5. `RemoteViews(landscape, portrait)`: xoay máy có đổi bố cục ngay; giá trị `OPTION_APPWIDGET_*` / `OPTION_APPWIDGET_SIZES` thực tế Launcher gửi.
  6. `WallpaperManager.setStream(..., FLAG_LOCK)` có thực sự đổi được màn hình khóa.
* **Tiêu chí nghiệm thu**: Ghi kết quả từng mục vào `docs/hyperos_spike_results.md`. Mục nào thất bại → cập nhật tài liệu kiến trúc (phương án thay thế) **trước khi** sang Phase 2.

---

### Phase 2: Data Layer, Lưu trữ JSON Nguyên tử & Quản lý Tài nguyên
* **Mục tiêu**: Hoàn thiện tầng dữ liệu cục bộ trong `context.filesDir`, đảm bảo an toàn đa luồng và không cần xin quyền bộ nhớ ngoài.
* **Hạng mục thực hiện**:
  1. Định nghĩa toàn bộ `@Serializable` models với cấu hình `Json { ignoreUnknownKeys = true; coerceInputValues = true; encodeDefaults = true }`: `WidgetConfig`, `WidgetSpec` (`DigitalClockSpec` có `fontScale`, `AnalogClockSpec`, `PhotoQuoteSpec`, `WeatherSpec`, `CalendarBatterySpec` dùng enum `CalendarBatteryMode`, cùng các spec mở rộng `CountdownSpec`, `HabitCheckSpec`, `WeekScheduleSpec`, `MusicMoodSpec`, `PolaroidPhotoSpec`, `ControlBubbleSpec` — mỗi subclass/enum có `@SerialName` cố định), enum `DecorPattern` (mặc định `NONE`), `CustomIconConfig` (có `style: IconStyle`, `imageRef`, `showLabel`, `labelColorHex`, `updatedAt`), `PlacedWidget`, `WeatherCache` (lưu dạng `Map` theo key tọa độ `lat,lon` làm tròn 2 chữ số). Mỗi file JSON có `schemaVersion` ở gốc. `themeMoodId` chỉ là nhãn (preset được sao chép vào các trường màu; bộ 4 preset mẫu lưu sẵn trong `assets/themes/`).
  2. Viết `AssetRef` (Kotlin thuần) cho quy ước `stickerRef` / `imageRef` / `cornerBadgeRef`: `builtin:<tên>` và `media/<file>`.
  3. Xây dựng `ConfigJsonRepository` (singleton trong `PadCraftApp`) sử dụng `Mutex` + `AtomicFile` + cache trong bộ nhớ cho `widgets.json`, `icons.json`, `placed.json`, tách biệt rõ thao tác xóa Template và gỡ Instance; hàm `reconcile(existingIds)` đồng bộ `placed.json` với `getAppWidgetIds()`.
  4. Xây dựng `AssetFileStore`: nhập ảnh qua Photo Picker / SAF URI -> giải mã bằng `ImageDecoder` -> hạ độ phân giải hợp lý và nén ra `.webp` (nền widget; sticker import tối đa 512x512) hoặc `.png` `256x256` (icon); sao chép font `.ttf`/`.otf` vào `filesDir/fonts/`; hàm `cleanOrphanAssets()` thu hồi file không còn được tham chiếu bởi bất kỳ trường đường dẫn / ref `media/...` nào trong `widgets.json` **hoặc** `icons.json`. Phần tính tập tham chiếu viết bằng Kotlin thuần để unit test được.
* **Tiêu chí nghiệm thu**:
  * Unit test (Kotlin thuần, không đụng `android.*`): round-trip serialize/deserialize cho mọi `WidgetSpec`, `DecorPattern`, `CalendarBatteryMode`, `IconStyle` (kể cả giá trị lạ / trường lạ từ bản mới), `ColorHexParser`, `AssetRef`, tập tham chiếu của `cleanOrphanAssets()` (không xóa sticker/ảnh import đang được `stickerRef` hoặc `imageRef` dùng).
  * Build bản `Release` (có bật R8) đọc/ghi/cập nhật JSON chính xác trên máy, không bị lỗi mất serializer.

---

### Phase 3: Core Rendering Engine & Hệ thống Widget trên HyperOS
* **Mục tiêu**: Xây dựng trái tim đồ họa của ứng dụng và giải quyết triệt để các giới hạn của `RemoteViews` / HyperOS Launcher trước khi làm UI phức tạp.
* **Hạng mục thực hiện**:
  1. **`WidgetSizeResolver` + `RenderCacheProvider`**: Tính kích thước pixel thật cho 2 hướng từ options của Launcher; render ra `filesDir/render_cache/w<appWidgetId>_<slot>_<version>_<token>.png` (`slot` ∈ `land`, `port`, `dial`, `hour`, `minute`, `icon`), phục vụ qua Content URI chỉ đọc với authority động `${context.packageName}.rendercache`, giữ lại **2 version gần nhất mỗi `(appWidgetId, slot)`** để tránh lỗi IPC bất đồng bộ và `purge` sạch khi xóa widget. Không nhúng Bitmap vào `RemoteViews`.
  2. **`WidgetBitmapRenderer`, `BotanicalDecorationDrawer` & `AnalogClockIconFactory`**:
     * Vẽ nền gradient bầu trời, mây bồng bềnh, đồi cỏ uốn lượn, nhành lá, sao 4 cánh (`✦`) bằng `Canvas`/`Path`; ghép sticker Chibi theo `stickerRef` (`builtin:` → `res/drawable`, `media/` → `filesDir/media/`) và chữ custom `.ttf` cho Quote/Calendar/Battery. Bo góc bằng `clipToOutline` / `setViewOutlinePreferredRadius`; viền sticker trắng vẽ lùi vào trong với **cùng bán kính px** với outline; mọi trang trí của thẻ Widget nằm trong khung.
     * Dựng **1 layout XML cho mỗi font** bo tròn nhúng sẵn của `TextClock` (`CLOCK_DIGITAL`); 12/24h, màu, cỡ chữ (`fontScale`), ẩn/hiện ngày đổi bằng phương thức remotable.
     * Vẽ mặt đồng hồ vòng hoa/cánh hoa và kim nhành lá (khung vuông có trục quay đúng tâm `(size/2, size/2)` hướng 12h) ra các `slot` riêng trong render cache, gắn vào `AnalogClock` bằng `setIcon(..., "setDial" / "setHourHand" / "setMinuteHand", ...)` (`CLOCK_ANALOG`). Mặt nhiều màu → đổi màu bằng cách vẽ lại, không dùng tint.
     * Layout **Placeholder** "Chạm để chọn mẫu" (cũng là `initialLayout`).
     * Đóng gói **Dual-Orientation `RemoteViews(landscapeViews, portraitViews)`**.
  3. **Tích hợp Hệ thống**: `PadCraftWidgetProvider` (`goAsync()` + scope IO dùng chung; `updatePeriodMillis = 1800000` chỉ lọc vẽ lại widget có hiển thị Pin khi `onUpdate` định kỳ; `getPlaced == null` → kiểm tra fallback `PendingPinRequest` diff `appWidgetIds` trước khi hiện Placeholder), `PinSuccessReceiver` (explicit, `FLAG_MUTABLE`, `requestCode` riêng; ghi `placed.json` xong ép vẽ ngay), `BootReceiver` (`BOOT_COMPLETED` + `MY_PACKAGE_REPLACED`, chạy `reconcile`), và `WidgetConfigActivity` (`reconfigurable|configuration_optional`).
* **Tiêu chí nghiệm thu**:
  * Unit test `WidgetSizeResolver` (ánh xạ MIN/MAX → ngang/dọc).
  * Ghim thử widget mẫu ra màn hình Xiaomi Pad: ảnh nền sắc nét ở độ phân giải thật, viền sticker liền mạch ở cả 4 góc (không bị cắt nửa), đồng hồ nhảy giờ chuẩn 0% pin, kim đồng hồ kim quay đúng tâm, xoay ngang ↔ dọc đổi bố cục tức thì không méo ảnh, kéo widget từ danh sách widget (bỏ qua cấu hình) hiện Placeholder thay vì trắng, khởi động lại máy widget tự phục hồi đầy đủ.

---

### Phase 4: Giao diện Studio Adaptive 3-Cột & Trình thiết kế Widget
* **Mục tiêu**: Xây dựng trải nghiệm thiết kế trực quan tối ưu cho màn hình lớn 16:10 của Xiaomi Pad.
* **Hạng mục thực hiện**:
  1. **`PadCraftShell`**: Bật `enableEdgeToEdge()` (chuẩn Android 15 / `targetSdk = 35`) kèm `WindowInsets.safeDrawing` và khoảng đệm tránh cụm nút 3 chấm điều khiển cửa sổ đa nhiệm ở mép trên giữa của Xiaomi Pad HyperOS. Bố cục 3 cột chuẩn Tablet với bảng màu **Kem sữa ấm (`#FFFBF4`) / Đêm (`#171C2B`)** — `NavigationRail` bên trái (chuyển đổi giữa *Widgets*, *Icons 1x1*, *Wallpaper*, *Backup*, *HyperOS Guide*), vùng **Live Preview Canvas** ở giữa (đặt Widget trên nền bầu trời mô phỏng Home Screen, chuyển Ngang/Dọc), và cột **Inspector** bên phải để chỉnh thông số.
  2. **Widget Studio Screen**:
     * Thư viện 4 Mood chủ đề (*Ban mai Pastel Sky*, *Hoàng hôn Peach*, *Vườn Matcha*, *Đêm Đầy sao*) & 5 mẫu Widget cốt lõi (*Cloud Clock*, *Flower Analog Clock*, *Chibi Polaroid Quote*, *Sky Mood Weather*, *Sprout Battery & Petal Calendar*) + tạo mới / nhân bản / xóa mẫu.
     * Bộ chọn màu gradient + viền sticker trắng, bo góc `cornerRadiusDp`, chọn họa tiết `DecorPattern`, gắn sticker Chibi có sẵn hoặc import PNG tách nền, tùy chỉnh thông số riêng cho từng `WidgetSpec` (phân tách rõ trên UI: nạp font `.ttf` ngoài dành cho nhóm widget vẽ `Canvas`, còn `CLOCK_DIGITAL` chọn trong 6 họ font hệ thống — xem `BuiltinClockFonts`). Chọn Mood = sao chép bộ màu vào config; chỉnh tay bất kỳ màu nào → `themeMoodId = "custom"`.
     * ~~Chọn bộ 6 font nhúng~~ → **Đã chốt**: dùng 6 họ font hệ thống Android (đủ dấu tiếng Việt, 0 KB), ghi trong `docs/asset_credits.md` và mục 9.1 tài liệu kiến trúc.
     * Live Preview render trên `Dispatchers.Default` với debounce (~50–100 ms) khi kéo slider.
     * Nút **"Ghim ra màn hình"** và nút **"Cập nhật mọi Widget đang dùng mẫu này"** tức thì.
  3. Hoàn thiện giao diện `WidgetConfigActivity` (có xử lý Edge-to-Edge) khi người dùng nhấn giữ widget ngoài màn hình chính để đổi mẫu.
* **Tiêu chí nghiệm thu**:
  * Mọi chỉnh sửa trên Inspector cập nhật Live Preview theo thời gian thực; không bị thanh trạng thái hay nút 3 chấm cửa sổ của HyperOS che giao diện; widget ngoài Home Screen **giống bản xem trước về bố cục, màu sắc và font**. (Không đặt mục tiêu giống từng pixel: `TextClock`/`AnalogClock` do Launcher vẽ, còn preview do Compose vẽ, nên khử răng cưa và căn chữ có thể lệch nhẹ.)

---

### Phase 5: Icon 1x1 Studio (Batch Queue) & Hình nền Safe-Zone 2 Chiều
* **Mục tiêu**: Hoàn thiện bộ công cụ đồng bộ hóa toàn diện màn hình chính (Icon + Wallpaper) không dính Badge của HyperOS.
* **Hạng mục thực hiện**:
  1. **Icon 1x1 Studio**:
     * Quét danh sách ứng dụng cài trên máy qua `PackageManager` (`<queries>` `MAIN`/`LAUNCHER`), hỗ trợ tìm kiếm nhanh và lấy `ComponentName(packageName, activityName)`.
     * Hỗ trợ 2 chế độ làm đẹp (`IconStyle`): **`DIE_CUT_STICKER`** (sticker Chibi tách nền trên layout nền trong suốt hoàn toàn) hoặc **`AUTO_FRAME`** (đặt icon/ký tự vào khung squircle pastel + viền sticker trắng + huy hiệu hoa/lá/sao ở góc `cornerBadgeRef`), sửa nhãn hiển thị (`displayLabel`, `labelColorHex`) hoặc ẩn nhãn (`showLabel = false`) căn theo thông số padding đo được từ bước Spike.
     * Xây dựng `IconWidgetProvider` gắn `PendingIntent.getActivity(FLAG_IMMUTABLE, requestCode = appWidgetId)` trực tiếp (fallback `getLaunchIntentForPackage` nếu Activity đích không còn) và `BatchPinCoordinator` dẫn dắt người dùng ghim tuần tự từng icon trong danh sách đã chọn (`1/N -> 2/N -> ...`), mỗi phần tử có `token` riêng chống tiến 2 lần và có fallback kiểm tra diff `afterIds - beforeIds` tại `ON_RESUME` nếu HyperOS nuốt callback.
  2. **Wallpaper Studio (Safe-Zone 2 Chiều & Trình sinh Bầu trời)**:
     * Hỗ trợ cả **Import ảnh cá nhân** lẫn **`ProceduralWallpaperGenerator`** (tự sinh nền bầu trời pastel + mây trôi + đồi cỏ đồng bộ màu với bộ Widget đang dùng, tốn 0 KB APK).
     * Giao diện kéo/phóng ảnh trong khung vuông (cạnh = cạnh dài màn hình thật) kèm 2 đường viền trực quan `16:10` (cầm ngang) và `10:16` (cầm dọc).
     * Xuất ảnh qua `WallpaperCropEngine` ra file nén rồi áp dụng bằng `WallpaperManager.setStream()` cho Màn hình chính, Màn hình khóa hoặc Cả hai (theo kết quả Spike về `FLAG_LOCK`).
* **Tiêu chí nghiệm thu**:
  * Unit test `BatchPinCoordinator`: callback đến trước/sau `ON_RESUME`, HyperOS nuốt callback nhưng có ID mới trong `afterIds - beforeIds`, người dùng hủy giữa chừng — mỗi phần tử chỉ tiến đúng 1 lần và không bao giờ bỏ sót icon mồ côi.
  * Icon 1x1 ngoài màn hình không có logo phụ ở góc, chạm mở thẳng app đích tức thì; ghim hàng loạt 5 icon liên tiếp không bị rớt popup, hủy 1 icon giữa chừng thì hàng đợi vẫn tiếp tục đúng; hình nền giữ đúng chủ thể ở cả chiều ngang lẫn chiều dọc.

---

### Phase 6: Thời tiết Offline-First, Theme Pack `.zip`, Checklist HyperOS & Tối ưu APK
* **Mục tiêu**: Hoàn thiện các tiện ích nâng cao, công cụ sao lưu trọn gói và kiểm tra chất lượng bản Release cuối cùng.
* **Hạng mục thực hiện**:
  1. **Thời tiết & Thiết bị**: Viết `OpenMeteoClient` (`HttpsURLConnection`) tìm tọa độ theo tên thành phố (hiển thị danh sách kết quả để chọn) và lấy nhiệt độ/mã thời tiết; `WeatherSyncJob` (`JobScheduler`, 60 phút/lần, cần mạng, `setPersisted`) gom tập tọa độ duy nhất `"{lat2},{lon2}"` cập nhật vào `weather_cache.json` — `schedule()`/`cancel()` theo việc `placed.json` có widget `WEATHER` hay không. Hoàn thiện widget Lịch tháng (`DayChangeReceiver`: alarm 0h + `TIME_SET`/`TIMEZONE_CHANGED`) & Trạng thái Pin (`CALENDAR_BATTERY`).
  2. **Backup / Restore (`.zip`)**: Xây dựng `ThemePackManager` đóng gói `configs/widgets.json`, `configs/icons.json`, `media/`, `fonts/` kèm `manifest.json` ra 1 file `.zip` duy nhất (**không** gồm `placed.json`, `weather_cache.json`, `render_cache/`) và khôi phục an toàn (chống **Zip Slip**, giới hạn dung lượng, kiểm tra `schemaVersion`). Thao tác import chạy qua `Mutex` của `ConfigJsonRepository`, mặc định **Merge theo ID** (hoặc giữ lại mẫu đang có trong `placed.json` khi chọn Replace All), nạp lại cache RAM và ép vẽ lại toàn bộ widget đang ghim.
  3. **HyperOS Checklist UI**: Tích hợp các nút Intent mở thẳng trang cài đặt *Autostart*, *Battery Saver (No restrictions)* và *Home screen shortcuts* của Xiaomi HyperOS.
  4. **Kiểm toán Dung lượng & Hiệu năng**: Rà soát bảng tài nguyên R8 (`mapping.txt`, APK Analyzer qua CLI `apkanalyzer`), kiểm tra độ mượt/tiêu thụ pin thực tế.
* **Tiêu chí nghiệm thu**:
  * Unit test `ThemePackManager` & `importThemePack`: entry `../evil.txt` và đường dẫn tuyệt đối bị từ chối; gói có `placed.json` được bỏ qua; `schemaVersion` cao hơn bị từ chối; chế độ Merge và Replace không làm mất mẫu của các instance đang nằm trong `placed.json`.
  * Xuất/nhập file `.zip` khôi phục nguyên vẹn thư viện mẫu và font chữ, các widget đang ghim ngoài màn hình không bị đứt liên kết; widget Lịch tự sang ngày mới sau 0h; job thời tiết tự tắt khi gỡ widget thời tiết cuối cùng; file `app-release.apk` cuối cùng đạt chuẩn **3.0 – 6.0 MB**, hoạt động bền bỉ qua nhiều ngày trên Xiaomi Pad.

---

## 4. Ngân sách Dung lượng APK Mục tiêu (APK Size Budget)

| Thành phần đóng gói trong `app-release.apk` | Ước tính sau nén R8 | Ghi chú kiểm soát |
| :--- | :--- | :--- |
| **Kotlin Runtime + Coroutines + Serialization** | ~0.7 – 0.9 MB | R8 cắt bỏ toàn bộ hàm không gọi tới. |
| **Jetpack Compose Core + Material 3** | ~1.8 – 2.5 MB | Chỉ lấy module cốt lõi, **cấm** `material-icons-extended`. |
| **AndroidX Core + Activity** | ~0.2 – 0.3 MB | Phục vụ `AtomicFile`, `activity-compose`. Không có WorkManager/Room (lịch nền dùng `JobScheduler` + `AlarmManager` của framework, 0 KB). |
| **Mã nguồn PadCraft Studio (DEX)** | ~0.2 – 0.4 MB | Toàn bộ Engine, Renderer, Providers và Studio UI. |
| **Tài nguyên nhúng (Vector/Sticker Chibi)** | ~0.2 – 0.3 MB | Font `TextClock` dùng họ font hệ thống (0 KB). Vector XML UI + ~14–16 sticker/huy hiệu (6 trang trí, 4 biến thể thời tiết, 4–6 huy hiệu góc; ưu tiên vector, WebP 512px) (~200–300 KB). |
| **Tổng cộng (Release APK, không có native lib)** | **~3.1 – 4.5 MB** (đo thực tế ngày 25/11/2026: **2.80 MB** gồm ~380 KB artwork WebP) | Thấp hơn ngưỡng 3 MB vì không nhúng font — vẫn đạt mục tiêu "siêu nhẹ". |

---

## 5. Quy trình Kiểm tra Nhanh bằng CLI sau mỗi Phase

Mỗi khi hoàn thành một Phase, chạy chuỗi lệnh tiêu chuẩn sau trên PowerShell tại thư mục gốc `d:\HaiTNDev\theme_custom`:

```powershell
# 1. Build Debug + Cài đặt + Mở thẳng App trên Xiaomi Pad bằng 1 lệnh (giống cam-hud):
.\deploy.bat

# 2. Chạy unit test JVM + Build bản Release nén R8 + Kiểm tra size + Cài đặt đè:
.\deploy-release.bat

# Hoặc chạy thủ công từng bước để theo dõi chi tiết:
.\gradlew.bat testDebugUnitTest assembleRelease
Get-Item app\build\outputs\apk\release\app-release.apk | Select-Object Name, @{N="SizeMB";E={[math]::Round($_.Length/1MB, 2)}}
adb install -r app\build\outputs\apk\release\app-release.apk
adb logcat -v time *:S PadCraft:* AndroidRuntime:E
```
