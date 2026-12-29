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
                val encoded = ScanCacheCodec.encode(result)
                if (encoded.length > maxBytes) return@withContext
                val temp = File(parent, cacheFile.name + ".tmp")
                temp.writeText(encoded)
                if (!temp.renameTo(cacheFile)) {
                    cacheFile.writeText(encoded)
                    temp.delete()
                }
            }
        }
    }

    companion object {
        const val FILE_NAME = "scan_cache_v1.txt"
        const val MAX_CACHE_BYTES = 8L * 1024 * 1024
    }
}
