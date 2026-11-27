package com.personal.padcraft.domain.renderer

import com.personal.padcraft.data.model.CustomIconConfig
import com.personal.padcraft.data.model.IconStyle

/**
 * Pure Kotlin auto-matcher pairing each designed [SkyIcon] in [BuiltinAssets.ICON_SET] with the
 * best installed launcher app (or Android Settings screen for system controls), while honoring
 * any user-reviewed override already saved in `icons.json`.
 */
object AutoIconMatcher {

    const val SETTINGS_PACKAGE = "com.android.settings"

    data class InstalledAppCandidate(
        val label: String,
        val packageName: String,
        val activityName: String
    )

    enum class MatchSource {
        /** User manually reassigned or saved this Sky Meadow preset in `icons.json`. */
        USER_SAVED,

        /** Automatically matched to an installed app on the device. */
        AUTO_APP,

        /** Automatically bound to a built-in Android Settings screen (Wi-Fi, Bluetooth, etc.). */
        SYSTEM_SETTINGS,

        /** No suitable app is installed on this device yet; skipped unless user assigns one. */
        UNMATCHED
    }

    data class MatchedSkyIconItem(
        val skyIcon: SkyIcon,
        val presetIconId: String,
        val source: MatchSource,
        val targetDescription: String,
        val config: CustomIconConfig?
    ) {
        val isMatched: Boolean get() = config != null
    }

    private data class MatchRule(
        val priorityPackages: List<String> = emptyList(),
        val excludedPackages: Set<String> = emptySet(),
        val labelOrTokenKeywords: List<String> = emptyList(),
        val settingsAction: String? = null,
        val settingsTitle: String? = null
    )

