# Tài liệu Kiến trúc & Đặc tả Hệ thống — PadCraft Studio (Xiaomi Pad)

> [!NOTE]
> Tài liệu này đặc tả kiến trúc hoàn chỉnh cho ứng dụng cá nhân **PadCraft Studio** — ứng dụng tùy biến Widget, Icon 1x1 và Hình nền tối ưu cho **Xiaomi Pad (HyperOS / MIUI Pad)** với mục tiêu **APK siêu nhẹ (~3–6 MB)**, không quảng cáo, hoạt động offline (trừ tùy chọn thời tiết), và **build/cài đặt hoàn toàn bằng dòng lệnh (Standalone Android SDK CLI) không cần cài Android Studio**.

---

## 1. Tech Stack & Chiến lược tối ưu APK (3–6 MB)

| Thành phần | Công nghệ lựa chọn | Lý do & Giải pháp tối ưu dung lượng |
| :--- | :--- | :--- |
| **Ngôn ngữ & SDK** | **Kotlin 2.x + `compileSdk = 35` / `targetSdk = 35` / `minSdk = 31`** | Các bản AndroidX & Compose BOM hiện hành yêu cầu `compileSdk >= 35`; giữ 34 sẽ bị khóa ở thư viện đời 2024. Cài thêm một lần: `sdkmanager "platforms;android-35" "build-tools;35.0.0"`. `minSdk = 31` (Android 12+) phủ toàn bộ Xiaomi Pad chạy HyperOS và mở khóa API Widget hiện đại (`setIcon`, `setClipToOutline`, `OPTION_APPWIDGET_SIZES`) không cần code tương thích ngược. |
| **UI App chính** | **Jetpack Compose + Material 3 (Core)** | Giao diện Adaptive 3-cột (Navigation Rail + Live Canvas + Inspector) cho màn ngang 16:10. **Không cài** `material-icons-extended`; chỉ nhúng các Vector `.xml` thực sự dùng. Cần plugin `org.jetbrains.kotlin.plugin.compose` (bắt buộc từ Kotlin 2.0). |
| **Widget Engine** | **`AppWidgetProvider` + `RemoteViews` + `Canvas` + `RenderCacheProvider`** | Nhẹ hơn Glance. `TextClock` (6 họ font hệ thống Android, 0 KB — xem 9.1) và `AnalogClock` (API 31+ `setIcon(..., "setDial", ...)`) để đồng hồ chạy **0% pin** trên Launcher. Ảnh do `Canvas` vẽ được **ghi ra file và truyền bằng Content URI** (không nhét Bitmap vào Binder) → nét đúng độ phân giải màn 3K, không lo `TransactionTooLargeException`. |
| **Lưu trữ cấu hình** | **`kotlinx.serialization` (JSON) + `AtomicFile`** | Không dùng Room/SQLite; Repository singleton bọc `Mutex` + ghi nguyên tử (`AtomicFile`) chống hỏng dữ liệu khi UI, Provider, Receiver, Job cùng truy cập. |
| **Xử lý ảnh** | **Android `ImageDecoder` + `BitmapFactory`** | Dùng API gốc của hệ điều hành thay cho Glide/Coil để tiết kiệm ~1.5–2 MB APK. |
| **Cập nhật nền** | **`JobScheduler` + `AlarmManager` + `BroadcastReceiver` (`goAsync`)** | **Không dùng WorkManager** (thư viện này kéo theo Room + SQLite, đi ngược mục tiêu bỏ Room). `JobScheduler` (framework, 0 KB) chạy job thời tiết 60 phút/lần khi có mạng, `setPersisted(true)` tự sống lại sau reboot; `AlarmManager.setWindow` lúc 0h cho widget Lịch/ngày. `BootReceiver` (`BOOT_COMPLETED`, `MY_PACKAGE_REPLACED`) chỉ làm dự phòng. |
| **Mạng (Tùy chọn)** | **`HttpsURLConnection` + Open-Meteo API** | Bỏ hoàn toàn `OkHttp` (tiết kiệm ~0.6–1 MB tính cả Okio). Dùng kết nối HTTPS có sẵn của Android SDK gọi API thời tiết miễn phí, không cần API key. |
| **Build & Đóng gói** | **Gradle Wrapper CLI + R8** | Build bằng JDK 17 + `C:\AndroidSDK` không cần Android Studio. Bật `isMinifyEnabled = true`, `isShrinkResources = true` (R8 Full Mode đã là mặc định từ AGP 8.0). App không có thư viện native nên `abiFilters` không ảnh hưởng dung lượng. |

---

## 2. Sơ đồ Use Case (Use Case Diagram)

```mermaid
flowchart LR
    User(["Người dùng Xiaomi Pad"])
    System(["Hệ thống Android / HyperOS"])

    subgraph App["PadCraft Studio"]
        UC1["Thiết kế & Xem trước Widget (WYSIWYG)"]
        UC2["Ghim / Chỉnh sửa lại Widget trên Home Screen"]
        UC3["Tạo Icon 1x1 tùy chỉnh (Không Badge)"]
        UC4["Ghim tuần tự hàng loạt Icon (Sequential Queue)"]
        UC5["Đặt Hình nền Safe-Zone 2 chiều (16:10 & 10:16)"]
        UC6["Áp dụng / Backup Theme Pack (.zip)"]
        UC7["Cấu hình quyền HyperOS (Autostart/Pin/Shortcut)"]
        UC8["Đổi bố cục tức thì khi Xoay màn hình / Resize"]
        UC9["Khôi phục Widget sau Reboot / Update APK"]
    end

    User --> UC1
    User --> UC2
    User --> UC3
    User --> UC4
    User --> UC5
    User --> UC6
    User --> UC7

    UC2 -.->|requestPinAppWidget + PinSuccessReceiver| System
    UC4 -.->|Sequential requestPinAppWidget| System
    UC5 -.->|WallpaperManager| System
    System --> UC8
    System --> UC9
```

---

## 3. Kiến trúc Hệ thống (System Architecture)

Hệ thống được chia thành 4 lớp tách biệt để phần **Live Preview trong App** và **Widget thật ngoài Home Screen** dùng chung một bộ Renderer:

```mermaid
flowchart TD
    subgraph Presentation["1. Presentation Layer (Jetpack Compose)"]
        UI_Rail["Navigation Rail"]
        UI_Editor["Widget, Icon & Wallpaper Studio UI"]
        UI_Reconfig["WidgetConfigActivity (Reconfigure)"]
        UI_HyperOS["HyperOS Setup Checklist UI"]
    end

    subgraph Engine["2. Rendering & Domain Engine"]
        Renderer["WidgetBitmapRenderer (Canvas/Paint/Dual-Orientation)"]
        Decor["BotanicalDecorationDrawer (Mây/Đồi cỏ/Sticker/Viền)"]
        IconGen["IconBitmapRenderer (Chibi / Auto-Frame Pastel)"]
        WallGen["WallpaperCropEngine (Square Safe-Zone)"]
        ProcWall["ProceduralWallpaperGenerator (Bầu trời pastel)"]
        PackMgr["ThemePackManager (Zip Safe Export/Import)"]
    end

    subgraph Data["3. Data & Local Storage (filesDir)"]
        JsonRepo["ConfigJsonRepository (Mutex + AtomicFile)"]
        AssetStore["Media & Font FileStore (.webp, .png, .ttf)"]
    end

    subgraph AndroidSys["4. Android / HyperOS Integration"]
        WidgetProv["PadCraftWidgetProvider & IconWidgetProvider (goAsync)"]
        PinRcv["PinSuccessReceiver (Anti-Race Binding)"]
        CacheProv["RenderCacheProvider (Content URI, read-only)"]
        SysMgr["AppWidgetManager / WallpaperManager / PackageManager"]
        Worker["WeatherSyncJob (JobScheduler), DayChangeReceiver (AlarmManager) & BootReceiver"]
    end

    UI_Editor --> Renderer
    UI_Editor --> IconGen
    UI_Editor --> WallGen
    UI_Editor --> ProcWall
    UI_Editor --> JsonRepo
    Renderer --> Decor
    IconGen --> Decor
    ProcWall --> Decor
    ProcWall --> WallGen
    Decor --> AssetStore
    UI_Reconfig --> JsonRepo
    UI_Reconfig --> WidgetProv
    UI_HyperOS --> SysMgr

    PinRcv --> JsonRepo
    PinRcv --> WidgetProv
    WidgetProv --> Renderer
    WidgetProv --> IconGen
    WidgetProv --> JsonRepo
    Renderer --> CacheProv
    Worker --> WidgetProv
    PackMgr --> JsonRepo
    PackMgr --> AssetStore
    Renderer --> AssetStore
```

---

## 4. Class Diagram (Đã chuẩn hóa Polymorphic & Đồng bộ Schema)

