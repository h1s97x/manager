package com.zenkit.manager.ui.screen

import android.content.Context
import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.zenkit.manager.R
import com.zenkit.manager.ui.theme.ManagerGlyph
import com.zenkit.manager.ui.theme.ManagerIcon
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun AppIcon(
    packageName: String,
    label: String,
    modifier: Modifier = Modifier,
    size: Dp = 42.dp,
    updateStamp: Long = 0L,
) {
    val context = LocalContext.current
    // 缓存键带上应用最后更新时间，应用升级更换图标后不会继续显示旧图标。
    val cacheKey = remember(packageName, updateStamp) { AppIconLoader.cacheKey(packageName, updateStamp) }
    var bitmap by remember(cacheKey) {
        mutableStateOf(AppIconLoader.peek(cacheKey))
    }
    LaunchedEffect(context, cacheKey) {
        if (bitmap == null) {
            bitmap = AppIconLoader.load(context, cacheKey, packageName)
        }
    }
    val shape = RoundedCornerShape(size * 0.27f)
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        val image = bitmap
        if (image != null) {
            Image(
                bitmap = image,
                contentDescription = stringResource(R.string.app_icon_description, label),
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        } else {
            ManagerIcon(
                glyph = ManagerGlyph.APPS,
                size = size * 0.5f,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
    }
}

private object AppIconLoader {
    private const val MAX_CACHE_BYTES = 4 * 1024 * 1024

    private val cache = object : LruCache<String, Bitmap>(MAX_CACHE_BYTES) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount.coerceAtLeast(1)
    }

    fun cacheKey(packageName: String, updateStamp: Long): String = "$packageName@$updateStamp"

    fun peek(key: String): ImageBitmap? = runCatching {
        cache.get(key)?.asImageBitmap()
    }.getOrNull()

    suspend fun load(context: Context, key: String, packageName: String): ImageBitmap? = withContext(Dispatchers.IO) {
        runCatching {
            // 同一应用图标可能被列表项与详情页同时请求，读取前再查一次缓存避免重复解码。
            cache.get(key)?.let { return@runCatching it.asImageBitmap() }
            val bitmap = context.packageManager.getApplicationIcon(packageName)
                .toBitmap(width = 96, height = 96)
            cache.put(key, bitmap)
            bitmap.asImageBitmap()
        }.getOrNull()
    }
}
