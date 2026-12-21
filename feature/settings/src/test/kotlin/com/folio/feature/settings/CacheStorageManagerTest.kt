package com.folio.feature.settings

import com.folio.core.database.CacheSizeLimit
import java.io.File
import kotlin.io.path.createTempDirectory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CacheStorageManagerTest {

    @Test
    fun orphanCalculationAndCleanupProtectActiveDraftMediaNomediaAndRespectAge() {
        val root = createTempDirectory("folio_cache_test").toFile()
        try {
            val composerDir = File(root, CacheStorageManager.COMPOSER_DRAFTS_DIR).apply { mkdirs() }
            val nomedia = File(composerDir, ".nomedia").apply { writeBytes(ByteArray(0)) }
            val activeFile = File(composerDir, "draft_active.jpg").apply {
                writeBytes(ByteArray(2048) { 1 })
                setLastModified(1_000L)
            }
            val oldOrphan = File(composerDir, "orphan_old.jpg").apply {
                writeBytes(ByteArray(4096) { 2 })
                setLastModified(1_000L)
            }
            val freshOrphan = File(composerDir, "orphan_fresh.jpg").apply {
                writeBytes(ByteArray(1024) { 3 })
                setLastModified(9_500_000L)
            }

            val activePaths = setOf(activeFile.absolutePath)
            val orphanSize = CacheStorageManager.orphanFilesSize(composerDir, activePaths)
            assertEquals(5120L, orphanSize)

            // Auto maintenance pass with 1h minAge deletes only oldOrphan.
            val autoFreed = CacheStorageManager.deleteOrphanFiles(
                composerDir = composerDir,
                activeDraftMediaPaths = activePaths,
                minAgeMs = CacheStorageManager.COMPOSER_ORPHAN_MIN_AGE_MS,
                nowMs = 10_000_000L,
            )
            assertEquals(4096L, autoFreed)
            assertTrue(nomedia.exists())
            assertTrue(activeFile.exists())
            assertFalse(oldOrphan.exists())
            assertTrue(freshOrphan.exists())

            // Manual cleanup (minAgeMs = 0L) deletes freshOrphan while still protecting activeFile & .nomedia.
            val manualFreed = CacheStorageManager.deleteOrphanFiles(composerDir, activePaths, minAgeMs = 0L)
            assertEquals(1024L, manualFreed)
            assertTrue(nomedia.exists())
            assertTrue(activeFile.exists())
            assertFalse(freshOrphan.exists())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun trimDirectoryLruEvictsOldestFilesDownToTargetAndPreservesNomedia() {
        val root = createTempDirectory("folio_lru_test").toFile()
        try {
            val dir = File(root, CacheStorageManager.LONG_IMAGE_CACHE_DIR).apply { mkdirs() }
            val nomedia = File(dir, ".nomedia").apply { writeBytes(ByteArray(0)) }
            val oldest = File(dir, "a.img").apply {
                writeBytes(ByteArray(40))
                setLastModified(1_000L)
            }
            val middle = File(dir, "b.img").apply {
                writeBytes(ByteArray(40))
                setLastModified(2_000L)
            }
            val newest = File(dir, "c.img").apply {
                writeBytes(ByteArray(40))
                setLastModified(3_000L)
            }

            // Under limit: untouched.
            assertEquals(0L, CacheStorageManager.trimDirectoryLru(dir, maxBytes = 120L, targetBytes = 96L))
            assertTrue(oldest.exists() && middle.exists() && newest.exists())

            // Over limit (120 > 100): evict oldest until <= 80 -> deletes oldest (remaining 80).
            val freed = CacheStorageManager.trimDirectoryLru(dir, maxBytes = 100L, targetBytes = 80L)
            assertEquals(40L, freed)
            assertTrue(nomedia.exists())
            assertFalse(oldest.exists())
            assertTrue(middle.exists())
            assertTrue(newest.exists())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun pruneTransientDirEnforcesExpiryByteCapAndRecentGuard() {
        val root = createTempDirectory("folio_transient_test").toFile()
        try {
            val dir = File(root, CacheStorageManager.SHARED_MEDIA_DIR).apply { mkdirs() }
            val nowMs = 100_000_000L
            val expired = File(dir, "expired.jpg").apply {
                writeBytes(ByteArray(50))
                setLastModified(nowMs - CacheStorageManager.SHARED_MEDIA_MAX_AGE_MS - 1_000L)
            }
            val olderMid = File(dir, "older_mid.jpg").apply {
                writeBytes(ByteArray(50))
                setLastModified(nowMs - 10L * 60L * 1000L)
            }
            val recentActive = File(dir, "recent_active.jpg").apply {
                writeBytes(ByteArray(50))
                setLastModified(nowMs - 60L * 1000L)
            }

            // First: expired is deleted; remaining = 100 bytes (> 80 maxBytes); olderMid is evicted; recentActive is guarded!
            val freed = CacheStorageManager.pruneTransientDir(
                dir = dir,
                nowMs = nowMs,
                maxAgeMs = CacheStorageManager.SHARED_MEDIA_MAX_AGE_MS,
                recentGuardMs = CacheStorageManager.SHARED_MEDIA_RECENT_GUARD_MS,
                maxBytes = 80L,
                targetBytes = 40L,
            )
            assertEquals(100L, freed)
            assertFalse(expired.exists())
            assertFalse(olderMid.exists())
            assertTrue(recentActive.exists())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun imageCacheDirSizeExcludesCoilJournalAndNomedia() {
        val root = createTempDirectory("folio_coil_size_test").toFile()
        try {
            val dir = File(root, CacheStorageManager.COIL_IMAGE_CACHE_DIR).apply { mkdirs() }
            File(dir, "journal").writeBytes(ByteArray(256))
            File(dir, "journal.tmp").writeBytes(ByteArray(128))
            File(dir, "journal.bkp").writeBytes(ByteArray(64))
            File(dir, ".nomedia").writeBytes(ByteArray(16))
            File(dir, "entry_0.0").writeBytes(ByteArray(1024))
            assertEquals(1024L, CacheStorageManager.imageCacheDirSize(dir))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun cacheSizeLimitComputesSubQuotasCorrectly() {
        val mb = 1024L * 1024L
        assertEquals(75L * mb, CacheSizeLimit.MB_100.coilDiskCacheBytes)
        assertEquals(25L * mb, CacheSizeLimit.MB_100.longImageMaxBytes)
        assertEquals(20L * mb, CacheSizeLimit.MB_100.longImageTargetBytes)
        assertEquals(64L * mb, CacheSizeLimit.MB_100.webCacheHighWaterBytes)

        assertEquals((250L * mb * 0.75).toLong(), CacheSizeLimit.MB_250.coilDiskCacheBytes)
        assertEquals((250L * mb * 0.25).toLong(), CacheSizeLimit.MB_250.longImageMaxBytes)
        assertEquals((250L * mb * 0.35).toLong(), CacheSizeLimit.MB_250.webCacheHighWaterBytes)

        assertEquals((500L * mb * 0.75).toLong(), CacheSizeLimit.MB_500.coilDiskCacheBytes)
        assertEquals(768L * mb, CacheSizeLimit.GB_1.coilDiskCacheBytes)

        assertFalse(CacheSizeLimit.MANUAL_ONLY.isAutoManaged)
        assertEquals(2L * 1024L * mb, CacheSizeLimit.MANUAL_ONLY.coilDiskCacheBytes)
        assertEquals(Long.MAX_VALUE, CacheSizeLimit.MANUAL_ONLY.longImageMaxBytes)
        assertEquals(Long.MAX_VALUE, CacheSizeLimit.MANUAL_ONLY.webCacheHighWaterBytes)
    }

    @Test
    fun formatBytesHandlesZeroKbMbGb() {
        assertEquals("0 B", CacheStorageManager.formatBytes(0L))
        assertEquals("512 B", CacheStorageManager.formatBytes(512L))
        assertEquals("1.5 KB", CacheStorageManager.formatBytes(1536L))
        assertEquals("12.5 MB", CacheStorageManager.formatBytes((12.5 * 1024 * 1024).toLong()))
    }
}
