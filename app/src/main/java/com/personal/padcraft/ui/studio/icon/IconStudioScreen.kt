package com.personal.padcraft.ui.studio.icon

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.personal.padcraft.ui.components.ThemeBackdrops
import com.personal.padcraft.PadCraftApp
import com.personal.padcraft.R
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalConfiguration
import android.content.res.Configuration
import com.personal.padcraft.data.model.CustomIconConfig
import com.personal.padcraft.data.model.IconStyle
import com.personal.padcraft.data.model.PlacedKind
import com.personal.padcraft.data.model.PlacedWidget
import com.personal.padcraft.data.storage.ColorHexParser
import com.personal.padcraft.domain.renderer.BotanicalDecorationDrawer
import com.personal.padcraft.domain.renderer.IconBitmapRenderer
import com.personal.padcraft.system.widget.BatchPinCoordinator
import com.personal.padcraft.system.widget.IconWidgetProvider
import com.personal.padcraft.system.widget.PendingPinRequest
import com.personal.padcraft.system.widget.PendingPinStore
import com.personal.padcraft.system.widget.PinRequestLauncher
import com.personal.padcraft.system.widget.PinSuccessReceiver
import com.personal.padcraft.domain.renderer.BuiltinAssets
import com.personal.padcraft.ui.components.BuiltinThumb
import com.personal.padcraft.ui.components.ColorHexEditor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

data class InstalledLauncherApp(
    val label: String,
    val packageName: String,
    val activityName: String
)

