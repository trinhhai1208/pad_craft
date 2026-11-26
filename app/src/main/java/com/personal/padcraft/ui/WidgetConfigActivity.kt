package com.personal.padcraft.ui

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.personal.padcraft.PadCraftApp
import com.personal.padcraft.data.model.PlacedKind
import com.personal.padcraft.data.model.PlacedWidget
import com.personal.padcraft.data.model.WidgetConfig
import com.personal.padcraft.domain.renderer.ThemePresets
import com.personal.padcraft.domain.renderer.WidgetSizeResolver
import com.personal.padcraft.system.widget.PadCraftWidgetProvider
import com.personal.padcraft.ui.theme.PadCraftTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Reconfigure / initial-configure Activity launched when tapping a Placeholder widget
 * or long-pressing a pinned widget -> Edit on HyperOS Home Screen.
 */
class WidgetConfigActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setResult(Activity.RESULT_CANCELED)

        val appWidgetId = intent.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        )
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }

        val app = application as PadCraftApp
        setContent {
            PadCraftTheme {
                var templates by remember { mutableStateOf<List<WidgetConfig>>(emptyList()) }
                val scope = rememberCoroutineScope()

                LaunchedEffect(Unit) {
                    var loaded = app.repository.getWidgetConfigs()
                    if (loaded.isEmpty()) {
                        ThemePresets.defaultWidgetTemplates().forEach {
                            app.repository.saveWidgetConfig(it)
                        }
                        loaded = app.repository.getWidgetConfigs()
                    }
                    templates = loaded
                }

                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .safeDrawingPadding()
                            .padding(horizontal = 24.dp, vertical = 20.dp)
                    ) {
                        // Top-center safe clearance for HyperOS 3-dot window controls
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "Chọn mẫu Widget (#$appWidgetId)",
                            style = MaterialTheme.typography.headlineSmall
                        )
                        Text(
                            text = "Chạm một mẫu bên dưới để áp dụng ngay cho widget ngoài màn hình chính.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp, bottom = 16.dp)
                        )

                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(bottom = 16.dp)
                        ) {
                            items(templates, key = { it.configId }) { item ->
                                val selectItem: () -> Unit = {
                                    scope.launch {
                                        // Rendering (Canvas + PNG encode + file write) must stay off the main thread.
                                        withContext(Dispatchers.IO) {
                                            val manager = AppWidgetManager.getInstance(this@WidgetConfigActivity)
                                            val dims = WidgetSizeResolver.fromOptions(
                                                manager.getAppWidgetOptions(appWidgetId)
                                            )
                                            app.repository.bindPlacedWidget(
                                                PlacedWidget(
                                                    appWidgetId = appWidgetId,
                                                    kind = PlacedKind.WIDGET,
                                                    targetId = item.configId,
                                                    landWidthDp = dims.landWidthDp,
                                                    landHeightDp = dims.landHeightDp,
                                                    portWidthDp = dims.portWidthDp,
                                                    portHeightDp = dims.portHeightDp,
                                                    updatedAt = System.currentTimeMillis()
                                                )
                                            )
                                            PadCraftWidgetProvider.renderWidgetBlocking(
                                                this@WidgetConfigActivity,
                                                appWidgetId
                                            )
                                        }
                                        val result = Intent().putExtra(
                                            AppWidgetManager.EXTRA_APPWIDGET_ID,
                                            appWidgetId
                                        )
                                        setResult(Activity.RESULT_OK, result)
                                        finish()
                                    }
                                }
                                Card(
                                    shape = RoundedCornerShape(20.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.surface
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(onClick = selectItem)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(16.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column {
                                            Text(
                                                text = item.name,
                                                style = MaterialTheme.typography.titleMedium
                                            )
                                            Text(
                                                text = "${item.themeMoodId} • ${item.decorPattern.name}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Button(onClick = selectItem) {
                                            Text("Chọn")
                                        }
                                    }
                                }
                            }
                        }

                        OutlinedButton(
                            onClick = { finish() },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Đóng")
                        }
                    }
                }
            }
        }
    }
}
