package com.zenkit.manager.domain

import com.zenkit.manager.domain.model.FileRecord
import com.zenkit.manager.domain.model.SkippedReason
import com.zenkit.manager.domain.model.StorageRules
import com.zenkit.manager.domain.model.StorageCategory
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
}
