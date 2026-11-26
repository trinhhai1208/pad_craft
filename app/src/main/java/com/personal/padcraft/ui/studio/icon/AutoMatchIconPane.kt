package com.personal.padcraft.ui.studio.icon

import android.annotation.SuppressLint
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.personal.padcraft.data.model.CustomIconConfig
import com.personal.padcraft.domain.renderer.AutoIconMatcher
import com.personal.padcraft.domain.renderer.AutoIconMatcher.MatchSource
import com.personal.padcraft.domain.renderer.AutoIconMatcher.MatchedSkyIconItem
import com.personal.padcraft.domain.renderer.BuiltinAssets
import com.personal.padcraft.system.widget.BatchPinCoordinator

enum class IconStudioMode {
    AUTO_PACK,
    CUSTOM_SINGLE
}

@Composable
fun IconStudioModeHeader(
    mode: IconStudioMode,
    onModeChange: (IconStudioMode) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "Icon 1x1 Studio",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = mode == IconStudioMode.AUTO_PACK,
                onClick = { onModeChange(IconStudioMode.AUTO_PACK) },
                label = { Text("Bộ 24 Icon Tự Ghép") }
            )
            FilterChip(
                selected = mode == IconStudioMode.CUSTOM_SINGLE,
                onClick = { onModeChange(IconStudioMode.CUSTOM_SINGLE) },
                label = { Text("Tùy chỉnh App lẻ") }
            )
        }
    }
}

