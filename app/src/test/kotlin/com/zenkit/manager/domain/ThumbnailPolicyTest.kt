package com.zenkit.manager.domain

import com.zenkit.manager.domain.model.FileRecord
import com.zenkit.manager.domain.model.StorageCategory
import com.zenkit.manager.domain.model.ThumbnailPolicy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ThumbnailPolicyTest {

    private fun file(category: StorageCategory): FileRecord = FileRecord(
        path = "/storage/emulated/0/file",
        name = "file",
        sizeBytes = 1024L,
        lastModified = 1L,
        category = category,
    )

    @Test
    fun onlyImagesAndVideosAreThumbnailable() {
        assertTrue(ThumbnailPolicy.isThumbnailable(file(StorageCategory.IMAGES)))
        assertTrue(ThumbnailPolicy.isThumbnailable(file(StorageCategory.VIDEOS)))
        assertFalse(ThumbnailPolicy.isThumbnailable(file(StorageCategory.AUDIOS)))
        assertFalse(ThumbnailPolicy.isThumbnailable(file(StorageCategory.DOCUMENTS)))
        assertFalse(ThumbnailPolicy.isThumbnailable(file(StorageCategory.PACKAGES)))
        assertFalse(ThumbnailPolicy.isThumbnailable(file(StorageCategory.OTHER)))
    }

    @Test
    fun sampleSizeHalvesLargePhotosToRequestSize() {
        assertEquals(16, ThumbnailPolicy.sampleSize(4000, 3000))
        assertEquals(8, ThumbnailPolicy.sampleSize(2048, 1536))
        assertEquals(32, ThumbnailPolicy.sampleSize(8192, 6144))
    }

    @Test
    fun sampleSizeKeepsSmallImagesAtOriginalResolution() {
        assertEquals(1, ThumbnailPolicy.sampleSize(128, 128))
        assertEquals(1, ThumbnailPolicy.sampleSize(96, 64))
        assertEquals(1, ThumbnailPolicy.sampleSize(200, 100))
    }

    @Test
    fun sampleSizeHandlesInvalidInput() {
        assertEquals(1, ThumbnailPolicy.sampleSize(0, 100))
        assertEquals(1, ThumbnailPolicy.sampleSize(100, -1))
        assertEquals(1, ThumbnailPolicy.sampleSize(4000, 3000, requestSizePx = 0))
    }

    @Test
    fun customRequestSizeIsRespected() {
        assertEquals(4, ThumbnailPolicy.sampleSize(4000, 3000, requestSizePx = 512))
        assertEquals(64, ThumbnailPolicy.sampleSize(4000, 3000, requestSizePx = 32))
    }

    @Test
    fun shouldDecodeRejectsInvalidOrOversizedDimensions() {
        assertTrue(ThumbnailPolicy.shouldDecode(4000, 3000))
        assertTrue(ThumbnailPolicy.shouldDecode(1, 1))
        assertFalse(ThumbnailPolicy.shouldDecode(0, 100))
        assertFalse(ThumbnailPolicy.shouldDecode(-10, 100))
        assertFalse(ThumbnailPolicy.shouldDecode(ThumbnailPolicy.MAX_SOURCE_SIDE_PX + 1, 100))
    }

    @Test
    fun supportsReturnsTrueOnlyForImagesAndVideos() {
        StorageCategory.entries.forEach { category ->
            val expected = category == StorageCategory.IMAGES || category == StorageCategory.VIDEOS
            assertEquals(expected, ThumbnailPolicy.supports(category), "分类：$category")
        }
    }

    @Test
    fun sampleSizeRespectsExactBoundariesAndShortSides() {
        assertEquals(2, ThumbnailPolicy.sampleSize(256, 256))
        assertEquals(1, ThumbnailPolicy.sampleSize(255, 256))
        assertEquals(4, ThumbnailPolicy.sampleSize(512, 512))
        // 任一边采样后低于请求尺寸就停止降采样
        assertEquals(1, ThumbnailPolicy.sampleSize(4000, 200))
        assertEquals(1, ThumbnailPolicy.sampleSize(200, 4000))
    }

    @Test
    fun sampleSizeHandlesRequestLargerThanSourceOrNegative() {
        assertEquals(1, ThumbnailPolicy.sampleSize(100, 100, requestSizePx = 128))
        assertEquals(1, ThumbnailPolicy.sampleSize(4000, 3000, requestSizePx = -8))
    }

    @Test
    fun shouldDecodeAcceptsExactMaxSidesAndRejectsEitherOversize() {
        val max = ThumbnailPolicy.MAX_SOURCE_SIDE_PX
        assertTrue(ThumbnailPolicy.shouldDecode(max, max))
        assertTrue(ThumbnailPolicy.shouldDecode(1, max))
        assertFalse(ThumbnailPolicy.shouldDecode(max, max + 1))
        assertFalse(ThumbnailPolicy.shouldDecode(1, 0))
    }
}
