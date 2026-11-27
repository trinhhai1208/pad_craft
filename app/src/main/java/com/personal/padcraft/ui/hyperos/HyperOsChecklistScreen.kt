package com.personal.padcraft.ui.hyperos

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.personal.padcraft.system.lifecycle.CrashLogStore
import com.personal.padcraft.system.lifecycle.HyperOsHelper

@Composable
fun HyperOsChecklistCenterPane() {
    val context = LocalContext.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Checklist Xiaomi HyperOS", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(
            text = "Mở nhanh các quyền đặc thù trên Xiaomi Pad để Widget, Đồng bộ thời tiết và Ghim Icon 1x1 hoạt động ổn định.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        ChecklistItemCard(
            title = "1. Tự khởi chạy nền (Autostart)",
            description = "Giúp BootReceiver, lịch 0h và job thời tiết hoạt động sau khi khởi động lại máy.",
            buttonLabel = "Mở Autostart",
            onClick = { HyperOsHelper.openAutostartSettings(context) }
        )
        ChecklistItemCard(
            title = "2. Tiết kiệm pin -> Không hạn chế",
            description = "Dành cho Widget Thời tiết tự cập nhật mỗi 60 phút mà không bị HyperOS đóng băng.",
            buttonLabel = "Mở Pin",
            onClick = { HyperOsHelper.openBatterySaverSettings(context) }
        )
        ChecklistItemCard(
            title = "3. Lối tắt màn hình chính (Home screen shortcuts)",
            description = "Bật sẵn quyền này để popup ghim Widget / Icon 1x1 luôn hiển thị mượt mà.",
            buttonLabel = "Mở Quyền",
            onClick = { HyperOsHelper.openHomeShortcutPermissions(context) }
        )
    }
}

@Composable
fun HyperOsChecklistInspectorPane() {
    val context = LocalContext.current
    var crashLog by remember { mutableStateOf(CrashLogStore.readAll(context)) }
    var copyStatus by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Ghi chú cho HyperOS Tablet", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text("• Đồng hồ số (TextClock) & Đồng hồ kim (AnalogClock) chạy hoàn toàn trên tiến trình Launcher → 0% pin nền.")
        Text("• Nếu dùng adb install từ PC, cần bật thêm 'Install via USB' và 'USB debugging (Security settings)' trong Developer Options.")

        Text(
            text = "Nhật ký lỗi nội bộ (Crash Log)",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = 8.dp)
        )
        Text(
            text = "Tự động ghi lại stack trace khi có crash hoặc lỗi nền trên HyperOS 3 để gửi kiểm tra mà không cần cáp ADB.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = {
                    val text = crashLog.ifBlank { "Không có lỗi nào được ghi nhận." }
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    cm?.setPrimaryClip(ClipData.newPlainText("PadCraft Crash Log", text))
                    copyStatus = "Đã sao chép log vào clipboard."
                },
                enabled = crashLog.isNotBlank()
            ) {
                Text("Sao chép Log")
            }
            OutlinedButton(
                onClick = {
                    crashLog = CrashLogStore.readAll(context)
                    copyStatus = "Đã tải lại log."
                }
            ) {
                Text("Tải lại")
            }
            OutlinedButton(
                onClick = {
                    CrashLogStore.clear(context)
                    crashLog = ""
                    copyStatus = "Đã xóa log."
                },
                enabled = crashLog.isNotBlank()
            ) {
                Text("Xóa")
            }
        }
        copyStatus?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 96.dp, max = 260.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .verticalScroll(rememberScrollState())
                .padding(10.dp)
        ) {
            Text(
                text = crashLog.ifBlank { "Chưa có lỗi nào được ghi nhận." },
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
            )
        }
    }
}

@Composable
private fun ChecklistItemCard(
    title: String,
    description: String,
    buttonLabel: String,
    onClick: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(description, style = MaterialTheme.typography.bodySmall)
            }
            Button(onClick = onClick) {
                Text(buttonLabel)
            }
        }
    }
}
