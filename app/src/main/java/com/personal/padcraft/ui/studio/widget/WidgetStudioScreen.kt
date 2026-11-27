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
import com.personal.padcraft.data.model.ControlBubbleSpec
import com.personal.padcraft.data.model.CountdownSpec
import com.personal.padcraft.data.model.HabitCheckSpec
import com.personal.padcraft.data.model.MusicMoodSpec
import com.personal.padcraft.data.model.PolaroidPhotoSpec
import com.personal.padcraft.data.model.WeekScheduleSpec
import com.personal.padcraft.domain.renderer.ExtraWidgetMath
import java.text.SimpleDateFormat
import java.util.Locale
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
import com.personal.padcraft.ui.components.ThemeBackdrops
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

@Composable
fun WidgetStudioCenterPane(
    selected: WidgetConfig?,
    backdropThemeId: String = ThemeBackdrops.DEFAULT_ID,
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
            // Live Canvas backdrop = the chosen theme's home-screen wallpaper (16:10 / 10:16).
            Image(
                painter = painterResource(ThemeBackdrops.byId(backdropThemeId).resFor(isLandscapePreview)),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize()
            )
            if (previewBitmap != null) {
                // Same ratio as the default 3 x 2 widget (WidgetSizeResolver DEFAULT_* dp).
                val aspect = if (isLandscapePreview) 1.5f else 1.25f
                Image(
                    bitmap = previewBitmap.asImageBitmap(),
                    contentDescription = "Widget Live Preview",
                    modifier = Modifier
                        .padding(24.dp)
                        .fillMaxWidth(if (isLandscapePreview) 0.6f else 0.5f)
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

    val polaroidPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        val spec = selected?.spec as? PolaroidPhotoSpec
        if (uri != null && selected != null && spec != null) {
            scope.launch(Dispatchers.IO) {
                val ref = app.assetStore.importWidgetBackground(context.contentResolver, uri)
                withContext(Dispatchers.Main) {
                    onUpdateSelected(selected.copy(spec = spec.copy(photoRef = ref), updatedAt = System.currentTimeMillis()))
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

        // Theme & background (guide §3): one tap sets the card colors of the theme and, through the
        // template's themeMoodId, the Live Canvas background.
        Text("Chủ đề & Background", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ThemeBackdrops.all.forEach { theme ->
                val isCurrent = selected.themeMoodId == theme.themeId
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .width(112.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .border(
                            width = if (isCurrent) 3.dp else 1.dp,
                            color = if (isCurrent) MaterialTheme.colorScheme.primary else Color(0x33000000),
                            shape = RoundedCornerShape(14.dp)
                        )
                        .clickable {
                            ThemePresets.moods.firstOrNull { it.id == theme.themeId }?.let { mood ->
                                onUpdateSelected(applyMood(selected, mood))
                            }
                        }
                        .padding(6.dp)
                ) {
                    Image(
                        painter = painterResource(theme.landscapeRes),
                        contentDescription = theme.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 10f)
                            .clip(RoundedCornerShape(10.dp))
                    )
                    Text(
                        text = theme.title,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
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
        val stickerHint = when (val s = selected.spec) {
            is ControlBubbleSpec -> "Widget Bong bóng dùng toàn bộ mặt thẻ cho nút chạm nên không hiển thị sticker."
            is PolaroidPhotoSpec -> "Khi chưa chọn ảnh riêng, sticker bên dưới sẽ hiển thị ngay trong khung ảnh Polaroid."
            is CalendarBatterySpec -> if (s.mode == CalendarBatteryMode.COMBINED) {
                "Chế độ COMBINED tự ẩn sticker để đủ chỗ cho Lịch + Pin (chuyển sang CALENDAR hoặc BATTERY để hiện sticker)."
            } else null
            is AnalogClockSpec -> "Đồng hồ kim chỉ hiện sticker góc khi widget ở khung Ngang rộng."
            else -> null
        }
        if (stickerHint != null) {
            Text(
                text = stickerHint,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = selected.stickerRef == null,
                onClick = { onUpdateSelected(selected.copy(stickerRef = null, updatedAt = System.currentTimeMillis())) },
                label = { Text("Không") }
            )
            OutlinedButton(
                onClick = {
                    stickerPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }
            ) {
                Text("Import PNG")
            }
        }
        // One row per built-in theme pack (docs §6.1).
        BuiltinAssets.STICKER_PACKS.forEach { (packId, names) ->
            Text(
                ThemePresets.moods.firstOrNull { it.id == packId }?.title ?: packId,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                names.forEach { name ->
                    val ref = "builtin:$name"
                    BuiltinThumb(
                        name = name,
                        label = STICKER_LABELS[name] ?: name.substringAfter('_'),
                        selected = selected.stickerRef == ref,
                        onClick = { onUpdateSelected(selected.copy(stickerRef = ref, updatedAt = System.currentTimeMillis())) },
                        size = 52.dp
                    )
                }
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
                Text("Cỡ chữ: ${String.format(Locale.US, "%.2f", spec.fontScale)}x")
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

            is CountdownSpec -> CountdownControls(selected, spec, onUpdateSelected)

            is HabitCheckSpec -> {
                OutlinedTextField(
                    value = spec.habitTitle,
                    onValueChange = { onUpdateSelected(selected.copy(spec = spec.copy(habitTitle = it))) },
                    label = { Text("Tên thói quen") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Biểu tượng", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ExtraWidgetMath.HABIT_ICONS.forEach { icon ->
                        FilterChip(
                            selected = spec.iconType == icon,
                            onClick = { onUpdateSelected(selected.copy(spec = spec.copy(iconType = icon))) },
                            label = { Text(HABIT_ICON_LABELS[icon] ?: icon) }
                        )
                    }
                }
                val target = ExtraWidgetMath.clampTarget(spec.targetCount)
                Text("Mục tiêu mỗi ngày: $target")
                Slider(
                    value = target.toFloat(),
                    onValueChange = {
                        val t = it.toInt().coerceIn(1, ExtraWidgetMath.MAX_HABIT_TARGET)
                        onUpdateSelected(selected.copy(spec = spec.copy(targetCount = t, completedCount = spec.completedCount.coerceAtMost(t))))
                    },
                    valueRange = 1f..ExtraWidgetMath.MAX_HABIT_TARGET.toFloat(),
                    steps = ExtraWidgetMath.MAX_HABIT_TARGET - 2
                )
                val lastChangedAt = if (spec.lastTickAt > 0L) spec.lastTickAt else selected.updatedAt
                val today = ExtraWidgetMath.effectiveHabitCount(
                    spec.completedCount, target, lastChangedAt, System.currentTimeMillis()
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Hôm nay: $today/$target", modifier = Modifier.weight(1f))
                    OutlinedButton(onClick = {
                        val now = System.currentTimeMillis()
                        onUpdateSelected(
                            selected.copy(
                                spec = spec.copy(completedCount = 0, lastTickAt = now),
                                updatedAt = now
                            )
                        )
                    }) { Text("Đặt lại") }
                    Button(onClick = {
                        val now = System.currentTimeMillis()
                        onUpdateSelected(
                            selected.copy(
                                spec = spec.copy(
                                    completedCount = ExtraWidgetMath.nextHabitCount(today, target),
                                    lastTickAt = now
                                ),
                                updatedAt = now
                            )
                        )
                    }) { Text("+1") }
                }
                Text(
                    "Trên màn hình chính: chạm góc ＋ để +1. Số đếm tự về 0 khi sang ngày mới.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            is WeekScheduleSpec -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Tô màu ngày hôm nay")
                    Switch(
                        checked = spec.highlightToday,
                        onCheckedChange = { onUpdateSelected(selected.copy(spec = spec.copy(highlightToday = it))) }
                    )
                }
            }

            is MusicMoodSpec -> {
                OutlinedTextField(
                    value = spec.trackTitle,
                    onValueChange = { onUpdateSelected(selected.copy(spec = spec.copy(trackTitle = it))) },
                    label = { Text("Tên bài hát") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = spec.artistSubtitle,
                    onValueChange = { onUpdateSelected(selected.copy(spec = spec.copy(artistSubtitle = it))) },
                    label = { Text("Nghệ sĩ / mô tả") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            is PolaroidPhotoSpec -> {
                OutlinedTextField(
                    value = spec.captionText,
                    onValueChange = { onUpdateSelected(selected.copy(spec = spec.copy(captionText = it))) },
                    label = { Text("Chú thích") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        polaroidPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }) {
                        Text(if (spec.photoRef == null) "Chọn ảnh" else "Đổi ảnh")
                    }
                    if (spec.photoRef != null) {
                        OutlinedButton(onClick = {
                            onUpdateSelected(selected.copy(spec = spec.copy(photoRef = null), updatedAt = System.currentTimeMillis()))
                        }) { Text("Dùng sticker") }
                    }
                }
                Text(
                    "Chưa chọn ảnh thì khung hiển thị Sticker Chibi đã chọn ở trên.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            is ControlBubbleSpec -> {
                Text(
                    "Bong bóng (tối đa ${ExtraWidgetMath.MAX_BUBBLES}, chạm để mở Cài đặt)",
                    style = MaterialTheme.typography.titleSmall
                )
                val current = ExtraWidgetMath.bubbles(spec.toggles)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ExtraWidgetMath.BUBBLE_KEYS.forEach { key ->
                        val on = key in current
                        FilterChip(
                            selected = on,
                            enabled = on || current.size < ExtraWidgetMath.MAX_BUBBLES,
                            onClick = {
                                val next = if (on) current - key else current + key
                                if (next.isNotEmpty()) {
                                    onUpdateSelected(selected.copy(spec = spec.copy(toggles = next), updatedAt = System.currentTimeMillis()))
                                }
                            },
                            label = { Text(BUBBLE_LABELS[key] ?: key) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CountdownControls(
    selected: WidgetConfig,
    spec: CountdownSpec,
    onUpdateSelected: (WidgetConfig) -> Unit
) {
    val fmt = remember { SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).apply { isLenient = false } }
    var dateText by remember(selected.configId, spec.targetEpochMillis) {
        mutableStateOf(if (spec.targetEpochMillis > 0L) fmt.format(java.util.Date(spec.targetEpochMillis)) else "")
    }
    var dateError by remember(selected.configId) { mutableStateOf(false) }
    OutlinedTextField(
        value = spec.title,
        onValueChange = { onUpdateSelected(selected.copy(spec = spec.copy(title = it))) },
        label = { Text("Sự kiện") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
    OutlinedTextField(
        value = dateText,
        onValueChange = { text ->
            dateText = text
            val parsed = if (text.length == 10) runCatching { fmt.parse(text) }.getOrNull() else null
            dateError = text.isNotEmpty() && parsed == null
            if (parsed != null) {
                onUpdateSelected(
                    selected.copy(spec = spec.copy(targetEpochMillis = parsed.time), updatedAt = System.currentTimeMillis())
                )
            }
        },
        label = { Text("Ngày (dd/MM/yyyy)") },
        isError = dateError,
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(7L to "+1 tuần", 30L to "+1 tháng", 100L to "+100 ngày").forEach { (days, label) ->
            OutlinedButton(onClick = {
                onUpdateSelected(
                    selected.copy(
                        spec = spec.copy(targetEpochMillis = ExtraWidgetMath.startOfDayIn(days)),
                        updatedAt = System.currentTimeMillis()
                    )
                )
            }) { Text(label) }
        }
    }
    if (spec.targetEpochMillis > 0L) {
        val days = ExtraWidgetMath.daysUntil(System.currentTimeMillis(), spec.targetEpochMillis)
        Text(
            ExtraWidgetMath.countdownHeadline(days),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary
        )
    }
}

private val HABIT_ICON_LABELS = mapOf(
    "water" to "💧 Nước",
    "star" to "⭐ Sao",
    "heart" to "💗 Tim",
    "leaf" to "🍃 Lá"
)

private val BUBBLE_LABELS = mapOf(
    "wifi" to "Wi-Fi",
    "bluetooth" to "Bluetooth",
    "sound" to "Âm lượng",
    "brightness" to "Độ sáng",
    "night" to "Chế độ đêm",
    "internet" to "Internet"
)

private val STICKER_LABELS = mapOf(
    "picnic_bear_strawberry" to "Gấu ôm dâu",
    "picnic_bunny_cake" to "Thỏ ăn bánh",
    "picnic_cloud_berry" to "Mây dâu tây",
    "picnic_milk_carton" to "Sữa dâu",
    "picnic_basket" to "Giỏ picnic",
    "picnic_sun" to "Mặt trời",
    "starry_cat_star" to "Mèo ngủ",
    "starry_sheep_cloud" to "Cừu trên mây",
    "starry_moon" to "Trăng cười",
    "starry_cloud_sleepy" to "Mây buồn ngủ",
    "starry_planet" to "Hành tinh tím",
    "starry_star_jar" to "Lọ sao",
    "sakura_shiba" to "Shiba hoa",
    "sakura_cat_matcha" to "Mèo matcha",
    "sakura_mochi" to "Bánh mochi",
    "sakura_cloud_petals" to "Mây cánh hoa",
    "sakura_teapot" to "Ấm trà",
    "sakura_bird_branch" to "Chim cành đào",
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
    "Lịch & Pin" to { CalendarBatterySpec() },
    "Đếm ngược" to { CountdownSpec(targetEpochMillis = ExtraWidgetMath.startOfDayIn(14)) },
    "Thói quen" to { HabitCheckSpec() },
    "Tuần này" to { WeekScheduleSpec() },
    "Nhạc mood" to { MusicMoodSpec() },
    "Polaroid" to { PolaroidPhotoSpec() },
    "Bong bóng" to { ControlBubbleSpec() }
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
        is CountdownSpec -> target.copy(
            textColorHex = text ?: target.textColorHex,
            accentColorHex = accent ?: target.accentColorHex
        )
        is HabitCheckSpec -> target.copy(textColorHex = text ?: target.textColorHex)
        is WeekScheduleSpec -> target.copy(
            textColorHex = text ?: target.textColorHex,
            accentColorHex = accent ?: target.accentColorHex
        )
        is MusicMoodSpec -> target.copy(
            textColorHex = text ?: target.textColorHex,
            vinylColorHex = accent ?: target.vinylColorHex
        )
        is PolaroidPhotoSpec -> target.copy(textColorHex = text ?: target.textColorHex)
        is ControlBubbleSpec -> target
    }
}

private fun specTextColor(spec: WidgetSpec): String? = when (spec) {
    is DigitalClockSpec -> spec.textColorHex
    is AnalogClockSpec -> spec.handColorHex
    is PhotoQuoteSpec -> spec.textColorHex
    is WeatherSpec -> spec.textColorHex
    is CalendarBatterySpec -> spec.textColorHex
    is CountdownSpec -> spec.textColorHex
    is HabitCheckSpec -> spec.textColorHex
    is WeekScheduleSpec -> spec.textColorHex
    is MusicMoodSpec -> spec.textColorHex
    is PolaroidPhotoSpec -> spec.textColorHex
    is ControlBubbleSpec -> null
}

private fun specAccentColor(spec: WidgetSpec): String? = when (spec) {
    is AnalogClockSpec -> spec.accentColorHex
    is CalendarBatterySpec -> spec.accentColorHex
    is CountdownSpec -> spec.accentColorHex
    is WeekScheduleSpec -> spec.accentColorHex
    is MusicMoodSpec -> spec.vinylColorHex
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
        is CountdownSpec -> {
            ColorHexEditor("Màu chữ", spec.textColorHex, { push(spec.copy(textColorHex = it)) }, resetKey = selected.configId)
            ColorHexEditor("Điểm nhấn", spec.accentColorHex, { push(spec.copy(accentColorHex = it)) }, resetKey = selected.configId)
        }
        is HabitCheckSpec ->
            ColorHexEditor("Màu chữ", spec.textColorHex, { push(spec.copy(textColorHex = it)) }, resetKey = selected.configId)
        is WeekScheduleSpec -> {
            ColorHexEditor("Màu chữ", spec.textColorHex, { push(spec.copy(textColorHex = it)) }, resetKey = selected.configId)
            ColorHexEditor("Ngày hôm nay", spec.accentColorHex, { push(spec.copy(accentColorHex = it)) }, resetKey = selected.configId)
        }
        is MusicMoodSpec -> {
            ColorHexEditor("Màu chữ", spec.textColorHex, { push(spec.copy(textColorHex = it)) }, resetKey = selected.configId)
            ColorHexEditor("Đĩa vinyl", spec.vinylColorHex, { push(spec.copy(vinylColorHex = it)) }, resetKey = selected.configId)
        }
        is PolaroidPhotoSpec ->
            ColorHexEditor("Màu chú thích", spec.textColorHex, { push(spec.copy(textColorHex = it)) }, resetKey = selected.configId)
        is ControlBubbleSpec ->
            ColorHexEditor("Màu bong bóng", spec.bubbleTintHex, { push(spec.copy(bubbleTintHex = it)) }, resetKey = selected.configId)
    }
}

private fun applyMood(config: WidgetConfig, mood: ThemeMoodPreset): WidgetConfig {
    val updatedSpec = ThemePresets.recolor(config.spec, mood)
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
