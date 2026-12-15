package com.folio.feature.settings

import java.io.File
import kotlin.io.path.createTempDirectory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CacheStorageManagerTest {

    @Test
    fun orphanCalculationAndCleanupProtectActiveDraftMedia() {
        val root = createTempDirectory("folio_cache_test").toFile()
        try {
            val composerDir = File(root, "composer_media").apply { mkdirs() }
            val activeFile = File(composerDir, "draft_active.jpg").apply {
                writeBytes(ByteArray(2048) { 1 })
            }
            val orphanFile = File(composerDir, "orphan_temp.jpg").apply {
                writeBytes(ByteArray(4096) { 2 })
            }

            val activePaths = setOf(activeFile.absolutePath)
            val orphanSize = CacheStorageManager.orphanFilesSize(composerDir, activePaths)
            assertEquals(4096L, orphanSize)

            val freed = CacheStorageManager.deleteOrphanFiles(composerDir, activePaths)
            assertEquals(4096L, freed)
            assertTrue(activeFile.exists())
            assertFalse(orphanFile.exists())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun formatBytesHandlesZeroKbMbGb() {
        assertEquals("0 B", CacheStorageManager.formatBytes(0L))
        assertEquals("512 B", CacheStorageManager.formatBytes(512L))
        assertEquals("1.5 KB", CacheStorageManager.formatBytes(1536L))
        assertEquals("12.5 MB", CacheStorageManager.formatBytes((12.5 * 1024 * 1024).toLong()))
    }
}
