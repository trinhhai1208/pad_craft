package com.personal.padcraft.domain.pack

import com.personal.padcraft.data.model.CustomIconConfig
import com.personal.padcraft.data.model.PadCraftJson
import com.personal.padcraft.data.model.ThemeManifest
import com.personal.padcraft.data.model.VersionedList
import com.personal.padcraft.data.model.WidgetConfig
import com.personal.padcraft.data.storage.AssetRef
import com.personal.padcraft.data.storage.ConfigJsonRepository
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
 * - Rejects Zip Slip traversal, oversized archives (> 200 MB), and unsupported `schemaVersion`.
 */
object ThemePackManager {

    const val CURRENT_SCHEMA_VERSION = 1
    const val MAX_UNZIPPED_BYTES = 200L * 1024L * 1024L

    private val json = PadCraftJson.instance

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
     * validates `manifest.json`, and imports templates via [repository].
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
            val manifest = if (manifestFile.exists()) {
                json.decodeFromString(ThemeManifest.serializer(), manifestFile.readText(Charsets.UTF_8))
            } else {
                ThemeManifest(schemaVersion = CURRENT_SCHEMA_VERSION, createdAt = 0L)
            }
            if (manifest.schemaVersion > CURRENT_SCHEMA_VERSION) {
                throw IllegalArgumentException(
                    "Gói backup có schemaVersion=${manifest.schemaVersion} cao hơn bản app hiện tại ($CURRENT_SCHEMA_VERSION)."
                )
            }

            val rawWidgets = readListOrEmpty(
                File(tempDir, "configs/widgets.json"),
                WidgetConfig.serializer()
            ).map { w ->
                val sanitizedSticker = if (AssetRef.isBuiltin(w.stickerRef)) {
                    val name = AssetRef.builtinName(w.stickerRef)
                    if (name != null && name in allowedBuiltinStickers) w.stickerRef else null
                } else {
                    w.stickerRef
                }
                w.copy(stickerRef = sanitizedSticker)
            }

            val rawIcons = readListOrEmpty(
                File(tempDir, "configs/icons.json"),
                CustomIconConfig.serializer()
            ).map { ic ->
                val sanitizedBadge = if (AssetRef.isBuiltin(ic.cornerBadgeRef)) {
                    val name = AssetRef.builtinName(ic.cornerBadgeRef)
                    if (name != null && name in allowedBuiltinStickers) ic.cornerBadgeRef else null
                } else {
                    ic.cornerBadgeRef
                }
                val sanitizedImage = if (AssetRef.isBuiltin(ic.imageRef)) {
                    val name = AssetRef.builtinName(ic.imageRef)
                    if (name != null && name in allowedBuiltinStickers) ic.imageRef else null
                } else {
                    ic.imageRef
                }
                ic.copy(cornerBadgeRef = sanitizedBadge, imageRef = sanitizedImage)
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

    fun extractZipSafely(input: InputStream, destDir: File) {
        val destCanonical = destDir.canonicalFile
        var totalBytes = 0L
        val buffer = ByteArray(8192)

        ZipInputStream(input).use { zis ->
            var entry: ZipEntry? = zis.nextEntry
            while (entry != null) {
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
            entryName.startsWith("media/") ||
            entryName.startsWith("fonts/")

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

    private fun <T> readListOrEmpty(
        file: File,
        serializer: kotlinx.serialization.KSerializer<T>
    ): List<T> {
        if (!file.exists()) return emptyList()
        val text = file.readText(Charsets.UTF_8)
        return runCatching {
            json.decodeFromString(VersionedList.serializer(serializer), text).items
        }.getOrElse { emptyList() }
    }

    data class ImportResult(
        val widgetCount: Int,
        val iconCount: Int
    )
}
