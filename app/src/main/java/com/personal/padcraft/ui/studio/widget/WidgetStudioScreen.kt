package com.personal.padcraft.ui.studio.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.personal.padcraft.PadCraftApp
import com.personal.padcraft.R
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import com.personal.padcraft.data.model.AnalogClockSpec
import com.personal.padcraft.data.model.CalendarBatteryMode
import com.personal.padcraft.data.model.CalendarBatterySpec
import com.personal.padcraft.data.model.DecorPattern
import com.personal.padcraft.data.model.DigitalClockSpec
import com.personal.padcraft.data.model.PhotoQuoteSpec
import com.personal.padcraft.data.model.PlacedKind
import com.personal.padcraft.data.model.WeatherSpec
import com.personal.padcraft.data.model.WidgetConfig
import com.personal.padcraft.data.network.GeoCityResult
import com.personal.padcraft.data.network.OpenMeteoClient
import com.personal.padcraft.domain.renderer.BotanicalDecorationDrawer
import com.personal.padcraft.domain.renderer.ThemeMoodPreset
import com.personal.padcraft.domain.renderer.ThemePresets
import com.personal.padcraft.domain.renderer.WidgetBitmapRenderer
import com.personal.padcraft.system.widget.PadCraftWidgetProvider
import com.personal.padcraft.system.widget.PendingPinRequest
import com.personal.padcraft.system.widget.PendingPinStore
import com.personal.padcraft.system.widget.PinSuccessReceiver
import com.personal.padcraft.system.lifecycle.WeatherSyncJob
import com.personal.padcraft.data.model.WidgetSpec
import com.personal.padcraft.domain.renderer.BuiltinAssets
import com.personal.padcraft.domain.renderer.BuiltinClockFonts
import com.personal.padcraft.ui.components.BuiltinThumb
import com.personal.padcraft.ui.components.ColorHexEditor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

@Composable
fun WidgetStudioCenterPane(
    selected: WidgetConfig?,
    isLandscapePreview: Boolean,
    onToggleOrientation: (Boolean) -> Unit,
    previewBitmap: Bitmap?,
    statusMessage: String?,
    onPinClick: () -> Unit,
    onUpdateAllClick: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = selected?.name ?: "Widget Studio",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Live Preview trên nền bầu trời Home Screen",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = isLandscapePreview,
                    onClick = { onToggleOrientation(true) },
                    label = { Text("Ngang") }
                )
                FilterChip(
                    selected = !isLandscapePreview,
                    onClick = { onToggleOrientation(false) },
                    label = { Text("Dọc") }
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(Color(0xFFBCE3FA)),
            contentAlignment = Alignment.Center
        ) {
            // Live Canvas backdrop = the designed Sky Meadow home-screen wallpaper (16:10 / 10:16).
            Image(
                painter = painterResource(
                    if (isLandscapePreview) R.drawable.wallpaper_sky_meadow_land else R.drawable.wallpaper_sky_meadow_port
                ),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize()
            )
            if (previewBitmap != null) {
                val aspect = if (isLandscapePreview) 2f else 1.55f
                Image(
                    bitmap = previewBitmap.asImageBitmap(),
                    contentDescription = "Widget Live Preview",
                    modifier = Modifier
                        .padding(24.dp)
                        .fillMaxWidth(if (isLandscapePreview) 0.85f else 0.65f)
                        .aspectRatio(aspect)
                        .clip(RoundedCornerShape((selected?.cornerRadiusDp ?: 26f).dp))
                )
            } else {
                Text("Đang tạo bản xem trước...", color = Color.White)
            }
        }

        if (!statusMessage.isNullOrBlank()) {
            Text(
                text = statusMessage,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 8.dp)
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = onPinClick,
                modifier = Modifier.weight(1f),
                enabled = selected != null
            ) {
                Text("Ghim ra màn hình")
            }
            OutlinedButton(
                onClick = onUpdateAllClick,
                modifier = Modifier.weight(1f),
                enabled = selected != null
            ) {
                Text("Cập nhật mọi Widget đang dùng mẫu")
            }
        }
    }
}

