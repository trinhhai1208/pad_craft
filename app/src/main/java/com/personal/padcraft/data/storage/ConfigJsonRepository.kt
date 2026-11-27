package com.personal.padcraft.data.storage

import androidx.core.util.AtomicFile
import com.personal.padcraft.data.model.CustomIconConfig
import com.personal.padcraft.data.model.PadCraftJson
import com.personal.padcraft.data.model.PlacedKind
import com.personal.padcraft.data.model.PlacedWidget
import com.personal.padcraft.data.model.VersionedList
import com.personal.padcraft.data.model.WeatherCache
import com.personal.padcraft.data.model.WeatherEntry
import com.personal.padcraft.data.model.WeatherSpec
import com.personal.padcraft.data.model.WidgetConfig
import com.personal.padcraft.data.model.weatherLocationKey
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import java.io.File
import java.io.FileOutputStream

/**
 * Thread-safe singleton repository storing `widgets.json`, `icons.json`, `placed.json`,
 * and `weather_cache.json` under `filesDir/configs/` using [Mutex] + [AtomicFile].
 */
class ConfigJsonRepository(
    filesDir: File,
    private val assetFileStore: AssetFileStore,
    private val textStore: TextFileStore = AtomicTextFileStore
) {
    private val configsDir = File(filesDir, "configs")
    private val widgetsFile = File(configsDir, "widgets.json")
    private val iconsFile = File(configsDir, "icons.json")
    private val placedFile = File(configsDir, "placed.json")
    private val weatherCacheFile = File(configsDir, "weather_cache.json")

    private val mutex = Mutex()
    private val json = PadCraftJson.instance

    private var widgetsCache: MutableList<WidgetConfig>? = null
    private var iconsCache: MutableList<CustomIconConfig>? = null
    private var placedCache: MutableList<PlacedWidget>? = null
    private var weatherCache: WeatherCache? = null

    suspend fun getWidgetConfigs(): List<WidgetConfig> = mutex.withLock {
        ensureWidgetsLoaded().toList()
    }

    suspend fun getWidgetConfig(configId: String): WidgetConfig? = mutex.withLock {
        ensureWidgetsLoaded().firstOrNull { it.configId == configId }
    }

    suspend fun saveWidgetConfig(config: WidgetConfig) = mutex.withLock {
        val list = ensureWidgetsLoaded()
        val idx = list.indexOfFirst { it.configId == config.configId }
        if (idx >= 0) list[idx] = config else list.add(config)
        writeVersionedList(widgetsFile, WidgetConfig.serializer(), list)
    }

    suspend fun deleteWidgetTemplate(configId: String): Int = mutex.withLock {
        val list = ensureWidgetsLoaded()
        list.removeAll { it.configId == configId }
        writeVersionedList(widgetsFile, WidgetConfig.serializer(), list)
        cleanOrphanAssetsLocked()
    }

    suspend fun getIconConfigs(): List<CustomIconConfig> = mutex.withLock {
        ensureIconsLoaded().toList()
    }

    suspend fun getIconConfig(iconId: String): CustomIconConfig? = mutex.withLock {
        ensureIconsLoaded().firstOrNull { it.iconId == iconId }
    }

    suspend fun saveIconConfig(config: CustomIconConfig) = mutex.withLock {
        val list = ensureIconsLoaded()
        val idx = list.indexOfFirst { it.iconId == config.iconId }
        if (idx >= 0) list[idx] = config else list.add(config)
        writeVersionedList(iconsFile, CustomIconConfig.serializer(), list)
    }

    suspend fun deleteIconTemplate(iconId: String): Int = mutex.withLock {
        val list = ensureIconsLoaded()
        list.removeAll { it.iconId == iconId }
        writeVersionedList(iconsFile, CustomIconConfig.serializer(), list)
        cleanOrphanAssetsLocked()
    }

    suspend fun getPlacedWidgets(): List<PlacedWidget> = mutex.withLock {
        ensurePlacedLoaded().toList()
    }

    suspend fun getPlacedWidget(appWidgetId: Int): PlacedWidget? = mutex.withLock {
        ensurePlacedLoaded().firstOrNull { it.appWidgetId == appWidgetId }
    }

    suspend fun getPlacedByTargetId(targetId: String): List<PlacedWidget> = mutex.withLock {
        ensurePlacedLoaded().filter { it.targetId == targetId }
    }

    suspend fun bindPlacedWidget(placed: PlacedWidget) = mutex.withLock {
        val list = ensurePlacedLoaded()
        val idx = list.indexOfFirst { it.appWidgetId == placed.appWidgetId }
        if (idx >= 0) list[idx] = placed else list.add(placed)
        writeVersionedList(placedFile, PlacedWidget.serializer(), list)
    }

    suspend fun unbindPlacedWidget(appWidgetId: Int) = mutex.withLock {
        val list = ensurePlacedLoaded()
        if (list.removeAll { it.appWidgetId == appWidgetId }) {
            writeVersionedList(placedFile, PlacedWidget.serializer(), list)
        }
    }

    /**
     * Removes entries from `placed.json` whose `appWidgetId` no longer exists in AppWidgetManager.
     * Returns the list of removed `appWidgetId`s.
     */
    suspend fun reconcile(existingWidgetIds: Set<Int>, existingIconIds: Set<Int>): List<Int> =
        mutex.withLock {
            val list = ensurePlacedLoaded()
            val removed = mutableListOf<Int>()
            val iterator = list.iterator()
            while (iterator.hasNext()) {
                val item = iterator.next()
                val exists = when (item.kind) {
                    PlacedKind.WIDGET -> item.appWidgetId in existingWidgetIds
                    PlacedKind.ICON -> item.appWidgetId in existingIconIds
                }
                if (!exists) {
                    removed.add(item.appWidgetId)
                    iterator.remove()
                }
            }
            if (removed.isNotEmpty()) {
                writeVersionedList(placedFile, PlacedWidget.serializer(), list)
            }
            removed
        }

    suspend fun hasPlacedWeatherWidget(): Boolean = mutex.withLock {
        val placed = ensurePlacedLoaded()
        val widgets = ensureWidgetsLoaded().associateBy { it.configId }
        placed.any { it.kind == PlacedKind.WIDGET && widgets[it.targetId]?.spec is WeatherSpec }
    }

    suspend fun getWeatherEntry(lat: Double, lon: Double): WeatherEntry? = mutex.withLock {
        ensureWeatherLoaded().entries[weatherLocationKey(lat, lon)]
    }

    suspend fun putWeatherEntries(updates: Map<String, WeatherEntry>) = mutex.withLock {
        val current = ensureWeatherLoaded()
        val merged = current.copy(entries = current.entries + updates)
        weatherCache = merged
        writeAtomicText(weatherCacheFile, json.encodeToString(WeatherCache.serializer(), merged))
    }

    suspend fun cleanOrphanAssets(): Int = mutex.withLock {
        cleanOrphanAssetsLocked()
    }

    /** Consistent snapshot of saved templates under [mutex] for safe `.zip` export. */
    suspend fun snapshotForExport(): Pair<List<WidgetConfig>, List<CustomIconConfig>> = mutex.withLock {
        ensureWidgetsLoaded().toList() to ensureIconsLoaded().toList()
    }

    /**
     * Imports widget & icon templates atomically under [mutex].
     * When [replaceAll] is true, templates referenced by `placed.json` are still preserved
     * so pinned widgets on the home screen do not break.
     */
    suspend fun importTemplates(
        incomingWidgets: List<WidgetConfig>,
        incomingIcons: List<CustomIconConfig>,
        replaceAll: Boolean,
        copyAssets: suspend () -> Unit
    ) = mutex.withLock {
        copyAssets()
        val currentWidgets = ensureWidgetsLoaded()
        val currentIcons = ensureIconsLoaded()
        val placed = ensurePlacedLoaded()

        val nextWidgets = if (replaceAll) {
            val placedWidgetIds = placed.filter { it.kind == PlacedKind.WIDGET }.map { it.targetId }.toSet()
            val incomingIds = incomingWidgets.map { it.configId }.toSet()
            val preserved = currentWidgets.filter { it.configId in placedWidgetIds && it.configId !in incomingIds }
            (preserved + incomingWidgets).toMutableList()
        } else {
            val map = currentWidgets.associateByTo(LinkedHashMap()) { it.configId }
            incomingWidgets.forEach { map[it.configId] = it }
            map.values.toMutableList()
        }

        val nextIcons = if (replaceAll) {
            val placedIconIds = placed.filter { it.kind == PlacedKind.ICON }.map { it.targetId }.toSet()
            val incomingIds = incomingIcons.map { it.iconId }.toSet()
            val preserved = currentIcons.filter { it.iconId in placedIconIds && it.iconId !in incomingIds }
            (preserved + incomingIcons).toMutableList()
        } else {
            val map = currentIcons.associateByTo(LinkedHashMap()) { it.iconId }
            incomingIcons.forEach { map[it.iconId] = it }
            map.values.toMutableList()
        }

        widgetsCache = nextWidgets
        iconsCache = nextIcons
        writeVersionedList(widgetsFile, WidgetConfig.serializer(), nextWidgets)
        writeVersionedList(iconsFile, CustomIconConfig.serializer(), nextIcons)
        cleanOrphanAssetsLocked()
    }

    private fun cleanOrphanAssetsLocked(): Int {
        val refs = AssetRef.collectReferencedRelativePaths(
            ensureWidgetsLoaded(),
            ensureIconsLoaded()
        )
        return assetFileStore.cleanOrphanAssets(refs)
    }

    private fun ensureWidgetsLoaded(): MutableList<WidgetConfig> {
        widgetsCache?.let { return it }
        return readVersionedList(widgetsFile, WidgetConfig.serializer()).toMutableList().also {
            widgetsCache = it
        }
    }

    private fun ensureIconsLoaded(): MutableList<CustomIconConfig> {
        iconsCache?.let { return it }
        return readVersionedList(iconsFile, CustomIconConfig.serializer()).toMutableList().also {
            iconsCache = it
        }
    }

    private fun ensurePlacedLoaded(): MutableList<PlacedWidget> {
        placedCache?.let { return it }
        return readVersionedList(placedFile, PlacedWidget.serializer()).toMutableList().also {
            placedCache = it
        }
    }

    private fun ensureWeatherLoaded(): WeatherCache {
        weatherCache?.let { return it }
        if (!weatherCacheFile.exists()) {
            return WeatherCache().also { weatherCache = it }
        }
        val text = runCatching { textStore.read(weatherCacheFile) }.getOrNull()
            ?: return WeatherCache().also { weatherCache = it }
        return runCatching {
            json.decodeFromString(WeatherCache.serializer(), text)
        }.getOrElse { WeatherCache() }.also { weatherCache = it }
    }

    private fun <T> readVersionedList(file: File, itemSerializer: KSerializer<T>): List<T> {
        if (!file.exists()) return emptyList()
        val text = runCatching { textStore.read(file) }.getOrNull() ?: return emptyList()
        return runCatching {
            json.decodeFromString(VersionedList.serializer(itemSerializer), text).items
        }.getOrElse {
            runCatching {
                json.decodeFromString(ListSerializer(itemSerializer), text)
            }.getOrElse {
                // Element-level fallback: salvage valid items if one item has an unknown/corrupt spec.
                runCatching {
                    val root = json.parseToJsonElement(text)
                    val arr: JsonArray? = when (root) {
                        is JsonObject -> root["items"]?.jsonArray
                        is JsonArray -> root
                        else -> null
                    }
                    arr?.mapNotNull { el ->
                        runCatching { json.decodeFromJsonElement(itemSerializer, el) }.getOrNull()
                    }.orEmpty()
                }.getOrElse { emptyList() }
            }
        }
    }

    private fun <T> writeVersionedList(file: File, itemSerializer: KSerializer<T>, items: List<T>) {
        val payload = json.encodeToString(
            VersionedList.serializer(itemSerializer),
            VersionedList(schemaVersion = 1, items = items)
        )
        writeAtomicText(file, payload)
    }

    private fun writeAtomicText(file: File, content: String) {
        configsDir.mkdirs()
        textStore.write(file, content)
    }
}

/** Seam over the on-disk write strategy so JVM unit tests can run without Android's AtomicFile. */
interface TextFileStore {
    fun read(file: File): String
    fun write(file: File, content: String)
}

/** Production store: `AtomicFile` (write to `.new`, fsync, rename) so a crash never leaves half a JSON. */
object AtomicTextFileStore : TextFileStore {
    override fun read(file: File): String =
        AtomicFile(file).readFully().toString(Charsets.UTF_8)

    override fun write(file: File, content: String) {
        val atomicFile = AtomicFile(file)
        var fos: FileOutputStream? = null
        try {
            fos = atomicFile.startWrite()
            fos.write(content.toByteArray(Charsets.UTF_8))
            atomicFile.finishWrite(fos)
        } catch (t: Throwable) {
            if (fos != null) atomicFile.failWrite(fos)
            throw t
        }
    }
}
