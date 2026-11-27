package com.personal.padcraft.data.storage

import com.personal.padcraft.data.model.CalendarBatterySpec
import com.personal.padcraft.data.model.CustomIconConfig
import com.personal.padcraft.data.model.PhotoQuoteSpec
import com.personal.padcraft.data.model.PolaroidPhotoSpec
import com.personal.padcraft.data.model.WeatherSpec
import com.personal.padcraft.data.model.WidgetConfig
import java.io.File

/**
 * Pure-Kotlin helper for resolving `builtin:<name>`, `media/<file>`, and `fonts/<file>`
 * references and collecting active file references for orphan cleanup.
 */
object AssetRef {
    const val BUILTIN_PREFIX = "builtin:"
    const val MEDIA_PREFIX = "media/"
    const val FONTS_PREFIX = "fonts/"

    fun isBuiltin(ref: String?): Boolean =
        ref != null && ref.startsWith(BUILTIN_PREFIX) && ref.length > BUILTIN_PREFIX.length

    fun builtinName(ref: String?): String? =
        if (isBuiltin(ref)) ref!!.removePrefix(BUILTIN_PREFIX) else null

    fun isMedia(ref: String?): Boolean =
        ref != null && ref.startsWith(MEDIA_PREFIX) && ref.length > MEDIA_PREFIX.length

    fun isFont(ref: String?): Boolean =
        ref != null && ref.startsWith(FONTS_PREFIX) && ref.length > FONTS_PREFIX.length

    fun toMediaFile(filesDir: File, ref: String?): File? {
        if (!isMedia(ref)) return null
        return resolveUnderRoot(File(filesDir, "media"), ref!!.removePrefix(MEDIA_PREFIX))
    }

    fun toFontFile(filesDir: File, ref: String?): File? {
        if (!isFont(ref)) return null
        return resolveUnderRoot(File(filesDir, "fonts"), ref!!.removePrefix(FONTS_PREFIX))
    }

    private fun resolveUnderRoot(rootDir: File, relativeName: String): File? {
        if (relativeName.isBlank() || relativeName.contains('/') || relativeName.contains('\\')) {
            return null
        }
        val rootCanonical = rootDir.canonicalFile
        val target = File(rootCanonical, relativeName).canonicalFile
        return if (target.parentFile == rootCanonical) target else null
    }

    /**
     * Collects all relative `media/...` and `fonts/...` paths referenced by any widget or icon
     * template. Builtin refs (`builtin:...`) and nulls are excluded.
     */
    fun collectReferencedRelativePaths(
        widgets: List<WidgetConfig>,
        icons: List<CustomIconConfig>
    ): Set<String> {
        val refs = LinkedHashSet<String>()
        fun addIfManaged(path: String?) {
            if (isMedia(path) || isFont(path)) {
                refs.add(path!!)
            }
        }

        for (w in widgets) {
            addIfManaged(w.bgImagePath)
            addIfManaged(w.stickerRef)
            when (val spec = w.spec) {
                is PhotoQuoteSpec -> addIfManaged(spec.customFontPath)
                is WeatherSpec -> addIfManaged(spec.customFontPath)
                is CalendarBatterySpec -> addIfManaged(spec.customFontPath)
                is PolaroidPhotoSpec -> addIfManaged(spec.photoRef)
                else -> Unit
            }
        }
        for (icon in icons) {
            addIfManaged(icon.imageRef)
            addIfManaged(icon.cornerBadgeRef)
        }
        return refs
    }
}