@Composable
fun WidgetStudioInspectorPane(
    templates: List<WidgetConfig>,
    selected: WidgetConfig?,
    onSelectTemplate: (WidgetConfig) -> Unit,
    onUpdateSelected: (WidgetConfig) -> Unit,
    onCreateNew: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
    onWeatherCacheUpdated: () -> Unit = {}
) {
    val context = LocalContext.current
    val app = context.applicationContext as PadCraftApp
    val scope = rememberCoroutineScope()

    val stickerPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null && selected != null) {
            scope.launch(Dispatchers.IO) {
                val ref = app.assetStore.importSticker(context.contentResolver, uri)
                withContext(Dispatchers.Main) {
                    onUpdateSelected(selected.copy(stickerRef = ref, updatedAt = System.currentTimeMillis()))
                }
            }
        }
    }

    val fontPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null && selected != null) {
            scope.launch(Dispatchers.IO) {
                val fontPath = app.assetStore.importFont(context.contentResolver, uri)
                val nextSpec = when (val s = selected.spec) {
                    is PhotoQuoteSpec -> s.copy(customFontPath = fontPath)
                    is WeatherSpec -> s.copy(customFontPath = fontPath)
                    is CalendarBatterySpec -> s.copy(customFontPath = fontPath)
                    else -> s
                }
                withContext(Dispatchers.Main) {
                    onUpdateSelected(selected.copy(spec = nextSpec, updatedAt = System.currentTimeMillis()))
                }
            }
        }
    }

    val bgPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null && selected != null) {
            scope.launch(Dispatchers.IO) {
                val ref = app.assetStore.importWidgetBackground(context.contentResolver, uri)
                withContext(Dispatchers.Main) {
                    onUpdateSelected(selected.copy(bgImagePath = ref, updatedAt = System.currentTimeMillis()))
                }
            }
        }
    }

    var weatherStatus by remember(selected?.configId) { mutableStateOf<String?>(null) }

    var cityQuery by remember(selected?.configId) {
        mutableStateOf((selected?.spec as? WeatherSpec)?.cityName ?: "")
    }
    var cityResults by remember { mutableStateOf<List<GeoCityResult>>(emptyList()) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Thư viện mẫu", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            templates.forEach { tpl ->
                FilterChip(
                    selected = tpl.configId == selected?.configId,
                    onClick = { onSelectTemplate(tpl) },
                    label = { Text(tpl.name) }
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onCreateNew) { Text("+ Mới") }
            OutlinedButton(onClick = onDuplicate, enabled = selected != null) { Text("Nhân bản") }
            OutlinedButton(onClick = onDelete, enabled = selected != null && templates.size > 1) {
                Text("Xóa mẫu")
            }
        }

        if (selected == null) return@Column

        OutlinedTextField(
            value = selected.name,
            onValueChange = { onUpdateSelected(selected.copy(name = it, updatedAt = System.currentTimeMillis())) },
            label = { Text("Tên mẫu") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Text("Loại widget", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            WIDGET_TYPES.forEach { (label, factory) ->
                val sample = factory()
                FilterChip(
                    selected = selected.spec::class == sample::class,
                    onClick = {
                        if (selected.spec::class != sample::class) {
                            onUpdateSelected(
                                selected.copy(
                                    spec = switchSpecType(selected.spec, sample),
                                    updatedAt = System.currentTimeMillis()
                                )
                            )
                        }
                    },
                    label = { Text(label) }
                )
            }
        }

        Text("Mood chủ đề", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ThemePresets.moods.forEach { mood ->
                FilterChip(
                    selected = selected.themeMoodId == mood.id,
                    onClick = { onUpdateSelected(applyMood(selected, mood)) },
                    label = { Text(mood.title) }
                )
            }
        }

        // Manual color editing: any change turns the template into a "custom" mood (see docs §4).
        Text(
            text = if (selected.themeMoodId == "custom") "Màu tùy chỉnh (custom)" else "Màu (chỉnh tay sẽ chuyển sang custom)",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold
        )
        ColorHexEditor(
            resetKey = selected.configId,
            label = "Nền (đầu)",
            hex = selected.bgColorHex,
            onChange = { onUpdateSelected(selected.asCustom().copy(bgColorHex = it)) }
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = selected.bgGradientEndHex == null,
                onClick = {
                    onUpdateSelected(
                        selected.asCustom().copy(
                            bgGradientEndHex = if (selected.bgGradientEndHex == null) "#FFFFFDF7" else null
                        )
                    )
                },
                label = { Text("Một màu (không gradient)") }
            )
        }
        selected.bgGradientEndHex?.let { endHex ->
            ColorHexEditor(
            resetKey = selected.configId,
                label = "Nền (cuối)",
                hex = endHex,
                onChange = { onUpdateSelected(selected.asCustom().copy(bgGradientEndHex = it)) }
            )
        }
        ColorHexEditor(
            resetKey = selected.configId,
            label = "Viền sticker",
            hex = selected.borderColorHex,
            onChange = { onUpdateSelected(selected.asCustom().copy(borderColorHex = it)) }
        )
        SpecColorEditors(selected, onUpdateSelected)

        Text("Ảnh nền", style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {
                bgPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }) {
                Text(if (selected.bgImagePath == null) "Chọn ảnh nền" else "Đổi ảnh nền")
            }
            if (selected.bgImagePath != null) {
                OutlinedButton(onClick = {
                    onUpdateSelected(selected.copy(bgImagePath = null, updatedAt = System.currentTimeMillis()))
                }) {
                    Text("Bỏ ảnh nền")
                }
            }
        }

        Text("Bo góc: ${selected.cornerRadiusDp.toInt()} dp", style = MaterialTheme.typography.titleSmall)
        Slider(
            value = selected.cornerRadiusDp,
            onValueChange = {
                onUpdateSelected(selected.copy(cornerRadiusDp = it, updatedAt = System.currentTimeMillis()))
            },
            valueRange = 8f..36f
        )

        Text("Họa tiết nền (Canvas)", style = MaterialTheme.typography.titleSmall)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DecorPattern.entries.forEach { pattern ->
                FilterChip(
                    selected = selected.decorPattern == pattern,
                    onClick = {
                        onUpdateSelected(selected.copy(decorPattern = pattern, updatedAt = System.currentTimeMillis()))
                    },
                    label = { Text(pattern.name.lowercase().replace('_', ' ')) }
                )
            }
        }

        Text("Sticker Chibi", style = MaterialTheme.typography.titleSmall)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = selected.stickerRef == null,
                onClick = { onUpdateSelected(selected.copy(stickerRef = null, updatedAt = System.currentTimeMillis())) },
                label = { Text("Không") }
            )
            BuiltinAssets.STICKERS.forEach { name ->
                val ref = "builtin:$name"
                BuiltinThumb(
                    name = name,
                    label = STICKER_LABELS[name] ?: name.removePrefix("chibi_"),
                    selected = selected.stickerRef == ref,
                    onClick = { onUpdateSelected(selected.copy(stickerRef = ref, updatedAt = System.currentTimeMillis())) },
                    size = 52.dp
                )
            }
            OutlinedButton(
                onClick = {
                    stickerPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }
            ) {
                Text("Import PNG")
            }
        }

        // Spec-specific controls
        when (val spec = selected.spec) {
            is DigitalClockSpec -> {
                Text("Đồng hồ số (0% pin)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Định dạng 24 giờ")
                    Switch(
                        checked = spec.use24Hour,
                        onCheckedChange = {
                            onUpdateSelected(selected.copy(spec = spec.copy(use24Hour = it)))
                        }
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Hiển thị ngày")
                    Switch(
                        checked = spec.showDate,
                        onCheckedChange = {
                            onUpdateSelected(selected.copy(spec = spec.copy(showDate = it)))
                        }
                    )
                }
                Text("Cỡ chữ: ${String.format("%.2f", spec.fontScale)}x")
                Slider(
                    value = spec.fontScale,
                    onValueChange = {
                        onUpdateSelected(selected.copy(spec = spec.copy(fontScale = it)))
                    },
                    valueRange = 0.7f..1.4f
                )
                Text("Font đồng hồ (font hệ thống, đủ dấu tiếng Việt)", style = MaterialTheme.typography.titleSmall)
                val currentFont = BuiltinClockFonts.resolve(spec.builtInFontResName)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BuiltinClockFonts.all.forEach { font ->
                        FilterChip(
                            selected = currentFont.key == font.key,
                            onClick = {
                                onUpdateSelected(selected.copy(spec = spec.copy(builtInFontResName = font.key)))
                            },
                            label = { Text(font.label) }
                        )
                    }
                }
            }

            is AnalogClockSpec -> {
                Text("Đồng hồ kim (0% pin)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("flower", "leaf").forEach { style ->
                        FilterChip(
                            selected = spec.dialStyle == style,
                            onClick = { onUpdateSelected(selected.copy(spec = spec.copy(dialStyle = style))) },
                            label = { Text(style) }
                        )
                    }
                }
            }

            is PhotoQuoteSpec -> {
                OutlinedTextField(
                    value = spec.quoteText,
                    onValueChange = { onUpdateSelected(selected.copy(spec = spec.copy(quoteText = it))) },
                    label = { Text("Nội dung Quote") },
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Cỡ chữ: ${spec.textSizeSp.toInt()} sp")
                Slider(
                    value = spec.textSizeSp,
                    onValueChange = { onUpdateSelected(selected.copy(spec = spec.copy(textSizeSp = it))) },
                    valueRange = 10f..32f
                )
                OutlinedButton(onClick = { fontPicker.launch(arrayOf("font/ttf", "font/otf", "application/octet-stream")) }) {
                    Text(if (spec.customFontPath == null) "Nạp font .ttf / .otf" else "Đổi font (${spec.customFontPath})")
                }
            }

            is WeatherSpec -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = cityQuery,
                        onValueChange = { cityQuery = it },
                        label = { Text("Thành phố (Open-Meteo)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(onClick = {
                        scope.launch(Dispatchers.IO) {
                            val list = OpenMeteoClient.searchCities(cityQuery)
                            withContext(Dispatchers.Main) { cityResults = list }
                        }
                    }) {
                        Text("Tìm")
                    }
                }
                cityResults.forEach { city ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                val updated = selected.copy(
                                    spec = spec.copy(
                                        cityName = city.name,
                                        lat = city.latitude,
                                        lon = city.longitude
                                    ),
                                    updatedAt = System.currentTimeMillis()
                                )
                                cityQuery = city.name
                                cityResults = emptyList()
                                // Apply the city right away: the user may pin, recolor or switch
                                // templates while the (up to 8 s) network call is running.
                                onUpdateSelected(updated)
                                weatherStatus = "Đang lấy thời tiết ${city.name}..."
                                scope.launch {
                                    val entry = withContext(Dispatchers.IO) {
                                        WeatherSyncJob.refreshNow(app, city.latitude, city.longitude)
                                    }
                                    weatherStatus = if (entry != null) null
                                    else "Không lấy được thời tiết (offline?) — widget sẽ tự cập nhật khi có mạng."
                                    // Only ask the preview to re-read the cache; never re-apply a stale config.
                                    if (entry != null) onWeatherCacheUpdated()
                                }
                            }
                            .padding(8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("${city.name} (${city.admin1 ?: city.country.orEmpty()})")
                        Text("Chọn", color = MaterialTheme.colorScheme.primary)
                    }
                }
                weatherStatus?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                }
                OutlinedButton(onClick = { fontPicker.launch(arrayOf("font/ttf", "font/otf", "application/octet-stream")) }) {
                    Text(if (spec.customFontPath == null) "Nạp font .ttf / .otf" else "Đổi font (${spec.customFontPath})")
                }
            }

            is CalendarBatterySpec -> {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CalendarBatteryMode.entries.forEach { mode ->
                        FilterChip(
                            selected = spec.mode == mode,
                            onClick = { onUpdateSelected(selected.copy(spec = spec.copy(mode = mode))) },
                            label = { Text(mode.name) }
                        )
                    }
                }
                OutlinedButton(onClick = { fontPicker.launch(arrayOf("font/ttf", "font/otf", "application/octet-stream")) }) {
                    Text(if (spec.customFontPath == null) "Nạp font .ttf / .otf" else "Đổi font (${spec.customFontPath})")
                }
            }
        }
    }
}