    private val RULES: Map<String, MatchRule> = mapOf(
        "icon_sky_phone" to MatchRule(
            priorityPackages = listOf(
                "com.google.android.dialer",
                "com.android.dialer",
                "com.android.incallui",
                "com.android.contacts",
                "com.google.android.contacts"
            ),
            labelOrTokenKeywords = listOf("dialer", "điện thoại", "danh bạ")
        ),
        "icon_sky_messages" to MatchRule(
            priorityPackages = listOf(
                "com.facebook.orca",
                "com.google.android.apps.messaging",
                "com.android.mms",
                "org.telegram.messenger"
            ),
            excludedPackages = setOf("com.zing.zalo"), // has its own icon_sky_zalo
            labelOrTokenKeywords = listOf("messenger", "tin nhắn", "messages", "messaging", "mms")
        ),
        "icon_sky_camera" to MatchRule(
            priorityPackages = listOf(
                "com.android.camera",
                "com.miui.camera",
                "com.google.android.GoogleCamera"
            ),
            labelOrTokenKeywords = listOf("camera", "máy ảnh")
        ),
        "icon_sky_gallery" to MatchRule(
            priorityPackages = listOf(
                "com.miui.gallery",
                "com.google.android.apps.photos",
                "com.android.gallery3d"
            ),
            labelOrTokenKeywords = listOf("gallery", "thư viện", "bộ sưu tập", "photos")
        ),
        "icon_sky_notes" to MatchRule(
            priorityPackages = listOf(
                "com.miui.notes",
                "com.google.android.keep",
                "notion.id"
            ),
            labelOrTokenKeywords = listOf("notes", "ghi chú", "keep", "notion", "goodnotes")
        ),
        "icon_sky_calendar" to MatchRule(
            priorityPackages = listOf(
                "com.xiaomi.calendar",
                "com.android.calendar",
                "com.google.android.calendar"
            ),
            labelOrTokenKeywords = listOf("calendar", "lịch")
        ),
        "icon_sky_clock" to MatchRule(
            priorityPackages = listOf(
                "com.android.deskclock",
                "com.google.android.deskclock"
            ),
            labelOrTokenKeywords = listOf("deskclock", "đồng hồ")
        ),
        "icon_sky_files" to MatchRule(
            priorityPackages = listOf(
                "com.android.fileexplorer",
                "com.mi.android.globalFileexplorer",
                "com.google.android.apps.nbu.files",
                "com.android.documentsui"
            ),
            labelOrTokenKeywords = listOf("fileexplorer", "globalfileexplorer", "quản lý tập tin", "quản lý tệp", "tệp")
        ),
        "icon_sky_calculator" to MatchRule(
            priorityPackages = listOf(
                "com.miui.calculator",
                "com.google.android.calculator",
                "com.android.calculator2"
            ),
            labelOrTokenKeywords = listOf("calculator", "máy tính")
        ),
        "icon_sky_settings" to MatchRule(
            priorityPackages = listOf(SETTINGS_PACKAGE),
            excludedPackages = setOf("com.google.android.gms"),
            labelOrTokenKeywords = listOf("cài đặt")
        ),
        "icon_sky_music" to MatchRule(
            priorityPackages = listOf(
                "com.spotify.music",
                "com.google.android.apps.youtube.music",
                "com.miui.player",
                "com.zing.mp3",
                "ht.nct",
                "com.apple.android.music"
            ),
            labelOrTokenKeywords = listOf("spotify", "zing mp3", "zingmp3", "nhạc", "music")
        ),
        "icon_sky_browser" to MatchRule(
            priorityPackages = listOf(
                "com.android.chrome",
                "com.mi.globalbrowser",
                "com.android.browser",
                "com.coccoc.trinhduyet",
                "org.mozilla.firefox",
                "com.microsoft.emmx",
                "com.brave.browser",
                "com.opera.browser"
            ),
            labelOrTokenKeywords = listOf("chrome", "globalbrowser", "trình duyệt", "browser", "firefox", "cốc cốc")
        ),
        "icon_sky_facebook" to MatchRule(
            priorityPackages = listOf(
                "com.facebook.katana",
                "com.facebook.lite",
                "com.facebook.wakizashi"
            ),
            excludedPackages = setOf(
                "com.facebook.orca",
                "com.facebook.mlite",
                "com.facebook.pages.app",
                "com.facebook.adsmanager"
            ),
            labelOrTokenKeywords = listOf("facebook")
        ),
        "icon_sky_instagram" to MatchRule(
            priorityPackages = listOf(
                "com.instagram.android",
                "com.instagram.lite"
            ),
            excludedPackages = setOf("com.instagram.barcelona"), // Threads
            labelOrTokenKeywords = listOf("instagram")
        ),
        "icon_sky_youtube" to MatchRule(
            priorityPackages = listOf(
                "com.google.android.youtube",
                "app.revanced.android.youtube"
            ),
            excludedPackages = setOf(
                "com.google.android.apps.youtube.music",
                "com.google.android.apps.youtube.creator",
                "com.google.android.apps.youtube.kids"
            ),
            labelOrTokenKeywords = listOf("youtube")
        ),
        "icon_sky_tiktok" to MatchRule(
            priorityPackages = listOf(
                "com.ss.android.ugc.trill",
                "com.zhiliaoapp.musically",
                "com.ss.android.ugc.aweme",
                "com.zhiliaoapp.musically.go"
            ),
            labelOrTokenKeywords = listOf("tiktok", "musically")
        ),
        "icon_sky_zalo" to MatchRule(
            priorityPackages = listOf("com.zing.zalo"),
            labelOrTokenKeywords = listOf("zalo")
        ),
        "icon_sky_threads" to MatchRule(
            priorityPackages = listOf("com.instagram.barcelona"),
            labelOrTokenKeywords = listOf("threads")
        ),
        "icon_sky_google" to MatchRule(
            priorityPackages = listOf("com.google.android.googlequicksearchbox"),
            // not the bare "google" token: it would hit every com.google.* app (Photos, Maps...)
            labelOrTokenKeywords = listOf("googlequicksearchbox")
        ),
        "icon_sky_netflix" to MatchRule(
            priorityPackages = listOf("com.netflix.mediaclient"),
            labelOrTokenKeywords = listOf("netflix")
        ),
        // icon_sky_letter: a second mail look with no auto rule (icon_sky_mail already takes the
        // mail app); users pick its target app by hand.
        "icon_sky_maps" to MatchRule(
            priorityPackages = listOf(
                "com.google.android.apps.maps",
                "com.google.android.apps.mapslite",
                "com.waze"
            ),
            labelOrTokenKeywords = listOf("google maps", "bản đồ", "maps")
        ),
        "icon_sky_mail" to MatchRule(
            priorityPackages = listOf(
                "com.google.android.gm",
                "com.microsoft.office.outlook",
                "com.android.email",
                "com.yahoo.mobile.client.android.mail"
            ),
            labelOrTokenKeywords = listOf("gmail", "outlook", "email")
        ),
        "icon_sky_paint" to MatchRule(
            priorityPackages = listOf(
                "com.miui.creation",
                "com.aige.hipaint",
                "jp.ne.ibis.ibispaintx.app",
                "com.brakefield.painter",
                "com.adsk.sketchbook",
                "com.concepts.app"
            ),
            labelOrTokenKeywords = listOf("mi canvas", "hipaint", "ibispaint", "sketchbook", "infinite painter")
        ),
        "icon_sky_weather" to MatchRule(
            priorityPackages = listOf(
                "com.miui.weather2",
                "com.google.android.apps.weather"
            ),
            labelOrTokenKeywords = listOf("weather2", "thời tiết", "weather")
        ),
        "icon_sky_wifi" to MatchRule(
            settingsAction = "android.settings.WIFI_SETTINGS",
            settingsTitle = "Cài đặt Wi-Fi"
        ),
        "icon_sky_bluetooth" to MatchRule(
            settingsAction = "android.settings.BLUETOOTH_SETTINGS",
            settingsTitle = "Cài đặt Bluetooth"
        ),
        "icon_sky_brightness" to MatchRule(
            settingsAction = "android.settings.DISPLAY_SETTINGS",
            settingsTitle = "Cài đặt Độ sáng & Màn hình"
        ),
        "icon_sky_night" to MatchRule(
            settingsAction = "android.settings.NIGHT_DISPLAY_SETTINGS",
            settingsTitle = "Chế độ Đọc sách / Ban đêm"
        )
    )