@Composable
fun AutoMatchCenterPane(
    mode: IconStudioMode,
    onModeChange: (IconStudioMode) -> Unit,
    mappings: List<MatchedSkyIconItem>,
    checkedPresetIds: Set<String>,
    editingPresetId: String?,
    placedIconCounts: Map<String, Int>,
    alreadyPinnedPackages: Set<String>,
    statusMessage: String?,
    onToggleChecked: (String) -> Unit,
    onSelectAllUnpinned: () -> Unit,
    onClearChecked: () -> Unit,
    onSelectForEdit: (MatchedSkyIconItem) -> Unit,
    onPinSingleItem: (CustomIconConfig) -> Unit,
    onUpdatePlacedItem: (CustomIconConfig) -> Unit,
    onConfirmPinChecked: () -> Unit,
    onCancelRunningBatch: () -> Unit
) {
    val batchState by BatchPinCoordinator.engine.state.collectAsState()
    val matchedCount = remember(mappings) { mappings.count { it.isMatched } }
    val validCheckedCount = remember(mappings, checkedPresetIds) {
        mappings.count { it.isMatched && it.presetIconId in checkedPresetIds }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        IconStudioModeHeader(mode = mode, onModeChange = onModeChange)

        Text(
            text = "Đã tự khớp $matchedCount/${mappings.size} icon • Kiểm tra từng dòng bên dưới, bấm 'Đổi app' nếu muốn gán lại rồi mới bấm Ghim.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 2.dp)
        )

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Đã duyệt chọn: $validCheckedCount icon",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onSelectAllUnpinned,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    modifier = Modifier.height(34.dp)
                ) {
                    Text("Chọn mục chưa ghim", style = MaterialTheme.typography.labelMedium)
                }
                OutlinedButton(
                    onClick = onClearChecked,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    modifier = Modifier.height(34.dp)
                ) {
                    Text("Bỏ chọn hết", style = MaterialTheme.typography.labelMedium)
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)),
            contentPadding = PaddingValues(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(mappings, key = { it.presetIconId }) { item ->
                val cfg = item.config
                val isEditing = editingPresetId == item.presetIconId
                val isChecked = cfg != null && item.presetIconId in checkedPresetIds
                val directPlacedCount = placedIconCounts[item.presetIconId] ?: 0
                val isPkgAlreadyPinned = cfg != null &&
                    cfg.targetAction == null &&
                    cfg.targetPackage in alreadyPinnedPackages
                val isPinned = directPlacedCount > 0 || isPkgAlreadyPinned

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            if (isEditing) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surface
                        )
                        .border(
                            width = if (isEditing) 2.dp else 1.dp,
                            color = if (isEditing) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                            shape = RoundedCornerShape(14.dp)
                        )
                        .clickable { onSelectForEdit(item) }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = isChecked,
                        enabled = cfg != null && !batchState.isRunning,
                        onCheckedChange = { onToggleChecked(item.presetIconId) }
                    )

                    SkyDrawableThumb(name = item.skyIcon.name, size = 44.dp)

                    Spacer(modifier = Modifier.width(10.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = item.skyIcon.label,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "➔",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = cfg?.displayLabel ?: "Chưa có app",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (cfg != null) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.error,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        val statusBadge = buildString {
                            if (isPinned) append("✓ Đã ghim • ")
                            if (item.source == MatchSource.USER_SAVED) append("Đã chỉnh tay • ")
                            append(item.targetDescription)
                        }
                        Text(
                            text = statusBadge,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isPinned) Color(0xFF2E7D32)
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    OutlinedButton(
                        onClick = { onSelectForEdit(item) },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.height(34.dp)
                    ) {
                        Text(
                            text = if (cfg != null) "Đổi app" else "Gán app",
                            style = MaterialTheme.typography.labelSmall
                        )
                    }

                    if (cfg != null) {
                        Spacer(modifier = Modifier.width(6.dp))
                        if (directPlacedCount > 0) {
                            OutlinedButton(
                                onClick = { onUpdatePlacedItem(cfg) },
                                enabled = !batchState.isRunning,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.height(34.dp)
                            ) {
                                Text("Cập nhật", style = MaterialTheme.typography.labelSmall)
                            }
                        } else {
                            Button(
                                onClick = { onPinSingleItem(cfg) },
                                enabled = !batchState.isRunning,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.height(34.dp)
                            ) {
                                Text("Ghim", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
        }

        if (batchState.isRunning) {
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Đang ghim ${batchState.currentIndex}/${batchState.total}: ${batchState.currentLabel} (Bấm 'Thêm' trên hộp thoại)",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.weight(1f)
                )
                OutlinedButton(
                    onClick = onCancelRunningBatch,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                    modifier = Modifier.height(32.dp)
                ) {
                    Text("Dừng", style = MaterialTheme.typography.labelSmall)
                }
            }
        } else if (!statusMessage.isNullOrBlank()) {
            Text(
                text = statusMessage,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 6.dp)
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Button(
            onClick = onConfirmPinChecked,
            enabled = validCheckedCount > 0 && !batchState.isRunning,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = if (validCheckedCount > 0) {
                    "Xác nhận & Ghim $validCheckedCount icon đã duyệt ra màn hình"
                } else {
                    "Hãy tích duyệt ít nhất 1 icon ở bảng trên để ghim"
                }
            )
        }
    }
}

@Composable
fun AutoMatchInspectorPane(
    selectedItem: MatchedSkyIconItem?,
    installedApps: List<InstalledLauncherApp>,
    placedCount: Int,
    onReassignApp: (MatchedSkyIconItem, InstalledLauncherApp) -> Unit,
    onUpdatePresetConfig: (CustomIconConfig) -> Unit,
    onResetToAutoMatch: (MatchedSkyIconItem) -> Unit,
    onPinAdditionalShortcut: (CustomIconConfig) -> Unit
) {
    var search by remember(selectedItem?.presetIconId) { mutableStateOf("") }

    if (selectedItem == null) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "Bấm vào một dòng hoặc nút 'Đổi app' ở bảng bên trái để đổi ứng dụng đích / sửa nhãn hiển thị.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }

    val cfg = selectedItem.config
    val filteredApps = remember(installedApps, search) {
        if (search.isBlank()) installedApps
        else installedApps.filter {
            it.label.contains(search, ignoreCase = true) ||
                it.packageName.contains(search, ignoreCase = true)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = "Kiểm tra & Đổi App Đích",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f))
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SkyDrawableThumb(name = selectedItem.skyIcon.name, size = 56.dp)
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Icon: ${selectedItem.skyIcon.label}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (cfg != null) "Đang mở: ${selectedItem.targetDescription}"
                    else "Chưa gán ứng dụng nào",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (cfg != null) {
            OutlinedTextField(
                value = cfg.displayLabel,
                onValueChange = { onUpdatePresetConfig(cfg.copy(displayLabel = it, updatedAt = System.currentTimeMillis())) },
                label = { Text("Nhãn chữ dưới icon") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Hiển thị nhãn chữ", style = MaterialTheme.typography.bodyMedium)
                Switch(
                    checked = cfg.showLabel,
                    onCheckedChange = { onUpdatePresetConfig(cfg.copy(showLabel = it, updatedAt = System.currentTimeMillis())) }
                )
            }
            if (placedCount > 0) {
                OutlinedButton(
                    onClick = { onPinAdditionalShortcut(cfg) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Ghim thêm 1 lối tắt mới cho '${cfg.displayLabel}'")
                }
            }
            if (selectedItem.source == MatchSource.USER_SAVED) {
                OutlinedButton(
                    onClick = { onResetToAutoMatch(selectedItem) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Khôi phục tự ghép mặc định")
                }
            }
        }

        Text(
            text = "Chọn ứng dụng khác trên máy cho icon '${selectedItem.skyIcon.label}'",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold
        )

        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            label = { Text("Tìm tên app (Zalo, Spotify, Chrome...)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(260.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
        ) {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(filteredApps, key = { "${it.packageName}/${it.activityName}" }) { appItem ->
                    val isCurrentTarget = cfg != null &&
                        cfg.targetAction == null &&
                        cfg.targetPackage == appItem.packageName &&
                        (cfg.targetActivity == null || cfg.targetActivity == appItem.activityName)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (isCurrentTarget) MaterialTheme.colorScheme.primaryContainer
                                else Color.Transparent
                            )
                            .clickable { onReassignApp(selectedItem, appItem) }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = isCurrentTarget, onClick = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = appItem.label,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (isCurrentTarget) FontWeight.Bold else FontWeight.Medium
                            )
                            Text(
                                text = appItem.packageName,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@SuppressLint("DiscouragedApi")
@Composable
fun SkyDrawableThumb(name: String, size: Dp) {
    val context = LocalContext.current
    val resId = remember(name) {
        BuiltinAssets.resolve(name)?.let {
            context.resources.getIdentifier(it, "drawable", context.packageName)
        } ?: 0
    }
    if (resId != 0) {
        Image(
            painter = painterResource(resId),
            contentDescription = name,
            modifier = Modifier.size(size)
        )
    } else {
        Spacer(modifier = Modifier.size(size))
    }
}
