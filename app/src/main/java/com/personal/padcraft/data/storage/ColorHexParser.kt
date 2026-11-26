package com.personal.padcraft.data.storage

/**
 * Pure-Kotlin ARGB hex color parser and formatter (`#AARRGGBB`, `#RRGGBB`, `#RGB`)
 * so JVM unit tests can run without Android framework stubs.
 */
object ColorHexParser {

    fun parseOrNull(hex: String?): Int? {
        if (hex.isNullOrBlank()) return null
        val raw = hex.trim().removePrefix("#")
        return when (raw.length) {
            3 -> {
                val r = raw[0].digitToIntOrNull(16) ?: return null
                val g = raw[1].digitToIntOrNull(16) ?: return null
                val b = raw[2].digitToIntOrNull(16) ?: return null
                (0xFF shl 24) or ((r * 17) shl 16) or ((g * 17) shl 8) or (b * 17)
            }
            6 -> {
                val rgb = raw.toLongOrNull(16) ?: return null
                (0xFF000000L or rgb).toInt()
            }
            8 -> {
                val argb = raw.toLongOrNull(16) ?: return null
                argb.toInt()
            }
            else -> null
        }
    }

    fun parse(hex: String, fallback: Int = 0xFFFFFFFF.toInt()): Int =
        parseOrNull(hex) ?: fallback

    fun formatArgb(color: Int): String =
        "#%08X".format(color)
}