    fun presetIdFor(skyIcon: SkyIcon): String = "sky_${skyIcon.name}"

    fun buildMappings(
        installedApps: List<InstalledAppCandidate>,
        savedConfigs: List<CustomIconConfig>,
        skySet: List<SkyIcon> = BuiltinAssets.ICON_SET
    ): List<MatchedSkyIconItem> {
        val savedById = savedConfigs.associateBy { it.iconId }
        val installedByPkg = installedApps.groupBy { it.packageName }

        return skySet.map { sky ->
            val presetId = presetIdFor(sky)
            val saved = savedById[presetId]

            // 1. Honor saved user mapping if its target package is still installed (or Settings action).
            if (saved != null) {
                val validAction = !saved.targetAction.isNullOrBlank()
                val installedMatch = installedByPkg[saved.targetPackage]?.firstOrNull {
                    saved.targetActivity == null || it.activityName == saved.targetActivity
                } ?: installedByPkg[saved.targetPackage]?.firstOrNull()

                if (validAction || installedMatch != null) {
                    val desc = if (validAction) {
                        "Cài đặt hệ thống (${saved.displayLabel})"
                    } else {
                        "${installedMatch!!.label} (${saved.targetPackage})"
                    }
                    return@map MatchedSkyIconItem(
                        skyIcon = sky,
                        presetIconId = presetId,
                        source = MatchSource.USER_SAVED,
                        targetDescription = desc,
                        config = saved.copy(imageRef = saved.imageRef ?: sky.ref)
                    )
                }
            }

            // 2. Auto-match rule
            autoMatchSingle(sky, presetId, installedApps, installedByPkg)
        }
    }

