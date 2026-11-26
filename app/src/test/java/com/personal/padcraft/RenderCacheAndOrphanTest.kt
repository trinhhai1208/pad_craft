package com.personal.padcraft

import com.personal.padcraft.data.storage.AssetFileStore
import com.personal.padcraft.system.widget.RenderCacheProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class RenderCacheAndOrphanTest {

    @Test
    fun pruneKeepsNewestVersionsByFileNameNotTimestamp() {
        val names = listOf(
            "w5_dial_100_aaa.png",
            "w5_dial_300_bbb.png",
            "w5_dial_200_ccc.png",
            "w5_hour_50_ddd.png",
            "w55_dial_1_eee.png"
        )
        val pruned = RenderCacheProvider.filesToPrune(names, "w5_dial_", keepLatest = 2)
        assertEquals(listOf("w5_dial_100_aaa.png"), pruned)
    }

    @Test
    fun cleanOrphanAssetsNeverDeletesFreshUnsavedImport() {
        val filesDir = File("build/tmp_orphan_test").apply {
            deleteRecursively()
            mkdirs()
        }
        try {
            val store = AssetFileStore(filesDir)
            store.mediaDir.mkdirs()
            val orphan = File(store.mediaDir, "bg_old.webp").apply { writeText("x") }
            val referenced = File(store.mediaDir, "bg_used.webp").apply { writeText("x") }
            // Imported in this session but its template is not saved yet (race with "delete template").
            val fresh = File(store.mediaDir, "sticker_new.webp").apply { writeText("x") }
            store.markImported("media/sticker_new.webp")

            val deleted = store.cleanOrphanAssets(setOf("media/bg_used.webp"))
            assertEquals(1, deleted)
            assertFalse(orphan.exists())
            assertTrue(referenced.exists())
            assertTrue(fresh.exists())
        } finally {
            filesDir.deleteRecursively()
        }
    }
}