private val STICKER_LABELS = mapOf(
    "chibi_bear_star" to "Gấu ôm sao",
    "chibi_cat_cloud" to "Mèo trên mây",
    "chibi_bunny_daisy" to "Thỏ cầm hoa",
    "chibi_cloud_hug" to "Mây ôm",
    "chibi_duckling_meadow" to "Vịt con",
    "chibi_planet" to "Hành tinh"
)

private val WIDGET_TYPES: List<Pair<String, () -> WidgetSpec>> = listOf(
    "Đồng hồ số" to { DigitalClockSpec() },
    "Đồng hồ kim" to { AnalogClockSpec() },
    "Quote" to { PhotoQuoteSpec() },
    "Thời tiết" to { WeatherSpec() },
    "Lịch & Pin" to { CalendarBatterySpec() }
)

/** Switches the widget type while keeping the template's text/accent colors. */
internal fun switchSpecType(old: WidgetSpec, target: WidgetSpec): WidgetSpec {
    val text = specTextColor(old)
    val accent = specAccentColor(old)
    return when (target) {
        is DigitalClockSpec -> target.copy(textColorHex = text ?: target.textColorHex)
        is AnalogClockSpec -> target.copy(
            handColorHex = text ?: target.handColorHex,
            accentColorHex = accent ?: target.accentColorHex
        )
        is PhotoQuoteSpec -> target.copy(textColorHex = text ?: target.textColorHex)
        is WeatherSpec -> target.copy(textColorHex = text ?: target.textColorHex)
        is CalendarBatterySpec -> target.copy(
            textColorHex = text ?: target.textColorHex,
            accentColorHex = accent ?: target.accentColorHex
        )
    }
}

