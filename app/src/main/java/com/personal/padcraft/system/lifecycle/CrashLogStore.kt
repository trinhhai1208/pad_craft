package com.personal.padcraft.system.lifecycle

import android.content.Context
import android.os.Build
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Lightweight local crash & caught-exception log store (`filesDir/crash_log.txt`)
 * so Release APK issues on HyperOS 3 can be inspected and copied without ADB.
 */
object CrashLogStore {
    private const val FILE_NAME = "crash_log.txt"
    private const val MAX_BYTES = 48 * 1024
    private val lock = Any()

    @Volatile
    private var logFile: File? = null

    fun init(context: Context) {
        val file = File(context.applicationContext.filesDir, FILE_NAME)
        logFile = file
        installUncaughtHandler()
    }

    private fun installUncaughtHandler() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        if (previous is PadCraftUncaughtHandler) return
        Thread.setDefaultUncaughtExceptionHandler(PadCraftUncaughtHandler(previous))
    }

    fun record(tag: String, throwable: Throwable) {
        val file = logFile ?: return
        val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(Date())
        val sw = StringWriter()
        throwable.printStackTrace(PrintWriter(sw))
        val entry = buildString {
            append("=== [").append(timestamp).append("] ").append(tag).append(" ===\n")
            append("Device: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL)
                .append(" | Android ").append(Build.VERSION.RELEASE)
                .append(" (API ").append(Build.VERSION.SDK_INT).append(")\n")
            append("Build: ").append(Build.DISPLAY).append('\n')
            append(sw.toString())
            append('\n')
        }
        synchronized(lock) {
            runCatching {
                file.parentFile?.mkdirs()
                val existing = if (file.exists()) file.readText(Charsets.UTF_8) else ""
                val combined = entry + existing
                val trimmed = if (combined.length > MAX_BYTES) combined.take(MAX_BYTES) else combined
                file.writeText(trimmed, Charsets.UTF_8)
            }
        }
    }

    fun readAll(context: Context): String {
        val file = logFile ?: File(context.applicationContext.filesDir, FILE_NAME)
        return synchronized(lock) {
            runCatching {
                if (file.exists()) file.readText(Charsets.UTF_8) else ""
            }.getOrDefault("")
        }
    }

    fun clear(context: Context) {
        val file = logFile ?: File(context.applicationContext.filesDir, FILE_NAME)
        synchronized(lock) {
            runCatching {
                if (file.exists()) file.delete()
            }
        }
    }

    private class PadCraftUncaughtHandler(
        private val delegate: Thread.UncaughtExceptionHandler?
    ) : Thread.UncaughtExceptionHandler {
        override fun uncaughtException(t: Thread, e: Throwable) {
            record("UNCAUGHT/${t.name}", e)
            delegate?.uncaughtException(t, e)
        }
    }
}
