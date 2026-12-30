package com.zenkit.manager.ui.screen

import com.zenkit.manager.domain.model.StorageCategory
import com.zenkit.manager.domain.model.StorageScanResult
import com.zenkit.manager.domain.model.StorageVolumeSummary
import com.zenkit.manager.ui.theme.ManagerGlyph
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ScreenHelpersTest {
    private fun scan(
        rootPath: String = "/storage/emulated/0",
        rootPaths: List<String> = listOf(rootPath),
        volumes: List<StorageVolumeSummary> = emptyList(),
    ) = StorageScanResult(
        rootPath = rootPath,
        totalBytes = 0L,
        totalFiles = 0,
        categories = emptyList(),
        largeFiles = emptyList(),
        emptyDirs = emptyList(),
        cacheDirs = emptyList(),
        truncated = false,
        scannedAtMillis = 1L,
        rootPaths = rootPaths,
        volumes = volumes,
    )

    @Test
    fun relativeDisplayPathHandlesRootNestedAndOutsidePaths() {
        assertEquals("/", relativeDisplayPath("/storage/emulated/0", "/storage/emulated/0"))
        assertEquals("/", relativeDisplayPath("/storage/emulated/0/", "/storage/emulated/0/"))
        assertEquals("DCIM/a.jpg", relativeDisplayPath("/storage/emulated/0", "/storage/emulated/0/DCIM/a.jpg"))
        assertEquals("/other/a.jpg", relativeDisplayPath("/storage/emulated/0", "/other/a.jpg"))
    }

    @Test
    fun categoryGlyphCoversEveryCategory() {
        StorageCategory.entries.forEach { category ->
            val expected = when (category) {
                StorageCategory.IMAGES -> ManagerGlyph.IMAGE
                StorageCategory.VIDEOS -> ManagerGlyph.VIDEO
                StorageCategory.AUDIOS -> ManagerGlyph.AUDIO
                StorageCategory.DOCUMENTS -> ManagerGlyph.DOCUMENT
                StorageCategory.PACKAGES -> ManagerGlyph.PACKAGE
                StorageCategory.OTHER -> ManagerGlyph.OTHER
            }
            assertEquals(expected, categoryGlyph(category))
        }
    }

    @Test
    fun volumeLabelsUseVolumeFlagsWhenPresent() {
        val result = scan(
            rootPaths = listOf("/storage/emulated/0", "/storage/9C33-6BBD"),
            volumes = listOf(
                StorageVolumeSummary("/storage/emulated/0", 10L, 1, removable = false),
                StorageVolumeSummary("/storage/9C33-6BBD", 20L, 2, removable = true),
            ),
        )
        assertEquals(
            mapOf("/storage/emulated/0" to "内部存储", "/storage/9C33-6BBD" to "外置存储卡"),
            volumeLabels(result, "内部存储", "外置存储卡"),
        )
    }

    @Test
    fun volumeLabelsTreatExtraRootsAsRemovableWithoutVolumeSummaries() {
        val legacy = scan(rootPaths = listOf("/storage/emulated/0", "/storage/9C33-6BBD"))
        assertEquals(
            mapOf("/storage/emulated/0" to "内部存储", "/storage/9C33-6BBD" to "外置存储卡"),
            volumeLabels(legacy, "内部存储", "外置存储卡"),
        )
        assertEquals(
            mapOf("/storage/emulated/0" to "内部存储"),
            volumeLabels(scan(), "内部存储", "外置存储卡"),
        )
    }

    @Test
    fun volumePathPrefixReturnsNullForSingleVolume() {
        val labels = mapOf("/storage/emulated/0" to "内部存储")
        assertNull(volumePathPrefix(listOf("/storage/emulated/0"), labels, "/storage/emulated/0", "/storage/emulated/0/DCIM/a.jpg"))
        assertNull(volumePathPrefix(emptyList(), labels, "/storage/emulated/0", "/storage/emulated/0/DCIM"))
        assertNull(volumePathPrefix(emptyList(), emptyMap(), "/storage/emulated/0", "/storage/emulated/0"))
    }

    @Test
    fun volumePathPrefixMarksOwningVolumeForMultiVolumeScans() {
        val roots = listOf("/storage/emulated/0", "/storage/9C33-6BBD")
        val labels = mapOf("/storage/emulated/0" to "内部存储", "/storage/9C33-6BBD" to "外置存储卡")
        assertEquals(
            "内部存储/DCIM/a.jpg",
            volumePathPrefix(roots, labels, roots.first(), "/storage/emulated/0/DCIM/a.jpg"),
        )
        assertEquals(
            "外置存储卡/DCIM",
            volumePathPrefix(roots, labels, roots.first(), "/storage/9C33-6BBD/DCIM"),
        )
        assertEquals(
            "外置存储卡",
            volumePathPrefix(roots, labels, roots.first(), "/storage/9C33-6BBD/"),
        )
        // 不属于任何卷的路径不强行加前缀，交由调用方回退到原始路径。
        assertNull(volumePathPrefix(roots, labels, roots.first(), "/data/local/tmp/a.bin"))
        // 缺少标签时退回根路径本身。
        assertEquals(
            "/storage/9C33-6BBD/DCIM",
            volumePathPrefix(roots, emptyMap(), roots.first(), "/storage/9C33-6BBD/DCIM"),
        )
    }
}
