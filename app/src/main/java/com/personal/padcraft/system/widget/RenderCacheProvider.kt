package com.personal.padcraft.system.widget

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import java.io.File
import java.io.FileNotFoundException

/**
 * Read-only ContentProvider serving rendered widget & icon PNGs from `filesDir/render_cache/`
 * via Content URIs so Bitmaps never cross the Binder IPC 1 MB transaction limit.
 */
class RenderCacheProvider : ContentProvider() {

    override fun onCreate(): Boolean = true

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        if (mode != "r") {
            throw SecurityException("RenderCacheProvider is read-only")
        }
        val ctx = context ?: throw FileNotFoundException("Missing context")
        val cacheDir = File(ctx.filesDir, CACHE_DIR_NAME).canonicalFile
        val segment = uri.lastPathSegment ?: throw FileNotFoundException("Missing file name")
        val target = File(cacheDir, segment).canonicalFile
        if (target.parentFile != cacheDir || !target.exists() || !target.isFile) {
            throw FileNotFoundException("Cache file not found: $segment")
        }
        return ParcelFileDescriptor.open(target, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?
    ): Cursor? = null

    override fun getType(uri: Uri): String = "image/png"

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?
    ): Int = 0

    companion object {
        const val CACHE_DIR_NAME = "render_cache"

        fun cacheDir(context: Context): File =
            File(context.filesDir, CACHE_DIR_NAME).apply { mkdirs() }

        fun fileFor(
            context: Context,
            appWidgetId: Int,
            slot: String,
            version: Long,
            token: String
        ): File = File(cacheDir(context), "w${appWidgetId}_${slot}_${version}_${token}.png")

        fun uriFor(
            context: Context,
            appWidgetId: Int,
            slot: String,
            version: Long,
            token: String
        ): Uri = Uri.Builder()
            .scheme("content")
            .authority("${context.packageName}.rendercache")
            .appendPath("w${appWidgetId}_${slot}_${version}_${token}.png")
            .build()

        /**
         * Keeps the [keepLatest] newest files for `(appWidgetId, slot)` and deletes older ones
         * so asynchronous Launcher IPC reads never hit a deleted file.
         */
        fun pruneOldVersions(context: Context, appWidgetId: Int, slot: String, keepLatest: Int = 2) {
            val prefix = "w${appWidgetId}_${slot}_"
            val names = cacheDir(context).list()?.toList() ?: return
            filesToPrune(names, prefix, keepLatest).forEach { File(cacheDir(context), it).delete() }
        }

        /**
         * Pure helper: among [names] starting with [prefix] (`w<id>_<slot>_`), returns those
         * beyond the [keepLatest] newest, ordered by the `<version>` embedded in the file name
         * (not `lastModified`, which has coarse resolution on some file systems).
         */
        fun filesToPrune(names: List<String>, prefix: String, keepLatest: Int): List<String> {
            val matching = names.filter { it.startsWith(prefix) && it.endsWith(".png") }
            if (matching.size <= keepLatest) return emptyList()
            return matching
                .sortedByDescending { it.removePrefix(prefix).substringBefore('_').toLongOrNull() ?: Long.MIN_VALUE }
                .drop(keepLatest)
        }

        /** Called whenever a widget/icon instance is removed (onDeleted, reconcile). */
        fun purge(context: Context, appWidgetId: Int) {
            PushedWidgetTracker.forget(appWidgetId)
            val prefix = "w${appWidgetId}_"
            cacheDir(context).listFiles { f ->
                f.isFile && f.name.startsWith(prefix)
            }?.forEach { it.delete() }
        }
    }
}
