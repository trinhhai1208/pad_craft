# Asset Credits & Licenses — PadCraft Studio

## Sky Meadow artwork (`app/src/main/res/drawable-nodpi/`, `mipmap-anydpi-v26/`)
Cut from the project's own design sheets in `assets/themes/sky_meadow_chibi/` by `tools/slice_theme_assets.py` (background removed, WebP):
- **Launcher icon**: `ic_launcher_foreground.webp` / `ic_launcher_background.webp` from `padcraft_app_icon.jpg` (debug build adds a "DEBUG" ribbon, `src/debug/res/drawable-nodpi/`).
- **24 ready-made 1x1 icons** `icon_sky_*.webp` (256 px) from `app_icons_core_sheet.jpg` and `app_icons_social_control_sheet.jpg`.
- **2 wallpapers** `wallpaper_sky_meadow_land.webp` (1376×768) / `wallpaper_sky_meadow_port.webp` (768×1376) from `wallpaper_landscape.jpg` / `wallpaper_portrait.jpg`: Live Canvas backdrop in Widget & Icon Studio and presets in Wallpaper Studio.
- **3 theme wallpapers** `wallpaper_strawberry_picnic_land.webp`, `wallpaper_starry_dream_land.webp`, `wallpaper_sakura_breeze_land.webp` (1376×768) from each theme's `wallpaper_landscape.jpg`: theme & background picker in Widget Studio, Live Canvas backdrop and Wallpaper Studio presets.
- **6 widget stickers** `chibi_bear_star`, `chibi_cat_cloud`, `chibi_bunny_daisy`, `chibi_cloud_hug`, `chibi_duckling_meadow`, `chibi_planet` (max 512 px) from `stickers_sheet.jpg`.

Source sheets are project-owned artwork. `icon_sky_facebook`, `icon_sky_instagram`, `icon_sky_youtube`, `icon_sky_tiktok`, `icon_sky_zalo`, `icon_sky_threads`, `icon_sky_google`, `icon_sky_netflix` are fan-style re-drawings of third-party brand marks — fine for this personal, non-distributed app; remove them before any public release.

## Built-in Vector Badges & Weather moods (`app/src/main/res/drawable/`)
`weather_sunny.xml`, `weather_cloudy.xml`, `weather_rainy.xml`, `weather_night.xml`, `badge_sakura.xml`, `badge_leaf.xml`, `badge_star.xml`, `badge_daisy.xml` are original lightweight VectorDrawables authored for PadCraft Studio (CC0 / Project-owned). The 6 placeholder `chibi_*.xml` vectors of the first build were replaced by the hand-drawn stickers above (old names are aliased in `BuiltinAssets`).

## Clock Typography (`res/layout/widget_clock_font_01..06.xml`)
The 6 built-in `TextClock` layouts use Android system font families (`sans-serif-rounded`, `sans-serif-medium`, `casual`, `cursive`, `serif`, `sans-serif-condensed-medium`) so Vietnamese diacritics (`Thứ Hai, 25/11`) render cleanly on Xiaomi HyperOS with 0 KB extra APK font overhead. They are listed in `BuiltinClockFonts.kt` under the keys `rounded`, `medium`, `casual`, `cursive`, `serif`, `condensed` (legacy keys such as `nunito_bold` are still accepted and mapped to the same layouts). No third-party font files are bundled, so no font license applies. Custom `.ttf`/`.otf` fonts imported by the user into `filesDir/fonts/` are supported for Canvas-rendered widgets (`PHOTO_QUOTE`, `WEATHER`, `CALENDAR_BATTERY`).
