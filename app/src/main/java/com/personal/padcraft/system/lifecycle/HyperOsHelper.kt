package com.personal.padcraft.system.lifecycle

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings

/**
 * Opens MIUI / HyperOS `com.miui.securitycenter` permission screens with safe fallback
 * to standard Android App Details settings.
 */
object HyperOsHelper {

    fun openAutostartSettings(context: Context) {
        val intent = Intent().apply {
            component = ComponentName(
                "com.miui.securitycenter",
                "com.miui.permcenter.autostart.AutoStartManagementActivity"
            )
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        startWithFallback(context, intent)
    }

    fun openBatterySaverSettings(context: Context) {
        val intent = Intent("miui.intent.action.POWER_HIDE_MODE_APP_LIST").apply {
            putExtra("package_name", context.packageName)
            putExtra("package_label", "PadCraft")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        startWithFallback(context, intent)
    }

    fun openHomeShortcutPermissions(context: Context) {
        val intent = Intent("miui.intent.action.APP_PERM_EDITOR").apply {
            setClassName(
                "com.miui.securitycenter",
                "com.miui.permcenter.permissions.PermissionsEditorActivity"
            )
            putExtra("extra_pkgname", context.packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        startWithFallback(context, intent)
    }

    fun openAppDetailsFallback(context: Context) {
        val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(fallback)
    }

    private fun startWithFallback(context: Context, intent: Intent) {
        // Call startActivity directly instead of gating on resolveActivity(), because on some
        // Xiaomi Pad / HyperOS tablet builds SecurityCenter has no launcher icon and would be
        // filtered out of PackageManager queries even when system_server can launch it.
        val ok = runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
        if (!ok) {
            openAppDetailsFallback(context)
        }
    }
}