```mermaid
classDiagram
    class PlacedKind {
        <<enumeration>>
        WIDGET
        ICON
    }

    class WidgetConfig {
        +String configId
        +String name
        +String themeMoodId
        +String bgColorHex
        +String? bgGradientEndHex
        +String borderColorHex
        +Float cornerRadiusDp
        +String? bgImagePath
        +String? stickerRef
        +DecorPattern decorPattern
        +WidgetSpec spec
        +Long updatedAt
    }

    class WidgetSpec {
        <<sealed interface>>
    }

    class DigitalClockSpec {
        +Boolean use24Hour
        +Boolean showDate
        +String builtInFontResName
        +String textColorHex
        +Float fontScale
    }

    class AnalogClockSpec {
        +String dialStyle
        +String dialColorHex
        +String handColorHex
        +String accentColorHex
    }

    class PhotoQuoteSpec {
        +String quoteText
        +String? customFontPath
        +String textColorHex
        +Float textSizeSp
    }

    class WeatherSpec {
        +String cityName
        +Double lat
        +Double lon
        +String? customFontPath
        +String textColorHex
    }

    class CalendarBatteryMode {
        <<enumeration>>
        CALENDAR
        BATTERY
        COMBINED
    }

    class CalendarBatterySpec {
        +CalendarBatteryMode mode
        +String? customFontPath
        +String textColorHex
        +String accentColorHex
    }

    class CountdownSpec {
        +String title
        +Long targetEpochMillis
        +String textColorHex
        +String accentColorHex
    }

    class HabitCheckSpec {
        +String habitTitle
        +Int targetCount
        +Int completedCount
        +String iconType
        +String textColorHex
    }

    class WeekScheduleSpec {
        +Boolean highlightToday
        +String accentColorHex
        +String textColorHex
    }

    class MusicMoodSpec {
        +String trackTitle
        +String artistSubtitle
        +String vinylColorHex
        +String textColorHex
    }

    class PolaroidPhotoSpec {
        +String? photoRef
        +String captionText
        +String textColorHex
    }

    class ControlBubbleSpec {
        +List~String~ toggles
        +String bubbleTintHex
    }

    class IconStyle {
        <<enumeration>>
        AUTO_FRAME
        DIE_CUT_STICKER
    }

    class CustomIconConfig {
        +String iconId
        +String targetPackage
        +String? targetActivity
        +String displayLabel
        +Boolean showLabel
        +String labelColorHex
        +IconStyle style
        +String? imageRef
        +String bgColorHex
        +String borderColorHex
        +String? cornerBadgeRef
        +Float cornerRadiusDp
        +Long updatedAt
    }

    class DecorPattern {
        <<enumeration>>
        NONE
        CLOUDS_AND_SPARKLES
        MEADOW_HILLS
        LEAF_CORNERS
        MOON_AND_STARS
    }

    class PlacedWidget {
        +Int appWidgetId
        +PlacedKind kind
        +String targetId
        +Int landWidthDp
        +Int landHeightDp
        +Int portWidthDp
        +Int portHeightDp
        +Long updatedAt
    }

    class ConfigJsonRepository {
        -Mutex mutex
        +saveWidgetConfig(config: WidgetConfig)
        +deleteWidgetTemplate(configId: String)
        +bindPlacedWidget(placed: PlacedWidget)
        +unbindPlacedWidget(appWidgetId: Int)
        +importTemplates(widgets, icons, replaceAll: Boolean, copyAssets)
        +cleanOrphanAssets()
    }

    class WidgetBitmapRenderer {
        +buildDualRemoteViews(context: Context, config: WidgetConfig, placed: PlacedWidget): RemoteViews
        +buildPlaceholderViews(context: Context, appWidgetId: Int): RemoteViews
        +renderPreviewBitmap(context: Context, config: WidgetConfig, widthPx: Int, heightPx: Int): Bitmap
        -renderToCache(context: Context, appWidgetId: Int, slot: String, version: Long, bitmap: Bitmap): Uri
    }

    class BotanicalDecorationDrawer {
        +drawSkyGradient(canvas: Canvas, width: Int, height: Int, startHex: String, endHex: String)
        +drawDecorPattern(canvas: Canvas, width: Int, height: Int, pattern: DecorPattern, accentHex: String)
        +drawSticker(canvas: Canvas, stickerRef: String?, bounds: RectF)
        +drawInsetBorder(canvas: Canvas, borderHex: String, strokePx: Float, outlineRadiusPx: Float)
    }

    class AssetRef {
        <<object>>
        +isBuiltin(ref: String): Boolean
        +builtinName(ref: String): String?
        +toMediaFile(ref: String): File?
    }

    class RenderCacheProvider {
        <<ContentProvider read-only>>
        +openFile(uri: Uri, mode: "r"): ParcelFileDescriptor
        +uriFor(context: Context, appWidgetId: Int, slot: String, version: Long, token: String): Uri
        +pruneOldVersions(appWidgetId: Int, slot: String, keepLatest: Int)
        +purge(appWidgetId: Int)
    }

    class PadCraftWidgetProvider {
        +onUpdate(context, appWidgetManager, appWidgetIds)
        +onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        +onDeleted(context, appWidgetIds)
        +renderAndPushAsync(context, appWidgetId)
    }

    WidgetConfig *-- WidgetSpec
    WidgetSpec <|.. DigitalClockSpec
    WidgetSpec <|.. AnalogClockSpec
    WidgetSpec <|.. PhotoQuoteSpec
    WidgetSpec <|.. WeatherSpec
    WidgetSpec <|.. CalendarBatterySpec
    WidgetSpec <|.. CountdownSpec
    WidgetSpec <|.. HabitCheckSpec
    WidgetSpec <|.. WeekScheduleSpec
    WidgetSpec <|.. MusicMoodSpec
    WidgetSpec <|.. PolaroidPhotoSpec
    WidgetSpec <|.. ControlBubbleSpec
    CalendarBatterySpec --> CalendarBatteryMode
    CustomIconConfig --> IconStyle
    PlacedWidget --> PlacedKind
    PadCraftWidgetProvider --> ConfigJsonRepository
    PadCraftWidgetProvider --> WidgetBitmapRenderer
    WidgetBitmapRenderer --> RenderCacheProvider
    WidgetBitmapRenderer --> BotanicalDecorationDrawer
    WidgetConfig --> DecorPattern
    BotanicalDecorationDrawer ..> AssetRef : giải stickerRef
    ConfigJsonRepository ..> AssetRef : cleanOrphanAssets
```

> [!NOTE]
> **Quyết định có chủ đích — 1 provider chung cho mọi loại widget:** `PadCraftWidgetProvider` phục vụ tất cả `WidgetSpec`, nên danh sách widget của Launcher chỉ hiện **1 mục** (1 ảnh preview, 1 kích thước mặc định). Người dùng chọn loại/mẫu qua `WidgetConfigActivity` hoặc ghim từ Studio. Đổi lại, code gọn và một instance có thể đổi sang loại khác bất kỳ lúc nào (Reconfigure). Nếu sau này cần preview riêng từng loại trong danh sách widget, chỉ cần tạo thêm các subclass provider rỗng kế thừa `PadCraftWidgetProvider`.
>
> **Màu nền**: alpha nằm luôn trong `bgColorHex` (`#AARRGGBB`), không có trường `bgOpacity` riêng để tránh hai nguồn sự thật.
>
> **Mood chỉ là preset, không phải nguồn màu**: chọn một Mood trong Studio nghĩa là **sao chép** bộ màu của Mood đó vào `bgColorHex`, `bgGradientEndHex`, `borderColorHex` và `textColorHex`/`accentColorHex` trong `spec`. `themeMoodId` chỉ là nhãn để Studio tô sáng Mood đang chọn; khi người dùng chỉnh tay bất kỳ màu nào, nó chuyển thành `"custom"`. Renderer **chỉ đọc các trường màu**, không bao giờ tra bảng Mood → đổi bảng màu Mood ở phiên bản app sau không làm thay đổi widget đã thiết kế.
>
> **Quy ước tham chiếu tài nguyên (`stickerRef`, `imageRef`, `cornerBadgeRef`)** — một chuỗi, phân biệt bằng tiền tố:
> * `"builtin:chibi_cat_cloud"` → sticker đóng gói sẵn trong `res/drawable/` (tra bằng `resources.getIdentifier`, chỉ chấp nhận tên trong danh sách cho phép). Không chiếm file trong `filesDir`, không đưa vào backup.
> * `"media/sticker_<uuid>.webp"` hoặc `"media/icon_<uuid>.png"` → ảnh/sticker người dùng import, nằm trong `filesDir/media/`.
> * `null` → không có sticker (với `CustomIconConfig` ở chế độ `AUTO_FRAME`, `imageRef == null` nghĩa là tự lấy icon gốc / chữ cái đầu của app đích đặt vào khung pastel).
>
> `cleanOrphanAssets()` và `ThemePackManager` gom **mọi** đường dẫn `media/...` từ `bgImagePath`, `customFontPath`, `stickerRef`, `imageRef`, `cornerBadgeRef` của cả `widgets.json` và `icons.json` — file nào trong `media/`/`fonts/` không nằm trong tập này mới bị xóa. Khi nhập gói backup, ref `builtin:` không có trong bản app hiện tại được thay bằng `null` (widget vẫn vẽ được, chỉ thiếu sticker).

---

## 5. Sequence Diagrams & Giải pháp xử lý "Bẫy" Android / HyperOS

### 5.1. Luồng Tạo & Ghim Widget (Chống Race Condition + Hỗ trợ Chỉnh sửa lại)
> [!IMPORTANT]
> Khi người dùng bấm "Thêm" trên hộp thoại hệ thống, HyperOS Launcher **có thể** gọi `onUpdate(appWidgetId)` **trước khi** `callbackIntent` kịp lưu liên kết (thứ tự thực tế sẽ được xác nhận ở bước Spike; thiết kế dưới đây đúng với cả hai thứ tự) `appWidgetId <-> configId`. Do đó `PinSuccessReceiver` phải là nơi chủ động ghi `placed.json` rồi lập tức ép vẽ lại `RemoteViews`.

