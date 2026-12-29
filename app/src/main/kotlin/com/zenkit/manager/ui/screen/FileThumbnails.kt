package com.zenkit.manager.ui.screen

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.ThumbnailUtils
import android.os.Build
import android.provider.MediaStore
import android.util.LruCache
import android.util.Size
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.zenkit.manager.domain.model.FileRecord
import com.zenkit.manager.domain.model.StorageCategory
import com.zenkit.manager.domain.model.ThumbnailPolicy
import com.zenkit.manager.ui.theme.ManagerTone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * 文件缩略图：图片与视频在 IO 线程异步解码为小尺寸 Bitmap 并做内存缓存，
 * 未加载完成、不支持或解码失败时展示 [fallback]。
 */
@Composable
fun FileThumbnail(
    record: FileRecord,
    tone: ManagerTone,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    shape: RoundedCornerShape = RoundedCornerShape(size * 0.33f),
    fallback: @Composable () -> Unit,
) {
    val thumbnailable = remember(record.category) { ThumbnailPolicy.isThumbnailable(record) }
    var thumbnail by remember(record.path, record.lastModified) {
        mutableStateOf(if (thumbnailable) ThumbnailLoader.peek(record) else null)
    }
    LaunchedEffect(record.path, record.lastModified, thumbnailable) {
        if (thumbnailable && thumbnail == null) {
            thumbnail = ThumbnailLoader.load(record)
        }
    }
    val loaded = thumbnail
    if (loaded != null) {
        Image(
            bitmap = loaded.asImageBitmap(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier
                .size(size)
                .clip(shape)
                .border(1.dp, tone.foreground.copy(alpha = 0.12f), shape),
        )
    } else {
        Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
            fallback()
        }
    }
}

private object ThumbnailLoader {
    private const val MAX_CACHE_BYTES = 6 * 1024 * 1024

    private val cache = object : LruCache<String, Bitmap>(MAX_CACHE_BYTES) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount.coerceAtLeast(1)
    }

    private fun key(record: FileRecord): String = "${record.path}|${record.lastModified}"

    fun peek(record: FileRecord): Bitmap? = runCatching { cache.get(key(record)) }.getOrNull()

    suspend fun load(record: FileRecord): Bitmap? = withContext(Dispatchers.IO) {
        val cacheKey = key(record)
        runCatching {
            // 同一文件可能被多个列表同时请求，解码前再查一次缓存避免重复解码。
            cache.get(cacheKey)?.let { return@runCatching it }
            val bitmap = if (record.category == StorageCategory.IMAGES) {
                decodeImage(record.path)
            } else {
                decodeVideo(record.path)
            }
            if (bitmap != null) cache.put(cacheKey, bitmap)
            bitmap
        }.getOrNull()
    }

    private fun decodeImage(path: String): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        val width = bounds.outWidth
        val height = bounds.outHeight
        if (!ThumbnailPolicy.shouldDecode(width, height)) return null
        val options = BitmapFactory.Options().apply {
            inSampleSize = ThumbnailPolicy.sampleSize(width, height)
        }
        return BitmapFactory.decodeFile(path, options)
    }

    private fun decodeVideo(path: String): Bitmap? {
        if (!File(path).isFile) return null
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val side = ThumbnailPolicy.REQUEST_SIZE_PX
            ThumbnailUtils.createVideoThumbnail(File(path), Size(side, side), null)
        } else {
            @Suppress("DEPRECATION")
            ThumbnailUtils.createVideoThumbnail(path, MediaStore.Video.Thumbnails.MINI_KIND)
        }
    }
}
