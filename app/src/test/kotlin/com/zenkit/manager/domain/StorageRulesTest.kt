package com.zenkit.manager.domain

import com.zenkit.manager.domain.model.FileRecord
import com.zenkit.manager.domain.model.ScanLimits
import com.zenkit.manager.domain.model.ScanMode
import com.zenkit.manager.domain.model.SkippedReason
import com.zenkit.manager.domain.model.StorageCategory
import com.zenkit.manager.domain.model.StorageRules
import com.zenkit.manager.domain.model.StorageScanResult
import com.zenkit.manager.domain.model.StorageVolumeSummary
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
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
    fun trashDirectoryIsProtectedFromScanAndCleanup() {
        assertEquals(".zenkit-trash", StorageRules.TRASH_DIR_NAME)
        assertTrue(StorageRules.isProtectedTopLevel(StorageRules.TRASH_DIR_NAME))
        assertTrue(StorageRules.isProtectedTopLevel(StorageRules.TRASH_DIR_NAME.uppercase()))
        assertEquals(
            SkippedReason.PROTECTED,
            StorageRules.scanSkipReason(root, "$root/${StorageRules.TRASH_DIR_NAME}"),
        )
        assertEquals(
            SkippedReason.PROTECTED,
            StorageRules.scanSkipReason(root, "$root/${StorageRules.TRASH_DIR_NAME}/1700000000000"),
        )
        // 只有根目录下的回收站受保护，普通目录里同名文件夹照常扫描。
        assertNull(StorageRules.scanSkipReason(root, "$root/Download/${StorageRules.TRASH_DIR_NAME}"))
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
        val files = (1..250).map { file("$root/f$it.bin", StorageRules.LARGE_FILE_THRESHOLD_BYTES + it) }
        val large = StorageRules.largeFiles(files)
        assertEquals(StorageRules.MAX_LARGE_FILES, large.size)
        assertEquals(250, large.first().sizeBytes - StorageRules.LARGE_FILE_THRESHOLD_BYTES)
    }

    @Test
    fun largeFilesSupportsCustomLimit() {
        val files = (1..5).map { file("$root/f$it.bin", 1000L + it) }
        assertEquals(2, StorageRules.largeFiles(files, threshold = 0L, limit = 2).size)
        assertEquals(listOf("f5.bin", "f4.bin"), StorageRules.largeFiles(files, threshold = 0L, limit = 2).map { it.name })
        assertTrue(StorageRules.largeFiles(files, threshold = 0L, limit = 0).isEmpty())
        assertTrue(StorageRules.largeFiles(files, threshold = 0L, limit = -3).isEmpty())
    }

    @Test
    fun scanLimitsEnhancedRaisesDefaultsAboveStandard() {
        val standard = ScanLimits.STANDARD
        val enhanced = ScanLimits.ENHANCED
        assertEquals(200_000, enhanced.maxScannedFiles)
        assertEquals(40_000, enhanced.maxFilesKept)
        assertEquals(200, enhanced.maxLargeFiles)
        assertEquals(50, enhanced.maxCacheSuggestions)
        assertEquals(100, enhanced.maxEmptyDirSuggestions)
        assertEquals(32, enhanced.maxScanDepth)
        assertEquals(80_000, standard.maxScannedFiles)
        assertEquals(20_000, standard.maxFilesKept)
        assertEquals(100, standard.maxLargeFiles)
        assertEquals(30, standard.maxCacheSuggestions)
        assertEquals(50, standard.maxEmptyDirSuggestions)
        assertEquals(24, standard.maxScanDepth)
        assertTrue(enhanced.maxScannedFiles > standard.maxScannedFiles)
        assertTrue(enhanced.maxFilesKept > standard.maxFilesKept)
        assertTrue(enhanced.maxLargeFiles > standard.maxLargeFiles)
        assertTrue(enhanced.maxCacheSuggestions > standard.maxCacheSuggestions)
        assertTrue(enhanced.maxEmptyDirSuggestions > standard.maxEmptyDirSuggestions)
        assertTrue(enhanced.maxScanDepth > standard.maxScanDepth)
        assertEquals(enhanced, ScanLimits())
    }

    @Test
    fun storageRuleConstantsMatchEnhancedLimitsAndScanModeMapsPresets() {
        assertEquals(ScanLimits.ENHANCED.maxScannedFiles, StorageRules.MAX_SCANNED_FILES)
        assertEquals(ScanLimits.ENHANCED.maxFilesKept, StorageRules.MAX_FILES_KEPT)
        assertEquals(ScanLimits.ENHANCED.maxLargeFiles, StorageRules.MAX_LARGE_FILES)
        assertEquals(ScanLimits.ENHANCED.maxCacheSuggestions, StorageRules.MAX_CACHE_SUGGESTIONS)
        assertEquals(ScanLimits.ENHANCED.maxEmptyDirSuggestions, StorageRules.MAX_EMPTY_DIR_SUGGESTIONS)
        assertEquals(ScanLimits.ENHANCED.maxScanDepth, StorageRules.MAX_SCAN_DEPTH)
        assertEquals(ScanLimits.STANDARD, ScanMode.STANDARD.limits)
        assertEquals(ScanLimits.ENHANCED, ScanMode.ENHANCED.limits)
    }

    @Test
    fun scanLimitsRejectNonPositiveValues() {
        assertFailsWith<IllegalArgumentException> { ScanLimits(maxScannedFiles = 0) }
        assertFailsWith<IllegalArgumentException> { ScanLimits(maxFilesKept = -1) }
        assertFailsWith<IllegalArgumentException> { ScanLimits(maxLargeFiles = 0) }
        assertFailsWith<IllegalArgumentException> { ScanLimits(maxCacheSuggestions = 0) }
        assertFailsWith<IllegalArgumentException> { ScanLimits(maxEmptyDirSuggestions = -2) }
        assertFailsWith<IllegalArgumentException> { ScanLimits(maxScanDepth = 0) }
        val tiny = ScanLimits(1, 1, 1, 1, 1, 1)
        assertEquals(1, tiny.maxScanDepth)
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
    fun resolveRootMatchesLongestRootAndFallsBackToFirstOnTie() {
        val card = "/storage/9C33-6BBD"
        val roots = listOf(root, card)
        assertEquals(root, StorageRules.resolveRoot(roots, "$root/DCIM/a.jpg"))
        assertEquals(card, StorageRules.resolveRoot(roots, "$card/DCIM/a.jpg"))
        assertEquals(card, StorageRules.resolveRoot(roots, card))
        assertNull(StorageRules.resolveRoot(roots, "/data/local/tmp/a.txt"))
        assertNull(StorageRules.resolveRoot(emptyList(), "$root/a.jpg"))

        // 前缀相近的两个卷：取匹配更长的一个。
        val nested = listOf("/storage", "/storage/emulated/0")
        assertEquals("/storage/emulated/0", StorageRules.resolveRoot(nested, "$root/a.jpg"))
        assertEquals("/storage", StorageRules.resolveRoot(nested, "/storage/other/a.jpg"))
        // 并列（同一路径重复出现）时取靠前的。
        assertEquals("$root/", StorageRules.resolveRoot(listOf("$root/", root), "$root/a.jpg"))
    }

    @Test
    fun relativeToAnyRootAndGroupByOwnerRootHandleMultipleVolumes() {
        val card = "/storage/9C33-6BBD"
        val roots = listOf(root, card)
        assertEquals("DCIM/a.jpg", StorageRules.relativeToAnyRoot(roots, "$card/DCIM/a.jpg"))
        assertEquals("", StorageRules.relativeToAnyRoot(roots, card))
        assertNull(StorageRules.relativeToAnyRoot(roots, "/data/local/a.jpg"))

        val files = listOf("$root/a.jpg", "$card/b.jpg", "$card/DCIM/c.jpg", "/data/local/d.jpg")
        val grouped = StorageRules.groupByOwnerRoot(root, roots, files) { it }
        assertEquals(2, grouped.size)
        assertEquals(root, grouped[0].first)
        assertEquals(listOf("$root/a.jpg", "/data/local/d.jpg"), grouped[0].second)
        assertEquals(card, grouped[1].first)
        assertEquals(listOf("$card/b.jpg", "$card/DCIM/c.jpg"), grouped[1].second)

        // 卷列表为空时全部归入主卷。
        val fallback = StorageRules.groupByOwnerRoot(root, emptyList(), files) { it }
        assertEquals(1, fallback.size)
        assertEquals(root, fallback[0].first)
        assertEquals(files, fallback[0].second)
        assertTrue(StorageRules.groupByOwnerRoot(root, roots, emptyList<String>()) { it }.isEmpty())
    }

    @Test
    fun groupByDirectorySupportsMultipleRoots() {
        val card = "/storage/9C33-6BBD"
        val files = listOf(
            file("$root/DCIM/a.jpg", 100),
            file("$card/DCIM/b.jpg", 300),
            file("$card/root.jpg", 50),
        )
        val groups = StorageRules.groupByDirectory(files, listOf(root, card))
        assertEquals(
            listOf("$card/DCIM", "$root/DCIM", card),
            groups.map { it.directory.path },
        )
        assertEquals(listOf("b.jpg"), groups[0].files.map { it.name })
        assertEquals(listOf("a.jpg"), groups[1].files.map { it.name })
        assertEquals(listOf("root.jpg"), groups[2].files.map { it.name })
        assertEquals(groups, StorageRules.groupByDirectory(files, listOf(root, card)))
    }

    @Test
    fun scanResultResolvesOwningRootAndDefaultsToSinglePrimaryRoot() {
        val card = "/storage/9C33-6BBD"
        val single = StorageScanResult(
            rootPath = root,
            totalBytes = 0L,
            totalFiles = 0,
            categories = emptyList(),
            largeFiles = emptyList(),
            emptyDirs = emptyList(),
            cacheDirs = emptyList(),
            truncated = false,
            scannedAtMillis = 1L,
        )
        assertEquals(listOf(root), single.effectiveRoots)
        assertEquals(root, single.rootFor("$card/a.jpg"))
        assertEquals(root, single.rootFor("$root/a.jpg"))

        val multi = single.copy(
            rootPaths = listOf(root, card),
            volumes = listOf(
                StorageVolumeSummary(root, 100L, 1, removable = false),
                StorageVolumeSummary(card, 200L, 2, removable = true),
            ),
        )
        assertEquals(listOf(root, card), multi.effectiveRoots)
        assertEquals(root, multi.rootFor("$root/a.jpg"))
        assertEquals(card, multi.rootFor("$card/DCIM/b.jpg"))
        assertEquals(root, multi.rootFor("/data/local/tmp/a.txt"))
        assertEquals(listOf(root), multi.copy(rootPaths = emptyList()).effectiveRoots)
        assertEquals(card, multi.volumes[1].rootPath)
        assertTrue(multi.volumes[1].removable)
        assertFalse(multi.volumes[0].removable)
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
