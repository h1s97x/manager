package com.zenkit.manager.domain

import com.zenkit.manager.domain.model.FileRecord
import com.zenkit.manager.domain.model.SkippedReason
import com.zenkit.manager.domain.model.StorageRules
import com.zenkit.manager.domain.model.StorageCategory
import com.zenkit.manager.domain.model.StorageScanResult
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class StorageRulesTest {
    private val root = "/storage/emulated/0"

    private fun file(path: String, size: Long, category: StorageCategory = StorageRules.classify(path)) =
        FileRecord(
            path = path,
            name = path.substringAfterLast('/'),
            sizeBytes = size,
            lastModified = 100L,
            category = category,
        )

    @Test
    fun resolvesRelativePathsAndRejectsOutsiders() {
        assertEquals("DCIM/a.jpg", StorageRules.relativeTo(root, "$root/DCIM/a.jpg"))
        assertEquals("", StorageRules.relativeTo(root, root))
        assertNull(StorageRules.relativeTo(root, "/storage/emulated/0/../secret"))
        assertNull(StorageRules.relativeTo(root, "/storage/emulated/1/a.jpg"))
        assertNull(StorageRules.relativeTo("/", "/a.jpg"))
        assertEquals(listOf("DCIM", "Camera", "a.jpg"), StorageRules.relativeSegments(root, "$root/DCIM/Camera/a.jpg"))
        assertNull(StorageRules.relativeSegments(root, "/sdcard/a.jpg"))
        assertTrue(StorageRules.isInsideRoot(root, "$root/a.txt"))
        assertFalse(StorageRules.isInsideRoot(root, "/data/local/tmp/a.txt"))
    }

    @Test
    fun recognizesProtectedTopLevelAndCacheDirectoryNames() {
        assertTrue(StorageRules.isProtectedTopLevel("Android"))
        assertTrue(StorageRules.isProtectedTopLevel("LOST.DIR"))
        assertTrue(StorageRules.isProtectedTopLevel(".android_secure"))
        assertFalse(StorageRules.isProtectedTopLevel("Download"))

        assertTrue(StorageRules.isCacheDirName(".cache"))
        assertTrue(StorageRules.isCacheDirName("Temp"))
        assertTrue(StorageRules.isCacheDirName("thumbnails"))
        assertFalse(StorageRules.isCacheDirName("Pictures"))
    }

    @Test
    fun skipReasonClassifiesPaths() {
        assertNull(StorageRules.scanSkipReason(root, "$root/DCIM/a.jpg"))
        assertEquals(SkippedReason.OUTSIDE_ROOT, StorageRules.scanSkipReason(root, "/data/a.jpg"))
        assertEquals(SkippedReason.INVALID_PATH, StorageRules.scanSkipReason(root, root))
        assertEquals(SkippedReason.INVALID_PATH, StorageRules.scanSkipReason(root, "$root/../etc/passwd"))
        assertEquals(SkippedReason.PROTECTED, StorageRules.scanSkipReason(root, "$root/Android/data/a.bin"))
        assertEquals(SkippedReason.PROTECTED, StorageRules.scanSkipReason(root, "$root/Android/obb/a.bin"))
        assertEquals(SkippedReason.CACHE, StorageRules.scanSkipReason(root, "$root/DCIM/.thumbnails/t.jpg"))
        assertEquals(SkippedReason.CACHE, StorageRules.scanSkipReason(root, "$root/app/cache/tmp.bin"))
    }

    @Test
    fun summarizesAllCategoriesInEnumOrder() {
        val files = listOf(
            file("$root/a.jpg", 100),
            file("$root/b.png", 50),
            file("$root/c.mp4", 300),
            file("$root/d.pdf", 20),
        )
        val summaries = StorageRules.summarize(files)
        assertEquals(StorageCategory.entries, summaries.map { it.category })
        val byCategory = summaries.associateBy { it.category }
        assertEquals(150, byCategory.getValue(StorageCategory.IMAGES).sizeBytes)
        assertEquals(2, byCategory.getValue(StorageCategory.IMAGES).fileCount)
        assertEquals(300, byCategory.getValue(StorageCategory.VIDEOS).sizeBytes)
        assertEquals(0, byCategory.getValue(StorageCategory.AUDIOS).sizeBytes)
        assertEquals(0, byCategory.getValue(StorageCategory.AUDIOS).fileCount)
        assertEquals(20, byCategory.getValue(StorageCategory.DOCUMENTS).sizeBytes)
    }

    @Test
    fun picksLargeFilesSortedBySizeWithLimit() {
        val threshold = 100L
        val files = listOf(
            file("$root/small.bin", 99),
            file("$root/exact.bin", 100),
            file("$root/large.bin", 500),
            file("$root/large2.bin", 300),
        )
        val large = StorageRules.largeFiles(files, threshold)
        assertEquals(listOf("large.bin", "large2.bin", "exact.bin"), large.map { it.name })
    }

    @Test
    fun largeFileListCapsAtMax() {
        val files = (1..150).map { file("$root/f$it.bin", StorageRules.LARGE_FILE_THRESHOLD_BYTES + it) }
        val large = StorageRules.largeFiles(files)
        assertEquals(StorageRules.MAX_LARGE_FILES, large.size)
        assertEquals(150, large.first().sizeBytes - StorageRules.LARGE_FILE_THRESHOLD_BYTES)
    }

    @Test
    fun groupsFilesByParentDirectory() {
        val files = listOf(
            file("$root/DCIM/Camera/a.jpg", 100),
            file("$root/DCIM/Camera/b.jpg", 300),
            file("$root/Pictures/c.jpg", 50),
        )
        val groups = StorageRules.groupByDirectory(files, root)
        assertEquals(2, groups.size)
        assertEquals("Camera", groups[0].directory.name)
        assertEquals(400, groups[0].totalBytes)
        assertEquals(listOf("b.jpg", "a.jpg"), groups[0].files.map { it.name })
        assertEquals("Pictures", groups[1].directory.name)
    }

    @Test
    fun normalizesBackslashesAndTrailingSlashes() {
        assertEquals("a/b/c", StorageRules.normalizePath("a\\b\\c/"))
        assertEquals(root, StorageRules.normalizePath("$root//"))
        assertEquals("DCIM/a.jpg", StorageRules.relativeTo("/storage/emulated/0/", "/storage/emulated/0/DCIM/a.jpg"))
    }

    @Test
    fun classifyTrimsWhitespaceAndHandlesHiddenAndMultiExtension() {
        assertEquals(StorageCategory.IMAGES, StorageRules.classify(" photo.JPG "))
        assertEquals(StorageCategory.DOCUMENTS, StorageRules.classify("A.B.PDF"))
        assertEquals(StorageCategory.OTHER, StorageRules.classify(".jpg"))
        assertEquals(StorageCategory.OTHER, StorageRules.classify("archive.tar.gz"))
    }

    @Test
    fun protectsCaseInsensitiveTopLevelButNotSimilarNames() {
        assertTrue(StorageRules.isProtectedTopLevel("ANDROID"))
        assertTrue(StorageRules.isProtectedTopLevel(".Android_Secure"))
        assertTrue(StorageRules.isProtectedTopLevel(".android_secure_backup"))
        assertFalse(StorageRules.isProtectedTopLevel("Androidx"))
        assertTrue(StorageRules.isCacheDirName("CACHE"))
        assertTrue(StorageRules.isCacheDirName("Temp"))
        assertFalse(StorageRules.isCacheDirName("Temporary"))
        assertNull(StorageRules.scanSkipReason(root, "$root/Androidx/a.txt"))
        assertNull(StorageRules.scanSkipReason(root, "$root/a.txt"))
    }

    @Test
    fun summarizeEmptyListReturnsZeroForEveryCategory() {
        val summaries = StorageRules.summarize(emptyList())
        assertEquals(StorageCategory.entries, summaries.map { it.category })
        assertTrue(summaries.all { it.sizeBytes == 0L && it.fileCount == 0 })
    }

    @Test
    fun largeFilesTieBreaksByNameAndHandlesEmptyList() {
        assertTrue(StorageRules.largeFiles(emptyList()).isEmpty())
        val files = listOf(
            file("$root/b.bin", 500),
            file("$root/A.bin", 500),
            file("$root/c.bin", 499),
        )
        val large = StorageRules.largeFiles(files, threshold = 500)
        assertEquals(listOf("A.bin", "b.bin"), large.map { it.name })
    }

    @Test
    fun groupByDirectorySortsByTotalThenPathAndUsesLatestModified() {
        val files = listOf(
            FileRecord("$root/Pictures/a.jpg", "a.jpg", 100, 10L, StorageCategory.IMAGES),
            FileRecord("$root/DCIM/b.jpg", "b.jpg", 100, 30L, StorageCategory.IMAGES),
            FileRecord("$root/DCIM/c.jpg", "c.jpg", 50, 20L, StorageCategory.IMAGES),
            FileRecord("$root/root.jpg", "root.jpg", 10, 5L, StorageCategory.IMAGES),
        )
        val groups = StorageRules.groupByDirectory(files, root)
        assertEquals(listOf("$root/DCIM", "$root/Pictures", root), groups.map { it.directory.path })
        assertEquals(150, groups[0].totalBytes)
        assertEquals(30L, groups[0].directory.lastModified)
        assertEquals(5L, groups[2].directory.lastModified)
        assertEquals(listOf("b.jpg", "c.jpg"), groups[0].files.map { it.name })
    }

    @Test
    fun selectFileRecordsKeepsLargestWithDeterministicTieBreak() {
        assertTrue(StorageRules.selectFileRecords(emptyList()).isEmpty())
        assertTrue(StorageRules.selectFileRecords(listOf(file("$root/a.bin", 100)), limit = 0).isEmpty())
        assertTrue(StorageRules.selectFileRecords(listOf(file("$root/a.bin", 100)), limit = -1).isEmpty())

        val files = listOf(
            file("$root/b.bin", 100),
            file("$root/A.bin", 500),
            file("$root/a.bin", 100),
            file("$root/c.bin", 300),
            file("$root/d.bin", 100),
        )
        assertEquals(
            listOf("A.bin", "c.bin", "a.bin", "b.bin", "d.bin"),
            StorageRules.selectFileRecords(files, limit = 10).map { it.name },
        )

        val top = StorageRules.selectFileRecords(files, limit = 3)
        assertEquals(listOf("A.bin", "c.bin", "a.bin"), top.map { it.name })

        val topWithPathTie = StorageRules.selectFileRecords(
            listOf(
                FileRecord("$root/dir1/same.bin", "same.bin", 100, 1L, StorageCategory.OTHER),
                FileRecord("$root/dir2/same.bin", "same.bin", 100, 1L, StorageCategory.OTHER),
            ),
            limit = 1,
        )
        assertEquals("$root/dir1/same.bin", topWithPathTie.single().path)
    }

    @Test
    fun filesInFiltersCategoryAndSortsBySizeThenNameIgnoringCase() {
        val result = StorageScanResult(
            rootPath = root,
            totalBytes = 1100L,
            totalFiles = 5,
            categories = emptyList(),
            largeFiles = emptyList(),
            emptyDirs = emptyList(),
            cacheDirs = emptyList(),
            truncated = false,
            scannedAtMillis = 1L,
            files = listOf(
                FileRecord("$root/b.JPG", "b.JPG", 100L, 1L, StorageCategory.IMAGES),
                FileRecord("$root/a.jpg", "a.jpg", 100L, 1L, StorageCategory.IMAGES),
                FileRecord("$root/big.jpg", "big.jpg", 300L, 1L, StorageCategory.IMAGES),
                FileRecord("$root/v.mp4", "v.mp4", 500L, 1L, StorageCategory.VIDEOS),
                FileRecord("$root/c.png", "c.png", 100L, 1L, StorageCategory.IMAGES),
            ),
        )
        assertEquals(
            listOf("big.jpg", "a.jpg", "b.JPG", "c.png"),
            result.filesIn(StorageCategory.IMAGES).map { it.name },
        )
        assertEquals(listOf("v.mp4"), result.filesIn(StorageCategory.VIDEOS).map { it.name })
        assertTrue(result.filesIn(StorageCategory.AUDIOS).isEmpty())
        assertTrue(result.copy(files = emptyList()).filesIn(StorageCategory.IMAGES).isEmpty())
    }
}
