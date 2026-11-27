package com.personal.padcraft.domain.pack

import com.personal.padcraft.data.model.CalendarBatterySpec
import com.personal.padcraft.data.model.CustomIconConfig
import com.personal.padcraft.data.model.PadCraftJson
import com.personal.padcraft.data.model.PhotoQuoteSpec
import com.personal.padcraft.data.model.PolaroidPhotoSpec
import com.personal.padcraft.data.model.ThemeManifest
import com.personal.padcraft.data.model.VersionedList
import com.personal.padcraft.data.model.WeatherSpec
import com.personal.padcraft.data.model.WidgetConfig
import com.personal.padcraft.data.storage.AssetRef
import com.personal.padcraft.data.storage.ConfigJsonRepository
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Exports and imports `.zip` theme packs safely:
 * - Packs only `manifest.json`, `configs/widgets.json`, `configs/icons.json`, `media/`, `fonts/`.
 * - Never packs `placed.json`, `weather_cache.json`, or `render_cache/`.
 * - Rejects Zip Slip traversal, oversized archives (> 200 MB), unrelated `.zip` files, and unsupported `schemaVersion`.
 */
object ThemePackManager {

    const val CURRENT_SCHEMA_VERSION = 1
    const val MAX_UNZIPPED_BYTES = 200L * 1024L * 1024L

    private val json = PadCraftJson.instance

    /**
     * Thread-safe export driven by [repository] under its Mutex; packs only referenced assets
     * so unreferenced session-temp imports never bloat the `.zip`.
     */
    suspend fun exportFromRepository(
        filesDir: File,
        repository: ConfigJsonRepository,
        output: OutputStream
    ) {
        val (widgets, icons) = repository.snapshotForExport()
        val referenced = AssetRef.collectReferencedRelativePaths(widgets, icons)

        ZipOutputStream(output).use { zos ->
            val manifest = json.encodeToString(
                ThemeManifest.serializer(),
                ThemeManifest(schemaVersion = CURRENT_SCHEMA_VERSION, createdAt = System.currentTimeMillis())
            )
            zos.putNextEntry(ZipEntry("manifest.json"))
            zos.write(manifest.toByteArray(Charsets.UTF_8))
            zos.closeEntry()

            val widgetsPayload = json.encodeToString(
                VersionedList.serializer(WidgetConfig.serializer()),
                VersionedList(schemaVersion = CURRENT_SCHEMA_VERSION, items = widgets)
            )
            zos.putNextEntry(ZipEntry("configs/widgets.json"))
            zos.write(widgetsPayload.toByteArray(Charsets.UTF_8))
            zos.closeEntry()

            val iconsPayload = json.encodeToString(
                VersionedList.serializer(CustomIconConfig.serializer()),
                VersionedList(schemaVersion = CURRENT_SCHEMA_VERSION, items = icons)
            )
            zos.putNextEntry(ZipEntry("configs/icons.json"))
            zos.write(iconsPayload.toByteArray(Charsets.UTF_8))
            zos.closeEntry()

            for (relPath in referenced) {
                val file = when {
                    AssetRef.isMedia(relPath) -> AssetRef.toMediaFile(filesDir, relPath)
                    AssetRef.isFont(relPath) -> AssetRef.toFontFile(filesDir, relPath)
                    else -> null
                }
                if (file != null && file.exists() && file.isFile) {
                    zos.putNextEntry(ZipEntry(relPath))
                    file.inputStream().use { it.copyTo(zos) }
                    zos.closeEntry()
                }
            }
        }
    }

    fun exportToStream(filesDir: File, output: OutputStream) {
        val configsDir = File(filesDir, "configs")
        val mediaDir = File(filesDir, "media")
        val fontsDir = File(filesDir, "fonts")

        ZipOutputStream(output).use { zos ->
            val manifest = json.encodeToString(
                ThemeManifest.serializer(),
                ThemeManifest(schemaVersion = CURRENT_SCHEMA_VERSION, createdAt = System.currentTimeMillis())
            )
            zos.putNextEntry(ZipEntry("manifest.json"))
            zos.write(manifest.toByteArray(Charsets.UTF_8))
            zos.closeEntry()

            listOf("widgets.json", "icons.json").forEach { name ->
                val f = File(configsDir, name)
                if (f.exists() && f.isFile) {
                    zos.putNextEntry(ZipEntry("configs/$name"))
                    f.inputStream().use { it.copyTo(zos) }
                    zos.closeEntry()
                }
            }

            addDirectoryFiles(zos, mediaDir, "media/")
            addDirectoryFiles(zos, fontsDir, "fonts/")
        }
    }