```mermaid
sequenceDiagram
    actor User as Người dùng
    participant UI as Widget Studio (Compose)
    participant Repo as ConfigJsonRepository
    participant Sys as AppWidgetManager (HyperOS)
    participant PinRcv as PinSuccessReceiver
    participant Prov as PadCraftWidgetProvider
    participant Ren as WidgetBitmapRenderer

    User->>UI: Chỉnh màu, bo góc, font, bố cục
    UI->>Ren: renderPreviewBitmap()
    Ren-->>UI: Bitmap xem trước trực tiếp
    User->>UI: Bấm "Ghim ra màn hình"
    UI->>Repo: saveWidgetConfig(config) (AtomicFile)
    UI->>Sys: requestPinAppWidget(provider, PinSuccessReceiver PendingIntent)
    Sys-->>User: Hiện popup xác nhận của HyperOS
    User->>Sys: Bấm "Thêm"
    par Hệ thống gọi song song
        Sys->>Prov: onUpdate(appWidgetId) (Có thể đến sớm)
        Prov->>Repo: getPlaced(appWidgetId) -> null
        Prov->>Sys: updateAppWidget(Placeholder "Chạm để chọn mẫu")
    and Callback ghim thành công
        Sys->>PinRcv: onReceive(EXTRA_APPWIDGET_ID + configId)
        PinRcv->>Repo: bindPlacedWidget(appWidgetId, WIDGET, configId)
        PinRcv->>Prov: renderAndPushAsync(appWidgetId) (goAsync + Dispatchers.IO)
        Prov->>Ren: buildDualRemoteViews(landscape + portrait)
        Ren-->>Prov: RemoteViews chỉ chứa Content URI (không chứa Bitmap)
        Prov->>Sys: updateAppWidget(appWidgetId, RemoteViews)
    end
```
* **Yêu cầu bắt buộc với `callbackIntent` (target SDK 34+)**:
  * Intent **explicit** trỏ thẳng `PinSuccessReceiver` (khai báo `android:exported="false"` — PendingIntent chạy dưới danh tính của chính app nên vẫn nhận được).
  * Dùng `PendingIntent.FLAG_MUTABLE` (thiếu cờ này hệ thống không chèn được `EXTRA_APPWIDGET_ID` vào Intent) + `FLAG_UPDATE_CURRENT`.
  * Mỗi lần ghim dùng **`requestCode` riêng** (ví dụ tăng dần hoặc `configId.hashCode() xor System.nanoTime().toInt()`), nếu không các extras `configId` sẽ bị ghi đè lẫn nhau khi ghim nhiều lần liên tiếp.
  * Trước khi ghim gọi `AppWidgetManager.isRequestPinAppWidgetSupported()`; nếu `false` → hiển thị hướng dẫn thêm widget thủ công từ danh sách widget của Launcher.
* **Fallback chống HyperOS Launcher nuốt `successCallback`**: Trên một số bản MIUI/HyperOS, `com.miui.home` đặt widget lên màn hình (`onUpdate` có chạy) nhưng không bắn `PinSuccessReceiver`. Để không bị rơi về Placeholder hay rớt icon mồ côi:
  * Ngay trước khi gọi `requestPinAppWidget`, lưu tạm `PendingPinRequest(token, kind, targetId, beforeIds = getAppWidgetIds(provider).toSet(), createdAt)` trong bộ nhớ process (hiệu lực ~15 giây).
  * Khi `onUpdate` chạy với ID mới hoặc khi Studio quay lại `ON_RESUME` mà chưa nhận được `PinSuccessReceiver`, tính `newIds = getAppWidgetIds(provider).toSet() - beforeIds`. Nếu xuất hiện đúng 1 `appWidgetId` mới chưa có trong `placed.json`, hệ thống tự động bind `newId <-> targetId`, ép render ngay và đánh dấu `token` hoàn tất.
* **Hỗ trợ thêm từ Home Screen & Chỉnh sửa lại (`Reconfigurable`)**: Khai báo `android:configure=".ui.WidgetConfigActivity"` kèm `android:widgetFeatures="reconfigurable|configuration_optional"` trong XML provider để người dùng có thể nhấn giữ widget ngoài màn hình Xiaomi Pad -> bấm **Chỉnh sửa** và đổi sang mẫu khác bất kỳ lúc nào.
* **Widget chưa có mẫu (Placeholder)**: Với `configuration_optional`, khi người dùng kéo widget từ danh sách widget và Launcher bỏ qua bước cấu hình, sẽ **không có callback nào** từ `PinSuccessReceiver` và cũng không có `PendingPinRequest`. Vì vậy mọi trường hợp `getPlaced(appWidgetId) == null` còn lại đều vẽ layout Placeholder "Chạm để chọn mẫu" kèm `PendingIntent` mở `WidgetConfigActivity` (truyền `EXTRA_APPWIDGET_ID`) — widget không bao giờ bị trắng vĩnh viễn. `initialLayout` trong XML provider cũng trỏ tới chính layout Placeholder này.

### 5.2. Luồng Tạo Icon 1x1 & Hàng đợi Ghim Tuần tự (Sequential Batch Queue)
* **Khai báo `<queries>` bắt buộc trên Android 11+**: Trong `AndroidManifest.xml`, khai báo `<queries>` chứa `<intent><action android:name="android.intent.action.MAIN"/><category android:name="android.intent.category.LAUNCHER"/></intent>` để lấy đủ 100% ứng dụng trên Xiaomi Pad mà không cần quyền nhạy cảm.
* **Định danh chính xác `ComponentName`**: Lưu cả `targetPackage` và `targetActivity` để mở đúng công cụ hệ thống của Xiaomi (vốn có thể chứa nhiều Launcher Activity chung 1 package).
* **Sequential Queue cho Ghim hàng loạt**: Không gọi vòng lặp `requestPinAppWidget` dồn dập (HyperOS sẽ nuốt popup). Khi chọn ghim $N$ icon, `BatchPinCoordinator` (singleton trong process) đẩy vào hàng đợi `ArrayDeque<CustomIconConfig>`, chụp lại `beforeIds` của `IconWidgetProvider` trước mỗi lần ghim, và chỉ gọi `requestPinAppWidget` cho phần tử kế tiếp sau khi phần tử hiện tại **kết thúc**:
  * **Thành công qua callback**: `PinSuccessReceiver` phát sự kiện `PinResult(token, appWidgetId)` qua một `MutableSharedFlow` trong `BatchPinCoordinator`.
  * **Fallback hoặc Hủy tại `ON_RESUME`**: Studio quay lại `ON_RESUME` mà sau ~1.5 s vẫn chưa có `PinResult` cho `token` hiện tại → đối chiếu `afterIds - beforeIds` của `IconWidgetProvider`: nếu lòi ra đúng 1 `appWidgetId` mới (HyperOS đã ghim nhưng nuốt callback) thì tự động bind cho `iconId` hiện tại, render ngay và tính là **Thành công**; chỉ khi không có ID mới nào xuất hiện mới coi như người dùng bấm **Hủy**.
  * **Chống tiến 2 lần**: mỗi phần tử mang một `token` riêng (đặt trong extras của callback). Coordinator chỉ chuyển sang phần tử kế tiếp **một lần duy nhất** cho mỗi token — sự kiện đến sau (ví dụ callback đến trễ sau `ON_RESUME`) chỉ dùng để đồng bộ bind, không kích hoạt thêm bước tiến.
* **Hiển thị nhãn & nền trong suốt cho Icon 1x1**: Khác với App Icon / Shortcut gốc, Launcher không tự vẽ nhãn chữ bên dưới ô lưới cho Widget 1x1. Khi `showLabel == true`, layout Icon 1x1 hiển thị dòng nhãn gọn (`labelColorHex`) ngay bên dưới hình icon trong phạm vi ô 1x1; ở chế độ `DIE_CUT_STICKER`, layout gốc để **nền trong suốt hoàn toàn** (không ép khung vuông `clipToOutline`).
* **`PendingIntent` mở app đích**: `PendingIntent.getActivity(..., FLAG_IMMUTABLE)` với `requestCode = appWidgetId`. Nếu `targetActivity` không còn tồn tại (app đích cập nhật đổi tên Activity) → fallback `getLaunchIntentForPackage(targetPackage)`; nếu app đã bị gỡ → icon hiển thị trạng thái mờ và chạm vào mở Studio.

```mermaid
sequenceDiagram
    actor User as Người dùng
    participant UI as Icon Studio (Batch Queue)
    participant PM as PackageManager
    participant Sys as AppWidgetManager
    participant PinRcv as PinSuccessReceiver
    participant IconProv as IconWidgetProvider

    User->>UI: Chọn 3 icon cần ghim -> Bấm "Ghim tuần tự (1/3)"
    UI->>Sys: requestPinAppWidget(icon_1)
    Sys-->>User: Xác nhận thêm icon 1
    Sys->>PinRcv: Callback thành công (appWidgetId_1)
    PinRcv->>IconProv: bindPlacedWidget(ICON, iconId) + PendingIntent.getActivity(ComponentName) + Ảnh 256x256 (Content URI)
    PinRcv-->>UI: PinResult(token_1) qua SharedFlow -> Tự động gọi tiếp icon_2 (2/3)
    Note over User,Sys: Khi chạm vào Icon 1x1 ngoài Home Screen:
    User->>Sys: Chạm Icon 1x1
    Sys->>PM: Mở thẳng Activity đích (0ms, không qua tiến trình nền PadCraft, không có Badge)
```

### 5.3. Luồng Xoay màn hình tức thì (0ms) & Hình nền 2 chiều trên Xiaomi Pad
1. **Dual-Orientation `RemoteViews` cho Widget**:
   * Trên Xiaomi Pad, nếu chỉ gửi 1 `RemoteViews` đơn lẻ, mỗi lần xoay ngang ↔ dọc hình ảnh sẽ bị kéo bẹt trong tích tắc trước khi `onAppWidgetOptionsChanged` kịp chạy.
   * `WidgetBitmapRenderer` dựng sẵn cả `landscapeViews` và `portraitViews` rồi gói vào constructor **`RemoteViews(landscapeViews, portraitViews)`**. Launcher tự động hoán đổi tức thì ngay khi xoay máy.
   * Kích thước 2 chiều lấy từ options: **dọc = (`OPTION_APPWIDGET_MIN_WIDTH`, `OPTION_APPWIDGET_MAX_HEIGHT`)**, **ngang = (`OPTION_APPWIDGET_MAX_WIDTH`, `OPTION_APPWIDGET_MIN_HEIGHT`)**. Trên API 31+ ưu tiên đọc `OPTION_APPWIDGET_SIZES` nếu Launcher cung cấp.
   * Khi người dùng **kéo giãn kích thước ô lưới (Resize)**, `onAppWidgetOptionsChanged` cập nhật lại `landWidthDp/landHeightDp/portWidthDp/portHeightDp` vào `placed.json` và render lại cặp ảnh mới đúng tỷ lệ.
   * `TextClock` không tự co giãn chữ theo kích thước widget → mỗi bản `RemoteViews` gọi `setTextViewTextSize(id, COMPLEX_UNIT_DIP, size)` tính theo chiều cao của hướng tương ứng.
