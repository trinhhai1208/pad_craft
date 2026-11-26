package com.personal.padcraft

import com.personal.padcraft.domain.pack.ThemePackManager
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ThemePackManagerTest {

    @Test(expected = SecurityException::class)
    fun rejectsZipSlipTraversalEntry() {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            zos.putNextEntry(ZipEntry("../evil.txt"))
            zos.write("bad".toByteArray())
            zos.closeEntry()
        }
        val tmpDir = File("build/tmp_zip_slip_test").apply { mkdirs() }
        try {
            ThemePackManager.extractZipSafely(ByteArrayInputStream(baos.toByteArray()), tmpDir)
        } finally {
            tmpDir.deleteRecursively()
        }
    }

    @Test(expected = SecurityException::class)
    fun rejectsAbsolutePathEntry() {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            zos.putNextEntry(ZipEntry("/etc/passwd"))
            zos.write("bad".toByteArray())
            zos.closeEntry()
        }
        val tmpDir = File("build/tmp_zip_abs_test").apply { mkdirs() }
        try {
            ThemePackManager.extractZipSafely(ByteArrayInputStream(baos.toByteArray()), tmpDir)
        } finally {
            tmpDir.deleteRecursively()
        }
    }

    @Test
    fun exportExcludesPlacedAndWeatherCacheAndRenderCache() {
        val filesDir = File("build/tmp_zip_export_test").apply {
            deleteRecursively()
            mkdirs()
        }
        try {
            File(filesDir, "configs").mkdirs()
            File(filesDir, "configs/widgets.json").writeText("{}")
            File(filesDir, "configs/placed.json").writeText("{\"secret\":true}")
            File(filesDir, "configs/weather_cache.json").writeText("{}")
            File(filesDir, "render_cache").mkdirs()
            File(filesDir, "render_cache/w1_land.png").writeText("png")

            val outZip = ByteArrayOutputStream()
            ThemePackManager.exportToStream(filesDir, outZip)

            val extractDir = File(filesDir, "extracted").apply { mkdirs() }
            ThemePackManager.extractZipSafely(ByteArrayInputStream(outZip.toByteArray()), extractDir)

            assertTrue(File(extractDir, "manifest.json").exists())
            assertTrue(File(extractDir, "configs/widgets.json").exists())
            assertFalse(File(extractDir, "configs/placed.json").exists())
            assertFalse(File(extractDir, "configs/weather_cache.json").exists())
            assertFalse(File(extractDir, "render_cache/w1_land.png").exists())
        } finally {
            filesDir.deleteRecursively()
        }
    }
}
