package com.zenkit.manager.data

import android.content.Context
import android.os.Environment
import com.zenkit.manager.R
import com.zenkit.manager.domain.StorageTreeScanner
import com.zenkit.manager.domain.model.CacheSuggestion
import com.zenkit.manager.domain.model.ScanLimits
import com.zenkit.manager.domain.model.StorageRoot
import com.zenkit.manager.domain.model.StorageRules
import com.zenkit.manager.domain.model.StorageScanResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.file.Files

/**
 * 共享存储扫描器：主卷与可移动卷（SD 卡等）合并统计，跳过受保护的顶层 Android 等目录，
 * 按类别汇总，同时收集大文件、缓存目录建议与空文件夹建议。
 */
class AndroidStorageScanner(
    private val context: Context,
    private val rootsProvider: StorageRootsProvider = AndroidStorageRootsProvider(context),
) : StorageScanner {
    override suspend fun scan(limits: ScanLimits): StorageScanResult = withContext(Dispatchers.IO) {
        scanBlocking(limits)
    }

    fun scanBlocking(limits: ScanLimits = ScanLimits.ENHANCED): StorageScanResult {
        val startedAt = System.currentTimeMillis()
        val tree = StorageTreeScanner.scan(candidateRoots(), limits)
        val cacheDirs = (tree.cacheDirs + collectOwnCacheSuggestions())
            .filter { it.sizeBytes > 0L || it.fileCount > 0 }
            .sortedWith(compareByDescending<CacheSuggestion> { it.sizeBytes }.thenBy { it.name })
            .take(limits.maxCacheSuggestions)
        val rootPaths = tree.volumes.map { it.rootPath }.ifEmpty { listOf(primaryRootPath()) }
        return StorageScanResult(
            rootPath = rootPaths.first(),
            totalBytes = tree.totalBytes,
            totalFiles = tree.totalFiles,
            categories = tree.categories,
            largeFiles = tree.largeFiles,
            emptyDirs = tree.emptyDirs,
            cacheDirs = cacheDirs,
            truncated = tree.truncated,
            scannedAtMillis = startedAt,
            unreadableDirs = tree.unreadableDirs,
            files = tree.files,
            rootPaths = rootPaths,
            volumes = tree.volumes,
        )
    }

    private fun candidateRoots(): List<StorageRoot> {
        val discovered = runCatching { rootsProvider.volumeRoots() }.getOrNull().orEmpty()
            .filter { it.rootPath.isNotBlank() }
        if (discovered.isNotEmpty()) return discovered
        return listOf(StorageRoot(primaryRootPath(), removable = false))
    }

    private fun primaryRootPath(): String =
        runCatching { Environment.getExternalStorageDirectory().absolutePath }
            .getOrDefault("")
            .let(StorageRules::normalizePath)

    private fun isSymbolicLink(file: File): Boolean = try {
        Files.isSymbolicLink(file.toPath())
    } catch (_: Exception) {
        false
    }

    private fun collectOwnCacheSuggestions(): List<CacheSuggestion> {
        val result = ArrayList<CacheSuggestion>()
        val internal = context.cacheDir
        if (internal != null) {
            val measured = measureDirectory(internal)
            if (measured.fileCount > 0 || measured.sizeBytes > 0L) {
                result.add(
                    CacheSuggestion(
                        path = runCatching { internal.canonicalPath }.getOrDefault(internal.absolutePath),
                        name = context.getString(R.string.scanner_own_cache_internal),
                        sizeBytes = measured.sizeBytes,
                        fileCount = measured.fileCount,
                        isOwnAppCache = true,
                        outsideSharedRoot = true,
                    ),
                )
            }
        }
        val external = runCatching { context.externalCacheDir }.getOrNull()
        if (external != null) {
            val measured = measureDirectory(external)
            if (measured.fileCount > 0 || measured.sizeBytes > 0L) {
                result.add(
                    CacheSuggestion(
                        path = runCatching { external.canonicalPath }.getOrDefault(external.absolutePath),
                        name = context.getString(R.string.scanner_own_cache_external),
                        sizeBytes = measured.sizeBytes,
                        fileCount = measured.fileCount,
                        isOwnAppCache = true,
                        outsideSharedRoot = true,
                    ),
                )
            }
        }
        return result
    }

    private fun measureDirectory(dir: File): Measured {
        val bytes = LongArray(1)
        val count = IntArray(1)
        val visited = HashSet<String>()
        fun visit(current: File, depth: Int) {
            if (depth > 20) return
            val canonical = runCatching { current.canonicalPath }.getOrNull() ?: return
            if (!visited.add(canonical)) return
            val children = runCatching { current.listFiles() }.getOrNull() ?: return
            for (child in children) {
                if (isSymbolicLink(child)) continue
                if (child.isDirectory) {
                    visit(child, depth + 1)
                } else if (child.isFile) {
                    bytes[0] += child.length().coerceAtLeast(0L)
                    count[0]++
                }
            }
        }
        if (dir.isDirectory) visit(dir, 0)
        return Measured(bytes[0], count[0])
    }

    private data class Measured(val sizeBytes: Long, val fileCount: Int)
}