2. **Hình nền Safe-Zone 2 chiều (UC5)**:
   * Không cắt cứng ảnh ở tỷ lệ 16:10 (vì khi xoay dọc hệ thống sẽ phóng to cắt giữa làm vỡ ảnh).
   * `maxSide` lấy từ **độ phân giải thật của màn hình** (`WindowManager.currentWindowMetrics.bounds`, ví dụ Xiaomi Pad 6S Pro là `3048x2032` → `maxSide = 3048`), không cố định 2560.
   * `WallpaperCropEngine` xuất ảnh vuông `maxSide x maxSide`, trên màn hình Studio hiển thị trực quan 2 khung hướng dẫn: khung ngang `16:10` và khung dọc `10:16` giao nhau ở tâm để người dùng căn bố cục chuẩn ở cả 2 chiều cầm máy.
   * Ảnh vuông 3048² ở `ARGB_8888` chiếm ~37 MB RAM → engine nén ra file JPEG/WebP tạm rồi gọi **`WallpaperManager.setStream(stream, null, true, which)`** thay vì `setBitmap`, tránh giữ bitmap lớn trong bộ nhớ.
   * **Cần kiểm chứng trên máy**: `FLAG_LOCK` có thể bị Theme Manager / tính năng "Màn hình khóa tự đổi hình nền" của HyperOS ghi đè; Studio cần thông báo nếu ảnh màn khóa không được áp dụng.

---

## 6. Giải pháp Kỹ thuật Chuyên sâu: Font, Bộ nhớ, Đa luồng & HyperOS

### 6.1. Giải bài toán Đồng hồ 0% Pin vs. Custom Font `.ttf`
`RemoteViews` chạy ở tiến trình của HyperOS Launcher nên **không hỗ trợ** nạp file `.ttf` động từ `filesDir` vào `TextClock` hay `TextView`. Hệ thống phân tách rõ 3 cơ chế render:

| Loại Widget | Cơ chế hiển thị | Xử lý Font / Đồ họa | Tiêu thụ Pin nền |
| :--- | :--- | :--- | :--- |
| **`CLOCK_DIGITAL`** | `TextClock` native của Android đặt chồng lên `ImageView` nền vẽ bằng `Canvas`. | Dùng **6 họ font hệ thống** của Android (xem 9.1: `sans-serif-rounded`, `sans-serif-medium`, `casual`, `cursive`, `serif`, `sans-serif-condensed-medium` — đủ dấu tiếng Việt, 0 KB APK). **Mỗi font đúng 1 layout** (`R.layout.widget_clock_font_01`...) vì `fontFamily` không đổi được qua RemoteViews; mọi tùy chọn khác đổi bằng phương thức remotable: `setCharSequence(id, "setFormat24Hour"/"setFormat12Hour", ...)`, `setTextColor`, `setTextViewTextSize` (nhân với hệ số `fontScale`), `setViewVisibility` (ẩn/hiện dòng ngày — cũng là một `TextClock` với format `"EEEE, dd/MM"`). | **0% pin** (Launcher tự nhảy giờ). |
| **`CLOCK_ANALOG`** | `AnalogClock` native với API 31+: `remoteViews.setIcon(R.id.clock, "setDial", icon)`, `"setHourHand"`, `"setMinuteHand"` (tùy chọn `"setSecondHand"`). | Dùng `Canvas` vẽ mặt đồng hồ, vạch chia và kim ra các slot PNG riêng trong render cache → `Icon.createWithContentUri(uri)` gắn vào `AnalogClock`. **Quy ước tâm quay kim**: `AnalogClock` xoay quanh đúng tâm ảnh, nên mọi bitmap kim do `AnalogClockIconFactory` xuất bắt buộc là khung vuông có trục quay đặt đúng tại `(size/2, size/2)` và mũi kim hướng thẳng lên 12h (`0°`). Tint (`setColorStateList(id, "setDialTintList" / ...)`) **chỉ dùng cho mặt/kim đơn sắc** — với mặt nhiều màu như *Flower Analog Clock*, mỗi lần đổi màu phải **vẽ lại ảnh** và tăng `version` URI. | **0% pin** (Launcher tự quay kim mượt). |
| **`PHOTO_QUOTE`, `WEATHER`, `CALENDAR_BATTERY`** | Vẽ toàn bộ chữ, icon và nền lên `Bitmap` bằng `Canvas` + `Paint`, ghi ra render cache và gắn bằng `setImageViewUri`. | Hỗ trợ **100% font `.ttf` / `.otf` bất kỳ** người dùng tự chép/import vào `filesDir/fonts/` thông qua `Typeface.createFromFile()`. | Rất thấp (chỉ vẽ lại khi đổi ngày lúc 0h, có dữ liệu thời tiết mới, chu kỳ 30 phút khi sáng màn hình với Pin, hoặc chạm làm mới). |

### 6.2. Cấu trúc lưu trữ cục bộ (`context.filesDir`) & Chống Zip Slip
```text
/data/user/0/com.personal.padcraft/files/
├── configs/
│   ├── widgets.json         # Thư viện mẫu Widget (Templates) trong Studio
│   ├── icons.json           # Thư viện mẫu Icon 1x1 trong Studio
│   ├── placed.json          # Bảng ánh xạ các instance đang ghim ngoài Home Screen
│   └── weather_cache.json   # Cache thời tiết offline (Map theo key tọa độ "lat,lon")
├── media/
│   ├── bg_<uuid>.webp       # Ảnh nền widget đã crop & nén WebP (quality 85)
│   ├── sticker_<uuid>.webp  # Sticker người dùng import (tách nền, tối đa 512x512px, ref "media/...")
│   └── icon_<uuid>.png      # Ảnh icon đã resize chuẩn 256x256px (ô 1x1 trên màn 3K ≈ 250px+)
├── fonts/
│   └── *.ttf / *.otf        # Font chữ cá nhân dùng cho Canvas Renderer
└── render_cache/            # Ảnh đã render cho widget/icon đang ghim (phục vụ qua RenderCacheProvider)
    └── w<appWidgetId>_<slot>_<version>_<token>.png
```
* **An toàn & Đồng bộ khi Import/Export Backup (`.zip`)**:
  * Gói backup luôn đính kèm `manifest.json` (`{"schemaVersion": 1, "createdAt": ...}`).
  * **Chỉ đóng gói** `configs/widgets.json`, `configs/icons.json`, `media/`, `fonts/`. **Không đóng gói** `placed.json` (`appWidgetId` chỉ có giá trị trên đúng thiết bị/lần cài đó, khôi phục sang máy mới sẽ ra bản ghi rác), `weather_cache.json` và `render_cache/` (dữ liệu tạm, tự sinh lại). Khi nhập gói cũ có chứa các file này thì bỏ qua.
  * Khi giải nén, `ThemePackManager` bắt buộc kiểm tra `destFile.canonicalPath.startsWith(tempDir.canonicalPath + File.separator)` để chặn lỗ hổng **Zip Slip**, giới hạn tổng dung lượng giải nén (ví dụ ≤ 200 MB) và chỉ chấp nhận các thư mục trong danh sách trên; giải nén ra thư mục tạm trước khi đưa vào `ConfigJsonRepository.importTemplates(...)` (gọi qua `ThemePackManager.importFromStream`).
  * **Bảo toàn widget đang ghim & đồng bộ cache RAM**: Thao tác áp dụng gói backup bắt buộc chạy **bên trong `Mutex` của `ConfigJsonRepository`**. Mặc định dùng chế độ **Merge (Gộp thêm / cập nhật mẫu trùng ID)** để không làm đứt liên kết `targetId` của các widget đang nằm ngoài màn hình (`placed.json`). Nếu người dùng chủ động chọn **Replace All (Ghi đè toàn bộ)**, hệ thống vẫn giữ lại các mẫu đang được `placed.json` tham chiếu (hoặc cảnh báo rõ những widget nào sẽ trở về Placeholder), sau đó nạp lại cache trong bộ nhớ của Repository, chạy `cleanOrphanAssets()` và gọi `renderAndPushAsync` cho toàn bộ instance đang ghim.
  * Nếu `schemaVersion` của gói lớn hơn phiên bản app hỗ trợ → từ chối nhập; nhỏ hơn → chạy migration tuần tự.

### 6.3. Truyền ảnh cho Widget bằng Content URI (không gửi Bitmap qua Binder)
Giới hạn giao dịch Binder IPC là ~`1 MB` cho toàn bộ `Parcel`. Nếu nhúng Bitmap trực tiếp vào `RemoteViews`, muốn an toàn phải hạ ảnh xuống cỡ ~90k px/ảnh — trong khi một widget 4x2 trên màn 3K cần khoảng **1–1.5 triệu px** → ảnh bị phóng 3–4 lần mỗi chiều và **rất mờ**. (Để tham chiếu: `ARGB_8888` = 4 byte/px, nên 450k px ≈ 1.8 MB, 90k px ≈ 360 KB.) Vì vậy PadCraft **không đưa Bitmap vào `RemoteViews`**:

1. **Render ra file theo `slot` + `token` ngẫu nhiên**: `WidgetBitmapRenderer` / `IconBitmapRenderer` vẽ đúng kích thước pixel thật (`widthDp × density`, tối đa cạnh dài = cạnh dài màn hình) ở `ARGB_8888`, nén PNG (hoặc WebP lossless) vào `filesDir/render_cache/w<appWidgetId>_<slot>_<version>_<token>.png`:
   * `slot` ∈ `land`, `port` (widget Canvas / nền đồng hồ số), `dial`, `hour`, `minute`, `second` (mặt & kim riêng biệt của `AnalogClock`), hoặc `icon` (Icon 1x1) — đảm bảo nhiều ảnh của cùng một `appWidgetId` không bao giờ đè nhau.
   * `token` là chuỗi ngẫu nhiên 64/128-bit sinh kèm mỗi file để không ứng dụng nào khác trên máy có thể quét đoán được URI ảnh cá nhân (ví dụ ảnh chụp trong `PhotoQuoteSpec`).
