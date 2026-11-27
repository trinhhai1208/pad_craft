package com.personal.padcraft.ui

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.personal.padcraft.PadCraftApp
import com.personal.padcraft.data.model.CustomIconConfig
import com.personal.padcraft.data.model.PlacedKind
import com.personal.padcraft.data.model.WeatherSpec
import com.personal.padcraft.data.model.WidgetConfig
import com.personal.padcraft.domain.renderer.TemplateNaming
import com.personal.padcraft.domain.renderer.AutoIconMatcher
import com.personal.padcraft.domain.renderer.ProceduralWallpaperGenerator
import com.personal.padcraft.domain.renderer.ThemePresets
import com.personal.padcraft.domain.renderer.WallpaperCropEngine
import com.personal.padcraft.domain.renderer.WidgetBitmapRenderer
import com.personal.padcraft.domain.renderer.WidgetSizeResolver
import com.personal.padcraft.system.lifecycle.CrashLogStore
import com.personal.padcraft.system.lifecycle.WeatherSyncJob
import com.personal.padcraft.system.widget.BatchPinCoordinator
import com.personal.padcraft.system.widget.IconWidgetProvider
import com.personal.padcraft.system.widget.PadCraftWidgetProvider
import com.personal.padcraft.system.widget.PendingPinRequest
import com.personal.padcraft.system.widget.PendingPinStore
import com.personal.padcraft.system.widget.RenderCacheProvider
import com.personal.padcraft.ui.components.ThemeBackdrops
import com.personal.padcraft.ui.backup.BackupPackCenterPane
import com.personal.padcraft.ui.backup.BackupPackInspectorPane
import com.personal.padcraft.ui.hyperos.HyperOsChecklistCenterPane
import com.personal.padcraft.ui.hyperos.HyperOsChecklistInspectorPane
import com.personal.padcraft.ui.navigation.PadCraftShell
import com.personal.padcraft.ui.navigation.StudioDestination
import com.personal.padcraft.ui.studio.icon.AutoMatchCenterPane
import com.personal.padcraft.ui.studio.icon.AutoMatchInspectorPane
import com.personal.padcraft.ui.studio.icon.IconSelectionState
import com.personal.padcraft.ui.studio.icon.IconStudioCenterPane
import com.personal.padcraft.ui.studio.icon.IconStudioInspectorPane
import com.personal.padcraft.ui.studio.icon.IconStudioMode
import com.personal.padcraft.ui.studio.icon.InstalledLauncherApp
import com.personal.padcraft.ui.studio.icon.rememberIconPinLauncher
import com.personal.padcraft.ui.studio.wallpaper.WallpaperStudioCenterPane
import com.personal.padcraft.ui.studio.wallpaper.WallpaperStudioInspectorPane
import com.personal.padcraft.ui.studio.widget.WidgetStudioCenterPane
import com.personal.padcraft.ui.studio.widget.WidgetStudioInspectorPane
import com.personal.padcraft.ui.studio.widget.requestPinWidget
import com.personal.padcraft.ui.studio.widget.resolveWidgetPinFallback
import com.personal.padcraft.ui.theme.PadCraftTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as PadCraftApp

        setContent {
            PadCraftTheme {
                val scope = rememberCoroutineScope()
                var destinationName by rememberSaveable { mutableStateOf(StudioDestination.WIDGETS.name) }
                val destination = remember(destinationName) {
                    runCatching { StudioDestination.valueOf(destinationName) }.getOrDefault(StudioDestination.WIDGETS)
                }

                // Widget Studio state (persisted across tablet rotation / HyperOS floating window resize)
                var widgetTemplates by remember { mutableStateOf<List<WidgetConfig>>(emptyList()) }
                var selectedWidgetId by rememberSaveable { mutableStateOf<String?>(null) }
                var selectedWidget by remember { mutableStateOf<WidgetConfig?>(null) }
                var isLandscapePreview by rememberSaveable { mutableStateOf(true) }
                // Theme whose wallpaper backs the Widget & Icon Studio canvases: follows the last
                // built-in theme picked on a template (custom / older moods keep the previous one)
                // and is saved, so a restart reopens on the same background.
                var studioThemeId by rememberSaveable {
                    mutableStateOf(ThemeBackdrops.loadStudioTheme(this@MainActivity))
                }
                // configId seen on the previous run of the effect: null = templates not loaded yet,
                // so the startup selection (always the first template) does not override the saved theme.
                var lastThemeSourceId by remember { mutableStateOf<String?>(null) }
                LaunchedEffect(selectedWidget?.configId, selectedWidget?.themeMoodId) {
                    val cfg = selectedWidget ?: return@LaunchedEffect
                    val isStartupLoad = lastThemeSourceId == null
                    lastThemeSourceId = cfg.configId
                    if (!isStartupLoad && ThemeBackdrops.isThemeId(cfg.themeMoodId) && cfg.themeMoodId != studioThemeId) {
                        studioThemeId = cfg.themeMoodId
                        ThemeBackdrops.saveStudioTheme(this@MainActivity, cfg.themeMoodId)
                    }
                }
                var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
                var widgetStatus by remember { mutableStateOf<String?>(null) }
                var pendingWidgetPin by remember { mutableStateOf<PendingPinRequest?>(null) }
                // Template just sent to the Launcher's pin dialog: the next edit forks a copy, so
                // tweaking the Studio to make another widget never rewrites the one already pinned.
                // Cleared when the user deliberately re-selects a template or the pin was cancelled.
                var forkOnEditId by rememberSaveable { mutableStateOf<String?>(null) }
                var widgetLiveSyncJob by remember { mutableStateOf<Job?>(null) }
                // Bumped when weather_cache.json changes so the preview re-reads it.
                var previewRefreshTick by remember { mutableIntStateOf(0) }

                // Icon Studio state (Auto-Match Pack + Custom Single-App)
                var iconStudioModeName by rememberSaveable { mutableStateOf(IconStudioMode.AUTO_PACK.name) }
                val iconStudioMode = remember(iconStudioModeName) {
                    runCatching { IconStudioMode.valueOf(iconStudioModeName) }.getOrDefault(IconStudioMode.AUTO_PACK)
                }
                var installedLauncherApps by remember { mutableStateOf<List<InstalledLauncherApp>>(emptyList()) }
                var iconTemplates by remember { mutableStateOf<List<CustomIconConfig>>(emptyList()) }
                var selectedIconId by rememberSaveable { mutableStateOf<String?>(null) }
                var iconSelection by remember { mutableStateOf(IconSelectionState()) }
                val selectedIcon = iconSelection.selectedIcon
                var placedIconCounts by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
                var alreadyPinnedPackages by remember { mutableStateOf<Set<String>>(emptySet()) }
                var checkedAutoPresetIdsList by rememberSaveable { mutableStateOf<List<String>>(emptyList()) }
                val checkedAutoPresetIds = remember(checkedAutoPresetIdsList) { checkedAutoPresetIdsList.toSet() }
                var autoCheckedInitialized by rememberSaveable { mutableStateOf(false) }
                var editingAutoPresetId by rememberSaveable { mutableStateOf<String?>(null) }
                var iconStatus by remember { mutableStateOf<String?>(null) }
                var iconLiveSyncJob by remember { mutableStateOf<Job?>(null) }
                val iconPinLauncher = rememberIconPinLauncher(app)

                val autoCandidates = remember(installedLauncherApps) {
                    installedLauncherApps.map {
                        AutoIconMatcher.InstalledAppCandidate(it.label, it.packageName, it.activityName)
                    }
                }
                val autoMappings = remember(autoCandidates, iconTemplates) {
                    AutoIconMatcher.buildMappings(autoCandidates, iconTemplates)
                }

                // Wallpaper Studio state (persisted across orientation changes)
                var wallMoodId by rememberSaveable { mutableStateOf(ThemePresets.moods.first().id) }
                val wallMood = remember(wallMoodId) {
                    ThemePresets.moods.firstOrNull { it.id == wallMoodId } ?: ThemePresets.moods.first()
                }
                var wallUriString by rememberSaveable { mutableStateOf<String?>(null) }
                val wallUri = remember(wallUriString) { wallUriString?.let(Uri::parse) }
                var wallFrameModeName by rememberSaveable {
                    mutableStateOf(WallpaperCropEngine.WallpaperFrameMode.LANDSCAPE.name)
                }
                val wallFrameMode = remember(wallFrameModeName) {
                    runCatching { WallpaperCropEngine.WallpaperFrameMode.valueOf(wallFrameModeName) }
                        .getOrDefault(WallpaperCropEngine.WallpaperFrameMode.LANDSCAPE)
                }
                var wallFitModeName by rememberSaveable {
                    mutableStateOf(WallpaperCropEngine.WallpaperFitMode.FIT_FULL.name)
                }
                val wallFitMode = remember(wallFitModeName) {
                    runCatching { WallpaperCropEngine.WallpaperFitMode.valueOf(wallFitModeName) }
                        .getOrDefault(WallpaperCropEngine.WallpaperFitMode.FIT_FULL)
                }
                var wallZoom by rememberSaveable { mutableFloatStateOf(1f) }
                var wallOffsetX by rememberSaveable { mutableFloatStateOf(0f) }
                var wallOffsetY by rememberSaveable { mutableFloatStateOf(0f) }
                var wallStatus by remember { mutableStateOf<String?>(null) }

                fun updateSelectedWidgetState(cfg: WidgetConfig?) {
                    selectedWidget = cfg
                    selectedWidgetId = cfg?.configId
                }

                fun updateIconSelectionState(next: IconSelectionState) {
                    iconSelection = next
                    selectedIconId = next.selectedIcon?.iconId
                }

                suspend fun refreshPlacedIconCounts() {
                    val (counts, pinnedPkgs) = withContext(Dispatchers.IO) {
                        val placedIcons = app.repository.getPlacedWidgets()
                            .filter { it.kind == PlacedKind.ICON }
                        val savedById = app.repository.getIconConfigs().associateBy { it.iconId }
                        val c = placedIcons.groupingBy { it.targetId }.eachCount()
                        val pkgs = placedIcons.mapNotNull { pw ->
                            savedById[pw.targetId]?.takeIf { it.targetAction == null }?.targetPackage
                        }.toSet()
                        c to pkgs
                    }
                    placedIconCounts = counts
                    alreadyPinnedPackages = pinnedPkgs
                }

                suspend fun reconcileAndSyncCounts() {
                    runCatching {
                        withContext(Dispatchers.IO) {
                            val manager = AppWidgetManager.getInstance(this@MainActivity)
                            val widgetIds = manager.getAppWidgetIds(
                                ComponentName(this@MainActivity, PadCraftWidgetProvider::class.java)
                            ).toSet()
                            val iconIds = manager.getAppWidgetIds(
                                ComponentName(this@MainActivity, IconWidgetProvider::class.java)
                            ).toSet()
                            val removed = app.repository.reconcile(widgetIds, iconIds)
                            removed.forEach { RenderCacheProvider.purge(this@MainActivity, it) }
                            PadCraftWidgetProvider.syncBackgroundSchedulers(this@MainActivity, app)
                        }
                        refreshPlacedIconCounts()
                    }.onFailure { t ->
                        CrashLogStore.record("MainActivity.reconcile", t)
                    }
                }

                suspend fun reloadAllData() {
                    runCatching {
                        var loadedWidgets = app.repository.getWidgetConfigs()
                        if (loadedWidgets.isEmpty()) {
                            ThemePresets.defaultWidgetTemplates().forEach { app.repository.saveWidgetConfig(it) }
                            loadedWidgets = app.repository.getWidgetConfigs()
                        }
                        widgetTemplates = loadedWidgets
                        val restoredWidget = selectedWidgetId?.let { id ->
                            loadedWidgets.firstOrNull { it.configId == id }
                        } ?: loadedWidgets.firstOrNull()
                        updateSelectedWidgetState(restoredWidget)

                        val loadedIcons = app.repository.getIconConfigs()
                        iconTemplates = loadedIcons
                        val desiredIconId = iconSelection.selectedIcon?.iconId ?: selectedIconId
                        val keptSelected = desiredIconId?.let { id ->
                            loadedIcons.firstOrNull { it.iconId == id }
                        }
                        updateIconSelectionState(IconSelectionState(selectedIcon = keptSelected))
                        refreshPlacedIconCounts()
                    }.onFailure { t ->
                        CrashLogStore.record("MainActivity.reloadAllData", t)
                    }
                }

                // Initial load + reconcile placed.json against AppWidgetManager + scan installed apps
                LaunchedEffect(Unit) {
                    installedLauncherApps = withContext(Dispatchers.IO) {
                        val pm = packageManager
                        val mainIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                        pm.queryIntentActivities(mainIntent, 0).map { ri ->
                            InstalledLauncherApp(
                                label = ri.loadLabel(pm).toString(),
                                packageName = ri.activityInfo.packageName,
                                activityName = ri.activityInfo.name
                            )
                        }.sortedBy { it.label.lowercase() }
                    }
                    reconcileAndSyncCounts()
                    reloadAllData()
                }

                // Pre-check matched & not-yet-pinned Sky Meadow icons once after initial load
                LaunchedEffect(installedLauncherApps, autoMappings, placedIconCounts, alreadyPinnedPackages) {
                    if (!autoCheckedInitialized && installedLauncherApps.isNotEmpty()) {
                        autoCheckedInitialized = true
                        checkedAutoPresetIdsList = autoMappings.filter { item ->
                            val cfg = item.config ?: return@filter false
                            val directPinned = (placedIconCounts[item.presetIconId] ?: 0) > 0
                            val pkgPinned = cfg.targetAction == null && cfg.targetPackage in alreadyPinnedPackages
                            !directPinned && !pkgPinned
                        }.map { it.presetIconId }
                        editingAutoPresetId = autoMappings.firstOrNull()?.presetIconId
                    } else if (editingAutoPresetId == null && autoMappings.isNotEmpty()) {
                        editingAutoPresetId = autoMappings.firstOrNull()?.presetIconId
                    }
                }

                // Refresh placed icon counts whenever PinSuccessReceiver binds a new icon
                LaunchedEffect(Unit) {
                    BatchPinCoordinator.engine.results.collect {
                        refreshPlacedIconCounts()
                    }
                }

                // ON_RESUME fallback for a single widget pin (survives rotation via PendingPinStore) + refresh counts
                val lifecycleOwner = LocalLifecycleOwner.current
                DisposableEffect(lifecycleOwner) {
                    val observer = LifecycleEventObserver { _, event ->
                        if (event == Lifecycle.Event.ON_RESUME) {
                            val request = pendingWidgetPin
                                ?: PendingPinStore.activeRequests(PlacedKind.WIDGET).maxByOrNull { it.createdAt }
                            scope.launch {
                                reconcileAndSyncCounts()
                                if (request != null) {
                                    delay(1500L)
                                    val bound = withContext(Dispatchers.IO) { resolveWidgetPinFallback(app, request) }
                                    if (bound) widgetStatus = "Đã ghim và gắn mẫu cho widget mới."
                                    pendingWidgetPin = null
                                    // Pin dialog cancelled: nothing uses the template yet, keep editing in place.
                                    val stillUnplaced = withContext(Dispatchers.IO) {
                                        app.repository.getPlacedByTargetId(request.targetId).isEmpty() &&
                                            PendingPinStore.activeRequests(PlacedKind.WIDGET).none { it.targetId == request.targetId }
                                    }
                                    if (stillUnplaced && forkOnEditId == request.targetId) forkOnEditId = null
                                } else {
                                    delay(1600L)
                                    refreshPlacedIconCounts()
                                }
                            }
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
                }

                // Debounced Live Preview rendering at real device density (true 4x2 WYSIWYG)
                LaunchedEffect(selectedWidget, isLandscapePreview, previewRefreshTick) {
                    val current = selectedWidget ?: return@LaunchedEffect
                    delay(75L)
                    val density = resources.displayMetrics.density
                    val wDp = if (isLandscapePreview) WidgetSizeResolver.DEFAULT_LAND_W_DP else WidgetSizeResolver.DEFAULT_PORT_W_DP
                    val hDp = if (isLandscapePreview) WidgetSizeResolver.DEFAULT_LAND_H_DP else WidgetSizeResolver.DEFAULT_PORT_H_DP
                    val wPx = (wDp * density).toInt().coerceAtLeast(160)
                    val hPx = (hDp * density).toInt().coerceAtLeast(120)
                    val bmp = runCatching {
                        val weather = (current.spec as? WeatherSpec)?.let {
                            app.repository.getWeatherEntry(it.lat, it.lon)
                        }
                        withContext(Dispatchers.Default) {
                            WidgetBitmapRenderer.renderPreviewBitmap(
                                this@MainActivity,
                                current,
                                wPx,
                                hPx,
                                weather
                            )
                        }
                    }.onFailure { t ->
                        CrashLogStore.record("MainActivity.previewRender", t)
                    }.getOrNull()
                    if (bmp != null) {
                        previewBitmap = bmp
                    }
                }

                PadCraftShell(
                    current = destination,
                    onSelect = { destinationName = it.name },
                    centerPane = {
                        when (destination) {
                            StudioDestination.WIDGETS -> WidgetStudioCenterPane(
                                selected = selectedWidget,
                                backdropThemeId = studioThemeId,
                                isLandscapePreview = isLandscapePreview,
                                onToggleOrientation = { isLandscapePreview = it },
                                previewBitmap = previewBitmap,
                                statusMessage = widgetStatus,
                                onPinClick = {
                                    val cfg = selectedWidget ?: return@WidgetStudioCenterPane
                                    scope.launch {
                                        withContext(Dispatchers.IO) {
                                            app.repository.saveWidgetConfig(cfg)
                                            // Weather widget pinned with no cached reading yet: fetch now.
                                            (cfg.spec as? WeatherSpec)?.let { w ->
                                                if (app.repository.getWeatherEntry(w.lat, w.lon) == null) {
                                                    WeatherSyncJob.refreshNow(app, w.lat, w.lon)
                                                }
                                            }
                                        }
                                        pendingWidgetPin = requestPinWidget(app, cfg) { widgetStatus = it }
                                        if (pendingWidgetPin != null) forkOnEditId = cfg.configId
                                    }
                                },
                                onUpdateAllClick = {
                                    val cfg = selectedWidget ?: return@WidgetStudioCenterPane
                                    scope.launch(Dispatchers.IO) {
                                        app.repository.saveWidgetConfig(cfg)
                                        PadCraftWidgetProvider.renderAllForTemplate(this@MainActivity, cfg.configId)
                                        PadCraftWidgetProvider.syncBackgroundSchedulers(this@MainActivity, app)
                                        withContext(Dispatchers.Main) {
                                            widgetStatus = "Đã cập nhật mọi Widget đang dùng mẫu '${cfg.name}'."
                                        }
                                    }
                                }
                            )

                            StudioDestination.ICONS -> {
                                if (iconStudioMode == IconStudioMode.AUTO_PACK) {
                                    AutoMatchCenterPane(
                                        mode = iconStudioMode,
                                        onModeChange = { iconStudioModeName = it.name },
                                        mappings = autoMappings,
                                        checkedPresetIds = checkedAutoPresetIds,
                                        editingPresetId = editingAutoPresetId,
                                        placedIconCounts = placedIconCounts,
                                        alreadyPinnedPackages = alreadyPinnedPackages,
                                        statusMessage = iconStatus,
                                        onToggleChecked = { presetId ->
                                            checkedAutoPresetIdsList = if (presetId in checkedAutoPresetIds) {
                                                checkedAutoPresetIdsList - presetId
                                            } else {
                                                checkedAutoPresetIdsList + presetId
                                            }
                                        },
                                        onSelectAllUnpinned = {
                                            checkedAutoPresetIdsList = autoMappings.filter { item ->
                                                val cfg = item.config ?: return@filter false
                                                val directPinned = (placedIconCounts[item.presetIconId] ?: 0) > 0
                                                val pkgPinned = cfg.targetAction == null && cfg.targetPackage in alreadyPinnedPackages
                                                !directPinned && !pkgPinned
                                            }.map { it.presetIconId }
                                        },
                                        onClearChecked = { checkedAutoPresetIdsList = emptyList() },
                                        onSelectForEdit = { item -> editingAutoPresetId = item.presetIconId },
                                        onPinSingleItem = { cfg ->
                                            scope.launch {
                                                withContext(Dispatchers.IO) { app.repository.saveIconConfig(cfg) }
                                                iconTemplates = if (iconTemplates.any { it.iconId == cfg.iconId }) {
                                                    iconTemplates.map { if (it.iconId == cfg.iconId) cfg else it }
                                                } else {
                                                    iconTemplates + cfg
                                                }
                                                checkedAutoPresetIdsList = checkedAutoPresetIdsList - cfg.iconId
                                                iconStatus = "Đã gửi yêu cầu ghim '${cfg.displayLabel}'."
                                                BatchPinCoordinator.start(listOf(cfg), iconPinLauncher)
                                            }
                                        },
                                        onUpdatePlacedItem = { cfg ->
                                            scope.launch {
                                                val count = withContext(Dispatchers.IO) {
                                                    app.repository.saveIconConfig(cfg)
                                                    IconWidgetProvider.renderAllForTemplate(this@MainActivity, cfg.iconId)
                                                }
                                                refreshPlacedIconCounts()
                                                iconStatus = "Đã cập nhật $count icon '${cfg.displayLabel}' ngoài màn hình!"
                                            }
                                        },
                                        onConfirmPinChecked = {
                                            val toPin = autoMappings
                                                .filter { it.presetIconId in checkedAutoPresetIds }
                                                .mapNotNull { it.config }
                                            if (toPin.isEmpty()) return@AutoMatchCenterPane
                                            scope.launch {
                                                withContext(Dispatchers.IO) {
                                                    toPin.forEach { app.repository.saveIconConfig(it) }
                                                }
                                                iconTemplates = withContext(Dispatchers.IO) { app.repository.getIconConfigs() }
                                                checkedAutoPresetIdsList = emptyList()
                                                iconStatus = "Đang ghim lần lượt ${toPin.size} icon đã duyệt..."
                                                BatchPinCoordinator.start(toPin, iconPinLauncher)
                                            }
                                        },
                                        onCancelRunningBatch = {
                                            BatchPinCoordinator.engine.cancelAll()
                                            iconStatus = "Đã dừng ghim hàng loạt."
                                        }
                                    )
                                } else {
                                    IconStudioCenterPane(
                                        mode = iconStudioMode,
                                        onModeChange = { iconStudioModeName = it.name },
                                        selectedIcon = selectedIcon,
                                        backdropThemeId = studioThemeId,
                                        placedCountForSelected = selectedIcon?.let { placedIconCounts[it.iconId] ?: 0 } ?: 0,
                                        statusMessage = iconStatus,
                                        onSinglePinClick = {
                                            val ic = selectedIcon ?: return@IconStudioCenterPane
                                            scope.launch {
                                                withContext(Dispatchers.IO) { app.repository.saveIconConfig(ic) }
                                                iconTemplates = if (iconTemplates.any { it.iconId == ic.iconId }) {
                                                    iconTemplates.map { if (it.iconId == ic.iconId) ic else it }
                                                } else {
                                                    iconTemplates + ic
                                                }
                                                iconStatus = "Đã gửi yêu cầu ghim '${ic.displayLabel}' ra màn hình chính."
                                                BatchPinCoordinator.start(listOf(ic), iconPinLauncher)
                                            }
                                        },
                                        onUpdatePlacedClick = {
                                            val ic = selectedIcon ?: return@IconStudioCenterPane
                                            scope.launch {
                                                val count = withContext(Dispatchers.IO) {
                                                    app.repository.saveIconConfig(ic)
                                                    IconWidgetProvider.renderAllForTemplate(this@MainActivity, ic.iconId)
                                                }
                                                refreshPlacedIconCounts()
                                                iconStatus = if (count > 0) {
                                                    "Đã cập nhật hình mới cho $count icon '${ic.displayLabel}' ngoài màn hình chính!"
                                                } else {
                                                    "Chưa có icon '${ic.displayLabel}' nào ghim ngoài màn hình."
                                                }
                                            }
                                        }
                                    )
                                }
                            }

                            StudioDestination.WALLPAPER -> WallpaperStudioCenterPane(
                                selectedMood = wallMood,
                                pickedUri = wallUri,
                                frameMode = wallFrameMode,
                                onFrameModeChange = { mode ->
                                    wallFrameModeName = mode.name
                                    wallStatus = null
                                },
                                fitMode = wallFitMode,
                                zoom = wallZoom,
                                offsetX = wallOffsetX,
                                offsetY = wallOffsetY,
                                onDragOffset = { dx, dy ->
                                    wallOffsetX = dx
                                    wallOffsetY = dy
                                },
                                statusMessage = wallStatus,
                                onApply = { target ->
                                    val capturedUri = wallUri
                                    val capturedMood = wallMood
                                    val capturedFrame = wallFrameMode
                                    val capturedFit = wallFitMode
                                    val capturedZoom = wallZoom
                                    val capturedOffX = wallOffsetX
                                    val capturedOffY = wallOffsetY
                                    scope.launch(Dispatchers.IO) {
                                        val msg = runCatching {
                                            val dims = WallpaperCropEngine.realScreenDims(this@MainActivity)
                                            val squareBmp = if (capturedUri != null) {
                                                WallpaperCropEngine.buildCroppedSquareFromUri(
                                                    context = this@MainActivity,
                                                    uri = capturedUri,
                                                    zoom = capturedZoom,
                                                    offsetXFraction = capturedOffX,
                                                    offsetYFraction = capturedOffY,
                                                    frameMode = capturedFrame,
                                                    fitMode = capturedFit,
                                                    targetDims = dims
                                                )
                                            } else {
                                                ProceduralWallpaperGenerator.generateSquareWallpaper(
                                                    dims.longSidePx,
                                                    capturedMood
                                                )
                                            }
                                            try {
                                                WallpaperCropEngine.applySquareWallpaper(this@MainActivity, squareBmp, target)
                                            } finally {
                                                squareBmp.recycle()
                                            }
                                            if (target == WallpaperCropEngine.Target.LOCK || target == WallpaperCropEngine.Target.BOTH) {
                                                "Đã đặt hình nền (${target.name}). Lưu ý: HyperOS Theme có thể ghi đè màn khóa nếu bật Carousel."
                                            } else {
                                                "Đã áp dụng trọn vẹn hình nền Màn hình chính!"
                                            }
                                        }.getOrElse { "Lỗi đặt hình nền: ${it.message}" }
                                        withContext(Dispatchers.Main) { wallStatus = msg }
                                    }
                                }
                            )

                            StudioDestination.BACKUP -> BackupPackCenterPane(
                                onReloadData = { reloadAllData() }
                            )

                            StudioDestination.HYPEROS -> HyperOsChecklistCenterPane()
                        }
                    },
                    inspectorPane = {
                        when (destination) {
                            StudioDestination.WIDGETS -> WidgetStudioInspectorPane(
                                templates = widgetTemplates,
                                selected = selectedWidget,
                                onSelectTemplate = {
                                    // Picking a template on purpose = edit it (and its pinned widgets) live.
                                    forkOnEditId = null
                                    updateSelectedWidgetState(it)
                                },
                                onUpdateSelected = onUpdate@{ updated ->
                                    if (updated.configId == forkOnEditId) {
                                        // First edit after pinning: keep the pinned template untouched and
                                        // carry this edit over to a new working copy.
                                        forkOnEditId = null
                                        val original = widgetTemplates.firstOrNull { it.configId == updated.configId }
                                        val copy = updated.copy(
                                            configId = "tpl_${UUID.randomUUID().toString().take(8)}",
                                            name = TemplateNaming.nextCopyName(
                                                original?.name ?: updated.name,
                                                widgetTemplates.map { it.name }
                                            ),
                                            updatedAt = System.currentTimeMillis()
                                        )
                                        updateSelectedWidgetState(copy)
                                        widgetTemplates = widgetTemplates + copy
                                        scope.launch(Dispatchers.IO) { app.repository.saveWidgetConfig(copy) }
                                        widgetStatus = "Widget '${original?.name ?: updated.name}' đã ghim được giữ nguyên. " +
                                            "Đang chỉnh mẫu mới '${copy.name}'."
                                        return@onUpdate
                                    }
                                    updateSelectedWidgetState(updated)
                                    widgetTemplates = widgetTemplates.map {
                                        if (it.configId == updated.configId) updated else it
                                    }
                                    scope.launch(Dispatchers.IO) {
                                        app.repository.saveWidgetConfig(updated)
                                    }
                                    widgetLiveSyncJob?.cancel()
                                    widgetLiveSyncJob = scope.launch(Dispatchers.IO) {
                                        delay(400L)
                                        PadCraftWidgetProvider.renderAllForTemplate(this@MainActivity, updated.configId)
                                        PadCraftWidgetProvider.syncBackgroundSchedulers(this@MainActivity, app)
                                    }
                                },
                                onCreateNew = {
                                    val newCfg = ThemePresets.newTemplate(
                                        configId = "tpl_${UUID.randomUUID().toString().take(8)}",
                                        name = "Mẫu mới"
                                    )
                                    updateSelectedWidgetState(newCfg)
                                    widgetTemplates = widgetTemplates + newCfg
                                    scope.launch(Dispatchers.IO) { app.repository.saveWidgetConfig(newCfg) }
                                },
                                onDuplicate = {
                                    val cur = selectedWidget ?: return@WidgetStudioInspectorPane
                                    val copy = cur.copy(
                                        configId = "tpl_${UUID.randomUUID().toString().take(8)}",
                                        name = "${cur.name} (Copy)",
                                        updatedAt = System.currentTimeMillis()
                                    )
                                    updateSelectedWidgetState(copy)
                                    widgetTemplates = widgetTemplates + copy
                                    scope.launch(Dispatchers.IO) { app.repository.saveWidgetConfig(copy) }
                                },
                                onWeatherCacheUpdated = { previewRefreshTick++ },
                                onDelete = {
                                    val cur = selectedWidget ?: return@WidgetStudioInspectorPane
                                    if (widgetTemplates.size <= 1) return@WidgetStudioInspectorPane
                                    val remaining = widgetTemplates.filterNot { it.configId == cur.configId }
                                    widgetTemplates = remaining
                                    updateSelectedWidgetState(remaining.firstOrNull())
                                    scope.launch(Dispatchers.IO) {
                                        app.repository.deleteWidgetTemplate(cur.configId)
                                        PadCraftWidgetProvider.renderAllForTemplate(this@MainActivity, cur.configId)
                                        PadCraftWidgetProvider.syncBackgroundSchedulers(this@MainActivity, app)
                                    }
                                }
                            )

                            StudioDestination.ICONS -> {
                                if (iconStudioMode == IconStudioMode.AUTO_PACK) {
                                    val editingItem = autoMappings.firstOrNull { it.presetIconId == editingAutoPresetId }
                                    AutoMatchInspectorPane(
                                        selectedItem = editingItem,
                                        installedApps = installedLauncherApps,
                                        placedCount = editingItem?.let { placedIconCounts[it.presetIconId] ?: 0 } ?: 0,
                                        onReassignApp = { item, chosenApp ->
                                            val candidate = AutoIconMatcher.InstalledAppCandidate(
                                                label = chosenApp.label,
                                                packageName = chosenApp.packageName,
                                                activityName = chosenApp.activityName
                                            )
                                            val updatedCfg = AutoIconMatcher.buildConfigForApp(
                                                sky = item.skyIcon,
                                                app = candidate,
                                                presetId = item.presetIconId,
                                                existing = item.config
                                            )
                                            iconTemplates = if (iconTemplates.any { it.iconId == updatedCfg.iconId }) {
                                                iconTemplates.map { if (it.iconId == updatedCfg.iconId) updatedCfg else it }
                                            } else {
                                                iconTemplates + updatedCfg
                                            }
                                            if ((placedIconCounts[item.presetIconId] ?: 0) == 0 && item.presetIconId !in checkedAutoPresetIds) {
                                                checkedAutoPresetIdsList = checkedAutoPresetIdsList + item.presetIconId
                                            }
                                            scope.launch(Dispatchers.IO) {
                                                app.repository.saveIconConfig(updatedCfg)
                                                val updatedOnHome = IconWidgetProvider.renderAllForTemplate(
                                                    this@MainActivity,
                                                    updatedCfg.iconId
                                                )
                                                withContext(Dispatchers.Main) {
                                                    refreshPlacedIconCounts()
                                                    iconStatus = if (updatedOnHome > 0) {
                                                        "Đã đổi icon '${item.skyIcon.label}' sang mở '${chosenApp.label}' (cập nhật luôn ngoài màn hình)!"
                                                    } else {
                                                        "Đã gán icon '${item.skyIcon.label}' ➔ '${chosenApp.label}'."
                                                    }
                                                }
                                            }
                                        },
                                        onUpdatePresetConfig = { updatedCfg ->
                                            iconTemplates = if (iconTemplates.any { it.iconId == updatedCfg.iconId }) {
                                                iconTemplates.map { if (it.iconId == updatedCfg.iconId) updatedCfg else it }
                                            } else {
                                                iconTemplates + updatedCfg
                                            }
                                            scope.launch(Dispatchers.IO) { app.repository.saveIconConfig(updatedCfg) }
                                            if ((placedIconCounts[updatedCfg.iconId] ?: 0) > 0) {
                                                iconLiveSyncJob?.cancel()
                                                iconLiveSyncJob = scope.launch(Dispatchers.IO) {
                                                    delay(300L)
                                                    IconWidgetProvider.renderAllForTemplate(this@MainActivity, updatedCfg.iconId)
                                                }
                                            }
                                        },
                                        onResetToAutoMatch = { item ->
                                            val remaining = iconTemplates.filterNot { it.iconId == item.presetIconId }
                                            iconTemplates = remaining
                                            scope.launch(Dispatchers.IO) {
                                                app.repository.deleteIconTemplate(item.presetIconId)
                                                if ((placedIconCounts[item.presetIconId] ?: 0) > 0) {
                                                    val fresh = AutoIconMatcher.autoMatchSingle(item.skyIcon, item.presetIconId, autoCandidates)
                                                    if (fresh.config != null) {
                                                        app.repository.saveIconConfig(fresh.config)
                                                    }
                                                    IconWidgetProvider.renderAllForTemplate(this@MainActivity, item.presetIconId)
                                                }
                                                withContext(Dispatchers.Main) {
                                                    refreshPlacedIconCounts()
                                                    iconStatus = "Đã khôi phục ghép tự động cho '${item.skyIcon.label}'."
                                                }
                                            }
                                        },
                                        onPinAdditionalShortcut = { cfg ->
                                            scope.launch {
                                                withContext(Dispatchers.IO) { app.repository.saveIconConfig(cfg) }
                                                BatchPinCoordinator.start(listOf(cfg), iconPinLauncher)
                                            }
                                        }
                                    )
                                } else {
                                    IconStudioInspectorPane(
                                        selectedIcon = selectedIcon,
                                        allIcons = iconTemplates,
                                        onSelectIcon = { cfg ->
                                            iconStatus = null
                                            val next = iconSelection.selectApp(cfg, iconTemplates)
                                            updateIconSelectionState(next)
                                            val resolved = next.selectedIcon ?: cfg
                                            if (iconTemplates.none { it.iconId == resolved.iconId }) {
                                                iconTemplates = iconTemplates + resolved
                                                scope.launch(Dispatchers.IO) { app.repository.saveIconConfig(resolved) }
                                            }
                                        },
                                        onDeleteIcon = { cfg ->
                                            val remaining = iconTemplates.filterNot { it.iconId == cfg.iconId }
                                            iconTemplates = remaining
                                            updateIconSelectionState(iconSelection.afterDeleteTemplate(cfg.iconId, remaining))
                                            iconStatus = "Đã xóa mẫu icon '${cfg.displayLabel}'."
                                            scope.launch(Dispatchers.IO) {
                                                app.repository.deleteIconTemplate(cfg.iconId)
                                                IconWidgetProvider.renderAllForTemplate(this@MainActivity, cfg.iconId)
                                                withContext(Dispatchers.Main) { refreshPlacedIconCounts() }
                                            }
                                        },
                                        onUpdateIcon = { updated ->
                                            updateIconSelectionState(iconSelection.updateSelected(updated))
                                            iconTemplates = if (iconTemplates.any { it.iconId == updated.iconId }) {
                                                iconTemplates.map { if (it.iconId == updated.iconId) updated else it }
                                            } else {
                                                iconTemplates + updated
                                            }
                                            scope.launch(Dispatchers.IO) { app.repository.saveIconConfig(updated) }
                                            if ((placedIconCounts[updated.iconId] ?: 0) > 0) {
                                                iconLiveSyncJob?.cancel()
                                                iconLiveSyncJob = scope.launch(Dispatchers.IO) {
                                                    delay(300L)
                                                    IconWidgetProvider.renderAllForTemplate(this@MainActivity, updated.iconId)
                                                }
                                            }
                                        }
                                    )
                                }
                            }

                            StudioDestination.WALLPAPER -> WallpaperStudioInspectorPane(
                                selectedMood = wallMood,
                                onSelectMood = { wallMoodId = it.id },
                                pickedUri = wallUri,
                                onSelectPresetWallpaper = { uri, targetFrame, defaultOffY ->
                                    wallUriString = uri.toString()
                                    wallFrameModeName = targetFrame.name
                                    wallFitModeName = WallpaperCropEngine.WallpaperFitMode.FIT_FULL.name
                                    wallZoom = 1f
                                    wallOffsetX = 0f
                                    wallOffsetY = defaultOffY
                                    wallStatus = null
                                },
                                onPickCustomUri = { uri ->
                                    wallUriString = uri?.toString()
                                    wallFitModeName = WallpaperCropEngine.WallpaperFitMode.FIT_FULL.name
                                    wallZoom = 1f
                                    wallOffsetX = 0f
                                    wallOffsetY = 0f
                                    wallStatus = null
                                },
                                fitMode = wallFitMode,
                                onFitModeChange = { mode ->
                                    wallFitModeName = mode.name
                                    wallOffsetX = 0f
                                    wallOffsetY = 0f
                                },
                                zoom = wallZoom,
                                onZoomChange = { wallZoom = it },
                                onResetFraming = { z, ox, oy ->
                                    wallZoom = z
                                    wallOffsetX = ox
                                    wallOffsetY = oy
                                }
                            )

                            StudioDestination.BACKUP -> BackupPackInspectorPane()

                            StudioDestination.HYPEROS -> HyperOsChecklistInspectorPane()
                        }
                    }
                )
            }
        }
    }
}
