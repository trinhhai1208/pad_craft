package com.personal.padcraft

import com.personal.padcraft.data.model.CustomIconConfig
import com.personal.padcraft.data.model.DigitalClockSpec
import com.personal.padcraft.data.model.PadCraftJson
import com.personal.padcraft.data.model.PlacedKind
import com.personal.padcraft.data.model.PlacedWidget
import com.personal.padcraft.data.model.ThemeManifest
import com.personal.padcraft.data.model.VersionedList
import com.personal.padcraft.data.model.WidgetConfig
import com.personal.padcraft.data.storage.AssetFileStore
import com.personal.padcraft.data.storage.ConfigJsonRepository
import com.personal.padcraft.data.storage.TextFileStore
import com.personal.padcraft.domain.pack.ThemePackManager
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Phase 6 acceptance scenarios for `importThemePack`: schemaVersion guard, `placed.json`
 * ignored, and Merge / Replace All never dropping templates referenced by pinned widgets.
 */
class ThemePackImportTest {

    private val json = PadCraftJson.instance
    private lateinit var root: File
    private lateinit var filesDir: File
    private lateinit var repo: ConfigJsonRepository

    @Before
    fun setUp() {
        root = File("build/tmp_pack_import_test").apply {
            deleteRecursively()
            mkdirs()
        }
        filesDir = File(root, "files").apply { mkdirs() }
        // androidx AtomicFile renames onto an existing file, which fails on Windows JVMs
        // (Android/Linux overwrites); the repository logic under test is independent of that.
        repo = ConfigJsonRepository(filesDir, AssetFileStore(filesDir), PlainTextFileStore)
    }

    @After
    fun tearDown() {
        root.deleteRecursively()
    }

    private fun widget(id: String, name: String = id) =
        WidgetConfig(configId = id, name = name, spec = DigitalClockSpec())

    private fun zip(entries: Map<String, String>): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            entries.forEach { (name, body) ->
                zos.putNextEntry(ZipEntry(name))
                zos.write(body.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
        }
        return baos.toByteArray()
    }

    private fun packWith(
        widgets: List<WidgetConfig>,
        schemaVersion: Int = 1,
        extra: Map<String, String> = emptyMap()
    ): ByteArray = zip(
        mapOf(
            "manifest.json" to json.encodeToString(ThemeManifest.serializer(), ThemeManifest(schemaVersion, 1L)),
            "configs/widgets.json" to json.encodeToString(
                VersionedList.serializer(WidgetConfig.serializer()),
                VersionedList(items = widgets)
            )
        ) + extra
    )

    private fun import(bytes: ByteArray, replaceAll: Boolean) = runBlocking {
        ThemePackManager.importFromStream(
            filesDir = filesDir,
            tempDir = File(root, "tmp_import"),
            input = ByteArrayInputStream(bytes),
            repository = repo,
            replaceAll = replaceAll,
            allowedBuiltinStickers = setOf("chibi_cat_cloud")
        )
    }

    @Test
    fun rejectsPackWithHigherSchemaVersion() {
        runBlocking { repo.saveWidgetConfig(widget("keep")) }
        val result = runCatching { import(packWith(listOf(widget("new")), schemaVersion = 99), replaceAll = false) }
        assertTrue(result.exceptionOrNull() is IllegalArgumentException)
        val ids = runBlocking { repo.getWidgetConfigs() }.map { it.configId }
        assertEquals(listOf("keep"), ids)
    }

    @Test
    fun ignoresPlacedJsonInsideImportedPack() {
        runBlocking {
            repo.bindPlacedWidget(PlacedWidget(appWidgetId = 7, kind = PlacedKind.WIDGET, targetId = "local"))
        }
        val foreignPlaced = json.encodeToString(
            VersionedList.serializer(PlacedWidget.serializer()),
            VersionedList(items = listOf(PlacedWidget(appWidgetId = 999, targetId = "foreign")))
        )
        import(
            packWith(listOf(widget("foreign")), extra = mapOf("configs/placed.json" to foreignPlaced)),
            replaceAll = false
        )
        val placed = runBlocking { repo.getPlacedWidgets() }
        assertEquals(listOf(7), placed.map { it.appWidgetId })
        assertNull(runBlocking { repo.getPlacedWidget(999) })
    }