2. **Phục vụ qua `RenderCacheProvider`**: ContentProvider `exported="true"`, **chỉ đọc** (`openFile` từ chối mọi mode khác `"r"`), chỉ phục vụ file trong `render_cache/` (kiểm tra `canonicalPath`), không có `query/insert/update/delete` (không liệt kê được danh sách file). Authority lấy động theo `"${context.packageName}.rendercache"` (`BuildConfig.APPLICATION_ID + ".rendercache"`) trong cả `AndroidManifest.xml` lẫn hàm `RenderCacheProvider.uriFor(context, ...)` để bản `.debug` và bản `release` không bao giờ gọi chéo nhau.
3. **Gắn vào `RemoteViews`**: `setImageViewUri(R.id.bg, uri)` cho widget Canvas / Icon 1x1; `setIcon(..., Icon.createWithContentUri(uri))` cho từng thành phần của `AnalogClock`.
4. **Chống cache cũ & tránh xóa sớm khi IPC chưa đọc xong**: Launcher có thể cache theo URI nên mỗi lần render tăng `version` (ví dụ `updatedAt`) và sinh `token` mới. Vì `appWidgetManager.updateAppWidget()` là lời gọi IPC bất đồng bộ (Launcher có thể mở đọc `ContentUri` trễ vài chục ms sau khi hàm trả về), `pruneOldVersions` **giữ lại 2 version mới nhất cho mỗi cặp `(appWidgetId, slot)`** và chỉ xóa từ bản cũ thứ 3 trở đi. Khi gỡ widget (`onDeleted` / `reconcile`), `RenderCacheProvider.purge(appWidgetId)` xóa sạch mọi file của `appWidgetId` đó.
5. **Bo góc & Nền trong suốt**:
   * Với **Widget dạng thẻ** (`PadCraftWidgetProvider`): layout gốc dùng `android:clipToOutline="true"` + `setViewOutlinePreferredRadius(rootId, cornerRadiusDp, COMPLEX_UNIT_DIP)` trên API 31+ (cần kiểm chứng giới hạn bán kính tối đa của `AppWidgetHostView` ở bước Spike). **Không dùng `RGB_565`** (gây sọc màu trên gradient và ảnh nền).
   * **Viền sticker phải khớp outline**: viền `borderColorHex` vẽ trong bitmap nhưng bị outline cắt, nên `drawInsetBorder` vẽ `RoundRect` lùi vào trong `strokePx / 2` với bán kính `outlineRadiusPx - strokePx / 2`, trong đó `outlineRadiusPx = cornerRadiusDp × density` — **đúng con số** đã truyền cho `setViewOutlinePreferredRadius`. Lệch bán kính sẽ làm viền ở góc bị cắt một nửa hoặc lộ răng cưa.
   * **Mọi trang trí của thẻ Widget nằm trong khung**: phần nằm ngoài outline đều bị cắt, nên sticker, *washi tape*, nhành lá vẽ sát mép bên trong.
   * Với **Icon 1x1 (`IconWidgetProvider`)**: ở chế độ `DIE_CUT_STICKER` (sticker Chibi tách nền), layout gốc để **nền trong suốt hoàn toàn** (không bật background khung chữ nhật); ở chế độ `AUTO_FRAME`, khung squircle `18dp` và viền trắng được vẽ khử răng cưa trực tiếp trên PNG `ARGB_8888`.
6. **Preview trong Studio** dùng `renderPreviewBitmap()` trả Bitmap trực tiếp (không qua Binder) — cùng code vẽ với bản ghi ra file.

### 6.4. Đa luồng (`goAsync`) & Quy tắc Dọn rác (Asset Garbage Collection)
* **Không chặn Main Thread**: Mọi hàm trong `PadCraftWidgetProvider`, `IconWidgetProvider`, `PinSuccessReceiver`, `BootReceiver`, `DayChangeReceiver` đều gọi `val pendingResult = goAsync()` và đẩy tác vụ đọc JSON + giải mã ảnh + vẽ `Canvas` sang một `CoroutineScope(SupervisorJob() + Dispatchers.IO)` dùng chung (giữ trong `PadCraftApp`), gọi `pendingResult.finish()` trong khối `finally`. Giới hạn thời gian của `goAsync` khoảng 10 giây → render mỗi widget phải gọn (cache `Typeface`, decode ảnh nền đúng kích thước bằng `ImageDecoder.setTargetSize`).
* **Repository là singleton trong process** (khởi tạo trong `PadCraftApp`), để `Mutex` thực sự bảo vệ được mọi luồng truy cập.
* **Đồng bộ lại danh sách instance**: `onDeleted` không phải lúc nào cũng được Launcher gọi. Mỗi lần mở app và trong `BootReceiver`, so `placed.json` với `AppWidgetManager.getAppWidgetIds(ComponentName)` của cả 2 provider → xóa bản ghi không còn tồn tại và `purge` render cache tương ứng.
* **Phân tách rõ Template và Placed Instance khi xóa**:
  * Khi người dùng gỡ widget khỏi Home Screen (`onDeleted`): **Chỉ xóa bản ghi trong `placed.json`**. Mẫu thiết kế gốc trong `widgets.json` / `icons.json` và file ảnh trong `media/` được giữ nguyên để người dùng có thể ghim lại bất cứ lúc nào từ thư viện Studio.
  * Chỉ khi người dùng bấm **"Xóa mẫu"** ngay trong ứng dụng PadCraft Studio, `ConfigJsonRepository` mới xóa mẫu khỏi `widgets.json` / `icons.json` và gọi `cleanOrphanAssets()` để xóa các file `.webp`/`.png`/`.ttf` không còn được bất kỳ mẫu nào khác tham chiếu (tập tham chiếu gồm mọi trường đường dẫn và mọi ref `media/...` — xem quy ước ở mục 4; ref `builtin:` không bao giờ bị xóa).

### 6.5. Vòng đời & Phân quyền đặc thù trên Xiaomi HyperOS
Ngoài `TextClock`/`AnalogClock` tự chạy và `BootReceiver` (`BOOT_COMPLETED` + `MY_PACKAGE_REPLACED`), màn hình **Checklist HyperOS** trong app cung cấp các nút mở thẳng cài đặt của `com.miui.securitycenter` (có fallback về `ACTION_APPLICATION_DETAILS_SETTINGS` chuẩn Android nếu đổi ROM):
1. **Bật Tự khởi chạy nền (Autostart)**: Đảm bảo `BootReceiver`, job thời tiết (`JobScheduler`) và alarm đổi ngày lúc 0h không bị chặn sau khi khởi động lại Xiaomi Pad.
2. **Tiết kiệm pin -> Không hạn chế (No restrictions)**: Dành riêng khi người dùng có sử dụng Widget Thời tiết tự cập nhật.
3. **Quyền "Lối tắt màn hình chính" (Home screen shortcuts)**: Trên MIUI/HyperOS, quyền này đôi khi mặc định ở trạng thái *Hỏi* hoặc *Từ chối*; bật sẵn giúp `requestPinAppWidget` luôn hiện popup ghim mượt mà.

---

## 7. Đặc tả Luồng dữ liệu tối giản & Schema JSON

### 7.1. Luồng Thời tiết & Pin tối giản
* **Thời tiết (Open-Meteo, không cần GPS nền)**:
  * Người dùng gõ tên thành phố một lần trong Studio → gọi Geocoding API (`count=5`, `language=vi`) → hiển thị **danh sách kết quả** (tên + tỉnh/quốc gia) để người dùng chọn đúng địa điểm → lưu `cityName`, `lat`, `lon`. (Tên có dấu như "Hà Nội" có thể không khớp; nên thử thêm dạng không dấu "Hanoi" nếu không có kết quả.)
  * `WeatherSyncJob` (`JobService` đăng ký qua `JobScheduler`: `setPeriodic(60 phút)`, `setRequiredNetworkType(NETWORK_TYPE_ANY)`, `setPersisted(true)` — cần quyền `RECEIVE_BOOT_COMPLETED`) gom tập tọa độ duy nhất (làm tròn 2 chữ số thập phân `"{lat2},{lon2}"`) của mọi widget `WEATHER` đang ghim, gọi Forecast qua `HttpsURLConnection` → lưu `weather_cache.json` dạng `Map<LocationKey, WeatherEntry>` (nhiều widget ở các thành phố khác nhau không ghi đè nhau) → vẽ lại widget.
  * **Bật/tắt job tự động**: sau mỗi lần `bindPlacedWidget` / `unbindPlacedWidget` / đồng bộ lại, nếu `placed.json` có ít nhất 1 widget `WEATHER` thì `schedule()`, nếu không còn thì `cancel()`.
  * Mất mạng tự động hiển thị bản cache cuối của đúng tọa độ đó kèm dấu thời gian cập nhật.
* **Đổi ngày (Lịch tháng & dòng ngày vẽ bằng Canvas)**: `ACTION_DATE_CHANGED` không nhận được qua manifest, nên dùng `AlarmManager.setWindow(RTC, nửa đêm kế tiếp, 5 phút, PendingIntent → DayChangeReceiver)` (không cần quyền exact alarm). `DayChangeReceiver` vẽ lại các widget `CALENDAR_BATTERY` có `mode` là `CALENDAR` hoặc `COMBINED` rồi tự đặt alarm cho ngày hôm sau. Đăng ký thêm `ACTION_TIME_CHANGED` và `ACTION_TIMEZONE_CHANGED` (được phép khai báo trong manifest) để vẽ lại khi người dùng chỉnh giờ/múi giờ. Alarm chỉ được đặt khi có ít nhất 1 widget lịch đang ghim.
* **Pin**: Không đăng ký `BroadcastReceiver` lắng nghe `ACTION_BATTERY_CHANGED` chạy ngầm liên tục. Khai báo `android:updatePeriodMillis="1800000"` (30 phút — hệ thống Android tự động hoãn không đánh thức máy khi màn hình tắt/ngủ nên 0% hao pin chờ) trong `padcraft_widget_info.xml`. Mỗi khi `onUpdate` định kỳ chạy, `PadCraftWidgetProvider` **chỉ lọc và vẽ lại các widget `CALENDAR_BATTERY` có `mode` là `BATTERY` hoặc `COMBINED`** (bỏ qua Clock/Quote/Weather), kết hợp chạm nhẹ vào góc widget để đọc tức thì `BatteryManager` (`BATTERY_PROPERTY_CAPACITY`) và làm mới ngay khi cần.

