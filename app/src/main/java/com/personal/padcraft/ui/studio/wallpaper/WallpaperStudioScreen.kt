package com.personal.padcraft.ui.studio.wallpaper

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.personal.padcraft.R
import com.personal.padcraft.domain.renderer.ProceduralWallpaperGenerator
import com.personal.padcraft.domain.renderer.ThemeMoodPreset
import com.personal.padcraft.domain.renderer.ThemePresets
import com.personal.padcraft.domain.renderer.WallpaperCropEngine
import com.personal.padcraft.domain.renderer.WallpaperCropEngine.WallpaperFitMode
import com.personal.padcraft.domain.renderer.WallpaperCropEngine.WallpaperFrameMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun WallpaperStudioCenterPane(
    selectedMood: ThemeMoodPreset,
    pickedUri: Uri?,
    frameMode: WallpaperFrameMode,
    onFrameModeChange: (WallpaperFrameMode) -> Unit,
    fitMode: WallpaperFitMode,
    zoom: Float,
    offsetX: Float,
    offsetY: Float,
    onDragOffset: (Float, Float) -> Unit,
    statusMessage: String?,
    onApply: (WallpaperCropEngine.Target) -> Unit
) {
    val context = LocalContext.current
    val screenDims = remember(context) { WallpaperCropEngine.realScreenDims(context) }
    val shortRatio = screenDims.shortRatio
    var previewBmp by remember { mutableStateOf<Bitmap?>(null) }

    // Decode the picked photo ONCE at preview resolution; drag/zoom only re-crops this small copy.
    var sourceBmp by remember { mutableStateOf<Bitmap?>(null) }
    var sourceError by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(pickedUri) {
        sourceBmp = null
        sourceError = null
        if (pickedUri != null) {
            sourceBmp = withContext(Dispatchers.IO) {
                runCatching {
                    WallpaperCropEngine.decodeSoftwareBitmap(context, pickedUri, PREVIEW_SIDE_PX)
                }.onFailure { sourceError = "Không đọc được ảnh: ${it.message}" }.getOrNull()
            }
        }
    }

    LaunchedEffect(selectedMood, pickedUri, sourceBmp, frameMode, fitMode, zoom, offsetX, offsetY) {
        val src = sourceBmp
        previewBmp = withContext(Dispatchers.Default) {
            val square = when {
                pickedUri == null -> ProceduralWallpaperGenerator.generateSquareWallpaper(PREVIEW_SIDE_PX, selectedMood)
                src != null -> WallpaperCropEngine.cropSquare(
                    src = src,
                    sidePx = PREVIEW_SIDE_PX,
                    zoom = zoom,
                    offsetXFraction = offsetX,
                    offsetYFraction = offsetY,
                    frameMode = frameMode,
                    fitMode = fitMode,
                    shortRatio = shortRatio
                )
                else -> null
            }
            square?.let { WallpaperCropEngine.extractPreviewSlice(it, frameMode, shortRatio) }
        }
    }

    // pointerInput(pickedUri) is not restarted on every drag, so read the latest state via rememberUpdatedState.
    val currentOffsetX by rememberUpdatedState(offsetX)
    val currentOffsetY by rememberUpdatedState(offsetY)
    val currentOnDrag by rememberUpdatedState(onDragOffset)
    val currentZoom by rememberUpdatedState(zoom)
    val currentSource by rememberUpdatedState(sourceBmp)
    val currentFrameMode by rememberUpdatedState(frameMode)
    val currentFitMode by rememberUpdatedState(fitMode)

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Wallpaper Studio", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                val resLabel = when (frameMode) {
                    WallpaperFrameMode.LANDSCAPE -> "Màn Ngang chuẩn máy (${screenDims.longSidePx}×${screenDims.shortSidePx}px)"
                    WallpaperFrameMode.PORTRAIT -> "Màn Dọc chuẩn máy (${screenDims.shortSidePx}×${screenDims.longSidePx}px)"
                    WallpaperFrameMode.DUAL_SQUARE -> "Xoay 2 chiều (${screenDims.longSidePx}×${screenDims.longSidePx}px)"
                }
                Text(
                    text = resLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(
                    selected = frameMode == WallpaperFrameMode.LANDSCAPE,
                    onClick = { onFrameModeChange(WallpaperFrameMode.LANDSCAPE) },
                    label = { Text("Ngang") }
                )
                FilterChip(
                    selected = frameMode == WallpaperFrameMode.PORTRAIT,
                    onClick = { onFrameModeChange(WallpaperFrameMode.PORTRAIT) },
                    label = { Text("Dọc") }
                )
                FilterChip(
                    selected = frameMode == WallpaperFrameMode.DUAL_SQUARE,
                    onClick = { onFrameModeChange(WallpaperFrameMode.DUAL_SQUARE) },
                    label = { Text("2 chiều") }
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            val targetAspect = when (frameMode) {
                WallpaperFrameMode.LANDSCAPE -> 1f / shortRatio
                WallpaperFrameMode.PORTRAIT -> shortRatio
                WallpaperFrameMode.DUAL_SQUARE -> 1f
            }
            val containerAspect = if (maxHeight > 0.dp) maxWidth / maxHeight else 1f
            val boxSizingModifier = if (containerAspect > targetAspect) {
                Modifier
                    .fillMaxHeight(0.94f)
                    .aspectRatio(targetAspect, matchHeightConstraintsFirst = true)
            } else {
                Modifier
                    .fillMaxWidth(0.96f)
                    .aspectRatio(targetAspect)
            }

            Box(
                modifier = boxSizingModifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xFF1E2749))
                    .border(
                        width = 1.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant,
                        shape = RoundedCornerShape(20.dp)
                    )
                    .pointerInput(pickedUri) {
                        if (pickedUri != null) {
                            detectDragGestures { change, dragAmount ->
                                change.consume()
                                val src = currentSource ?: return@detectDragGestures
                                val mode = currentFrameMode
                                val masterSide = if (mode == WallpaperFrameMode.PORTRAIT) {
                                    size.height.coerceAtLeast(1).toFloat()
                                } else {
                                    size.width.coerceAtLeast(1).toFloat()
                                }
                                val p = WallpaperCropEngine.computePlacement(
                                    srcW = src.width,
                                    srcH = src.height,
                                    sidePx = masterSide,
                                    frameMode = mode,
                                    fitMode = currentFitMode,
                                    shortRatio = shortRatio,
                                    zoom = currentZoom,
                                    offsetXFraction = currentOffsetX,
                                    offsetYFraction = currentOffsetY
                                )
                                currentOnDrag(
                                    if (p.maxShiftX > 0.5f) (currentOffsetX + dragAmount.x / p.maxShiftX).coerceIn(-1f, 1f) else 0f,
                                    if (p.maxShiftY > 0.5f) (currentOffsetY + dragAmount.y / p.maxShiftY).coerceIn(-1f, 1f) else 0f
                                )
                            }
                        }
                    }
            ) {
                if (previewBmp != null) {
                    Image(
                        bitmap = previewBmp!!.asImageBitmap(),
                        contentDescription = "Wallpaper Preview",
                        contentScale = ContentScale.FillBounds,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                if (frameMode == WallpaperFrameMode.DUAL_SQUARE) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val s = size.minDimension
                        val landH = s * shortRatio
                        drawRect(
                            color = Color.White.copy(alpha = 0.85f),
                            topLeft = Offset(0f, (s - landH) / 2f),
                            size = Size(s, landH),
                            style = Stroke(width = 3f)
                        )
                        val portW = s * shortRatio
                        drawRect(
                            color = Color(0xFFFFD66B).copy(alpha = 0.9f),
                            topLeft = Offset((s - portW) / 2f, 0f),
                            size = Size(portW, s),
                            style = Stroke(width = 3f)
                        )
                    }
                }
            }
        }

        val shownStatus = sourceError ?: statusMessage
        if (!shownStatus.isNullOrBlank()) {
            Text(
                text = shownStatus,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 6.dp)
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = { onApply(WallpaperCropEngine.Target.HOME) },
                modifier = Modifier.weight(1f)
            ) { Text("Màn hình chính") }
            OutlinedButton(
                onClick = { onApply(WallpaperCropEngine.Target.LOCK) },
                modifier = Modifier.weight(1f)
            ) { Text("Màn hình khóa") }
            OutlinedButton(
                onClick = { onApply(WallpaperCropEngine.Target.BOTH) },
                modifier = Modifier.weight(1f)
            ) { Text("Cả hai") }
        }
    }
}

