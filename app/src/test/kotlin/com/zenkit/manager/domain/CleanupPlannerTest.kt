package com.zenkit.manager.domain

import com.zenkit.manager.domain.model.CacheSuggestion
import com.zenkit.manager.domain.model.CleanItemResult
import com.zenkit.manager.domain.model.CleanItemStatus
import com.zenkit.manager.domain.model.CleanResult
import com.zenkit.manager.domain.model.CleanupItem
import com.zenkit.manager.domain.model.CleanupItemKind
import com.zenkit.manager.domain.model.CleanupPlanner
import com.zenkit.manager.domain.model.CleanupReason
import com.zenkit.manager.domain.model.EmptyDirSuggestion
import com.zenkit.manager.domain.model.FileRecord
import com.zenkit.manager.domain.model.StorageRules
import com.zenkit.manager.domain.model.StorageScanResult
import com.zenkit.manager.domain.model.TrashFailureReason
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CleanupPlannerTest {
    private val root = "/storage/emulated/0"

    private fun file(path: String, size: Long) = FileRecord(
        path = path,
        name = path.substringAfterLast('/'),
        sizeBytes = size,
        lastModified = 100L,
        category = StorageRules.classify(path),
    )

    private fun scan(
        cacheDirs: List<CacheSuggestion> = emptyList(),
        emptyDirs: List<EmptyDirSuggestion> = emptyList(),
        largeFiles: List<FileRecord> = emptyList(),
        files: List<FileRecord> = emptyList(),
    ) = StorageScanResult(
        rootPath = root,
        totalBytes = 0L,
        totalFiles = 0,
        categories = emptyList(),
        largeFiles = largeFiles,
        emptyDirs = emptyDirs,
        cacheDirs = cacheDirs,
        truncated = false,
        scannedAtMillis = 1_000L,
        files = files,
    )

    @Test
    fun itemIdsAreStableAndScopedByKind() {
        assertEquals(
            "CACHE_DIR:$root/App/cache",
            CleanupPlanner.itemId(CleanupItemKind.CACHE_DIR, "$root/App/cache"),
        )
        val path = "$root/Download/x.bin"
        assertEquals(CleanupPlanner.itemId(CleanupItemKind.FILE, path), CleanupPlanner.itemId(CleanupItemKind.FILE, path))
        assertTrue(
            CleanupPlanner.itemId(CleanupItemKind.FILE, path) !=
                CleanupPlanner.itemId(CleanupItemKind.EMPTY_DIR, path),
        )
    }

    @Test
    fun explainsWhatWhereHowMuchAndWhy() {
        val ownCache = CacheSuggestion(
            path = "$root/Android/data/com.zenkit.manager/cache",
            name = "cache",
            sizeBytes = 2_048L,
            fileCount = 12,
            isOwnAppCache = true,
        )
        val namedCache = CacheSuggestion(
            path = "$root/Pictures/.thumbnails",
            name = ".thumbnails",
            sizeBytes = 1_024L,
            fileCount = 4,
            outsideSharedRoot = true,
        )
        val emptyDir = EmptyDirSuggestion(path = "$root/Download/old", name = "old")

        val own = CleanupPlanner.cacheItem(ownCache)
        assertEquals(CleanupItemKind.CACHE_DIR, own.kind)
        assertEquals(ownCache.path, own.path)
        assertEquals("cache", own.name)
        assertEquals(2_048L, own.sizeBytes)
        assertEquals(12, own.fileCount)
        assertEquals(CleanupReason.OWN_APP_CACHE, own.reason)
        assertFalse(own.reversible)
        assertTrue(own.isOwnAppCache)
        assertFalse(own.outsideSharedRoot)

        val named = CleanupPlanner.cacheItem(namedCache)
        assertEquals(CleanupReason.CACHE_DIR_NAME, named.reason)
        assertTrue(named.outsideSharedRoot)
        assertFalse(named.isOwnAppCache)
        assertFalse(named.reversible)

        val empty = CleanupPlanner.emptyDirItem(emptyDir)
        assertEquals(CleanupItemKind.EMPTY_DIR, empty.kind)
        assertEquals(0L, empty.sizeBytes)
        assertEquals(0, empty.fileCount)
        assertEquals(CleanupReason.EMPTY_DIRECTORY, empty.reason)
        assertTrue(empty.reversible)

        val large = CleanupPlanner.fileItem(file("$root/DCIM/clip.mp4", StorageRules.LARGE_FILE_THRESHOLD_BYTES))
        assertEquals(CleanupItemKind.FILE, large.kind)
        assertEquals(1, large.fileCount)
        assertEquals(CleanupReason.LARGE_FILE, large.reason)
        assertTrue(large.reversible)

        val small = CleanupPlanner.fileItem(file("$root/DCIM/note.txt", 1_024L))
        assertEquals(CleanupReason.USER_SELECTED, small.reason)
        assertEquals(1_024L, small.sizeBytes)
        assertTrue(small.reversible)
    }

    @Test
    fun itemsKeepCategoryOrderAndCanBeFilteredByKind() {
        val result = scan(
            cacheDirs = listOf(CacheSuggestion("$root/A/cache", "cache", 10L, 1)),
            emptyDirs = listOf(EmptyDirSuggestion("$root/B/empty", "empty")),
            largeFiles = listOf(file("$root/C/big.mp4", 100L)),
        )
        val items = CleanupPlanner.items(result)
        assertEquals(
            listOf(CleanupItemKind.CACHE_DIR, CleanupItemKind.EMPTY_DIR, CleanupItemKind.FILE),
            items.map { it.kind },
        )
        assertEquals(1, CleanupPlanner.itemsOfKind(result, CleanupItemKind.CACHE_DIR).size)
        assertEquals("$root/B/empty", CleanupPlanner.itemsOfKind(result, CleanupItemKind.EMPTY_DIR).single().path)
        assertEquals("$root/C/big.mp4", CleanupPlanner.itemsOfKind(result, CleanupItemKind.FILE).single().path)
        assertTrue(CleanupPlanner.items(scan()).isEmpty())
    }

    @Test
    fun installPackagesBecomeReversibleSuggestionsSkippingLargeAndCacheFiles() {
        val largeApk = file("$root/Download/big.apk", StorageRules.LARGE_FILE_THRESHOLD_BYTES)
        val smallApk = file("$root/Download/app-release.apk", 8_192L)
        val xapk = file("$root/Download/game.xapk", 16_384L)
        val cachedApk = file("$root/Download/cache/cached.apk", 4_096L)
        val photo = file("$root/DCIM/a.jpg", 2_048L)
        val result = scan(
            cacheDirs = listOf(CacheSuggestion("$root/Download/cache", "cache", 4_096L, 1)),
            largeFiles = listOf(largeApk),
            files = listOf(largeApk, smallApk, xapk, cachedApk, photo),
        )
        val packageItems = CleanupPlanner.items(result).filter { it.reason == CleanupReason.INSTALL_PACKAGE }
        // 大文件里的 apk 沿用 LARGE_FILE，缓存目录内的 apk 归缓存建议，都不重复生成安装包建议。
        assertEquals(listOf(xapk.path, smallApk.path), packageItems.map { it.path })
        assertTrue(packageItems.all { it.kind == CleanupItemKind.FILE && it.reversible && it.fileCount == 1 })
        assertEquals(16_384L, packageItems.first().sizeBytes)
        val largeItems = CleanupPlanner.items(result).filter { it.reason == CleanupReason.LARGE_FILE }
        assertEquals(listOf(largeApk.path), largeItems.map { it.path })

        val single = CleanupPlanner.packageItem(smallApk)
        assertEquals(CleanupPlanner.itemId(CleanupItemKind.FILE, smallApk.path), single.id)
        assertEquals("app-release.apk", single.name)
        assertEquals(CleanupReason.INSTALL_PACKAGE, single.reason)
        assertTrue(single.reversible)
    }

    @Test
    fun selectionKeepsScanOrderAndIgnoresUnknownIds() {
        val items = CleanupPlanner.items(
            scan(
                cacheDirs = listOf(CacheSuggestion("$root/A/cache", "cache", 10L, 1)),
                emptyDirs = listOf(EmptyDirSuggestion("$root/B/empty", "empty")),
                largeFiles = listOf(file("$root/C/big.mp4", 100L)),
            ),
        )
        val picked = CleanupPlanner.selected(items, setOf(items[2].id, "不存在的条目", items[0].id))
        assertEquals(listOf(items[0], items[2]), picked)
        assertTrue(CleanupPlanner.selected(items, emptySet()).isEmpty())
    }

    @Test
    fun totalsIgnoreNegativeSizesAndCountsCoverEveryKind() {
        val items = listOf(
            CleanupPlanner.fileItem(file("$root/a.bin", 100L)),
            CleanupPlanner.fileItem(file("$root/b.bin", -5L)),
            CleanupPlanner.emptyDirItem(EmptyDirSuggestion("$root/empty", "empty")),
        )
        assertEquals(100L, CleanupPlanner.totalBytes(items))
        assertEquals(0L, CleanupPlanner.totalBytes(emptyList()))
        assertEquals(
            mapOf(
                CleanupItemKind.CACHE_DIR to 0,
                CleanupItemKind.EMPTY_DIR to 1,
                CleanupItemKind.FILE to 2,
            ),
            CleanupPlanner.countsByKind(items),
        )
        assertEquals(CleanupItemKind.entries.associateWith { 0 }, CleanupPlanner.countsByKind(emptyList()))
    }

    @Test
    fun convertsItemsBackToCleanerInputs() {
        val cache = CacheSuggestion(
            path = "$root/A/cache",
            name = "cache",
            sizeBytes = 10L,
            fileCount = 3,
            isOwnAppCache = true,
            outsideSharedRoot = true,
        )
        assertEquals(cache, CleanupPlanner.toCacheSuggestion(CleanupPlanner.cacheItem(cache)))
        val empty = EmptyDirSuggestion(path = "$root/B/empty", name = "empty")
        assertEquals(empty, CleanupPlanner.toEmptyDirSuggestion(CleanupPlanner.emptyDirItem(empty)))
    }

    @Test
    fun cleanResultKeepsLegacyShapeAndCarriesItemResults() {
        val legacy = CleanResult(1, 1_024L, listOf("失败"))
        assertTrue(legacy.itemResults.isEmpty())

        val item = CleanupItem(
            id = "FILE:$root/a.bin",
            kind = CleanupItemKind.FILE,
            path = "$root/a.bin",
            name = "a.bin",
            sizeBytes = 10L,
            fileCount = 1,
            reason = CleanupReason.USER_SELECTED,
            reversible = true,
        )
        val detailed = CleanResult(
            removedItems = 0,
            freedBytes = 0L,
            itemResults = listOf(
                CleanItemResult(
                    itemId = item.id,
                    name = item.name,
                    kind = item.kind,
                    status = CleanItemStatus.FAILED,
                    failureReason = TrashFailureReason.MISSING,
                ),
            ),
        )
        val result = detailed.itemResults.single()
        assertEquals(CleanItemStatus.FAILED, result.status)
        assertEquals(TrashFailureReason.MISSING, result.failureReason)
        assertEquals(0L, result.freedBytes)
        assertEquals(0, result.removedItems)
        assertNull(result.detail)
    }
}