    /**
     * Extracts [input] into a temporary directory with Zip Slip + size checks,
     * validates `manifest.json`, sanitizes asset references, and imports templates via [repository].
     */
    suspend fun importFromStream(
        filesDir: File,
        tempDir: File,
        input: InputStream,
        repository: ConfigJsonRepository,
        replaceAll: Boolean,
        allowedBuiltinStickers: Set<String>
    ): ImportResult {
        if (tempDir.exists()) tempDir.deleteRecursively()
        tempDir.mkdirs()

        try {
            extractZipSafely(input, tempDir)
            val manifestFile = File(tempDir, "manifest.json")
            val widgetsFile = File(tempDir, "configs/widgets.json")
            val iconsFile = File(tempDir, "configs/icons.json")

            if (!manifestFile.exists() && !widgetsFile.exists() && !iconsFile.exists()) {
                throw IllegalArgumentException("File .zip không phải gói sao lưu PadCraft hợp lệ (thiếu manifest.json và configs/).")
            }

            val manifest = if (manifestFile.exists()) {
                runCatching {
                    json.decodeFromString(ThemeManifest.serializer(), manifestFile.readText(Charsets.UTF_8))
                }.getOrElse {
                    throw IllegalArgumentException("manifest.json trong gói sao lưu không hợp lệ.")
                }
            } else {
                ThemeManifest(schemaVersion = CURRENT_SCHEMA_VERSION, createdAt = 0L)
            }
            if (manifest.schemaVersion > CURRENT_SCHEMA_VERSION) {
                throw IllegalArgumentException(
                    "Gói backup có schemaVersion=${manifest.schemaVersion} cao hơn bản app hiện tại ($CURRENT_SCHEMA_VERSION)."
                )
            }

            val rawWidgets = readListStrict(widgetsFile, WidgetConfig.serializer()).map { w ->
                sanitizeWidget(filesDir, w, allowedBuiltinStickers)
            }

            val rawIcons = readListStrict(iconsFile, CustomIconConfig.serializer()).map { ic ->
                ic.copy(
                    cornerBadgeRef = sanitizeRef(
                        filesDir, ic.cornerBadgeRef,
                        allowBuiltin = true, allowMedia = true, allowFont = false,
                        allowedBuiltins = allowedBuiltinStickers
                    ),
                    imageRef = sanitizeRef(
                        filesDir, ic.imageRef,
                        allowBuiltin = true, allowMedia = true, allowFont = false,
                        allowedBuiltins = allowedBuiltinStickers
                    )
                )
            }

            repository.importTemplates(
                incomingWidgets = rawWidgets,
                incomingIcons = rawIcons,
                replaceAll = replaceAll,
                copyAssets = {
                    copyDirIfExists(File(tempDir, "media"), File(filesDir, "media"))
                    copyDirIfExists(File(tempDir, "fonts"), File(filesDir, "fonts"))
                }
            )
            return ImportResult(widgetCount = rawWidgets.size, iconCount = rawIcons.size)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    private fun sanitizeWidget(
        filesDir: File,
        w: WidgetConfig,
        allowedBuiltins: Set<String>
    ): WidgetConfig {
        val cleanBg = sanitizeRef(
            filesDir, w.bgImagePath,
            allowBuiltin = false, allowMedia = true, allowFont = false,
            allowedBuiltins = allowedBuiltins
        )
        val cleanSticker = sanitizeRef(
            filesDir, w.stickerRef,
            allowBuiltin = true, allowMedia = true, allowFont = false,
            allowedBuiltins = allowedBuiltins
        )
        val cleanSpec = when (val s = w.spec) {
            is PhotoQuoteSpec -> s.copy(
                customFontPath = sanitizeRef(filesDir, s.customFontPath, false, false, true, allowedBuiltins)
            )
            is WeatherSpec -> s.copy(
                customFontPath = sanitizeRef(filesDir, s.customFontPath, false, false, true, allowedBuiltins)
            )
            is CalendarBatterySpec -> s.copy(
                customFontPath = sanitizeRef(filesDir, s.customFontPath, false, false, true, allowedBuiltins)
            )
            is PolaroidPhotoSpec -> s.copy(
                photoRef = sanitizeRef(filesDir, s.photoRef, true, true, false, allowedBuiltins)
            )
            else -> s
        }
        return w.copy(bgImagePath = cleanBg, stickerRef = cleanSticker, spec = cleanSpec)
    }

    private fun sanitizeRef(
        filesDir: File,
        ref: String?,
        allowBuiltin: Boolean,
        allowMedia: Boolean,
        allowFont: Boolean,
        allowedBuiltins: Set<String>
    ): String? {
        if (ref.isNullOrBlank()) return null
        return when {
            AssetRef.isBuiltin(ref) -> {
                val name = AssetRef.builtinName(ref)
                if (allowBuiltin && name != null && name in allowedBuiltins) ref else null
            }
            AssetRef.isMedia(ref) -> {
                if (allowMedia && AssetRef.toMediaFile(filesDir, ref) != null) ref else null
            }
            AssetRef.isFont(ref) -> {
                if (allowFont && AssetRef.toFontFile(filesDir, ref) != null) ref else null
            }
            else -> null
        }
    }

    fun extractZipSafely(input: InputStream, destDir: File) {
        val destCanonical = destDir.canonicalFile
        var totalBytes = 0L
        var entryCount = 0
        val buffer = ByteArray(8192)

        ZipInputStream(input).use { zis ->
            var entry: ZipEntry? = zis.nextEntry
            while (entry != null) {
                entryCount++
                if (entryCount > 4096) {
                    throw IllegalArgumentException("Gói backup chứa quá nhiều mục (tối đa 4096 file).")
                }
                val entryName = entry.name.replace('\\', '/')
                if (entryName.startsWith("/") || entryName.contains(":")) {
                    throw SecurityException("Rejected absolute zip entry: $entryName")
                }
                val outFile = File(destCanonical, entryName).canonicalFile
                val prefix = destCanonical.path + File.separator
                if (outFile.path != destCanonical.path && !outFile.path.startsWith(prefix)) {
                    throw SecurityException("Zip Slip detected: $entryName")
                }

                if (!entry.isDirectory && isAllowedEntry(entryName)) {
                    outFile.parentFile?.mkdirs()
                    outFile.outputStream().use { fos ->
                        while (true) {
                            val read = zis.read(buffer)
                            if (read <= 0) break
                            totalBytes += read
                            if (totalBytes > MAX_UNZIPPED_BYTES) {
                                throw IllegalArgumentException("Gói backup vượt quá giới hạn 200 MB.")
                            }
                            fos.write(buffer, 0, read)
                        }
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
    }

    private fun isAllowedEntry(entryName: String): Boolean =
        entryName == "manifest.json" ||
            entryName == "configs/widgets.json" ||
            entryName == "configs/icons.json" ||
            (entryName.startsWith("media/") && entryName.count { it == '/' } == 1) ||
            (entryName.startsWith("fonts/") && entryName.count { it == '/' } == 1)

    private fun addDirectoryFiles(zos: ZipOutputStream, dir: File, zipPrefix: String) {
        if (!dir.exists() || !dir.isDirectory) return
        dir.listFiles()?.forEach { file ->
            if (file.isFile) {
                zos.putNextEntry(ZipEntry("$zipPrefix${file.name}"))
                file.inputStream().use { it.copyTo(zos) }
                zos.closeEntry()
            }
        }
    }

    private fun copyDirIfExists(srcDir: File, dstDir: File) {
        if (!srcDir.exists() || !srcDir.isDirectory) return
        dstDir.mkdirs()
        srcDir.listFiles()?.forEach { f ->
            if (f.isFile) {
                f.copyTo(File(dstDir, f.name), overwrite = true)
            }
        }
    }

    private fun <T> readListStrict(
        file: File,
        serializer: KSerializer<T>
    ): List<T> {
        if (!file.exists()) return emptyList()
        val text = file.readText(Charsets.UTF_8)
        return runCatching {
            json.decodeFromString(VersionedList.serializer(serializer), text).items
        }.getOrElse {
            // Validate root JSON structure; salvage known items if only an individual item is unknown,
            // or throw IllegalArgumentException if the file itself is corrupt JSON.
            val root = runCatching { json.parseToJsonElement(text) }.getOrElse {
                throw IllegalArgumentException("Tệp ${file.name} trong gói sao lưu bị hỏng định dạng JSON.")
            }
            val arr: JsonArray = when (root) {
                is JsonObject -> root["items"] as? JsonArray
                    ?: throw IllegalArgumentException("Tệp ${file.name} thiếu danh sách 'items'.")
                is JsonArray -> root
                else -> throw IllegalArgumentException("Tệp ${file.name} không đúng cấu trúc danh sách.")
            }
            arr.mapNotNull { el ->
                runCatching { json.decodeFromJsonElement(serializer, el) }.getOrNull()
            }
        }
    }

    data class ImportResult(
        val widgetCount: Int,
        val iconCount: Int
    )
}