private fun specTextColor(spec: WidgetSpec): String? = when (spec) {
    is DigitalClockSpec -> spec.textColorHex
    is AnalogClockSpec -> spec.handColorHex
    is PhotoQuoteSpec -> spec.textColorHex
    is WeatherSpec -> spec.textColorHex
    is CalendarBatterySpec -> spec.textColorHex
}

private fun specAccentColor(spec: WidgetSpec): String? = when (spec) {
    is AnalogClockSpec -> spec.accentColorHex
    is CalendarBatterySpec -> spec.accentColorHex
    else -> null
}

private fun WidgetConfig.asCustom(): WidgetConfig =
    copy(themeMoodId = "custom", updatedAt = System.currentTimeMillis())

@Composable
private fun SpecColorEditors(selected: WidgetConfig, onUpdateSelected: (WidgetConfig) -> Unit) {
    fun push(spec: WidgetSpec) = onUpdateSelected(selected.asCustom().copy(spec = spec))
    when (val spec = selected.spec) {
        is DigitalClockSpec ->
            ColorHexEditor("Màu chữ", spec.textColorHex, { push(spec.copy(textColorHex = it)) }, resetKey = selected.configId)
        is AnalogClockSpec -> {
            ColorHexEditor("Mặt đồng hồ", spec.dialColorHex, { push(spec.copy(dialColorHex = it)) }, resetKey = selected.configId)
            ColorHexEditor("Kim & vạch", spec.handColorHex, { push(spec.copy(handColorHex = it)) }, resetKey = selected.configId)
            ColorHexEditor("Cánh hoa", spec.accentColorHex, { push(spec.copy(accentColorHex = it)) }, resetKey = selected.configId)
        }
        is PhotoQuoteSpec ->
            ColorHexEditor("Màu chữ", spec.textColorHex, { push(spec.copy(textColorHex = it)) }, resetKey = selected.configId)
        is WeatherSpec ->
            ColorHexEditor("Màu chữ", spec.textColorHex, { push(spec.copy(textColorHex = it)) }, resetKey = selected.configId)
        is CalendarBatterySpec -> {
            ColorHexEditor("Màu chữ", spec.textColorHex, { push(spec.copy(textColorHex = it)) }, resetKey = selected.configId)
            ColorHexEditor("Điểm nhấn", spec.accentColorHex, { push(spec.copy(accentColorHex = it)) }, resetKey = selected.configId)
        }
    }
}

