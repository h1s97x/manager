package com.zenkit.manager.domain

import com.zenkit.manager.domain.model.CacheSuggestion
import com.zenkit.manager.domain.model.CategorySummary
import com.zenkit.manager.domain.model.EmptyDirSuggestion
import com.zenkit.manager.domain.model.FileRecord
import com.zenkit.manager.domain.model.ScanCacheCodec
import com.zenkit.manager.domain.model.StorageCategory
import com.zenkit.manager.domain.model.StorageScanResult
import com.zenkit.manager.domain.model.StorageVolumeSummary
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ScanCacheCodecTest {

    private fun sampleResult() = StorageScanResult(
        rootPath = "/storage/emulated/0",
        totalBytes = 100L * 1024 * 1024,
        totalFiles = 4,
        categories = listOf(
            CategorySummary(StorageCategory.IMAGES, 10L * 1024 * 1024, 2),
            CategorySummary(StorageCategory.PACKAGES, 90L * 1024 * 1024, 2),
        ),
        largeFiles = listOf(
            FileRecord(
                path = "/storage/emulated/0/Download/big file\twith\ttab.zip",
                name = "big file\twith\ttab.zip",
                sizeBytes = 60L * 1024 * 1024,
                lastModified = 1_700_000_000_000L,
                category = StorageCategory.PACKAGES,
            ),
        ),
        emptyDirs = listOf(EmptyDirSuggestion("/storage/emulated/0/empty", "empty")),
        cacheDirs = listOf(
            CacheSuggestion("/storage/emulated/0/Download/cache", "cache", 4096L, 2),
            CacheSuggestion("/data/user/0/com.zenkit.manager/cache", "cache", 1024L, 1, isOwnAppCache = true),
            CacheSuggestion("/storage/emulated/0/other\\cache", "other\\cache\nline", 8L, 1, outsideSharedRoot = true),
        ),
        truncated = true,
        scannedAtMillis = 1_700_000_123_456L,
        unreadableDirs = 2,
        files = listOf(
            FileRecord(
                path = "/storage/emulated/0/DCIM/line\nbreak\\slash.jpg",
                name = "line\nbreak\\slash.jpg",
                sizeBytes = 5L * 1024 * 1024,
                lastModified = 1_699_999_000_000L,
                category = StorageCategory.IMAGES,
            ),
            FileRecord(
                path = "/storage/emulated/0/Download/big file\twith\ttab.zip",
                name = "big file\twith\ttab.zip",
                sizeBytes = 60L * 1024 * 1024,
                lastModified = 1_700_000_000_000L,
                category = StorageCategory.PACKAGES,
            ),
        ),
    )

    @Test
    fun encodeAndDecodeRoundTripPreservesEscapedFieldsAndFlags() {
        val result = sampleResult()
        val encoded = ScanCacheCodec.encode(result)
        assertTrue(encoded.startsWith("v1\nmeta\t"))
        assertEquals(result, ScanCacheCodec.decode(encoded))
    }

    @Test
    fun encodeHandlesEmptyCollections() {
        val result = StorageScanResult(
            rootPath = "/storage/emulated/0",
            totalBytes = 0L,
            totalFiles = 0,
            categories = emptyList(),
            largeFiles = emptyList(),
            emptyDirs = emptyList(),
            cacheDirs = emptyList(),
            truncated = false,
            scannedAtMillis = 1_000L,
        )
        assertEquals(result, ScanCacheCodec.decode(ScanCacheCodec.encode(result)))
    }

    @Test
    fun decodeRejectsBlankOrWrongVersion() {
        assertNull(ScanCacheCodec.decode(null))
        assertNull(ScanCacheCodec.decode(""))
        assertNull(ScanCacheCodec.decode("   \n  "))
        assertNull(ScanCacheCodec.decode("v2\nmeta\t/x\t1\t1\tfalse\t1\t0"))
        assertNull(ScanCacheCodec.decode("garbage"))
        assertNull(ScanCacheCodec.decode("v1\n"))
    }

    @Test
    fun decodeRejectsMissingOrMalformedMeta() {
        val badMetas = listOf(
            "meta\t/x\t1\t1\tfalse\t1", // 字段不足
            "meta\t\t1\t1\tfalse\t1\t0", // 根路径为空
            "meta\t/x\t-1\t1\tfalse\t1\t0", // 负大小
            "meta\t/x\tabc\t1\tfalse\t1\t0", // 非数字
            "meta\t/x\t1\t1\tmaybe\t1\t0", // 非布尔
            "meta\t/x\t1\t-1\tfalse\t1\t0", // 负文件数
            "meta\t/x\t1\t1\tfalse\t1\t-1", // 负不可读目录数
        )
        badMetas.forEach { meta ->
            assertNull(ScanCacheCodec.decode("v1\n$meta"), "应拒绝：$meta")
        }
    }

    @Test
    fun decodeSkipsMalformedNonMetaLinesAndKeepsValidOnes() {
        val raw = listOf(
            "v1",
            "meta\t/root\t10\t2\tfalse\t100\t0",
            "cat\tNOT_A_CATEGORY\t1\t1",
            "cat\tIMAGES\tabc\t1",
            "cat\tIMAGES\t4\t2",
            "large\t/p\tp\t1\t1", // 字段不足
            "large\t/p\tp\t-5\t1\tIMAGES",
            "large\t/p\tp\t5\t1\tUNKNOWN",
            "empty\t", // 空路径
            "empty\t/root/empty\ttab",
            "cache\t/c\tc\t1\t1\ttrue", // 字段不足
            "cache\t/c\tc\t1\t1\tyes\ttrue",
            "cache\t/c\tc\t1\t1\ttrue\tfalse",
            "file\t/f\tf\t2\t3\tVIDEOS",
            "file\tmissing_fields",
            "unknown\ta\tb",
            "",
        ).joinToString("\n")
        val decoded = ScanCacheCodec.decode(raw)!!
        assertEquals("/root", decoded.rootPath)
        assertEquals(10L, decoded.totalBytes)
        assertEquals(2, decoded.totalFiles)
        assertEquals(listOf(CategorySummary(StorageCategory.IMAGES, 4L, 2)), decoded.categories)
        assertTrue(decoded.largeFiles.isEmpty())
        assertEquals(listOf(EmptyDirSuggestion("/root/empty", "tab")), decoded.emptyDirs)
        assertEquals(listOf(CacheSuggestion("/c", "c", 1L, 1, isOwnAppCache = true)), decoded.cacheDirs)
        assertEquals(
            listOf(FileRecord("/f", "f", 2L, 3L, StorageCategory.VIDEOS)),
            decoded.files,
        )
    }

    @Test
    fun decodeAcceptsCrlfAndLastMetaWins() {
        val raw = listOf(
            "v1\r",
            "file\t/f\tf\t2\t3\tVIDEOS\r",
            "meta\t/first\t10\t1\tfalse\t100\t0\r",
            "meta\t/second\t20\t2\ttrue\t200\t1\r",
        ).joinToString("\n")
        val decoded = ScanCacheCodec.decode(raw)!!
        assertEquals("/second", decoded.rootPath)
        assertEquals(20L, decoded.totalBytes)
        assertEquals(2, decoded.totalFiles)
        assertTrue(decoded.truncated)
        assertEquals(1, decoded.unreadableDirs)
        assertEquals(1, decoded.files.size)
    }

    @Test
    fun decodeRejectsInvalidFlagsAndFieldValues() {
        val badLines = listOf(
            "meta\t/x\t1\t1\tTRUE\t1\t0",
            "meta\t/x\t1\t1\tfalse\tabc\t0",
            "meta\t/x\t1\t1\tfalse\t1",
            "cat\tIMAGES\t-1\t1",
            "cat\tIMAGES\t1\t-1",
            "large\t\tp\t1\t1\tIMAGES",
            "large\t/p\tp\t1\tabc\tIMAGES",
            "empty\t\tname",
            "cache\t\tc\t1\t1\ttrue\tfalse",
            "cache\t/c\tc\t1\t1\ttrue\tmaybe",
            "cache\t/c\tc\t1\t-1\ttrue\tfalse",
            "file\t\tf\t1\t1\tIMAGES",
            "file\t/f\tf\t1\t1",
        )
        badLines.forEach { line ->
            val decoded = ScanCacheCodec.decode("v1\n$line") ?: return@forEach
            assertTrue(
                decoded.categories.isEmpty() && decoded.largeFiles.isEmpty() &&
                    decoded.emptyDirs.isEmpty() && decoded.cacheDirs.isEmpty() && decoded.files.isEmpty(),
                "应跳过非法行：$line",
            )
        }
        assertNull(ScanCacheCodec.decode("v1\nmeta\t/x\t1\t1\tTRUE\t1\t0"))
    }

    @Test
    fun decodeAcceptsNegativeTimestamps() {
        val raw = listOf(
            "v1",
            "meta\t/x\t0\t0\tfalse\t-5\t0",
            "file\t/f\tf\t0\t-1\tOTHER",
        ).joinToString("\n")
        val decoded = ScanCacheCodec.decode(raw)!!
        assertEquals(-5L, decoded.scannedAtMillis)
        assertEquals(-1L, decoded.files.single().lastModified)
    }

    @Test
    fun encodeAndDecodeRoundTripPreservesMultiVolumeRootsAndSummaries() {
        val result = sampleResult().copy(
            rootPaths = listOf("/storage/emulated/0", "/storage/9C33-6BBD"),
            volumes = listOf(
                StorageVolumeSummary("/storage/emulated/0", 150L, 3, removable = false),
                StorageVolumeSummary("/storage/9C33-6BBD\tcard", 80L, 2, removable = true),
            ),
        )
        val encoded = ScanCacheCodec.encode(result)
        assertTrue(encoded.contains("\nroot\t/storage/emulated/0\n"))
        assertTrue(encoded.contains("\nroot\t/storage/9C33-6BBD\n"))
        assertTrue(encoded.contains("\nvol\t/storage/9C33-6BBD\\tcard\t80\t2\ttrue\n"))
        assertEquals(result, ScanCacheCodec.decode(encoded))
    }

    @Test
    fun decodeSkipsMalformedRootAndVolumeLinesAndKeepsValidOnes() {
        val raw = listOf(
            "v1",
            "meta\t/storage/emulated/0\t10\t1\tfalse\t100\t0",
            "root\t", // 空路径
            "root\t/a\tb", // 字段过多
            "root\t/storage/card", // 有效
            "root\t/storage/card", // 重复
            "vol\t/storage/card\t10\t2", // 字段不足
            "vol\t\t10\t2\ttrue", // 空路径
            "vol\t/storage/card\t-1\t2\ttrue", // 负大小
            "vol\t/storage/card\t10\t-1\ttrue", // 负文件数
            "vol\t/storage/card\t10\t2\tmaybe", // 非布尔
            "vol\t/storage/emulated/0\t5\t1\tfalse", // 有效
        ).joinToString("\n")
        val decoded = ScanCacheCodec.decode(raw)!!
        assertEquals(listOf("/storage/emulated/0", "/storage/card"), decoded.rootPaths)
        assertEquals(
            listOf(StorageVolumeSummary("/storage/emulated/0", 5L, 1, removable = false)),
            decoded.volumes,
        )
        assertEquals("/storage/card", decoded.rootFor("/storage/card/DCIM/a.jpg"))
        assertEquals("/storage/emulated/0", decoded.rootFor("/elsewhere/a.jpg"))
    }

    @Test
    fun decodeLegacyCacheWithoutRootLinesDefaultsToSinglePrimaryRoot() {
        val raw = listOf(
            "v1",
            "meta\t/storage/emulated/0\t10\t1\tfalse\t100\t0",
            "large\t/storage/emulated/0/a.bin\ta.bin\t5\t1\tOTHER",
        ).joinToString("\n")
        val decoded = ScanCacheCodec.decode(raw)!!
        assertEquals("/storage/emulated/0", decoded.rootPath)
        assertEquals(listOf("/storage/emulated/0"), decoded.rootPaths)
        assertTrue(decoded.volumes.isEmpty())
        assertEquals("/storage/emulated/0", decoded.rootFor("/storage/emulated/0/a.bin"))
        assertEquals("/storage/emulated/0", decoded.rootFor("/storage/9C33-6BBD/a.bin"))
    }

    @Test
    fun decodePrependsMetaRootWhenRootLinesOmitIt() {
        val raw = listOf(
            "v1",
            "meta\t/storage/emulated/0\t10\t1\tfalse\t100\t0",
            "root\t/storage/card",
            "root\t/storage/card",
            "root\t/storage/emulated/0",
        ).joinToString("\n")
        val decoded = ScanCacheCodec.decode(raw)!!
        assertEquals(listOf("/storage/emulated/0", "/storage/card"), decoded.rootPaths)
    }

    @Test
    fun encodeEscapesRootPathWithSpecialCharacters() {
        val root = "/storage/weird\troot\\name\nline"
        val result = StorageScanResult(
            rootPath = root,
            totalBytes = 1L,
            totalFiles = 0,
            categories = emptyList(),
            largeFiles = emptyList(),
            emptyDirs = emptyList(),
            cacheDirs = emptyList(),
            truncated = false,
            scannedAtMillis = 1L,
        )
        val encoded = ScanCacheCodec.encode(result)
        assertEquals(root, ScanCacheCodec.decode(encoded)?.rootPath)
        assertEquals(result, ScanCacheCodec.decode(encoded))
    }
}
