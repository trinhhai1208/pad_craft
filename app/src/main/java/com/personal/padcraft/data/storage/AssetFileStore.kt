package com.personal.padcraft.data.storage

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.ImageDecoder
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Manages user-imported media (`.webp` / `.png`) under `filesDir/media/`
 * and custom fonts (`.ttf` / `.otf`) under `filesDir/fonts/`.
 */
class AssetFileStore(private val filesDir: File) {

    val mediaDir: File = File(filesDir, "media")
    val fontsDir: File = File(filesDir, "fonts")

    /**
     * Refs imported in this process that may not be saved into `widgets.json` / `icons.json` yet.
     * [cleanOrphanAssets] never deletes them, so a concurrent "delete template" or backup import
     * cannot remove a freshly imported file before its config is saved. Unused imports are
     * collected by the first cleanup after the process restarts.
     */
    private val recentImports: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()

    fun importWidgetBackground(
        contentResolver: ContentResolver,
        uri: Uri,
        maxWidth: Int = 1440,
        maxHeight: Int = 1440
    ): String {
        mediaDir.mkdirs()
        val fileName = "bg_${UUID.randomUUID()}.webp"
        val outFile = File(mediaDir, fileName)
        val bitmap = decodeScaledBitmap(contentResolver, uri, maxWidth, maxHeight)
        try {
            FileOutputStream(outFile).use { fos ->
                bitmap.compress(Bitmap.CompressFormat.WEBP_LOSSY, 85, fos)
            }
        } finally {
            bitmap.recycle()
        }
        return markImported("${AssetRef.MEDIA_PREFIX}$fileName")
    }

    fun importSticker(
        contentResolver: ContentResolver,
        uri: Uri,
        maxSize: Int = 512
    ): String {
        mediaDir.mkdirs()
        val fileName = "sticker_${UUID.randomUUID()}.webp"
        val outFile = File(mediaDir, fileName)
        val bitmap = decodeScaledBitmap(contentResolver, uri, maxSize, maxSize)
        try {
            FileOutputStream(outFile).use { fos ->
                bitmap.compress(Bitmap.CompressFormat.WEBP_LOSSY, 90, fos)
            }
        } finally {
            bitmap.recycle()
        }
        return markImported("${AssetRef.MEDIA_PREFIX}$fileName")
    }

    fun importIconImage(
        contentResolver: ContentResolver,
        uri: Uri,
        targetSize: Int = 256
    ): String {
        mediaDir.mkdirs()
        val fileName = "icon_${UUID.randomUUID()}.png"
        val outFile = File(mediaDir, fileName)
        // Decode so the SHORTER side reaches targetSize, then center-crop to a square
        // (createScaledBitmap straight to 256x256 would distort non-square images).
        val decoded = decodeScaledBitmap(contentResolver, uri, targetSize, targetSize, coverTarget = true)
        val finalBitmap = if (decoded.width != targetSize || decoded.height != targetSize) {
            centerCropSquare(decoded, targetSize).also { decoded.recycle() }
        } else {
            decoded
        }
        try {
            FileOutputStream(outFile).use { fos ->
                finalBitmap.compress(Bitmap.CompressFormat.PNG, 100, fos)
            }
        } finally {
            finalBitmap.recycle()
        }
        return markImported("${AssetRef.MEDIA_PREFIX}$fileName")
    }

    fun importFont(contentResolver: ContentResolver, uri: Uri): String {
        fontsDir.mkdirs()
        val ext = resolveFontExtension(contentResolver, uri)
        val fileName = "font_${UUID.randomUUID()}.$ext"
        val outFile = File(fontsDir, fileName)
        contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(outFile).use { output ->
                input.copyTo(output)
            }
        } ?: error("Cannot open font URI: $uri")
        return markImported("${AssetRef.FONTS_PREFIX}$fileName")
    }

    internal fun markImported(ref: String): String {
        recentImports.add(ref)
        return ref
    }

    /**
     * Deletes any file in `media/` or `fonts/` not present in [referencedPaths].
     * Returns the count of deleted files.
     */
    fun cleanOrphanAssets(referencedPaths: Set<String>): Int {
        val keep = referencedPaths + recentImports
        var deleted = 0
        mediaDir.listFiles()?.forEach { file ->
            if (file.isFile && "${AssetRef.MEDIA_PREFIX}${file.name}" !in keep) {
                if (file.delete()) deleted++
            }
        }
        fontsDir.listFiles()?.forEach { file ->
            if (file.isFile && "${AssetRef.FONTS_PREFIX}${file.name}" !in keep) {
                if (file.delete()) deleted++
            }
        }
        return deleted
    }

    private fun decodeScaledBitmap(
        contentResolver: ContentResolver,
        uri: Uri,
        maxWidth: Int,
        maxHeight: Int,
        coverTarget: Boolean = false
    ): Bitmap {
        val source = ImageDecoder.createSource(contentResolver, uri)
        return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            // Software allocation: HARDWARE bitmaps cannot be drawn on a software Canvas.
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val srcW = info.size.width.coerceAtLeast(1)
            val srcH = info.size.height.coerceAtLeast(1)
            val scale = if (coverTarget) {
                max(maxWidth.toFloat() / srcW, maxHeight.toFloat() / srcH)
            } else {
                min(maxWidth.toFloat() / srcW, maxHeight.toFloat() / srcH)
            }
            if (scale < 1f) {
                decoder.setTargetSize(
                    (srcW * scale).roundToInt().coerceAtLeast(1),
                    (srcH * scale).roundToInt().coerceAtLeast(1)
                )
            }
        }
    }

    private fun centerCropSquare(src: Bitmap, side: Int): Bitmap {
        val out = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val scale = max(side.toFloat() / src.width, side.toFloat() / src.height)
        val w = src.width * scale
        val h = src.height * scale
        val left = (side - w) / 2f
        val top = (side - h) / 2f
        canvas.drawBitmap(src, null, RectF(left, top, left + w, top + h), Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        return out
    }

    private fun resolveFontExtension(contentResolver: ContentResolver, uri: Uri): String {
        var name: String? = null
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) name = cursor.getString(idx)
            }
        }
        return if (name?.endsWith(".otf", ignoreCase = true) == true) "otf" else "ttf"
    }
}