private fun applyMood(config: WidgetConfig, mood: ThemeMoodPreset): WidgetConfig {
    val updatedSpec = when (val s = config.spec) {
        is DigitalClockSpec -> s.copy(textColorHex = mood.textHex)
        is AnalogClockSpec -> s.copy(handColorHex = mood.textHex, accentColorHex = mood.accentHex)
        is PhotoQuoteSpec -> s.copy(textColorHex = mood.textHex)
        is WeatherSpec -> s.copy(textColorHex = mood.textHex)
        is CalendarBatterySpec -> s.copy(textColorHex = mood.textHex, accentColorHex = mood.accentHex)
    }
    return config.copy(
        themeMoodId = mood.id,
        bgColorHex = mood.bgStartHex,
        bgGradientEndHex = mood.bgEndHex,
        borderColorHex = mood.borderHex,
        spec = updatedSpec,
        updatedAt = System.currentTimeMillis()
    )
}

/**
 * Requests a pin for [config]. Returns the registered [PendingPinRequest] (used by Studio's
 * `ON_RESUME` fallback when HyperOS swallows the success callback), or null if not launched.
 */
fun requestPinWidget(
    app: PadCraftApp,
    config: WidgetConfig,
    onResultMessage: (String) -> Unit
): PendingPinRequest? {
    val manager = AppWidgetManager.getInstance(app)
    if (!manager.isRequestPinAppWidgetSupported) {
        onResultMessage("Launcher không hỗ trợ ghim trực tiếp. Hãy thêm Widget PadCraft từ màn hình chính.")
        return null
    }
    val provider = ComponentName(app, PadCraftWidgetProvider::class.java)
    val beforeIds = manager.getAppWidgetIds(provider).toSet()
    val token = UUID.randomUUID().toString()
    val request = PendingPinRequest(
        token = token,
        kind = PlacedKind.WIDGET,
        targetId = config.configId,
        beforeIds = beforeIds
    )
    PendingPinStore.register(request)
    val callbackIntent = Intent(app, PinSuccessReceiver::class.java).apply {
        putExtra(PinSuccessReceiver.EXTRA_KIND, PlacedKind.WIDGET.name)
        putExtra(PinSuccessReceiver.EXTRA_TARGET_ID, config.configId)
        putExtra(PinSuccessReceiver.EXTRA_TOKEN, token)
    }
    val requestCode = (config.configId.hashCode() xor System.nanoTime().toInt())
    val successCallback = PendingIntent.getBroadcast(
        app,
        requestCode,
        callbackIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
    )
    val ok = manager.requestPinAppWidget(provider, null, successCallback)
    onResultMessage(
        if (ok) "Đã gửi yêu cầu ghim '${config.name}' ra màn hình chính."
        else "Không thể mở hộp thoại ghim của Launcher."
    )
    if (!ok) PendingPinStore.consume(token)
    return if (ok) request else null
}

