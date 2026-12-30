package com.zenkit.manager.data

import com.zenkit.manager.domain.model.ScanCacheCodec
import com.zenkit.manager.domain.model.ScanCacheStore
import com.zenkit.manager.domain.model.StorageScanResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * 基于应用私有缓存目录的扫描结果缓存：先写临时文件再替换，避免写入中断留下半截数据。
 * 仅保存在本机私有目录，系统清理缓存或卸载应用时随之删除。
 */
class FileScanCacheStore(
    private val cacheFile: File,
    private val maxBytes: Long = MAX_CACHE_BYTES,
) : ScanCacheStore {
    override suspend fun load(): StorageScanResult? = withContext(Dispatchers.IO) {
        runCatching {
            if (!cacheFile.isFile || cacheFile.length() <= 0L || cacheFile.length() > maxBytes) {
                return@withContext null
            }
            ScanCacheCodec.decode(cacheFile.readText())
        }.getOrNull()
    }

    override suspend fun save(result: StorageScanResult) {
        withContext(Dispatchers.IO) {
            runCatching {
                val parent = cacheFile.parentFile
                parent?.mkdirs()
                // 上限按 UTF-8 字节数判断：load 也按文件字节数校验，中文文件名每个字占 3 字节。
                val encoded = ScanCacheCodec.encode(result).toByteArray(Charsets.UTF_8)
                if (encoded.size > maxBytes) return@withContext
                val temp = File(parent, cacheFile.name + ".tmp")
                temp.writeBytes(encoded)
                if (!temp.renameTo(cacheFile)) {
                    cacheFile.writeBytes(encoded)
                    temp.delete()
                }
            }
        }
    }

    companion object {
        const val FILE_NAME = "scan_cache_v1.txt"
        const val MAX_CACHE_BYTES = 16L * 1024 * 1024
    }
}