### 7.2. Schema JSON chuẩn hóa (Lưu trong `filesDir/configs/`)

Mỗi file là một object có `schemaVersion` ở gốc để migrate về sau: `{ "schemaVersion": 1, "items": [ ... ] }`. Bộ đọc/ghi dùng chung cấu hình **`Json { ignoreUnknownKeys = true; coerceInputValues = true; encodeDefaults = true }`** (bỏ qua trường lạ từ bản mới hơn, tự ép enum lạ về giá trị mặc định, và luôn ghi đầy đủ các trường có default như `schemaVersion = 1` hay `decorPattern = NONE`). Các ví dụ dưới đây chỉ in phần `items`.

**`widgets.json`** (Đa hình theo trường `"type"` của `kotlinx.serialization`, mã màu Hex `#AARRGGBB` dễ đọc — alpha nằm luôn trong mã màu):
> Mỗi subclass của `WidgetSpec` **bắt buộc** gắn `@SerialName("CLOCK_DIGITAL")`, `@SerialName("CLOCK_ANALOG")`, `@SerialName("PHOTO_QUOTE")`, `@SerialName("WEATHER")`, `@SerialName("CALENDAR_BATTERY")`, `@SerialName("COUNTDOWN")`, `@SerialName("HABIT_CHECK")`, `@SerialName("WEEK_SCHEDULE")`, `@SerialName("MUSIC_MOOD")`, `@SerialName("POLAROID_PHOTO")`, `@SerialName("CONTROL_BUBBLE")` để giá trị `"type"` ổn định, không phụ thuộc tên class/package khi refactor. Các enum (`DecorPattern`, `CalendarBatteryMode`, `IconStyle`) cũng gắn `@SerialName` và khai báo giá trị mặc định trong data class để `coerceInputValues = true` hoạt động. `stickerRef` / `imageRef` / `cornerBadgeRef` theo quy ước `builtin:` / `media/` ở mục 4.

### 6.1. Bộ 4 Theme Mẫu Tích hợp Sẵn (`assets/themes/`)
* **`sky_meadow_chibi`** (*Bầu Trời Hoa Cỏ & Thú Chibi*): Hình nền ngang/dọc, bộ 24 icon ứng dụng, bộ 6 sticker, icon app `padcraft_app_icon.jpg` và `theme_pack.json`.
* **`strawberry_picnic`** (*Dã Ngoại Dâu Tây & Bánh Ngọt*): Hình nền ngang, bộ 6 sticker gấu/thỏ picnic dâu tây và `theme_pack.json`.
* **`starry_dream`** (*Đêm Sao Mộng Mơ & Mây Ngủ*): Hình nền ngang, bộ 6 sticker mèo/cừu/trăng sao và `theme_pack.json`.
* **`sakura_breeze`** (*Gió Hoa Anh Đào & Mèo Trà Sữa*): Hình nền ngang, bộ 6 sticker Shiba/mèo matcha/hoa anh đào và `theme_pack.json`.
```json
[
  {
    "configId": "w_clock_01",
    "name": "Đồng hồ Mây Ban Mai",
    "themeMoodId": "pastel_sky",
    "bgColorHex": "#FFBCE3FA",
    "bgGradientEndHex": "#FFFFFDF7",
    "borderColorHex": "#CCFFFFFF",
    "cornerRadiusDp": 26.0,
    "bgImagePath": null,
    "stickerRef": "builtin:chibi_cat_cloud",
    "decorPattern": "CLOUDS_AND_SPARKLES",
    "updatedAt": 1795585000000,
    "spec": {
      "type": "CLOCK_DIGITAL",
      "use24Hour": true,
      "showDate": true,
      "builtInFontResName": "rounded",
      "textColorHex": "#FF3B4D6B",
      "fontScale": 1.0
    }
  },
  {
    "configId": "w_weather_01",
    "name": "Thời tiết Hà Nội",
    "themeMoodId": "botanical_sage",
    "bgColorHex": "#FFDCEAD3",
    "bgGradientEndHex": "#FFFAF6EB",
    "borderColorHex": "#CCFFFFFF",
    "cornerRadiusDp": 26.0,
    "bgImagePath": "media/bg_a1b2c3.webp",
    "stickerRef": "media/sticker_7f3e9a.webp",
    "decorPattern": "MEADOW_HILLS",
    "updatedAt": 1795585200000,
    "spec": {
      "type": "WEATHER",
      "cityName": "Hà Nội",
      "lat": 21.0285,
      "lon": 105.8542,
      "customFontPath": "fonts/mali_semibold.ttf",
      "textColorHex": "#FF3E5641"
    }
  }
]
```

**`icons.json`** (Danh sách mẫu Icon 1x1 tùy chỉnh):
```json
[
  {
    "iconId": "ic_notes_01",
    "targetPackage": "com.miui.notes",
    "targetActivity": "com.miui.notes.ui.NotesListActivity",
    "displayLabel": "Ghi chú",
    "showLabel": true,
    "labelColorHex": "#FF3B4D6B",
    "style": "AUTO_FRAME",
    "imageRef": "media/icon_notes.png",
    "bgColorHex": "#FFFFE5EC",
    "borderColorHex": "#E6FFFFFF",
    "cornerBadgeRef": "builtin:badge_sakura",
    "cornerRadiusDp": 18.0,
    "updatedAt": 1795585300000
  }
]
```

**`placed.json`** (Các instance thực tế đang nằm ngoài Home Screen của Xiaomi Pad):
```json
[
  {
    "appWidgetId": 42,
    "kind": "WIDGET",
    "targetId": "w_clock_01",
    "landWidthDp": 320,
    "landHeightDp": 150,
    "portWidthDp": 280,
    "portHeightDp": 140,
    "updatedAt": 1795585500000
  }
]
```

---

## 8. Quy trình Build & Cài đặt Siêu Nhẹ bằng CLI (Không cần Android Studio)

Dự án được thiết kế để biên dịch, ký số và cài đặt trực tiếp từ dòng lệnh PowerShell dựa trên bộ **Standalone Android SDK** và **JDK 17** đã có sẵn trên máy, tiết kiệm hàng chục GB dung lượng đĩa và RAM so với việc cài Android Studio.

### 8.1. Môi trường sẵn có trên máy phát triển
* **JDK**: OpenJDK 17 (`JAVA_HOME = C:\Program Files\Eclipse Adoptium\jdk-17.0.21.9-hotspot`) — tương thích với Android Gradle Plugin (AGP) 8.x và Kotlin 2.x.
* **Android SDK**: `ANDROID_HOME = C:\AndroidSDK`
  * Đã cài đặt sẵn: `platforms\android-34`, `build-tools\34.0.0`, `platform-tools\adb.exe`, `cmdline-tools\latest\bin\sdkmanager.bat` và `licenses`.
  * **Cần cài thêm một lần** (để dùng được các bản AndroidX / Compose hiện hành):
    ```powershell
    & "C:\AndroidSDK\cmdline-tools\latest\bin\sdkmanager.bat" "platforms;android-35" "build-tools;35.0.0"
    ```
* **Phiên bản build (khác `cam-hud`)**: Project `cam-hud` (`D:\HaiTNDev\cam-hud`) dùng **Gradle 8.5 + AGP 8.2.2 + Kotlin 1.9.22 + compileSdk 34**. Bộ này **không dùng được** cho PadCraft: Gradle 8.5 chỉ chạy được tối đa AGP 8.3 (AGP 8.4 cần Gradle ≥ 8.6), mà AGP 8.3 chưa hỗ trợ chính thức `compileSdk 35`; Kotlin 1.9 cũng không có plugin `kotlin.plugin.compose`. PadCraft dùng bộ:

  | Thành phần | Phiên bản |
  | :--- | :--- |
  | Gradle Wrapper | **8.11.1** (hoặc mới hơn trong dòng 8.x) |
  | Android Gradle Plugin | **8.7.x** (hỗ trợ `compileSdk 35`, chạy với JDK 17) |
  | Kotlin + plugin `compose` / `serialization` | **2.x** (cùng một phiên bản Kotlin) |

  Thư viện đã tải về nằm ở `~/.gradle/caches/modules-2` và **dùng chung cho mọi phiên bản Gradle**, nên không cần giữ 8.5 chỉ để tận dụng cache.
* **Gradle Wrapper lần đầu (mượn bản 8.5 có sẵn trên máy)**: Bản Gradle 8.5 mà `cam-hud` đã tải nằm trong `%USERPROFILE%\.gradle\wrapper\dists\gradle-8.5-bin\<hash>\gradle-8.5\bin\gradle.bat`. Dùng nó **chỉ để sinh wrapper** cho bản mới, không cần tải Gradle rời:
  ```powershell
  $g = Get-ChildItem "$env:USERPROFILE\.gradle\wrapper\dists\gradle-8.5-bin" -Recurse -Filter gradle.bat | Select-Object -First 1
  & $g.FullName wrapper --gradle-version 8.11.1
  ```
  Chạy lệnh này tại thư mục gốc dự án **sau khi** đã có `settings.gradle.kts` (tối thiểu chỉ cần `rootProject.name = "PadCraft"`) để Gradle nhận diện đúng thư mục build. Lần build đầu `gradlew.bat` sẽ tự tải Gradle 8.11.1. Sau đó commit `gradlew`, `gradlew.bat`, `gradle/wrapper/*`; từ đó mọi lệnh chỉ dùng `.\gradlew.bat`.

### 8.2. Cấu hình Gradle tối ưu RAM & Dung lượng APK
1. **`local.properties`** (Trỏ thẳng tới SDK nhẹ trên máy, không commit lên Git):
   ```properties
   sdk.dir=C\:\\AndroidSDK
   ```
