package com.personal.padcraft.domain.renderer

import androidx.annotation.DrawableRes
import com.personal.padcraft.R

/**
 * Compile-time mapping from `builtin:` drawable names to [R.drawable] resource IDs.
 *
 * Replaces runtime `Resources.getIdentifier(...)` reflection so R8 strict resource shrinking
 * keeps every built-in sticker, icon, badge, and weather graphic, and Lint reports zero
 * `UnusedResources` / `DiscouragedApi` warnings.
 */
object BuiltinDrawables {

    private val RES_MAP: Map<String, Int> = mapOf(
        // Sky Meadow stickers
        "chibi_bear_star" to R.drawable.chibi_bear_star,
        "chibi_cat_cloud" to R.drawable.chibi_cat_cloud,
        "chibi_bunny_daisy" to R.drawable.chibi_bunny_daisy,
        "chibi_cloud_hug" to R.drawable.chibi_cloud_hug,
        "chibi_duckling_meadow" to R.drawable.chibi_duckling_meadow,
        "chibi_planet" to R.drawable.chibi_planet,

        // Strawberry Picnic stickers
        "picnic_bear_strawberry" to R.drawable.picnic_bear_strawberry,
        "picnic_bunny_cake" to R.drawable.picnic_bunny_cake,
        "picnic_cloud_berry" to R.drawable.picnic_cloud_berry,
        "picnic_milk_carton" to R.drawable.picnic_milk_carton,
        "picnic_basket" to R.drawable.picnic_basket,
        "picnic_sun" to R.drawable.picnic_sun,

        // Starry Dream stickers
        "starry_cat_star" to R.drawable.starry_cat_star,
        "starry_sheep_cloud" to R.drawable.starry_sheep_cloud,
        "starry_moon" to R.drawable.starry_moon,
        "starry_cloud_sleepy" to R.drawable.starry_cloud_sleepy,
        "starry_planet" to R.drawable.starry_planet,
        "starry_star_jar" to R.drawable.starry_star_jar,

        // Sakura Breeze stickers
        "sakura_shiba" to R.drawable.sakura_shiba,
        "sakura_cat_matcha" to R.drawable.sakura_cat_matcha,
        "sakura_mochi" to R.drawable.sakura_mochi,
        "sakura_cloud_petals" to R.drawable.sakura_cloud_petals,
        "sakura_teapot" to R.drawable.sakura_teapot,
        "sakura_bird_branch" to R.drawable.sakura_bird_branch,

        // Weather moods
        "weather_sunny" to R.drawable.weather_sunny,
        "weather_cloudy" to R.drawable.weather_cloudy,
        "weather_rainy" to R.drawable.weather_rainy,
        "weather_night" to R.drawable.weather_night,

        // Corner badges
        "badge_sakura" to R.drawable.badge_sakura,
        "badge_leaf" to R.drawable.badge_leaf,
        "badge_star" to R.drawable.badge_star,
        "badge_daisy" to R.drawable.badge_daisy,

        // 29 Sky Meadow 1x1 icons
        "icon_sky_phone" to R.drawable.icon_sky_phone,
        "icon_sky_messages" to R.drawable.icon_sky_messages,
        "icon_sky_camera" to R.drawable.icon_sky_camera,
        "icon_sky_gallery" to R.drawable.icon_sky_gallery,
        "icon_sky_notes" to R.drawable.icon_sky_notes,
        "icon_sky_calendar" to R.drawable.icon_sky_calendar,
        "icon_sky_clock" to R.drawable.icon_sky_clock,
        "icon_sky_files" to R.drawable.icon_sky_files,
        "icon_sky_calculator" to R.drawable.icon_sky_calculator,
        "icon_sky_settings" to R.drawable.icon_sky_settings,
        "icon_sky_music" to R.drawable.icon_sky_music,
        "icon_sky_browser" to R.drawable.icon_sky_browser,
        "icon_sky_facebook" to R.drawable.icon_sky_facebook,
        "icon_sky_instagram" to R.drawable.icon_sky_instagram,
        "icon_sky_youtube" to R.drawable.icon_sky_youtube,
        "icon_sky_tiktok" to R.drawable.icon_sky_tiktok,
        "icon_sky_zalo" to R.drawable.icon_sky_zalo,
        "icon_sky_threads" to R.drawable.icon_sky_threads,
        "icon_sky_google" to R.drawable.icon_sky_google,
        "icon_sky_netflix" to R.drawable.icon_sky_netflix,
        "icon_sky_letter" to R.drawable.icon_sky_letter,
        "icon_sky_maps" to R.drawable.icon_sky_maps,
        "icon_sky_mail" to R.drawable.icon_sky_mail,
        "icon_sky_paint" to R.drawable.icon_sky_paint,
        "icon_sky_weather" to R.drawable.icon_sky_weather,
        "icon_sky_wifi" to R.drawable.icon_sky_wifi,
        "icon_sky_bluetooth" to R.drawable.icon_sky_bluetooth,
        "icon_sky_brightness" to R.drawable.icon_sky_brightness,
        "icon_sky_night" to R.drawable.icon_sky_night
    )

    @DrawableRes
    fun resIdOf(rawName: String?): Int {
        val canonical = BuiltinAssets.resolve(rawName) ?: return 0
        return RES_MAP[canonical] ?: 0
    }
}
