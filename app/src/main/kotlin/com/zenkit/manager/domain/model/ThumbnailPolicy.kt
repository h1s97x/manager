package com.zenkit.manager.domain.model

/**
 * 缩略图策略：只对图片与视频生成缩略图，并按目标尺寸计算 2 的幂采样率，
 * 避免解码超大原图占用过多内存。
 */
object ThumbnailPolicy {
    const val REQUEST_SIZE_PX = 128
    const val MAX_SOURCE_SIDE_PX = 16_384

    fun isThumbnailable(record: FileRecord): Boolean = supports(record.category)

    fun supports(category: StorageCategory): Boolean =
        category == StorageCategory.IMAGES || category == StorageCategory.VIDEOS

    /** 返回 BitmapFactory 使用的 inSampleSize（2 的幂），保证采样后的宽高仍不小于请求尺寸。 */
    fun sampleSize(srcWidth: Int, srcHeight: Int, requestSizePx: Int = REQUEST_SIZE_PX): Int {
        if (srcWidth <= 0 || srcHeight <= 0 || requestSizePx <= 0) return 1
        var sample = 1
        while (srcWidth / (sample * 2) >= requestSizePx && srcHeight / (sample * 2) >= requestSizePx) {
            sample *= 2
        }
        return sample
    }

    /** 源图尺寸合法且未超过上限时才解码，防止异常尺寸导致解码失败或内存峰值过高。 */
    fun shouldDecode(srcWidth: Int, srcHeight: Int): Boolean =
        srcWidth in 1..MAX_SOURCE_SIDE_PX && srcHeight in 1..MAX_SOURCE_SIDE_PX
}