2. **`gradle.properties`** của dự án (Giới hạn RAM của tiến trình nền Gradle để máy luôn nhẹ; R8 Full Mode đã là mặc định từ AGP 8.0 nên không cần khai báo):
   ```properties
   org.gradle.jvmargs=-Xmx1536m -Dfile.encoding=UTF-8
   org.gradle.daemon=true
   org.gradle.parallel=true
   org.gradle.caching=true
   android.useAndroidX=true
   android.nonTransitiveRClass=true
   ```
3. **Cấu hình `app/build.gradle.kts` cốt lõi**:
   * Plugins: `com.android.application`, `org.jetbrains.kotlin.android`, **`org.jetbrains.kotlin.plugin.compose`** (bắt buộc với Compose từ Kotlin 2.0), `org.jetbrains.kotlin.plugin.serialization`.
   * `compileSdk = 35`, `targetSdk = 35`, `minSdk = 31` (dùng gói `android-35` đã cài ở 8.1).
   * **Tách debug và release để cài song song**: `buildTypes.debug { applicationIdSuffix = ".debug"; versionNameSuffix = "-debug" }`. Bản debug (ký bằng debug key) và bản release (ký bằng `.jks`) có `applicationId` khác nhau (`com.personal.padcraft.debug` / `com.personal.padcraft`), nên chuyển qua lại **không bao giờ** gặp `INSTALL_FAILED_UPDATE_INCOMPATIBLE` và không phải gỡ app (gỡ app = mất toàn bộ widget đang ghim). Đặt `android:label` của bản debug là "PadCraft (Debug)" (qua `resValue` hoặc `src/debug/res/values/strings.xml`) để phân biệt trong danh sách widget. `RenderCacheProvider` dùng `android:authorities="${applicationId}.rendercache"` để 2 bản không trùng authority.
   * `packaging { resources { excludes += setOf("/META-INF/{AL2.0,LGPL2.1}", "DebugProbesKt.bin", "kotlin-tooling-metadata.json") } }`.
   * Không cần `abiFilters`: app không có thư viện native (`.so`) nên bộ lọc ABI không đổi dung lượng APK.
4. **Ký Release — không để mật khẩu trong repo**:
   * Đặt thông tin ký trong `%USERPROFILE%\.gradle\gradle.properties` (file cấp người dùng, nằm ngoài dự án):
     ```properties
     PADCRAFT_STORE_FILE=D:/keys/padcraft-release.jks
     PADCRAFT_STORE_PASSWORD=...
     PADCRAFT_KEY_ALIAS=padcraft
     PADCRAFT_KEY_PASSWORD=...
     ```
   * `signingConfigs.release` đọc bằng `providers.gradleProperty("PADCRAFT_STORE_FILE")`... Nếu thiếu bất kỳ thuộc tính nào, `build.gradle.kts` phải **báo lỗi dừng build** (`error("Thiếu PADCRAFT_STORE_FILE...")`) khi chạy task release, không được âm thầm xuất APK release chưa ký.
   * `.gitignore` của dự án tối thiểu gồm: `local.properties`, `*.jks`, `*.keystore`, `build/`, `.gradle/`, `app/build/`.
5. **Quy tắc R8 (`app/proguard-rules.pro`)**: `kotlinx-serialization-json` đã kèm sẵn consumer rules cho R8, nên chỉ cần:
   * Gắn `@SerialName` cố định cho mọi class đa hình (xem mục 7.2).
   * Kiểm chứng bằng **smoke test bản Release trên máy** (mở Studio → tạo/lưu/đọc lại một mẫu của mỗi loại widget). Lưu ý: unit test JVM (`testDebugUnitTest`) chạy trên code **chưa** qua R8, nên chỉ chứng minh logic serialize đúng, không chứng minh R8 giữ đủ serializer. Chỉ bổ sung rule thủ công nếu bản Release thực sự làm mất serializer.
6. **Unit test JVM không có Android framework**: các class `android.*` (`Color`, `Bundle`, `AtomicFile`, `Bitmap`...) trong `src/test` chỉ là stub và báo lỗi "Method not mocked". Quy tắc:
   * Logic cần test viết bằng **Kotlin thuần**: `ColorHexParser` tự parse `"#AARRGGBB"` → `Int` (không gọi `android.graphics.Color`); `WidgetSizeResolver` nhận các số `Int` (min/max width/height) thay vì `Bundle`; `BatchPinCoordinator` nhận sự kiện qua interface; `ThemePackManager` kiểm tra đường dẫn bằng `java.io.File` / `java.util.zip`.
   * Lớp mỏng phía Android (đọc `Bundle`, gọi `AtomicFile`, vẽ `Canvas`) không unit test, được kiểm chứng trên máy ở tiêu chí nghiệm thu của từng Phase.

### 8.3. Các lệnh CLI làm việc hằng ngày (PowerShell)

#### Bước 1: Tạo Keystore cá nhân một lần duy nhất (dùng `keytool` có sẵn của JDK 17)
> [!TIP]
> Luôn ký bằng cùng một file `.jks` cá nhân để mọi lần nâng cấp APK sau này chỉ cần cài đè (`adb install -r`) mà không mất các widget đang ghim trên màn hình Xiaomi Pad.