@Composable
fun IconStudioCenterPane(
    mode: IconStudioMode = IconStudioMode.CUSTOM_SINGLE,
    onModeChange: (IconStudioMode) -> Unit = {},
    selectedIcon: CustomIconConfig?,
    backdropThemeId: String = ThemeBackdrops.DEFAULT_ID,
    placedCountForSelected: Int = 0,
    statusMessage: String? = null,
    onSinglePinClick: () -> Unit,
    onUpdatePlacedClick: () -> Unit = {}
) {
    val context = LocalContext.current
    val batchState by BatchPinCoordinator.engine.state.collectAsState()
    var previewBmp by remember { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(selectedIcon) {
        if (selectedIcon != null) {
            val bmp = withContext(Dispatchers.Default) {
                IconBitmapRenderer.renderIconBitmap(context, selectedIcon)
            }
            previewBmp = bmp
        } else {
            previewBmp = null
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        IconStudioModeHeader(mode = mode, onModeChange = onModeChange)
        if (selectedIcon != null) {
            Text(
                text = "Đang chọn: ${selectedIcon.displayLabel} (${selectedIcon.targetPackage})",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        } else {
            Text(
                text = "Chế độ chọn từng ứng dụng • Không dính logo góc (Badge) của HyperOS",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(Color(0xFFBCE3FA)),
            contentAlignment = Alignment.Center
        ) {
            Image(
                // Follow how the Pad is held: landscape or portrait wallpaper of the chosen theme.
                painter = painterResource(
                    ThemeBackdrops.byId(backdropThemeId).resFor(
                        LocalConfiguration.current.orientation != Configuration.ORIENTATION_PORTRAIT
                    )
                ),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize()
            )
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(horizontal = 24.dp)
            ) {
                if (selectedIcon == null) {
                    Text(
                        text = "Hãy chấm chọn 1 ứng dụng ở cột bên phải để xem trước & tùy chỉnh Icon",
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold,
                        style = MaterialTheme.typography.bodyMedium
                    )
                } else if (previewBmp != null) {
                    Image(
                        bitmap = previewBmp!!.asImageBitmap(),
                        contentDescription = "Icon Preview",
                        modifier = Modifier.size(128.dp)
                    )
                }
                if (selectedIcon?.showLabel == true) {
                    val labelArgb = ColorHexParser.parse(selectedIcon.labelColorHex, 0xFF3B4D6B.toInt())
                    Text(
                        text = selectedIcon.displayLabel,
                        color = Color(labelArgb),
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = FontWeight.Bold,
                            shadow = if (selectedIcon.style == IconStyle.DIE_CUT_STICKER) {
                                Shadow(color = Color(0x88000000), offset = Offset(0f, 1.5f), blurRadius = 3f)
                            } else {
                                Shadow(color = Color(0x88FFFFFF), offset = Offset(0f, 1f), blurRadius = 3f)
                            }
                        ),
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }
                if (batchState.isRunning) {
                    Text(
                        text = "Đang chờ xác nhận ghim: ${batchState.currentLabel}",
                        color = Color.White,
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(top = 16.dp)
                    )
                }
            }
        }

        statusMessage?.let { msg ->
            Text(
                text = msg,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 8.dp)
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (selectedIcon != null && placedCountForSelected > 0) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onUpdatePlacedClick,
                    enabled = !batchState.isRunning,
                    modifier = Modifier.weight(1.25f)
                ) {
                    Text(
                        text = "Cập nhật Icon đang ghim ($placedCountForSelected)",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                OutlinedButton(
                    onClick = onSinglePinClick,
                    enabled = !batchState.isRunning,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "Ghim thêm lối tắt mới",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        } else {
            Button(
                onClick = onSinglePinClick,
                enabled = selectedIcon != null && !batchState.isRunning,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (selectedIcon != null) {
                        "Ghim Icon '${selectedIcon.displayLabel}' ra màn hình"
                    } else {
                        "Chọn 1 ứng dụng bên phải để ghim"
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun IconStudioInspectorPane(
    selectedIcon: CustomIconConfig?,
    allIcons: List<CustomIconConfig>,
    onSelectIcon: (CustomIconConfig) -> Unit,
    onUpdateIcon: (CustomIconConfig) -> Unit,
    onDeleteIcon: (CustomIconConfig) -> Unit
) {
    val context = LocalContext.current
    val app = context.applicationContext as PadCraftApp
    val scope = rememberCoroutineScope()
    var search by remember { mutableStateOf("") }
    var installedApps by remember { mutableStateOf<List<InstalledLauncherApp>>(emptyList()) }

    LaunchedEffect(Unit) {
        installedApps = withContext(Dispatchers.IO) {
            val pm = context.packageManager
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            pm.queryIntentActivities(intent, 0).map { ri ->
                InstalledLauncherApp(
                    label = ri.loadLabel(pm).toString(),
                    packageName = ri.activityInfo.packageName,
                    activityName = ri.activityInfo.name
                )
            }.sortedBy { it.label.lowercase() }
        }
    }

    val imagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        val target = selectedIcon
        if (uri != null && target != null) {
            scope.launch(Dispatchers.IO) {
                val ref = app.assetStore.importIconImage(context.contentResolver, uri)
                withContext(Dispatchers.Main) {
                    onUpdateIcon(target.copy(imageRef = ref, updatedAt = System.currentTimeMillis()))
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Chọn 1 ứng dụng trên máy", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            label = { Text("Tìm ứng dụng...") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        val filtered = remember(installedApps, search) {
            if (search.isBlank()) installedApps
            else installedApps.filter {
                it.label.contains(search, ignoreCase = true) ||
                    it.packageName.contains(search, ignoreCase = true)
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(170.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
        ) {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(filtered, key = { "${it.packageName}/${it.activityName}" }) { item ->
                    val id = iconIdFor(item)
                    val isSelected = selectedIcon?.iconId == id
                    // Reuse the saved template (custom image, style, badge...) when it exists;
                    // only fall back to a fresh default config for apps never customized.
                    val configForRow = allIcons.firstOrNull { it.iconId == id } ?: defaultIconConfig(item, id)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (isSelected) MaterialTheme.colorScheme.primaryContainer
                                else Color.Transparent
                            )
                            .border(
                                width = if (isSelected) 1.5.dp else 0.dp,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
                                shape = RoundedCornerShape(12.dp)
                            )
                            .clickable { onSelectIcon(configForRow) }
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = isSelected,
                            onClick = null
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.label,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
                                else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = item.packageName,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (isSelected) {
                            Text(
                                text = "Đang chọn",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(start = 6.dp)
                            )
                        }
                    }
                }
            }
        }

        if (selectedIcon == null) {
            Text(
                text = "Chấm chọn 1 ứng dụng ở danh sách trên để bắt đầu tùy chỉnh icon.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            return@Column
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f))
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Text(
                text = "Ứng dụng đích: ${selectedIcon.displayLabel}",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = selectedIcon.targetPackage,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        OutlinedTextField(
            value = selectedIcon.displayLabel,
            onValueChange = { onUpdateIcon(selectedIcon.copy(displayLabel = it)) },
            label = { Text("Nhãn hiển thị") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Hiển thị nhãn chữ")
            Switch(
                checked = selectedIcon.showLabel,
                onCheckedChange = { onUpdateIcon(selectedIcon.copy(showLabel = it)) }
            )
        }

        Text("Kiểu Icon", style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            IconStyle.entries.forEach { st ->
                FilterChip(
                    selected = selectedIcon.style == st,
                    onClick = { onUpdateIcon(selectedIcon.copy(style = st)) },
                    label = { Text(if (st == IconStyle.AUTO_FRAME) "Auto-Frame Pastel" else "Die-Cut Sticker") }
                )
            }
        }

        Text("Bộ icon Sky Meadow", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        val suggested = remember(selectedIcon.targetPackage, selectedIcon.targetActivity, selectedIcon.displayLabel) {
            BuiltinAssets.suggestIcon(selectedIcon.targetPackage, selectedIcon.targetActivity, selectedIcon.displayLabel)
        }
        if (suggested != null && selectedIcon.imageRef != suggested.ref) {
            OutlinedButton(
                onClick = { onUpdateIcon(selectedIcon.withSkyIcon(suggested.ref)) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Gợi ý: dùng icon \"${suggested.label}\"")
            }
        }
        // Suggested icon first, then the rest of the set.
        val orderedSet = remember(suggested) {
            listOfNotNull(suggested) + BuiltinAssets.ICON_SET.filter { it != suggested }
        }
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            orderedSet.forEach { sky ->
                BuiltinThumb(
                    name = sky.name,
                    label = sky.label,
                    selected = selectedIcon.imageRef == sky.ref,
                    onClick = { onUpdateIcon(selectedIcon.withSkyIcon(sky.ref)) },
                    size = 52.dp
                )
            }
        }

        Text("Huy hiệu góc (Corner Badge)", style = MaterialTheme.typography.titleSmall)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = selectedIcon.cornerBadgeRef == null,
                onClick = { onUpdateIcon(selectedIcon.copy(cornerBadgeRef = null)) },
                label = { Text("Không") }
            )
            BuiltinAssets.BADGES.forEach { b ->
                val ref = "builtin:$b"
                FilterChip(
                    selected = selectedIcon.cornerBadgeRef == ref,
                    onClick = { onUpdateIcon(selectedIcon.copy(cornerBadgeRef = ref)) },
                    label = { Text(b.removePrefix("badge_")) }
                )
            }
        }

        ColorHexEditor(
            resetKey = selectedIcon.iconId,
            label = "Màu nền khung",
            hex = selectedIcon.bgColorHex,
            onChange = { onUpdateIcon(selectedIcon.copy(bgColorHex = it, updatedAt = System.currentTimeMillis())) }
        )
        ColorHexEditor(
            resetKey = selectedIcon.iconId,
            label = "Màu viền",
            hex = selectedIcon.borderColorHex,
            onChange = { onUpdateIcon(selectedIcon.copy(borderColorHex = it, updatedAt = System.currentTimeMillis())) }
        )
        ColorHexEditor(
            resetKey = selectedIcon.iconId,
            label = "Màu nhãn",
            hex = selectedIcon.labelColorHex,
            onChange = { onUpdateIcon(selectedIcon.copy(labelColorHex = it, updatedAt = System.currentTimeMillis())) }
        )
        Text("Bo góc squircle: ${selectedIcon.cornerRadiusDp.toInt()} dp", style = MaterialTheme.typography.titleSmall)
        Slider(
            value = selectedIcon.cornerRadiusDp,
            onValueChange = { onUpdateIcon(selectedIcon.copy(cornerRadiusDp = it, updatedAt = System.currentTimeMillis())) },
            valueRange = 8f..32f
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = {
                    imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                modifier = Modifier.weight(1f)
            ) {
                Text("Chọn ảnh Icon riêng")
            }
            if (selectedIcon.imageRef != null) {
                OutlinedButton(
                    onClick = { onUpdateIcon(selectedIcon.copy(imageRef = null, updatedAt = System.currentTimeMillis())) }
                ) {
                    Text("Dùng icon gốc")
                }
            }
        }

        if (allIcons.any { it.iconId == selectedIcon.iconId }) {
            OutlinedButton(
                onClick = { onDeleteIcon(selectedIcon) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Xóa mẫu Icon này")
            }
        }
    }
}

/**
 * Sky Meadow icons already carry their own pastel frame and white sticker border, so they are
 * shown as DIE_CUT_STICKER (transparent layout, no extra squircle/badge drawn on top).
 */
private fun CustomIconConfig.withSkyIcon(ref: String): CustomIconConfig =
    copy(imageRef = ref, style = IconStyle.DIE_CUT_STICKER, cornerBadgeRef = null, updatedAt = System.currentTimeMillis())

fun iconIdFor(app: InstalledLauncherApp): String =
    "ic_${app.packageName}_${app.activityName}".replace('.', '_')

fun defaultIconConfig(app: InstalledLauncherApp, id: String = iconIdFor(app)): CustomIconConfig =
    CustomIconConfig(
        iconId = id,
        targetPackage = app.packageName,
        targetActivity = app.activityName,
        displayLabel = app.label,
        updatedAt = System.currentTimeMillis()
    )

@Composable
fun rememberIconPinLauncher(app: PadCraftApp): PinRequestLauncher {
    val scope = rememberCoroutineScope()
    val launcher = remember(app) {
        object : PinRequestLauncher {
            override fun currentIconWidgetIds(): Set<Int> {
                val manager = AppWidgetManager.getInstance(app)
                return manager.getAppWidgetIds(ComponentName(app, IconWidgetProvider::class.java)).toSet()
            }

            override fun requestPinIcon(config: CustomIconConfig, token: String): Boolean {
                val manager = AppWidgetManager.getInstance(app)
                if (!manager.isRequestPinAppWidgetSupported) return false
                val provider = ComponentName(app, IconWidgetProvider::class.java)
                val beforeIds = currentIconWidgetIds()
                PendingPinStore.register(
                    PendingPinRequest(
                        token = token,
                        kind = PlacedKind.ICON,
                        targetId = config.iconId,
                        beforeIds = beforeIds
                    )
                )
                val callbackIntent = Intent(app, PinSuccessReceiver::class.java).apply {
                    putExtra(PinSuccessReceiver.EXTRA_KIND, PlacedKind.ICON.name)
                    putExtra(PinSuccessReceiver.EXTRA_TARGET_ID, config.iconId)
                    putExtra(PinSuccessReceiver.EXTRA_TOKEN, token)
                }
                val requestCode = (config.iconId.hashCode() xor System.nanoTime().toInt())
                val pi = PendingIntent.getBroadcast(
                    app,
                    requestCode,
                    callbackIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
                )
                return manager.requestPinAppWidget(provider, null, pi)
            }
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, launcher) {
        BatchPinCoordinator.attachLauncher(launcher)
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && BatchPinCoordinator.engine.state.value.isRunning) {
                // Capture which item this resume belongs to: by the time the delay ends the
                // callback may already have advanced the queue and opened the next popup.
                val tokenAtResume = BatchPinCoordinator.engine.currentToken() ?: return@LifecycleEventObserver
                scope.launch {
                    delay(1500L)
                    // Another popup covering Studio again means the user is still deciding.
                    if (!lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return@launch
                    val fallback = BatchPinCoordinator.engine.onResumeFallback(tokenAtResume, launcher)
                    if (fallback != null) {
                        val (cfg, newId) = fallback
                        PendingPinStore.consumeTarget(PlacedKind.ICON, cfg.iconId)
                        app.repository.bindPlacedWidget(
                            PlacedWidget(
                                appWidgetId = newId,
                                kind = PlacedKind.ICON,
                                targetId = cfg.iconId,
                                updatedAt = System.currentTimeMillis()
                            )
                        )
                        withContext(Dispatchers.IO) {
                            IconWidgetProvider.renderIconBlocking(app, newId)
                        }
                    } else {
                        PendingPinStore.consume(tokenAtResume)
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    return launcher
}
