package com.personal.padcraft.domain.renderer

/**
 * Catalogue of drawables reachable through `builtin:<name>` refs (pure Kotlin, unit-testable).
 *
 * - Stickers & the "Sky Meadow" icon set are WebP cut from the design sheets in
 *   `assets/themes/<theme>/` by `tools/slice_theme_assets.py` (`res/drawable-nodpi/`).
 * - Weather moods and corner badges are small VectorDrawables (`res/drawable/`).
 *
 * Only names listed here are ever resolved with `getIdentifier` (allow-list), and the string
 * literals also tell the resource shrinker to keep these drawables in the release APK.
 */
object BuiltinAssets {

    /**
     * Chibi stickers for widget corners (`stickerRef`), grouped by built-in theme pack
     * (`assets/themes/<themeMoodId>/stickers_sheet.jpg`, docs §6.1).
     */
    val STICKER_PACKS: Map<String, List<String>> = linkedMapOf(
        "sky_meadow_chibi" to listOf(
            "chibi_bear_star", "chibi_cat_cloud", "chibi_bunny_daisy",
            "chibi_cloud_hug", "chibi_duckling_meadow", "chibi_planet"
        ),
        "strawberry_picnic" to listOf(
            "picnic_bear_strawberry", "picnic_bunny_cake", "picnic_cloud_berry",
            "picnic_milk_carton", "picnic_basket", "picnic_sun"
        ),
        "starry_dream" to listOf(
            "starry_cat_star", "starry_sheep_cloud", "starry_moon",
            "starry_cloud_sleepy", "starry_planet", "starry_star_jar"
        ),
        "sakura_breeze" to listOf(
            "sakura_shiba", "sakura_cat_matcha", "sakura_mochi",
            "sakura_cloud_petals", "sakura_teapot", "sakura_bird_branch"
        )
    )

    val STICKERS: List<String> = STICKER_PACKS.values.flatten()

    /** Mood stickers auto-picked by the Sky Mood Weather widget. */
    val WEATHER: List<String> = listOf("weather_sunny", "weather_cloudy", "weather_rainy", "weather_night")

    /** Corner badges for AUTO_FRAME icons (`cornerBadgeRef`). */
    val BADGES: List<String> = listOf("badge_sakura", "badge_leaf", "badge_star", "badge_daisy")

    /** Ready-made 1x1 icons (`CustomIconConfig.imageRef`), already framed -> use DIE_CUT_STICKER. */
    val ICON_SET: List<SkyIcon> = listOf(
        SkyIcon("icon_sky_phone", "Điện thoại", listOf("dialer", "phone", "contacts", "incallui")),
        SkyIcon("icon_sky_messages", "Tin nhắn", listOf("mms", "messaging", "message", "sms", "messenger")),
        SkyIcon("icon_sky_camera", "Camera", listOf("camera")),
        SkyIcon("icon_sky_gallery", "Thư viện ảnh", listOf("gallery", "photos", "album")),
        SkyIcon("icon_sky_notes", "Ghi chú", listOf("notes", "note", "keep", "notion")),
        SkyIcon("icon_sky_calendar", "Lịch", listOf("calendar")),
        SkyIcon("icon_sky_clock", "Đồng hồ", listOf("deskclock", "clock", "alarm")),
        SkyIcon("icon_sky_files", "Tệp", listOf("fileexplorer", "files", "documents", "drive")),
        SkyIcon("icon_sky_calculator", "Máy tính", listOf("calculator")),
        SkyIcon("icon_sky_settings", "Cài đặt", listOf("settings", "securitycenter")),
        SkyIcon("icon_sky_music", "Nhạc", listOf("music", "player", "spotify", "zingmp3")),
        SkyIcon("icon_sky_browser", "Trình duyệt", listOf("browser", "chrome", "firefox", "coccoc")),
        SkyIcon("icon_sky_facebook", "Facebook", listOf("facebook.katana", "facebook")),
        SkyIcon("icon_sky_instagram", "Instagram", listOf("instagram")),
        SkyIcon("icon_sky_youtube", "YouTube", listOf("youtube")),
        SkyIcon("icon_sky_tiktok", "TikTok", listOf("tiktok", "musically", "aweme")),
        SkyIcon("icon_sky_zalo", "Zalo", listOf("zing.zalo", "zalo")),
        SkyIcon("icon_sky_threads", "Threads", listOf("barcelona", "threads")),
        SkyIcon("icon_sky_google", "Google", listOf("googlequicksearchbox", "google")),
        SkyIcon("icon_sky_netflix", "Netflix", listOf("netflix")),
        SkyIcon("icon_sky_letter", "Thư tay", listOf("letter", "inbox")),
        SkyIcon("icon_sky_maps", "Bản đồ", listOf("maps", "map")),
        SkyIcon("icon_sky_mail", "Thư", listOf("gm", "gmail", "email", "mail", "outlook")),
        SkyIcon("icon_sky_paint", "Vẽ", listOf("creation", "paint", "draw", "sketch", "procreate")),
        SkyIcon("icon_sky_weather", "Thời tiết", listOf("weather")),
        SkyIcon("icon_sky_wifi", "Wi-Fi", listOf("wifi")),
        SkyIcon("icon_sky_bluetooth", "Bluetooth", listOf("bluetooth")),
        SkyIcon("icon_sky_brightness", "Độ sáng", listOf("brightness", "display")),
        SkyIcon("icon_sky_night", "Ban đêm", listOf("sleep", "night", "bedtime"))
    )

    /** Every drawable name a `builtin:` ref may resolve to. */
    val ALL: Set<String> = (STICKERS + WEATHER + BADGES + ICON_SET.map { it.name }).toSet()

    /**
     * Stickers of the first build were placeholder vectors; templates saved with those names
     * keep working and now show the closest hand-drawn sticker.
     */
    private val LEGACY_ALIASES: Map<String, String> = mapOf(
        "chibi_bear_tea" to "chibi_bear_star",
        "chibi_bunny_leaf" to "chibi_bunny_daisy",
        "chibi_fox_sakura" to "chibi_planet",
        "chibi_happy_cloud" to "chibi_cloud_hug",
        "chibi_succulent" to "chibi_duckling_meadow"
    )

    /** Resolves a builtin name (after legacy aliasing) or returns null if it is not allowed. */
    fun resolve(name: String?): String? {
        if (name.isNullOrBlank()) return null
        val mapped = LEGACY_ALIASES[name] ?: name
        return mapped.takeIf { it in ALL }
    }

    /** Names accepted when importing a backup (current names + legacy aliases). */
    val ACCEPTED_ON_IMPORT: Set<String> = ALL + LEGACY_ALIASES.keys

    /**
     * Suggests the Sky Meadow icon for an app by matching keywords against its package /
     * activity name and label (e.g. `com.miui.notes` -> notes). Null when nothing matches.
     */
    fun suggestIcon(packageName: String, activityName: String?, label: String): SkyIcon? {
        val haystack = listOf(packageName, activityName.orEmpty(), label).joinToString(" ").lowercase()
        val tokens = haystack.split('.', ' ', '_', '-').filter { it.isNotBlank() }.toSet()
        return ICON_SET.firstOrNull { icon -> icon.keywords.any { kw -> kw in tokens || (kw.contains('.') && kw in haystack) } }
            ?: ICON_SET.firstOrNull { icon -> icon.keywords.any { kw -> kw.length >= 5 && haystack.contains(kw) } }
    }
}

data class SkyIcon(
    val name: String,
    val label: String,
    val keywords: List<String>
) {
    val ref: String get() = "builtin:$name"
}
