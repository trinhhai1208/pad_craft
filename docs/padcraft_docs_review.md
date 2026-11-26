# Báo cáo Review Dự án PadCraft Studio so với Docs (Lần 2)

Đối chiếu lại toàn bộ mã nguồn hiện tại của **PadCraft Studio** sau đợt cập nhật với bộ tài liệu mới nhất trong `docs/` ([padcraft_architecture_docs.md](file:///D:/HaiTNDev/theme_custom/docs/padcraft_architecture_docs.md), [padcraft_implementation_plan.md](file:///D:/HaiTNDev/theme_custom/docs/padcraft_implementation_plan.md), [asset_credits.md](file:///D:/HaiTNDev/theme_custom/docs/asset_credits.md)).

> [!IMPORTANT]
> Theo quy tắc dự án, báo cáo này **chỉ kiểm tra độc lập, giải thích nguyên nhân và đề xuất giải pháp**, không tự ý chỉnh sửa bất kỳ file nào trong thư mục dự án `d:\HaiTNDev\theme_custom`.

---

## 1. Tổng quan Sau Đợt Cập nhật (Build & Test Thực tế)

* **Unit Test JVM**: **29/29 bài test PASS** trên 9 bộ test (`AssetRefTest`, `BatchPinCoordinatorTest`, `ColorHexParserTest`, `ModelSerializationTest`, `RenderCacheAndOrphanTest`, `SmokeUnitTest`, `ThemePackImportTest`, `ThemePackManagerTest`, `WidgetSizeResolverTest`).
* **Build Debug & Release**: Biên dịch sạch, `app-release.apk` đạt **2.23 MB** (siêu nhẹ, khớp giải thích tại mục 4 của [padcraft_implementation_plan.md](file:///D:/HaiTNDev/theme_custom/docs/padcraft_implementation_plan.md#L240)).
* **Mức độ khớp Docs**: Tăng mạnh từ ~75% ở vòng 1 lên **~92%**. Toàn bộ 4 lỗi **P0** của vòng 1 đã được xử lý triệt để; tài liệu và code đã thống nhất về cơ chế font hệ thống (`BuiltinClockFonts`).
* **Điểm cần lưu ý mới**: Quá trình tối ưu ở đợt sửa vừa qua đã làm phát sinh **2 lỗi logic bất đồng bộ/vòng đời mức Cao (P1 mới)** trên thiết bị thật và **3 điểm nhỏ (P2)**.

| Giai đoạn / Hạng mục | Vòng 1 | Vòng 2 | Đánh giá hiện tại |
| :--- | :---: | :---: | :--- |
| **Phase 1 — Khung Gradle CLI, Keystore & R8** | 95% | **98%** | Đã bổ sung `.kotlin/` vào [.gitignore](file:///D:/HaiTNDev/theme_custom/.gitignore#L9) và tách `@string/icon_widget_label` cho bản Debug/Release. Chỉ còn chưa tạo Git commit đầu tiên. |
| **Spike — Kiểm chứng HyperOS Launcher** | Thiếu | **Chờ máy thật** | Vẫn chưa có `docs/hyperos_spike_results.md` (cần chạy thực nghiệm trên Xiaomi Pad thật). |
| **Phase 2 — Data Layer, JSON & Asset Store** | 90% | **99%** | Đã thêm `ALLOCATOR_SOFTWARE`, cắt vuông tâm `centerCropSquare`, `recentImports` chống xóa nhầm file vừa import, và tách `TextFileStore` seam cho JVM test. |
| **Phase 3 — Core Rendering & Widget Provider** | 75% | **88%** | Đã chuẩn hóa `BuiltinClockFonts`, render `AnalogClock` 1 lần/lượt, `filesToPrune` theo số `version`, vẽ Lịch hoa / Pin mầm cây / Trăng lưỡi liềm. **Còn 1 lỗi mới ở điều kiện `hasCache` trong `onUpdate` sau khi reboot**. |
| **Phase 4 — Studio 3-Cột & Widget Editor** | 65% | **94%** | Đã có chọn loại `WidgetSpec`, `ColorHexEditor` (`themeMoodId = "custom"`), chọn ảnh nền `bgImagePath`, slider `textSizeSp`, sửa nút `"Chọn"` ở `WidgetConfigActivity`. Còn 1 race nhỏ khi chọn thành phố lúc mạng chậm. |
| **Phase 5 — Icon 1x1 Queue & Wallpaper 2 Chiều** | 55% | **85%** | Đã sửa Batch Pin với app chưa lưu, giữ cấu hình cũ, làm mờ icon khi gỡ app, tách ảnh preview 1024px cho Wallpaper. **Còn 1 lỗi mới ở timer `delay(1500L)` của Batch Pin và lỗi lộ viền đen khi kéo pan Wallpaper ở `zoom = 1x`**. |
| **Phase 6 — Thời tiết, Backup `.zip` & HyperOS** | 80% | **97%** | Đã fetch thời tiết ngay khi chọn/ghim, hiện `"Cập nhật HH:mm"`, vẽ lại cả Icon sau khi nhập `.zip`, và phủ đủ toàn bộ kịch bản unit test nghiệm thu ở `ThemePackImportTest`. |

---

## 2. Xác nhận Nghiệm thu các Hạng mục từ Vòng 1

Tất cả các bản sửa dưới đây đã được kiểm tra từng dòng code và xác nhận hoạt động đúng thiết kế:

1. **Sửa dứt điểm crash `Hardware Bitmap` (`P0-1` cũ)**: `ImageDecoder` trong cả [WallpaperCropEngine.kt](file:///D:/HaiTNDev/theme_custom/app/src/main/java/com/personal/padcraft/domain/renderer/WallpaperCropEngine.kt#L44) và [AssetFileStore.kt](file:///D:/HaiTNDev/theme_custom/app/src/main/java/com/personal/padcraft/data/storage/AssetFileStore.kt#L148) đều đã đặt `ALLOCATOR_SOFTWARE`; ảnh Icon được cắt vuông ở tâm thay vì ép méo tỷ lệ.
2. **Tối ưu bộ nhớ & closure kéo ảnh Wallpaper (`P0-2` cũ)**: [WallpaperStudioScreen.kt](file:///D:/HaiTNDev/theme_custom/app/src/main/java/com/personal/padcraft/ui/studio/wallpaper/WallpaperStudioScreen.kt#L76-L106) chỉ giải mã 1 lần ở `1024px` cho preview và dùng `rememberUpdatedState` nên kéo mượt, không còn giật về `(0, 0)`.
3. **Sửa hàng đợi Batch Pin & quản lý mẫu Icon (`P0-3` cũ)**: [MainActivity.kt](file:///D:/HaiTNDev/theme_custom/app/src/main/java/com/personal/padcraft/ui/MainActivity.kt#L83-L85) giữ `batchSelection: Map<String, CustomIconConfig>`, [IconStudioScreen.kt](file:///D:/HaiTNDev/theme_custom/app/src/main/java/com/personal/padcraft/ui/studio/icon/IconStudioScreen.kt#L258) tái sử dụng mẫu đã lưu trong `allIcons`, có thêm chỉnh màu/bo góc và xóa mẫu Icon.
4. **Sửa nút `"Chọn"` & tách Main Thread trong `WidgetConfigActivity` (`P0-4` cũ)**: [WidgetConfigActivity.kt](file:///D:/HaiTNDev/theme_custom/app/src/main/java/com/personal/padcraft/ui/WidgetConfigActivity.kt#L117-L178) dùng chung `selectItem` và bọc `withContext(Dispatchers.IO)` cho tác vụ render.
5. **Đồng bộ Font Đồng hồ số giữa Code & Docs (`P1-1` cũ)**: [BuiltinClockFonts.kt](file:///D:/HaiTNDev/theme_custom/app/src/main/java/com/personal/padcraft/domain/renderer/BuiltinClockFonts.kt#L22-L52) hỗ trợ tương thích ngược các khóa cũ (`nunito_bold`...), đồng bộ `Typeface` trên Live Preview và cập nhật nhất quán ở mục 6.1 & 9.1 của [padcraft_architecture_docs.md](file:///D:/HaiTNDev/theme_custom/docs/padcraft_architecture_docs.md#L738-L750).
6. **Hoàn thiện Inspector, Đồ họa Lịch/Pin/Trăng, Backup & Test (`P1-2, P1-4, P1-5, P1-6, P2-1..5` cũ)**: Đầy đủ `WIDGET_TYPES`, [ColorHexEditor.kt](file:///D:/HaiTNDev/theme_custom/app/src/main/java/com/personal/padcraft/ui/components/ColorHexEditor.kt#L41-L96), `bgPicker`, `AnalogUris` render 1 lần, `drawMonthCalendar` (đánh dấu bông hoa), `drawSproutBattery` (chậu cây mọc mầm & nở hoa khi pin ≥ 90%), `drawCrescentMoon`, `renderAllPlacedIcons`, làm mờ icon khi gỡ app, và bộ test [ThemePackImportTest.kt](file:///D:/HaiTNDev/theme_custom/app/src/test/java/com/personal/padcraft/ThemePackImportTest.kt#L33-L165) + [RenderCacheAndOrphanTest.kt](file:///D:/HaiTNDev/theme_custom/app/src/test/java/com/personal/padcraft/RenderCacheAndOrphanTest.kt#L11-L50).

---

## 3. Các Lỗi Phát sinh Mới & Lỗ hổng Tinh vi (Phát hiện ở Vòng 2)

> [!WARNING]
> Hai mục **R2-P1-1** và **R2-P1-2** dưới đây không làm gãy JVM unit test hiện tại nhưng sẽ gây lỗi trực tiếp trên Xiaomi Pad thật trong hai tình huống phổ biến: **khởi động lại máy / restart Launcher** và **ghim hàng loạt từ 2 icon trở lên**.

### R2-P1-1. Widget bị kẹt ở màn hình Placeholder sau khi Reboot (khi chưa bật Autostart) hoặc khi Launcher khởi động lại
* **Mức độ**: Cao (P1)
* **Vị trí**: [PadCraftWidgetProvider.kt](file:///D:/HaiTNDev/theme_custom/app/src/main/java/com/personal/padcraft/system/widget/PadCraftWidgetProvider.kt#L88-L90) và [RenderCacheProvider.kt](file:///D:/HaiTNDev/theme_custom/app/src/main/java/com/personal/padcraft/system/widget/RenderCacheProvider.kt#L104-L107).
* **Nguyên nhân**: Trong `PadCraftWidgetProvider.onUpdate`, điều kiện lọc mới viết:
  ```kotlin
  val mustRender = WidgetBitmapRenderer.needsPeriodicRefresh(config.spec) ||
      !RenderCacheProvider.hasCache(context, id)
  if (!mustRender) continue
  ```
  Thư mục `filesDir/render_cache/` nằm trên bộ nhớ trong bền vững (vẫn tồn tại sau khi tắt máy), trong khi `RemoteViews` trên `AppWidgetService` / `com.miui.home` mất đi sau khi khởi động lại thiết bị hoặc khi HyperOS Launcher bị kill/restart — lúc đó hệ thống hiển thị `initialLayout` (`@layout/widget_placeholder`: *"Chạm để chọn mẫu PadCraft"*) rồi gọi `onUpdate` để lấy lại `RemoteViews`.
  Trên HyperOS, quyền **Autostart mặc định tắt** nên `BootReceiver` không chạy (mục 1 của Docs cũng xác định `BootReceiver` chỉ là dự phòng). Khi `onUpdate` chạy, `RenderCacheProvider.hasCache(context, id)` trả về `true` do file PNG cũ vẫn nằm trên đĩa → `mustRender = false` → bỏ qua `updateAppWidget(id, rv)` → **mọi widget Đồng hồ, Quote, Thời tiết, Lịch kẹt vĩnh viễn ở Placeholder**.
* **Giải pháp đề xuất**: Giữ thêm một tập `pushedIdsInProcess = ConcurrentHashMap.newKeySet<Int>()` trong RAM của tiến trình (xóa `id` khi `onDeleted`). Nếu `id !in pushedIdsInProcess`, luôn dựng và gọi `updateAppWidget(id, rv)` rồi đánh dấu `pushedIdsInProcess.add(id)`; từ lần `onUpdate` định kỳ thứ 2 trở đi trong tiến trình mới bỏ qua các widget `!needsPeriodicRefresh`.

### R2-P1-2. Timer `delay(1500L)` của `ON_RESUME` bắn nhầm sang Icon kế tiếp khi Ghim hàng loạt (`Batch Pin`)
* **Mức độ**: Cao (P1)
* **Vị trí**: [IconStudioScreen.kt](file:///D:/HaiTNDev/theme_custom/app/src/main/java/com/personal/padcraft/ui/studio/icon/IconStudioScreen.kt#L438-L459) và [BatchPinCoordinator.kt](file:///D:/HaiTNDev/theme_custom/app/src/main/java/com/personal/padcraft/system/widget/BatchPinCoordinator.kt#L82-L102).
* **Nguyên nhân**: Xét luồng chuẩn khi người dùng ghim tuần tự 3 icon (`A`, `B`, `C`) và HyperOS **có** trả `PinSuccessReceiver`:
  1. `t = 0ms`: Hiện popup xác nhận của **Icon A** (`activeToken = token_A`), `MainActivity` chuyển sang `ON_PAUSE`.
  2. `t = 1000ms`: Người dùng bấm *"Thêm"* cho Icon A → popup đóng, `MainActivity` vào `ON_RESUME` và khởi chạy coroutine `delay(1500L)` nhưng **không lưu lại `token_A` lúc resume**.
  3. `t = 1100ms`: `PinSuccessReceiver` của **Icon A** chạy xong → `notifyPinSuccess(token_A)` chuyển hàng đợi sang **Icon B** (`activeToken = token_B`) và mở popup xác nhận cho **Icon B**.
  4. `t = 2500ms` (người dùng đang đọc popup của **Icon B**, chưa kịp bấm *"Thêm"*): Coroutine `delay(1500L)` từ bước 2 thức dậy và gọi `engine.onResumeFallback(launcher)`. Do `onResumeFallback` lấy `activeToken` hiện tại (đã là **`token_B`**!), nó kết luận nhầm rằng **Icon B bị hủy**, tăng `cancelledCount` và gọi chồng `requestPinAppWidget` của **Icon C** ngay khi popup **Icon B** vẫn đang mở!
* **Giải pháp đề xuất**:
  - Cho phép đọc `activeToken` hiện tại từ `BatchPinQueueEngine` và truyền `expectedToken` vào `onResumeFallback(expectedToken: String, launcher: PinRequestLauncher)` (nếu `activeToken != expectedToken` thì trả về `null` ngay).
  - Trong `IconStudioScreen`, chụp `val tokenAtResume = BatchPinCoordinator.engine.currentToken() ?: return` ngay khi nhận `ON_RESUME`, và sau `delay(1500L)` kiểm tra thêm `lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)` trước khi gọi fallback.

---

## 4. Các Điểm Hoàn thiện Nhỏ & Hạng mục Tồn đọng có Chủ đích (P2)

### R2-P2-1. Kéo ảnh (`Pan`) trong Wallpaper Studio có thể làm lộ viền đen khi `zoom` nhỏ
* **Vị trí**: [WallpaperCropEngine.kt](file:///D:/HaiTNDev/theme_custom/app/src/main/java/com/personal/padcraft/domain/renderer/WallpaperCropEngine.kt#L65-L79).
* **Chi tiết**: `cropSquare` dịch `left` và `top` theo `offsetXFraction * (sidePx * 0.35f)` mà chưa kẹp biên `coerceIn(sidePx - drawW, 0f)` / `coerceIn(sidePx - drawH, 0f)`. Khi `zoom = 1.0f`, cạnh ngắn của ảnh bằng đúng `sidePx` (không có phần dư để pan), nên kéo tay theo trục đó sẽ đẩy ảnh hở khỏi biên bitmap, tạo thành dải màu đen khi nén ra file `JPEG`.

### R2-P2-2. Trì hoãn cập nhật thành phố Thời tiết tới sau khi tải mạng xong
* **Vị trí**: [WidgetStudioScreen.kt](file:///D:/HaiTNDev/theme_custom/app/src/main/java/com/personal/padcraft/ui/studio/widget/WidgetStudioScreen.kt#L555-L576).
* **Chi tiết**: Khi chọn một thành phố, `onUpdateSelected(updated)` chỉ được gọi sau khi `WeatherSyncJob.refreshNow(...)` trả về (có thể mất tới 8 giây nếu mạng yếu/offline). Nếu trong lúc chờ người dùng bấm *"Ghim ra màn hình"*, chỉnh màu khác, hoặc đổi sang mẫu widget khác, callback muộn sẽ ghim nhầm thành phố cũ hoặc ghi đè/nhảy mẫu đang chọn. Nên gọi `onUpdateSelected(updated)` ngay lập tức, còn khi `refreshNow` xong chỉ kích hoạt làm mới bitmap preview.

### R2-P2-3. Tinh chỉnh UI nhỏ & Các mục ngoài code đã ghi nhận trong Docs
* **`onCreateNew` trong Widget Studio** ([MainActivity.kt](file:///D:/HaiTNDev/theme_custom/app/src/main/java/com/personal/padcraft/ui/MainActivity.kt#L298-L304)): Gán nhãn `themeMoodId = "pastel_sky"` nhưng chưa gán `bgGradientEndHex = "#FFFFFDF7"` cho khớp bộ màu preset `pastel_sky`.
* **`ColorHexEditor`** ([ColorHexEditor.kt](file:///D:/HaiTNDev/theme_custom/app/src/main/java/com/personal/padcraft/ui/components/ColorHexEditor.kt#L48-L51)): Nếu gõ dở chuỗi hex không hợp lệ rồi chuyển sang mẫu khác có trùng mã màu `hex`, `LaunchedEffect(hex)` không chạy lại nên ô nhập vẫn giữ chuỗi lỗi.
* **Vùng chạm làm mới Pin** ([widget_canvas.xml](file:///D:/HaiTNDev/theme_custom/app/src/main/res/layout/widget_canvas.xml#L16-L22)): Đã hoạt động đúng chức năng ở góc trên phải (`56dp`), nhưng hoàn toàn trong suốt nên người dùng khó nhận biết nếu không có ký hiệu gợi ý nhỏ.
* **Hai hạng mục phi-logic đã được ghi nhận rõ**:
  1. `docs/hyperos_spike_results.md` ([padcraft_implementation_plan.md](file:///D:/HaiTNDev/theme_custom/docs/padcraft_implementation_plan.md#L25)) chờ chạy thực nghiệm trên Xiaomi Pad thật.
  2. Bộ 14 vector sticker trong `res/drawable/` hiện là vector hình khối tối giản, chưa phải bộ minh họa Chibi chi tiết 4 trạng thái như mục 9.2 ([padcraft_architecture_docs.md](file:///D:/HaiTNDev/theme_custom/docs/padcraft_architecture_docs.md#L761)).

---

## 5. Trạng thái xử lý Vòng 2 (cập nhật 25/11/2026)

Build Debug + Release thành công, **35/35 unit test PASS** (thêm `Round2FixesTest` + kịch bản timer cũ trong `BatchPinCoordinatorTest`). `app-release.apk` hiện **2.80 MB** (đã gồm ~380 KB artwork Sky Meadow).

| Mục | Trạng thái | Cách xử lý |
| :--- | :---: | :--- |
| R2-P1-1 Widget kẹt Placeholder sau reboot | Đã sửa | Bỏ `RenderCacheProvider.hasCache` (dựa trên đĩa). Thêm `PushedWidgetTracker` (RAM của tiến trình): `onUpdate` luôn vẽ widget mà tiến trình hiện tại chưa push; từ lần sau chỉ vẽ lại widget Pin. `renderWidgetBlocking` đánh dấu đã push; `purge` (onDeleted / reconcile) xóa đánh dấu. |
| R2-P1-2 Timer `ON_RESUME` bắn nhầm icon kế tiếp | Đã sửa | Chụp `currentToken()` ngay lúc `ON_RESUME`; `onResumeFallback(expectedToken, …)` bỏ qua nếu hàng đợi đã sang icon khác; sau `delay(1500)` kiểm tra Activity vẫn `RESUMED`. Test `staleResumeTimerDoesNotCancelTheNextItem`. |
| R2-P2-1 Lộ viền đen khi pan | Đã sửa | `WallpaperCropEngine.panSlackPx()` tính phần ảnh dư thật theo zoom; offset `-1..1` ánh xạ đúng vào phần dư (trục không dư thì đứng yên). Thao tác kéo trong Studio dùng cùng hàm nên ngón tay đi đúng 1:1. |
| R2-P2-2 Chọn thành phố cập nhật muộn | Đã sửa | Gọi `onUpdateSelected` ngay khi chọn; khi tải xong chỉ báo `onWeatherCacheUpdated` để preview đọc lại cache (không ghi đè config cũ). |
| R2-P2-3 `+ Mới` thiếu gradient | Đã sửa | `ThemePresets.newTemplate()` sao chép đủ bộ màu Mood `pastel_sky` (nền, gradient, viền, màu chữ). |
| R2-P2-3 `ColorHexEditor` giữ chuỗi lỗi | Đã sửa | Tham số `resetKey` (`configId` / `iconId`) reset ô nhập khi đổi mẫu, không reset khi đang gõ. |
| R2-P2-3 Vùng chạm làm mới Pin vô hình | Đã sửa | Vẽ biểu tượng ↻ nhỏ trên nền tròn mờ ở giữa vùng chạm 56dp góc trên phải (chỉ widget Pin `BATTERY`/`COMBINED`). |
| R2-P2-3 "14 vector sticker tối giản" | Đã lỗi thời | 6 sticker Chibi đã là WebP vẽ tay + 24 icon Sky Meadow + launcher icon (xem `asset_credits.md`). Còn vector: 4 sticker thời tiết, 4 huy hiệu góc. |
| Spike HyperOS | Chưa làm | Cần chạy trên Xiaomi Pad thật. |