/**
 * Studio `ON_RESUME` fallback for a single widget pin (docs §5.1): if neither PinSuccessReceiver
 * nor onUpdate resolved [request], diff `afterIds - beforeIds`; exactly one new unbound id is
 * bound to the template and rendered. Returns true when it bound a widget.
 */
suspend fun resolveWidgetPinFallback(app: PadCraftApp, request: PendingPinRequest): Boolean {
    if (PendingPinStore.peek(request.token) == null) return false
    val manager = AppWidgetManager.getInstance(app)
    val provider = ComponentName(app, PadCraftWidgetProvider::class.java)
    val placedIds = app.repository.getPlacedWidgets().map { it.appWidgetId }.toSet()
    val newIds = manager.getAppWidgetIds(provider).toSet() - request.beforeIds - placedIds
    if (newIds.size != 1) return false
    if (PendingPinStore.consume(request.token) == null) return false
    val newId = newIds.first()
    val dims = com.personal.padcraft.domain.renderer.WidgetSizeResolver.fromOptions(manager.getAppWidgetOptions(newId))
    app.repository.bindPlacedWidget(
        com.personal.padcraft.data.model.PlacedWidget(
            appWidgetId = newId,
            kind = PlacedKind.WIDGET,
            targetId = request.targetId,
            landWidthDp = dims.landWidthDp,
            landHeightDp = dims.landHeightDp,
            portWidthDp = dims.portWidthDp,
            portHeightDp = dims.portHeightDp,
            updatedAt = System.currentTimeMillis()
        )
    )
    PadCraftWidgetProvider.renderWidgetBlocking(app, newId)
    return true
}