    fun autoMatchSingle(
        sky: SkyIcon,
        presetId: String = presetIdFor(sky),
        installedApps: List<InstalledAppCandidate>,
        installedByPkg: Map<String, List<InstalledAppCandidate>> = installedApps.groupBy { it.packageName }
    ): MatchedSkyIconItem {
        val rule = RULES[sky.name]
        if (rule?.settingsAction != null) {
            val cfg = CustomIconConfig(
                iconId = presetId,
                targetPackage = SETTINGS_PACKAGE,
                targetActivity = null,
                targetAction = rule.settingsAction,
                displayLabel = sky.label,
                style = IconStyle.DIE_CUT_STICKER,
                imageRef = sky.ref
            )
            return MatchedSkyIconItem(
                skyIcon = sky,
                presetIconId = presetId,
                source = MatchSource.SYSTEM_SETTINGS,
                targetDescription = rule.settingsTitle ?: sky.label,
                config = cfg
            )
        }

        val matchedApp = findBestInstalledApp(rule, installedApps, installedByPkg)
        return if (matchedApp != null) {
            val cfg = buildConfigForApp(sky, matchedApp, presetId)
            MatchedSkyIconItem(
                skyIcon = sky,
                presetIconId = presetId,
                source = MatchSource.AUTO_APP,
                targetDescription = "${matchedApp.label} (${matchedApp.packageName})",
                config = cfg
            )
        } else {
            MatchedSkyIconItem(
                skyIcon = sky,
                presetIconId = presetId,
                source = MatchSource.UNMATCHED,
                targetDescription = "Chưa tìm thấy trên máy",
                config = null
            )
        }
    }

    fun buildConfigForApp(
        sky: SkyIcon,
        app: InstalledAppCandidate,
        presetId: String = presetIdFor(sky),
        existing: CustomIconConfig? = null
    ): CustomIconConfig = CustomIconConfig(
        iconId = presetId,
        targetPackage = app.packageName,
        targetActivity = app.activityName,
        targetAction = null,
        displayLabel = app.label,
        showLabel = existing?.showLabel ?: true,
        labelColorHex = existing?.labelColorHex ?: "#FF3B4D6B",
        style = IconStyle.DIE_CUT_STICKER,
        imageRef = sky.ref,
        updatedAt = System.currentTimeMillis()
    )

    private fun findBestInstalledApp(
        rule: MatchRule?,
        installedApps: List<InstalledAppCandidate>,
        installedByPkg: Map<String, List<InstalledAppCandidate>>
    ): InstalledAppCandidate? {
        if (rule == null) return null

        // Tier 1: Exact priority package order
        for (pkg in rule.priorityPackages) {
            val candidate = installedByPkg[pkg]?.firstOrNull()
            if (candidate != null) return candidate
        }

        // Tier 2: Exact label match or whole-token match (excluding explicitly blocked sibling packages)
        val allowed = installedApps.filter { it.packageName !in rule.excludedPackages }
        for (kw in rule.labelOrTokenKeywords) {
            val kwLower = kw.lowercase()
            val exactLabel = allowed.firstOrNull { it.label.trim().lowercase() == kwLower }
            if (exactLabel != null) return exactLabel
        }

        for (kw in rule.labelOrTokenKeywords) {
            val kwLower = kw.lowercase()
            val tokenMatch = allowed.firstOrNull { app ->
                if (kwLower.contains(' ')) {
                    app.label.lowercase().contains(kwLower)
                } else {
                    val pkgTokens = app.packageName.lowercase().split('.', '_', '-')
                    val labelTokens = app.label.lowercase().split(' ', '.', '_', '-')
                    kwLower in pkgTokens || kwLower in labelTokens
                }
            }
            if (tokenMatch != null) return tokenMatch
        }

        return null
    }
}
