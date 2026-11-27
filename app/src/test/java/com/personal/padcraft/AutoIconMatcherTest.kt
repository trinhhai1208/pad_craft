package com.personal.padcraft

import com.personal.padcraft.domain.renderer.AutoIconMatcher
import com.personal.padcraft.domain.renderer.AutoIconMatcher.InstalledAppCandidate
import com.personal.padcraft.domain.renderer.AutoIconMatcher.MatchSource
import com.personal.padcraft.domain.renderer.BuiltinAssets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AutoIconMatcherTest {

    @Test
    fun messengerDoesNotStealFacebookSlotAndYoutubeMusicDoesNotStealYoutubeSlot() {
        val installed = listOf(
            InstalledAppCandidate("Messenger", "com.facebook.orca", "com.facebook.orca.MainActivity"),
            InstalledAppCandidate("YT Music", "com.google.android.apps.youtube.music", "com.ytm.Main"),
            InstalledAppCandidate("TikTok", "com.ss.android.ugc.trill", "com.ss.Main"),
            InstalledAppCandidate("Zalo", "com.zing.zalo", "com.zing.zalo.ui.ZaloLauncherActivity"),
            InstalledAppCandidate("Threads", "com.instagram.barcelona", "com.instagram.barcelona.Main"),
            InstalledAppCandidate("Google", "com.google.android.googlequicksearchbox", "com.google.Main"),
            InstalledAppCandidate("Netflix", "com.netflix.mediaclient", "com.netflix.Main"),
            InstalledAppCandidate("Cài đặt", "com.android.settings", "com.android.settings.Settings")
        )

        val mappings = AutoIconMatcher.buildMappings(installed, emptyList()).associateBy { it.skyIcon.name }

        // Facebook is NOT installed -> must NOT match Messenger (`com.facebook.orca`)!
        assertEquals(MatchSource.UNMATCHED, mappings["icon_sky_facebook"]?.source)
        assertNull(mappings["icon_sky_facebook"]?.config)

        // Messenger matches Messages (`icon_sky_messages`)
        assertEquals("com.facebook.orca", mappings["icon_sky_messages"]?.config?.targetPackage)

        // YouTube main app is NOT installed -> must NOT match YT Music (`...youtube.music`)!
        assertEquals(MatchSource.UNMATCHED, mappings["icon_sky_youtube"]?.source)

        // YT Music matches Music (`icon_sky_music`)
        assertEquals("com.google.android.apps.youtube.music", mappings["icon_sky_music"]?.config?.targetPackage)

        // TikTok Vietnam (`com.ss.android.ugc.trill`) matches `icon_sky_tiktok`
        assertEquals("com.ss.android.ugc.trill", mappings["icon_sky_tiktok"]?.config?.targetPackage)

        // Zalo gets its own icon and does not take the Messages slot
        assertEquals("com.zing.zalo", mappings["icon_sky_zalo"]?.config?.targetPackage)

        // Extra sheet icons: Threads / Google / Netflix match their own apps
        assertEquals("com.instagram.barcelona", mappings["icon_sky_threads"]?.config?.targetPackage)
        assertEquals("com.google.android.googlequicksearchbox", mappings["icon_sky_google"]?.config?.targetPackage)
        assertEquals("com.netflix.mediaclient", mappings["icon_sky_netflix"]?.config?.targetPackage)
        assertEquals(MatchSource.UNMATCHED, mappings["icon_sky_letter"]?.source)

        // Wi-Fi control icon maps to Android Wi-Fi Settings action
        assertEquals("android.settings.WIFI_SETTINGS", mappings["icon_sky_wifi"]?.config?.targetAction)
        assertEquals(MatchSource.SYSTEM_SETTINGS, mappings["icon_sky_wifi"]?.source)
    }

    @Test
    fun userReassignmentOverridesAutoMatchAndPersists() {
        val messenger = InstalledAppCandidate("Messenger", "com.facebook.orca", "com.facebook.orca.Main")
        val zalo = InstalledAppCandidate("Zalo", "com.zing.zalo", "com.zing.zalo.ui.ZaloLauncherActivity")
        val msgSky = BuiltinAssets.ICON_SET.first { it.name == "icon_sky_messages" }

        // User reassigns Messages icon from Messenger -> Zalo
        val savedOverride = AutoIconMatcher.buildConfigForApp(msgSky, zalo)
        val mappings = AutoIconMatcher.buildMappings(
            installedApps = listOf(messenger, zalo),
            savedConfigs = listOf(savedOverride)
        ).associateBy { it.skyIcon.name }

        val resolved = mappings["icon_sky_messages"]!!
        assertEquals(MatchSource.USER_SAVED, resolved.source)
        assertEquals("com.zing.zalo", resolved.config?.targetPackage)
        assertEquals("Zalo", resolved.config?.displayLabel)
    }
}
