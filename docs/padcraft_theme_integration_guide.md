# Hướng dẫn Tích hợp Theme, Icon & UI Mẫu vào PadCraft Studio

> [!NOTE]
> Tài liệu này dành cho agent / developer triển khai mã nguồn Android (**Kotlin + Jetpack Compose**) dựa trên bộ tài nguyên mẫu đã thiết kế sẵn trong `assets/themes/` và đặc tả tại [padcraft_architecture_docs.md](./padcraft_architecture_docs.md).

---

## 1. Bản đồ Tài nguyên (`assets/themes/`)

Toàn bộ tài nguyên đồ họa mẫu hiện có trong `assets/themes/`:

```text
assets/themes/
├── themes_gallery.html                      # Preview 4 theme & 6 widget mở rộng
├── sky_meadow_chibi/                        # Theme chính (Bầu Trời Hoa Cỏ & Thú Chibi)
│   ├── padcraft_app_icon.jpg                # Icon chính thức của app PadCraft Studio
│   ├── wallpaper_landscape.jpg              # Hình nền ngang (16:9 -> crop 16:10)
│   ├── wallpaper_portrait.jpg               # Hình nền dọc (9:16 -> crop 10:16, có quote)
│   ├── stickers_sheet.jpg                   # Lưới 3x2 (6 sticker chibi)
│   ├── app_icons_core_sheet.jpg             # Lưới 4x3 (12 icon hệ thống cơ bản)
│   ├── app_icons_social_control_sheet.jpg   # Lưới 4x3 (8 icon MXH/tiện ích + 4 Control Bubble)
│   ├── app_icons_extra_sheet.jpg            # Lưới 2x2 (Threads, Google, Mail, Netflix)
│   ├── icon_zalo.jpg                        # Icon Zalo riêng (1:1)
│   ├── theme_pack.json                      # Metadata bảng màu, widget & icon mẫu
│   ├── preview.html                         # Mẫu Home Screen Xiaomi Pad hoàn chỉnh
│   └── app_ui_prototype.html                # Mẫu UI 3-cột của app PadCraft Studio
├── strawberry_picnic/                       # Theme 2: Dã Ngoại Dâu Tây
│   ├── wallpaper_landscape.jpg
│   ├── stickers_sheet.jpg                   # Lưới 3x2 (6 sticker)
│   └── theme_pack.json
├── starry_dream/                            # Theme 3: Đêm Sao Mộng Mơ
│   ├── wallpaper_landscape.jpg
│   ├── stickers_sheet.jpg                   # Lưới 3x2 (6 sticker)
│   └── theme_pack.json
└── sakura_breeze/                           # Theme 4: Gió Hoa Anh Đào
    ├── wallpaper_landscape.jpg
    ├── stickers_sheet.jpg                   # Lưới 3x2 (6 sticker)
    └── theme_pack.json
```

---

## 2. Quy trình Cắt & Đóng gói Tài nguyên vào Android (`app/src/main/res/`)

Để giữ dung lượng APK nhẹ (**~3–6 MB** theo mục tiêu kiến trúc), agent triển khai cần:

1. **Launcher Icon (`padcraft_app_icon.jpg`)**:
   - Tạo Adaptive Icon (`ic_launcher.xml` / `ic_launcher_foreground.webp` + màu nền `#5BA4E5`) hoặc xuất `mipmap-mdpi`..`xxxhdpi` từ `assets/themes/sky_meadow_chibi/padcraft_app_icon.jpg`.
2. **Cắt các Sheet thành từng `.webp` (`lossy quality 85`, `256x256px` cho icon, `384x384px` cho sticker)**:
   - **Lưới `3x2` (`stickers_sheet.jpg`)**: Chia 3 cột × 2 hàng → đặt tên theo quy ước `AssetRef`:
     - `sky_meadow_chibi`: `builtin:chibi_bear_star`, `builtin:chibi_cat_cloud`, `builtin:chibi_bunny_daisy`, `builtin:chibi_cloud_bag`, `builtin:chibi_duck_flower`, `builtin:chibi_planet`
     - Tương tự cho `strawberry_picnic`, `starry_dream`, `sakura_breeze`.
   - **Lưới `4x3` (`app_icons_core_sheet.jpg`)**:
     - Hàng 1: `icon_phone`, `icon_messages`, `icon_camera`, `icon_photos`
     - Hàng 2: `icon_notes`, `icon_calendar`, `icon_clock`, `icon_files`
     - Hàng 3: `icon_calculator`, `icon_settings`, `icon_music`, `icon_browser`
   - **Lưới `4x3` (`app_icons_social_control_sheet.jpg`)**:
     - Hàng 1: `icon_facebook`, `icon_instagram`, `icon_youtube`, `icon_tiktok`
     - Hàng 2: `icon_maps`, `icon_mail_classic`, `icon_art`, `icon_weather`
     - Hàng 3: `ctrl_wifi`, `ctrl_bluetooth`, `ctrl_brightness`, `ctrl_focus`
   - **Lưới `2x2` (`app_icons_extra_sheet.jpg`)**:
     - `(0,0)` `icon_threads`, `(1,0)` `icon_google`, `(0,1)` `icon_mail`, `(1,1)` `icon_netflix`
   - **Icon lẻ**: `icon_zalo.jpg` → `builtin:icon_zalo`