@Composable
fun WallpaperStudioInspectorPane(
    selectedMood: ThemeMoodPreset,
    onSelectMood: (ThemeMoodPreset) -> Unit,
    pickedUri: Uri?,
    onSelectPresetWallpaper: (Uri, WallpaperFrameMode, Float) -> Unit,
    onPickCustomUri: (Uri?) -> Unit,
    fitMode: WallpaperFitMode,
    onFitModeChange: (WallpaperFitMode) -> Unit,
    zoom: Float,
    onZoomChange: (Float) -> Unit,
    onResetFraming: (Float, Float, Float) -> Unit
) {
    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onPickCustomUri(uri)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Hình nền theo chủ đề", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        val context = LocalContext.current
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SKY_MEADOW_WALLPAPERS.forEach { preset ->
                val uri = remember(preset.resId) {
                    Uri.parse("android.resource://${context.packageName}/${preset.resId}")
                }
                val selected = pickedUri == uri
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .border(
                            width = if (selected) 3.dp else 1.dp,
                            color = if (selected) MaterialTheme.colorScheme.primary else Color(0x33000000),
                            shape = RoundedCornerShape(14.dp)
                        )
                        .clickable {
                            onSelectPresetWallpaper(uri, preset.defaultFrameMode, preset.defaultOffsetY)
                        }
                        .padding(6.dp)
                ) {
                    Image(
                        painter = painterResource(preset.resId),
                        contentDescription = preset.label,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .height(84.dp)
                            .aspectRatio(
                                if (preset.defaultFrameMode == WallpaperFrameMode.LANDSCAPE) 16f / 10f
                                else 10f / 16f
                            )
                            .clip(RoundedCornerShape(10.dp))
                    )
                    Text(preset.label, style = MaterialTheme.typography.labelSmall)
                }
            }
        }

        Text("Nguồn hình nền khác", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
                picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }) {
                Text("Chọn ảnh cá nhân")
            }
            if (pickedUri != null) {
                OutlinedButton(onClick = { onPickCustomUri(null) }) {
                    Text("Dùng nền bầu trời")
                }
            }
        }

        if (pickedUri == null) {
            Text("Sinh nền Bầu trời Pastel (0 KB APK)", style = MaterialTheme.typography.titleSmall)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ThemePresets.moods.forEach { mood ->
                    FilterChip(
                        selected = mood.id == selectedMood.id,
                        onClick = { onSelectMood(mood) },
                        label = { Text(mood.title) }
                    )
                }
            }
        } else {
            Text("Kiểu căn khung ảnh", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = fitMode == WallpaperFitMode.FIT_FULL,
                    onClick = { onFitModeChange(WallpaperFitMode.FIT_FULL) },
                    label = { Text("Trọn vẹn 100% ảnh") }
                )
                FilterChip(
                    selected = fitMode == WallpaperFitMode.COVER,
                    onClick = { onFitModeChange(WallpaperFitMode.COVER) },
                    label = { Text("Lấp kín khung") }
                )
            }

            Text(
                text = "Thu / Phóng: ${(zoom * 100).toInt()}%",
                style = MaterialTheme.typography.titleSmall
            )
            Slider(
                value = zoom,
                onValueChange = onZoomChange,
                valueRange = WallpaperCropEngine.MIN_ZOOM..WallpaperCropEngine.MAX_ZOOM
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { onResetFraming(1.0f, 0f, presetOffsetYFor(pickedUri)) },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Vừa khít 100%")
                }
                OutlinedButton(
                    onClick = { onResetFraming(0.93f, 0f, presetOffsetYFor(pickedUri)) },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Trừ hao HyperOS (93%)")
                }
            }

            Text(
                text = "Mẹo: Chế độ 'Trọn vẹn 100% ảnh' giữ nguyên toàn bộ mặt trời, thú bông và thảm hoa, tự động nối mượt màu bầu trời/cỏ ở mép màn hình. Nếu HyperOS Launcher phóng nhẹ khi mở app, bấm 'Trừ hao HyperOS (93%)'.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private const val PREVIEW_SIDE_PX = 1024

private data class SkyMeadowPreset(
    val resId: Int,
    val label: String,
    val defaultFrameMode: WallpaperFrameMode,
    val defaultOffsetY: Float
)

/**
 * Designed wallpapers bundled in res/drawable-nodpi: Sky Meadow landscape + portrait, then the
 * landscape art of the other 3 built-in themes (assets/themes/<id>/wallpaper_landscape.jpg).
 */
private val SKY_MEADOW_WALLPAPERS = listOf(
    SkyMeadowPreset(
        resId = R.drawable.wallpaper_sky_meadow_land,
        label = "Ngang Full",
        defaultFrameMode = WallpaperFrameMode.LANDSCAPE,
        defaultOffsetY = 1f // Anchor meadow to bottom of Landscape screen & extend pure sky at top
    ),
    SkyMeadowPreset(
        resId = R.drawable.wallpaper_sky_meadow_port,
        label = "Dọc Full",
        defaultFrameMode = WallpaperFrameMode.PORTRAIT,
        defaultOffsetY = 0f
    ),
    // Ground/picnic scene sits at the bottom of these arts too: anchor it like Sky Meadow.
    SkyMeadowPreset(
        resId = R.drawable.wallpaper_strawberry_picnic_land,
        label = "Dâu Tây",
        defaultFrameMode = WallpaperFrameMode.LANDSCAPE,
        defaultOffsetY = 1f
    ),
    SkyMeadowPreset(
        resId = R.drawable.wallpaper_starry_dream_land,
        label = "Đêm Sao",
        defaultFrameMode = WallpaperFrameMode.LANDSCAPE,
        defaultOffsetY = 1f
    ),
    SkyMeadowPreset(
        resId = R.drawable.wallpaper_sakura_breeze_land,
        label = "Anh Đào",
        defaultFrameMode = WallpaperFrameMode.LANDSCAPE,
        defaultOffsetY = 1f
    )
)

/** "Reset framing" keeps a bundled preset's own vertical anchor; picked photos stay centered. */
private fun presetOffsetYFor(uri: Uri?): Float {
    val s = uri?.toString() ?: return 0f
    return SKY_MEADOW_WALLPAPERS.firstOrNull { s.endsWith("/${it.resId}") }?.defaultOffsetY ?: 0f
}
