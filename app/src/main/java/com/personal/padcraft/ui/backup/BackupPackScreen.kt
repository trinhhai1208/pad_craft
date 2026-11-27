package com.personal.padcraft.ui.backup

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.personal.padcraft.PadCraftApp
import com.personal.padcraft.domain.pack.ThemePackManager
import com.personal.padcraft.domain.renderer.BuiltinAssets
import com.personal.padcraft.system.widget.IconWidgetProvider
import com.personal.padcraft.system.widget.PadCraftWidgetProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun BackupPackCenterPane(
    onReloadData: suspend () -> Unit
) {
    val context = LocalContext.current
    val app = context.applicationContext as PadCraftApp
    val scope = rememberCoroutineScope()
    var replaceAll by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) {
            scope.launch(Dispatchers.IO) {
                val msg = runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        ThemePackManager.exportFromRepository(context.filesDir, app.repository, out)
                    } ?: error("Không mở được file xuất.")
                    "Đã xuất gói giao diện .zip thành công!"
                }.getOrElse { "Lỗi xuất .zip: ${it.message}" }
                withContext(Dispatchers.Main) { status = msg }
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch(Dispatchers.IO) {
                val msg = runCatching {
                    val tmpDir = File(context.cacheDir, "theme_pack_import_tmp")
                    val res = context.contentResolver.openInputStream(uri)?.use { input ->
                        ThemePackManager.importFromStream(
                            filesDir = context.filesDir,
                            tempDir = tmpDir,
                            input = input,
                            repository = app.repository,
                            replaceAll = replaceAll,
                            allowedBuiltinStickers = BuiltinAssets.ACCEPTED_ON_IMPORT
                        )
                    } ?: error("Không đọc được file .zip.")
                    onReloadData()
                    PadCraftWidgetProvider.renderAllPlacedWidgets(context)
                    IconWidgetProvider.renderAllPlacedIcons(context)
                    "Đã nhập ${res.widgetCount} mẫu Widget và ${res.iconCount} mẫu Icon!"
                }.getOrElse { "Lỗi nhập .zip: ${it.message}" }
                withContext(Dispatchers.Main) { status = msg }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("Sao lưu & Khôi phục (.zip)", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(
            text = "Đóng gói toàn bộ widgets.json, icons.json, media/ và fonts/ thành 1 file .zip duy nhất (tự động loại trừ placed.json và kiểm tra Zip Slip).",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Chế độ Replace All khi nhập", style = MaterialTheme.typography.titleSmall)
                Text(
                    text = "Mặc định tắt (Merge theo ID). Khi bật vẫn bảo toàn mẫu đang ghim ngoài màn hình.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(checked = replaceAll, onCheckedChange = { replaceAll = it })
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(
                onClick = { exportLauncher.launch("padcraft_theme_backup.zip") },
                modifier = Modifier.weight(1f)
            ) {
                Text("Xuất gói .zip")
            }
            OutlinedButton(
                onClick = { importLauncher.launch(arrayOf("application/zip", "application/octet-stream")) },
                modifier = Modifier.weight(1f)
            ) {
                Text("Nhập gói .zip")
            }
        }

        if (!status.isNullOrBlank()) {
            Text(text = status!!, color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
fun BackupPackInspectorPane() {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Quy tắc an toàn gói .zip", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text("• Chỉ đóng gói manifest.json, configs/widgets.json, configs/icons.json, media/, fonts/.")
        Text("• Không đóng gói placed.json, weather_cache.json, render_cache/.")
        Text("• Tự động chặn Zip Slip (../) và gói vượt quá 200 MB.")
        Text("• Từ chối gói có schemaVersion cao hơn phiên bản app.")
    }
}
