package com.zenkit.manager.domain

import com.zenkit.manager.domain.model.ScanLimits
import com.zenkit.manager.domain.model.StorageCategory
import com.zenkit.manager.domain.model.StorageRoot
import com.zenkit.manager.domain.model.StorageRules
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class StorageTreeScannerTest {
    private val generous = ScanLimits(
        maxScannedFiles = 1000,
        maxFilesKept = 100,
        maxLargeFiles = 100,
        maxCacheSuggestions = 100,
        maxEmptyDirSuggestions = 100,
        maxScanDepth = 20,
    )

    private fun withDirs(count: Int, block: (List<File>) -> Unit) {
        val dirs = (1..count).map { Files.createTempDirectory("zenkit-tree-$it-").toFile() }
        try {
            block(dirs)
        } finally {
            dirs.forEach { it.deleteRecursively() }
        }
    }

    private fun write(root: File, relative: String, bytes: Int) {
        val file = File(root, relative)
        file.parentFile?.mkdirs()
        file.writeBytes(ByteArray(bytes) { 1 })
    }

    private fun path(root: File, relative: String): String = File(root, relative).absolutePath

    private fun rootPath(root: File): String = StorageRules.normalizePath(root.absolutePath)

    private fun normalize(file: File): String = StorageRules.normalizePath(file.absolutePath)

    @Test
    fun aggregatesMultipleRootsAndBuildsVolumeSummaries() {
        withDirs(2) { (primary, card) ->
            write(primary, "DCIM/a.jpg", 100)
            write(primary, "Download/b.apk", 250)
            write(primary, "Android/hidden.bin", 999)
            write(card, "Music/c.mp3", 300)
            write(card, "DCIM/d.jpg", 50)
            write(card, "LOST.DIR/e.bin", 888)
            write(card, "Android/obb/secret.bin", 777)
            write(card, ".zenkit-trash/x.bin", 700)
            val roots = listOf(
                StorageRoot(rootPath(primary), removable = false),
                StorageRoot(rootPath(card), removable = true),
            )
            val scan = StorageTreeScanner.scan(roots, generous, largeFileThreshold = 200)
            assertEquals(700L, scan.totalBytes)
            assertEquals(4, scan.totalFiles)
            assertFalse(scan.truncated)
            assertEquals(0, scan.unreadableDirs)

            val byCategory = scan.categories.associateBy { it.category }
            assertEquals(StorageCategory.entries, scan.categories.map { it.category })
            assertEquals(150L, byCategory.getValue(StorageCategory.IMAGES).sizeBytes)
            assertEquals(2, byCategory.getValue(StorageCategory.IMAGES).fileCount)
            assertEquals(300L, byCategory.getValue(StorageCategory.AUDIOS).sizeBytes)
            assertEquals(250L, byCategory.getValue(StorageCategory.PACKAGES).sizeBytes)
            assertEquals(1, byCategory.getValue(StorageCategory.AUDIOS).fileCount)
            assertEquals(0L, byCategory.getValue(StorageCategory.VIDEOS).sizeBytes)

            assertEquals(listOf("c.mp3", "b.apk"), scan.largeFiles.map { it.name })
            assertEquals(listOf("c.mp3", "b.apk", "a.jpg", "d.jpg"), scan.files.map { it.name })

            assertEquals(2, scan.volumes.size)
            assertEquals(rootPath(primary), scan.volumes[0].rootPath)
            assertEquals(350L, scan.volumes[0].totalBytes)
            assertEquals(2, scan.volumes[0].totalFiles)
            assertFalse(scan.volumes[0].removable)
            assertEquals(rootPath(card), scan.volumes[1].rootPath)
            assertEquals(350L, scan.volumes[1].totalBytes)
            assertEquals(2, scan.volumes[1].totalFiles)
            assertTrue(scan.volumes[1].removable)
        }
    }

    @Test
    fun collectsCacheDirsAndEmptyDirsAcrossRoots() {
        withDirs(2) { (primary, card) ->
            write(primary, "DCIM/x.jpg", 10)
            write(primary, "Download/cache/one.bin", 120)
            write(primary, "Download/cache/deep/two.bin", 30)
            File(primary, "Download/Empty").mkdirs()
            write(card, "temp/t.bin", 40)
            File(card, "Music/emptycard").mkdirs()
            val roots = listOf(StorageRoot(rootPath(primary)), StorageRoot(rootPath(card), true))
            val scan = StorageTreeScanner.scan(roots, generous)
            assertEquals(listOf("cache", "temp"), scan.cacheDirs.map { it.name })
            assertEquals(150L, scan.cacheDirs[0].sizeBytes)
            assertEquals(2, scan.cacheDirs[0].fileCount)
            assertEquals(path(primary, "Download/cache"), scan.cacheDirs[0].path)
            assertEquals(40L, scan.cacheDirs[1].sizeBytes)
            assertEquals(1, scan.cacheDirs[1].fileCount)
            assertEquals(path(card, "temp"), scan.cacheDirs[1].path)
            assertEquals(
                setOf(path(primary, "Download/Empty"), path(card, "Music/emptycard")),
                scan.emptyDirs.map { it.path }.toSet(),
            )
            // 缓存目录内的文件仍计入总占用与文件数。
            assertEquals(200L, scan.totalBytes)
            assertEquals(4, scan.totalFiles)

            // 顶层空目录不进入建议，避免系统预建目录造成噪音。
            File(primary, "TopLevelEmpty").mkdirs()
            val withTopLevel = StorageTreeScanner.scan(roots, generous)
            assertEquals(2, withTopLevel.emptyDirs.size)
            assertTrue(withTopLevel.emptyDirs.none { it.path.endsWith("TopLevelEmpty") })
        }
    }

    @Test
    fun emptyPrimaryRootIsKeptInVolumesButNotSuggestedAsEmptyDir() {
        withDirs(2) { (primary, other) ->
            write(other, "DCIM/a.jpg", 10)
            val roots = listOf(StorageRoot(rootPath(primary)), StorageRoot(rootPath(other), true))
            val scan = StorageTreeScanner.scan(roots, generous)
            assertEquals(listOf(rootPath(primary), rootPath(other)), scan.volumes.map { it.rootPath })
            assertEquals(0L, scan.volumes[0].totalBytes)
            assertEquals(0, scan.volumes[0].totalFiles)
            assertEquals(10L, scan.volumes[1].totalBytes)
            assertEquals(1, scan.volumes[1].totalFiles)
            assertTrue(scan.emptyDirs.isEmpty())
            assertEquals(0, scan.unreadableDirs)
        }
    }

    @Test
    fun enforcesGlobalFileAndHeapLimitsAcrossRoots() {
        withDirs(2) { (primary, card) ->
            write(primary, "p1.bin", 10)
            write(primary, "p2.bin", 20)
            write(primary, "p3.bin", 30)
            write(card, "c1.bin", 40)
            write(card, "c2.bin", 50)
            val limits = ScanLimits(
                maxScannedFiles = 4,
                maxFilesKept = 2,
                maxLargeFiles = 2,
                maxCacheSuggestions = 5,
                maxEmptyDirSuggestions = 5,
                maxScanDepth = 10,
            )
            val roots = listOf(StorageRoot(rootPath(primary)), StorageRoot(rootPath(card), true))
            val scan = StorageTreeScanner.scan(roots, limits, largeFileThreshold = 25)
            assertEquals(4, scan.totalFiles)
            assertTrue(scan.truncated)
            assertEquals(2, scan.volumes.size)
            assertEquals(3, scan.volumes[0].totalFiles)
            assertEquals(1, scan.volumes[1].totalFiles)
            assertEquals(4, scan.volumes.sumOf { it.totalFiles })
            assertEquals(listOf("c1.bin", "p3.bin"), scan.files.map { it.name })
            assertEquals(listOf("c1.bin", "p3.bin"), scan.largeFiles.map { it.name })
            assertEquals(100L, scan.totalBytes)
        }
    }

    @Test
    fun stopsScanningRemainingRootsOnceLimitReached() {
        withDirs(3) { dirs ->
            val (primary, firstCard, secondCard) = dirs
            write(primary, "p1.bin", 10)
            write(primary, "p2.bin", 20)
            write(primary, "p3.bin", 30)
            write(primary, "p4.bin", 40)
            write(primary, "p5.bin", 50)
            write(firstCard, "c1.bin", 60)
            write(secondCard, "c2.bin", 70)
            val limits = ScanLimits(
                maxScannedFiles = 4,
                maxFilesKept = 10,
                maxLargeFiles = 10,
                maxCacheSuggestions = 5,
                maxEmptyDirSuggestions = 5,
                maxScanDepth = 10,
            )
            val roots = listOf(
                StorageRoot(rootPath(primary)),
                StorageRoot(rootPath(firstCard), true),
                StorageRoot(rootPath(secondCard), true),
            )
            val scan = StorageTreeScanner.scan(roots, limits)
            assertEquals(4, scan.totalFiles)
            assertTrue(scan.truncated)
            assertEquals(listOf(rootPath(primary)), scan.volumes.map { it.rootPath })
            assertEquals(4, scan.volumes[0].totalFiles)
            assertEquals(100L, scan.totalBytes)
        }
    }

    @Test
    fun droppedFilesWhenKeptHeapFullMarksResultTruncated() {
        withDirs(1) { dirs ->
            val primary = dirs[0]
            write(primary, "a.bin", 10)
            write(primary, "b.bin", 30)
            write(primary, "c.bin", 20)
            val limits = ScanLimits(
                maxScannedFiles = 100,
                maxFilesKept = 1,
                maxLargeFiles = 5,
                maxCacheSuggestions = 5,
                maxEmptyDirSuggestions = 5,
                maxScanDepth = 10,
            )
            val scan = StorageTreeScanner.scan(listOf(StorageRoot(rootPath(primary))), limits)
            assertEquals(3, scan.totalFiles)
            assertEquals(60L, scan.totalBytes)
            assertTrue(scan.truncated)
            assertEquals(listOf("b.bin"), scan.files.map { it.name })
        }
    }

    @Test
    fun unreadableRootsAreKeptOnlyForPrimary() {
        withDirs(2) { (primary, card) ->
            write(primary, "a.jpg", 100)
            val missing = File(card.parentFile, "${card.name}-missing")
            val roots = listOf(StorageRoot(rootPath(primary)), StorageRoot(normalize(missing), true))
            val withoutCard = StorageTreeScanner.scan(roots, generous)
            assertEquals(listOf(rootPath(primary)), withoutCard.volumes.map { it.rootPath })
            assertEquals(1, withoutCard.unreadableDirs)
            assertEquals(100L, withoutCard.totalBytes)

            val primaryMissing = listOf(
                StorageRoot(normalize(missing), false),
                StorageRoot(rootPath(card), true),
            )
            val withoutPrimary = StorageTreeScanner.scan(primaryMissing, generous)
            assertEquals(2, withoutPrimary.volumes.size)
            assertEquals(normalize(missing), withoutPrimary.volumes[0].rootPath)
            assertFalse(withoutPrimary.volumes[0].removable)
            assertEquals(0L, withoutPrimary.volumes[0].totalBytes)
            assertEquals(0, withoutPrimary.volumes[0].totalFiles)
            assertEquals(rootPath(card), withoutPrimary.volumes[1].rootPath)
            assertEquals(1, withoutPrimary.unreadableDirs)
        }
    }

    @Test
    fun deduplicatesRootsAndIgnoresNestedCandidates() {
        withDirs(2) { (primary, card) ->
            write(primary, "a.jpg", 10)
            write(card, "b.jpg", 20)
            val roots = listOf(
                StorageRoot(rootPath(primary)),
                StorageRoot(rootPath(primary)),
                StorageRoot(path(primary, "DCIM"), true),
                StorageRoot(rootPath(card), true),
                StorageRoot("${rootPath(card)}/"),
            )
            val scan = StorageTreeScanner.scan(roots, generous)
            assertEquals(listOf(rootPath(primary), rootPath(card)), scan.volumes.map { it.rootPath })
            assertEquals(30L, scan.totalBytes)
            assertEquals(2, scan.totalFiles)
            assertEquals(0, scan.unreadableDirs)
            assertFalse(scan.truncated)
        }
    }

    @Test
    fun emptyRootListReturnsZeroedScan() {
        val scan = StorageTreeScanner.scan(emptyList(), generous)
        assertEquals(0L, scan.totalBytes)
        assertEquals(0, scan.totalFiles)
        assertTrue(scan.volumes.isEmpty())
        assertTrue(scan.files.isEmpty())
        assertTrue(scan.largeFiles.isEmpty())
        assertTrue(scan.emptyDirs.isEmpty())
        assertTrue(scan.cacheDirs.isEmpty())
        assertFalse(scan.truncated)
        assertEquals(0, scan.unreadableDirs)
        assertEquals(StorageCategory.entries, scan.categories.map { it.category })
        assertTrue(scan.categories.all { it.sizeBytes == 0L && it.fileCount == 0 })
    }
}