3. **Hình nền (`wallpaper_landscape.jpg`, `wallpaper_portrait.jpg`)**:
   - Đóng gói vào `res/raw/` hoặc `assets/builtin_themes/` dưới dạng `.webp` (`1920x1200` cho ngang và `1200x1920` cho dọc) để `WallpaperCropEngine` áp dụng trực tiếp bằng `WallpaperManager`.

---

## 3. Ánh xạ Giao diện Mẫu (`app_ui_prototype.html`) sang Jetpack Compose

Agent UI cần bám sát cấu trúc **Adaptive 3-cột** trong [app_ui_prototype.html](../assets/themes/sky_meadow_chibi/app_ui_prototype.html):

1. **Phong cách Thị giác (Soft Kawaii Doodle)**:
   - Nền app gradient pastel: `#EFF8FF` → `#F8FCFF` → `#F2FBF4`.
   - Thẻ Widget (`puffy-card`): Nền `#FFFDF8` (alpha 88–92%), viền trắng `2.5.dp`, đổ bóng xanh pastel `4.dp` phía dưới (`#BAE6FD`), kết hợp viền nét đứt bên trong (`PathEffect.dashPathEffect`) ở `BotanicalDecorationDrawer`.
   - Font chữ bo tròn (`ui-rounded` / `Nunito` hoặc `Quicksand` nhúng trong `res/font/`) với màu mực dịu (`#3B5998` cho Sky Meadow, `#7F3B4A` cho Strawberry, `#3730A3` cho Starry, `#6D3B47` cho Sakura).
2. **Navigation Rail (Cột trái)**:
   - 4 mục: **Widget**, **Icon 1x1**, **Hình nền**, **HyperOS** + thẻ hiển thị Theme đang chọn ở đáy rail.
3. **Live Canvas (Cột giữa)**:
   - Nút chuyển tỉ lệ `16:10` ↔ `10:16` gọi `WidgetBitmapRenderer.renderPreviewBitmap(...)`.
   - Nút **📌 Ghim lên Home Screen** kích hoạt `AppWidgetManager.requestPinAppWidget` + `PinSuccessReceiver`.
4. **Inspector (Cột phải)**:
   - Bộ chọn **Chủ đề & Background (4 mẫu)** đọc từ `theme_pack.json` của 4 thư mục trong `assets/themes/`.
   - Bộ chọn **Loại Widget**, **Nhân vật Chibi**, **Bảng màu Pastel**, và thanh trượt **Bo góc (`12dp`–`40dp`)**.

---

## 4. Tích hợp Các `WidgetSpec` Mở rộng

Ngoài 5 spec ban đầu, khi triển khai `WidgetSpec.kt` và `WidgetBitmapRenderer.kt` cần hỗ trợ thêm 6 spec đã khai báo trong [padcraft_architecture_docs.md](./padcraft_architecture_docs.md):

| `@SerialName` | Data Class | Cơ chế cập nhật / Tương tác |
| :--- | :--- | :--- |
| `COUNTDOWN` | `CountdownSpec` | Tính số ngày còn lại so với `targetEpochMillis`, cập nhật 0h qua `DayChangeReceiver`. |
| `HABIT_CHECK` | `HabitCheckSpec` | Vẽ `completedCount / targetCount` giọt nước hoặc bông hoa; chạm widget gửi `PendingIntent` tăng/reset đếm trong `ConfigJsonRepository`. |
| `WEEK_SCHEDULE` | `WeekScheduleSpec` | Vẽ dải 7 ngày `T2..CN`, tô pill nổi bật cho ngày hiện tại, cập nhật lúc 0h. |
| `MUSIC_MOOD` | `MusicMoodSpec` | Vẽ đĩa vinyl pastel + `trackTitle` / `artistSubtitle`. |
| `POLAROID_PHOTO` | `PolaroidPhotoSpec` | Vẽ khung Polaroid trắng bo nhẹ + `photoRef` + `captionText` viết tay. |
| `CONTROL_BUBBLE` | `ControlBubbleSpec` | Vẽ nhóm bong bóng pastel (`ctrl_wifi`, `ctrl_bluetooth`, `ctrl_brightness`, `ctrl_focus`) gắn `PendingIntent` mở Settings panel tương ứng. |