    @Test
    fun mergeUpdatesByIdAndKeepsExistingTemplates() {
        runBlocking {
            repo.saveWidgetConfig(widget("pinned", "Old name"))
            repo.saveWidgetConfig(widget("other"))
            repo.bindPlacedWidget(PlacedWidget(appWidgetId = 1, targetId = "pinned"))
        }
        import(packWith(listOf(widget("pinned", "New name"), widget("incoming"))), replaceAll = false)
        val byId = runBlocking { repo.getWidgetConfigs() }.associateBy { it.configId }
        assertEquals(setOf("pinned", "other", "incoming"), byId.keys)
        assertEquals("New name", byId.getValue("pinned").name)
    }

    @Test
    fun replaceAllStillKeepsTemplatesReferencedByPlacedWidgets() {
        runBlocking {
            repo.saveWidgetConfig(widget("pinned"))
            repo.saveWidgetConfig(widget("unpinned"))
            repo.saveIconConfig(
                CustomIconConfig(iconId = "pinned_icon", targetPackage = "com.example", displayLabel = "x")
            )
            repo.bindPlacedWidget(PlacedWidget(appWidgetId = 1, kind = PlacedKind.WIDGET, targetId = "pinned"))
            repo.bindPlacedWidget(PlacedWidget(appWidgetId = 2, kind = PlacedKind.ICON, targetId = "pinned_icon"))
        }
        import(packWith(listOf(widget("incoming"))), replaceAll = true)
        val widgetIds = runBlocking { repo.getWidgetConfigs() }.map { it.configId }.toSet()
        val iconIds = runBlocking { repo.getIconConfigs() }.map { it.iconId }.toSet()
        assertEquals(setOf("pinned", "incoming"), widgetIds)
        assertFalse("unpinned" in widgetIds)
        assertEquals(setOf("pinned_icon"), iconIds)
    }

    @Test
    fun unknownBuiltinStickerIsDroppedOnImport() {
        val w = widget("w").copy(stickerRef = "builtin:not_in_this_app", bgImagePath = "media/../evil.webp")
        val ok = widget("ok").copy(stickerRef = "builtin:chibi_cat_cloud", bgImagePath = "media/valid_bg.webp")
        import(packWith(listOf(w, ok)), replaceAll = false)
        val byId = runBlocking { repo.getWidgetConfigs() }.associateBy { it.configId }
        assertNull(byId.getValue("w").stickerRef)
        assertNull(byId.getValue("w").bgImagePath)
        assertEquals("builtin:chibi_cat_cloud", byId.getValue("ok").stickerRef)
        assertEquals("media/valid_bg.webp", byId.getValue("ok").bgImagePath)
    }

    @Test
    fun rejectsUnrelatedZipSoReplaceAllNeverWipesTemplates() {
        runBlocking { repo.saveWidgetConfig(widget("precious")) }
        val unrelatedZip = zip(mapOf("readme.txt" to "hello"))
        val res = runCatching { import(unrelatedZip, replaceAll = true) }
        assertTrue(res.exceptionOrNull() is IllegalArgumentException)
        assertEquals(listOf("precious"), runBlocking { repo.getWidgetConfigs() }.map { it.configId })
    }

    @Test
    fun rejectsCorruptWidgetsJsonInsteadOfTreatingAsEmpty() {
        runBlocking { repo.saveWidgetConfig(widget("precious")) }
        val corruptZip = zip(
            mapOf(
                "manifest.json" to json.encodeToString(ThemeManifest.serializer(), ThemeManifest(1, 1L)),
                "configs/widgets.json" to "{not valid json"
            )
        )
        val res = runCatching { import(corruptZip, replaceAll = true) }
        assertTrue(res.exceptionOrNull() is IllegalArgumentException)
        assertEquals(listOf("precious"), runBlocking { repo.getWidgetConfigs() }.map { it.configId })
    }
}

private object PlainTextFileStore : TextFileStore {
    override fun read(file: File): String = file.readText(Charsets.UTF_8)
    override fun write(file: File, content: String) = file.writeText(content, Charsets.UTF_8)
}