> [!WARNING]
> **Backup file `.jks` và mật khẩu ra ít nhất 2 nơi** (ví dụ USB + trình quản lý mật khẩu). Mất keystore = không thể cài đè bản mới, buộc phải gỡ app → mất toàn bộ widget đang ghim và dữ liệu trong `filesDir`. Đặt keystore **ngoài thư mục dự án** (ví dụ `D:\keys\`).

```powershell
keytool -genkeypair -v -keystore D:\keys\padcraft-release.jks -keyalg RSA -keysize 2048 -validity 10000 -alias padcraft
```

#### Bước 2: Biên dịch APK siêu nhẹ bằng Gradle Wrapper
```powershell
# Build bản Debug để test nhanh khi đang code:
.\gradlew.bat assembleDebug

# Build bản Release đã nén R8 (~3-6 MB) để dùng thật lâu dài trên Xiaomi Pad:
.\gradlew.bat assembleRelease
```

#### Bước 3: Kết nối Xiaomi Pad (Cáp USB hoặc Không dây) & Cài đặt nhanh qua `adb`
> [!IMPORTANT]
> Trên Xiaomi HyperOS, trong **Tùy chọn nhà phát triển (Developer options)**, ngoài mục *Gỡ lỗi USB (USB debugging)*, cần bật thêm hai công tắc đặc thù của Xiaomi là **"Cài đặt qua USB" (Install via USB)** và **"Gỡ lỗi USB (Cài đặt bảo mật)"** để `adb install` không bị báo lỗi `INSTALL_FAILED_USER_RESTRICTED`.

```powershell
# Cách A — Cắm cáp USB: kiểm tra thiết bị nhận diện
adb devices

# Cách B — Cài không dây qua Wi-Fi (Bật "Gỡ lỗi không dây / Wireless debugging" trên Xiaomi Pad):
adb pair <IP_XIAOMI_PAD>:<PORT_PAIRING>
adb connect <IP_XIAOMI_PAD>:<PORT_CONNECT>

# Cài đặt đè APK Release (giữ nguyên toàn bộ dữ liệu & widget ngoài màn hình):
adb install -r app\build\outputs\apk\release\app-release.apk
```

#### Bước 4: Kiểm tra dung lượng APK & Theo dõi Log trực tiếp không cần IDE
```powershell
# Kiểm tra kích thước APK sau khi nén R8 (MB):
Get-Item app\build\outputs\apk\release\app-release.apk | Select-Object Name, @{N="SizeMB";E={[math]::Round($_.Length/1MB, 2)}}

# Xem log riêng của PadCraft (lọc lỗi crash / render widget):
adb logcat -v time *:S PadCraft:* AndroidRuntime:E
```

### 8.4. Script Build & Cài đặt 1 Chạm (`deploy.bat` & `deploy-release.bat` theo mẫu `cam-hud`)
Học theo workflow gọn nhẹ của project `cam-hud` (`D:\HaiTNDev\cam-hud\deploy.bat`), dự án cung cấp 2 file script `.bat` ở thư mục gốc để chỉ cần 1 lệnh là **Build APK → Cài qua `adb install -r` → Mở thẳng App**:

* **`deploy.bat`** (Dùng khi đang code & test nhanh bản Debug):
  ```bat
  @echo off
  setlocal
  echo ==========================================================
  echo [PadCraft] Building Debug APK, Installing via ADB ^& Launching
  echo ==========================================================

  if defined ANDROID_HOME (
      set "PATH=%ANDROID_HOME%\platform-tools;%PATH%"
  ) else if exist "C:\AndroidSDK\platform-tools" (
      set "PATH=C:\AndroidSDK\platform-tools;%PATH%"
  )

  call .\gradlew.bat assembleDebug
  if %ERRORLEVEL% neq 0 exit /b %ERRORLEVEL%

  adb install -r app\build\outputs\apk\debug\app-debug.apk
  if %ERRORLEVEL% neq 0 exit /b %ERRORLEVEL%

  rem Bản debug có applicationIdSuffix ".debug" nên package khác bản release:
  adb shell am start -n com.personal.padcraft.debug/com.personal.padcraft.ui.MainActivity
  endlocal
  ```
* **`deploy-release.bat`** (Dùng xuất bản nén R8 siêu nhẹ ~3–6 MB đã ký `.jks` cá nhân để cài dùng thật lâu dài trên Xiaomi Pad):
  * Thực hiện `.\gradlew.bat testDebugUnitTest assembleRelease` → in dung lượng thực tế của `app\build\outputs\apk\release\app-release.apk` → chạy `adb install -r app\build\outputs\apk\release\app-release.apk` → mở `com.personal.padcraft/com.personal.padcraft.ui.MainActivity`.
  * Nếu thiếu thông tin ký (`PADCRAFT_STORE_FILE`...), Gradle tự dừng build (xem 8.2 mục 4) → script dừng theo `%ERRORLEVEL%`, không cài APK chưa ký.
  * Kiểm tra thêm chữ ký trước khi cài: `& "$env:ANDROID_HOME\build-tools\35.0.0\apksigner.bat" verify --print-certs app\build\outputs\apk\release\app-release.apk`.

---

## 9. Đặc tả Thiết kế Thẩm mỹ — "Pastel Sky & Botanical Chibi"

Để giao diện mang không khí **bầu trời, cỏ cây hoa lá & Chibi đáng yêu** (nhẹ nhàng kiểu Studio Ghibli / sticker pastel) mà vẫn giữ được mục tiêu **APK 3–6 MB** và độ sắc nét trên màn hình 2.5K/3K của Xiaomi Pad, hệ thống thẩm mỹ được thiết kế theo 4 nguyên tắc sau:

### 9.1. Bảng màu & Ngôn ngữ "Sticker Mây"
* **4 Mood Chủ đề Tích hợp sẵn** (chọn 1 chạm trong Studio):
  1. **Ban mai (`pastel_sky`)**: Gradient xanh trời `#BCE3FA` → trắng mây kem `#FFFDF7`; chữ `#3B4D6B`; điểm nhấn xanh lá non `#7BC96F` & vàng hoa cúc `#FFD66B`.
  2. **Hoàng hôn (`peach_sunset`)**: Gradient hồng đào `#FFD1C1` → tím oải hương `#D8C7FF`; chữ nâu socola `#4A3531` (dịu mắt hơn đen tuyền).
  3. **Vườn Matcha (`botanical_sage`)**: Xanh bơ `#DCEAD3` → nền giấy kem `#FAF6EB`; chữ xanh rêu `#3E5641`; điểm nhấn hoa anh đào `#F7B2C4`.
  4. **Đêm Đầy sao (`dreamy_night`)**: Xanh chàm `#1E2749` → tím than `#2F365F`; chữ trắng kem `#FFF9E6`; trăng sao vàng `#FFEAA7`.
* **Chất liệu "Sticker Viền Trắng"**: Widget bo góc mềm (`24–28dp`), Icon 1x1 bo squircle (`18dp`), kết hợp viền mảnh sáng mờ (`1.5–2dp` `#CCFFFFFF`) giúp từng thẻ nổi bật rõ trên mọi hình nền ngoài Home Screen.
* **Typography (quyết định đã chốt khi triển khai)**: **6 font cho `TextClock`** dùng **họ font hệ thống** của Android thay vì nhúng `.ttf` vào `res/font/` — đủ dấu tiếng Việt trên HyperOS, 0 KB APK, không cần subset/giấy phép. Danh sách nằm ở `BuiltinClockFonts` (khóa lưu trong `builtInFontResName`):
  | Khóa | Nhãn UI | `fontFamily` | Layout |
  | :--- | :--- | :--- | :--- |
  | `rounded` | Bo tròn | `sans-serif-rounded` | `widget_clock_font_01` |
  | `medium` | Hiện đại | `sans-serif-medium` | `widget_clock_font_02` |
  | `casual` | Thân thiện | `casual` | `widget_clock_font_03` |
  | `cursive` | Viết tay | `cursive` | `widget_clock_font_04` |
  | `serif` | Cổ điển | `serif` | `widget_clock_font_05` |
  | `condensed` | Gọn | `sans-serif-condensed-medium` | `widget_clock_font_06` |
  * Các khóa cũ theo kế hoạch ban đầu (`nunito_bold`, `quicksand_bold`, `mali_semibold`, `patrick_hand`, `baloo2_bold`, `comfortaa_bold`) vẫn đọc được và được ánh xạ sang đúng layout cũ.
  * Live Preview vẽ bằng **cùng họ font** (`Typeface.create(family, ...)`) nên khớp widget ngoài Home Screen.
  * Font cá nhân `.ttf`/`.otf` vẫn dùng được cho nhóm widget vẽ `Canvas` (`PHOTO_QUOTE`, `WEATHER`, `CALENDAR_BATTERY`) qua `filesDir/fonts/`.
  * Nếu sau này muốn font OFL riêng (Nunito, Quicksand...) cho `TextClock`: thêm `res/font/*.ttf` + 1 layout/font + 1 dòng trong `BuiltinClockFonts`.

### 9.2. Chiến lược Đồ họa Siêu nhẹ (< 500 KB tài nguyên, tính cả font)
Chia đồ họa thành 2 lớp để vừa giống vẽ tay, vừa không làm nặng APK:
1. **Lớp Phong cảnh vẽ bằng `Canvas` / `Path` (`BotanicalDecorationDrawer` — 0 KB APK)**:
   * Đám mây bồng bềnh, dải đồi cỏ uốn lượn ở đáy widget, nhành lá góc thẻ, tia nắng, trăng lưỡi liềm, sao 4 cánh (`✦`) đều vẽ bằng đường cong Bezier (`Path`) trên `Canvas` → sắc nét tuyệt đối ở mọi độ phân giải 3K.
   * Tích hợp **`ProceduralWallpaperGenerator`** sinh hình nền bầu trời pastel + mây + đồi cỏ đồng bộ mã màu với bộ Widget/Icon đang chọn mà không tốn dung lượng ảnh mẫu.
2. **Lớp Chibi & Hoa lá dạng Sticker Vector / WebP (~200–300 KB)**:
   * **Ưu tiên VectorDrawable XML** (nét sắc ở mọi kích thước, thường 3–10 KB/sticker). Chỉ dùng WebP cho sticker có texture khó vẽ vector, ở kích thước **512×512px** (sticker ở góc widget 4x2 trên màn 3K hiển thị khoảng 300–450px, nên 256px sẽ bị mờ), ~20–35 KB/sticker.
   * **Đã triển khai**: sticker và bộ icon là WebP cắt từ sheet thiết kế `assets/themes/sky_meadow_chibi/` bằng `tools/slice_theme_assets.py` (tách nền giấy, `res/drawable-nodpi/`), danh mục nằm ở `BuiltinAssets` — 6 sticker Chibi, **24 icon 1x1 "Sky Meadow"** (Icon Studio gợi ý theo package, áp dụng ở chế độ `DIE_CUT_STICKER`) và launcher icon adaptive. Tổng ~380 KB, APK release 2.8 MB.
   * **Danh mục sticker có sẵn** (`builtin:`, kế hoạch ban đầu):
     * 6 sticker trang trí chung: *Mèo ngủ trên mây, Thỏ ôm lá, Gấu uống trà, Cáo dưới hoa anh đào, Đám mây cười, Chậu sen đá*.
     * Biến thể cho **Sky Mood Weather** (1 nhân vật × 4 trạng thái): *nắng, mây, mưa (che ô lá sen), đêm (ôm gối dưới trăng sao)*.
     * 4–6 huy hiệu góc cho Icon 1x1 (`cornerBadgeRef`): *hoa anh đào, lá, sao, hoa cúc...*.
     * Tổng khoảng 14–16 tài nguyên → ngân sách **~200–300 KB** (đã cập nhật trong bảng dung lượng của kế hoạch triển khai).
   * **Nguồn hình**: lấy cảm hứng phong cách từ tranh vẽ tay kiểu Ghibli / sticker pastel, nhưng mọi sticker đóng gói trong APK phải **do mình tự vẽ** hoặc lấy từ nguồn có **giấy phép rõ ràng cho phép dùng lại** (ví dụ CC0 / CC-BY, ghi nguồn trong `docs/asset_credits.md`). Không dùng nhân vật hay hình ảnh của tác phẩm có bản quyền.
   * Hỗ trợ người dùng **import thêm sticker PNG tách nền** từ thư viện cá nhân vào `filesDir/media/sticker_<uuid>.webp` (ref `media/...`) để tùy biến không giới hạn.

### 9.3. Bộ 5 Widget, Icon 1x1 & Giao diện Studio 3-Cột
* **5 Mẫu Widget Chủ đề**:
  1. **Cloud Clock**: Nền gradient bầu trời + đồi cỏ/mây `Canvas` + sticker Chibi góc thẻ + `TextClock` chữ bo tròn (`0% pin`).
  2. **Flower Analog Clock**: Mặt đồng hồ vòng hoa/cánh hoa cúc + kim nhành lá chạy trên `AnalogClock` API 31+ (`0% pin`). Mặt nhiều màu → đổi màu bằng cách vẽ lại ảnh, không dùng tint (xem 6.1).
  3. **Chibi Polaroid Quote**: Khung Polaroid viền kem có *washi tape* hoa lá **sát mép trên, nằm trong khung** (không tràn ra ngoài outline — xem 6.3), ảnh cá nhân hoặc Chibi + dòng ghi chú font viết tay.
  4. **Sky Mood Weather**: Tự đổi nền bầu trời & biểu cảm sticker Chibi theo dữ liệu Open-Meteo (Nắng → đón nắng; Mưa → che ô lá sen; Đêm → ôm gối dưới trăng sao).
  5. **Sprout Battery & Petal Calendar**: Pin hiển thị dạng **chậu cây mọc mầm / thanh mây đong đầy**; lịch tháng đánh dấu ngày hôm nay bằng bông hoa nhỏ hoặc dấu chân mèo.
* **Icon 1x1 "Sticker & Khung Pastel"**:
  * Hỗ trợ dùng ảnh Chibi tách nền trực tiếp **hoặc** chế độ **Auto-Frame Pastel** (đặt icon/ký tự app vào nền màu pastel + viền sticker trắng + họa tiết góc lá/sao/hoa anh đào `cornerBadgeRef`) để đồng bộ nhanh hàng loạt icon.
* **UI trong App PadCraft Studio**:
  * Nền app **Kem sữa ấm `#FFFBF4`** (chế độ Đêm `#171C2B`), thẻ card bo `24dp`; vùng **Live Preview** ở giữa đặt thử Widget/Icon lên nền bầu trời mô phỏng Home Screen Xiaomi Pad để ngắm trước khi ghim.
  * **Edge-to-Edge chuẩn Android 15 (`targetSdk = 35`) & HyperOS Tablet**: `MainActivity` và `WidgetConfigActivity` bật `enableEdgeToEdge()`, áp dụng `WindowInsets.safeDrawing` và chừa khoảng trống an toàn ở chính giữa mép trên màn hình để không bị cụm **nút 3 chấm điều khiển cửa sổ đa nhiệm** đặc thù của HyperOS che khuất thanh tiêu đề / nút thao tác.
