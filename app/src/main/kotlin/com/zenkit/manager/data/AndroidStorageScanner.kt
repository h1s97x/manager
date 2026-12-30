package com.zenkit.manager.data

import android.content.Context
import android.os.Environment
import com.zenkit.manager.R
import com.zenkit.manager.domain.model.CacheSuggestion
import com.zenkit.manager.domain.model.CategorySummary
import com.zenkit.manager.domain.model.EmptyDirSuggestion
import com.zenkit.manager.domain.model.FileRecord
import com.zenkit.manager.domain.model.ScanLimits
import com.zenkit.manager.domain.model.StorageCategory
import com.zenkit.manager.domain.model.StorageRules
import com.zenkit.manager.domain.model.StorageScanResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.file.Files
import java.util.Locale

/**
 * 共享存储扫描器：跳过受保护的顶层 Android 等目录，按类别统计，
 * 同时收集大文件、缓存目录建议与空文件夹建议。
 */
class AndroidStorageScanner(private val context: Context) : StorageScanner {
    override suspend fun scan(limits: ScanLimits): StorageScanResult = withContext(Dispatchers.IO) {
        scanBlocking(limits)
    }

    fun scanBlocking(limits: ScanLimits = ScanLimits.ENHANCED): StorageScanResult {
        val startedAt = System.currentTimeMillis()
        val rootDir = Environment.getExternalStorageDirectory()
        val rootPath = rootDir.absolutePath
        val rootCanonical = runCatching { rootDir.canonicalPath }.getOrDefault(rootPath)
        val session = ScanSession(
            rootPath = rootPath,
            rootCanonical = rootCanonical,
            rootPrefix = if (rootCanonical.endsWith(File.separator)) rootCanonical else rootCanonical + File.separator,
            limits = limits,
        )
        session.run()
        val ownCache = collectOwnCacheSuggestions()
        val cacheDirs = (session.cacheDirs + ownCache)
            .filter { it.sizeBytes > 0L || it.fileCount > 0 }
            .sortedWith(compareByDescending<CacheSuggestion> { it.sizeBytes }.thenBy { it.name })
            .take(limits.maxCacheSuggestions)
        return StorageScanResult(
            rootPath = rootPath,
            totalBytes = session.totalBytes,
            totalFiles = session.totalFiles,
            categories = session.categorySummaries(),
            largeFiles = StorageRules.largeFiles(session.largeRecords(), limit = limits.maxLargeFiles),
            emptyDirs = session.emptyDirs
                .sortedBy { it.path.lowercase(Locale.ROOT) }
                .take(limits.maxEmptyDirSuggestions),
            cacheDirs = cacheDirs,
            truncated = session.truncated || session.droppedFiles > 0,
            scannedAtMillis = startedAt,
            unreadableDirs = session.unreadableDirs,
            files = session.keptFiles(),
        )
    }

    private inner class ScanSession(
        val rootPath: String,
        val rootCanonical: String,
        val rootPrefix: String,
        val limits: ScanLimits,
    ) {
        val fileHeap = java.util.PriorityQueue<FileRecord>(
            limits.maxFilesKept + 1,
            StorageRules.fileKeepWorstFirst(),
        )
        val largeHeap = java.util.PriorityQueue<FileRecord>(
            limits.maxLargeFiles + 1,
            StorageRules.fileKeepWorstFirst(),
        )
        val emptyDirs = ArrayList<EmptyDirSuggestion>()
        val cacheDirs = ArrayList<CacheSuggestion>()
        val categoryBytes = LongArray(StorageCategory.entries.size)
        val categoryCounts = IntArray(StorageCategory.entries.size)
        val visitedCanonical = HashSet<String>()

        var totalBytes = 0L
        var totalFiles = 0
        var unreadableDirs = 0
        var truncated = false
        var limitReached = false
        var droppedFiles = 0

        /** 用大小为上限的堆保留体积最大的文件记录，避免记录全部驻留内存。 */
        fun keepFile(record: FileRecord) {
            if (fileHeap.size < limits.maxFilesKept) {
                fileHeap.add(record)
                return
            }
            val worst = fileHeap.peek() ?: return
            if (StorageRules.fileKeepWorstFirst().compare(record, worst) > 0) {
                fileHeap.poll()
                fileHeap.add(record)
            }
            droppedFiles++
        }

        fun keptFiles(): List<FileRecord> =
            fileHeap.sortedWith(StorageRules.fileKeepWorstFirst().reversed())

        fun largeRecords(): List<FileRecord> = largeHeap.toList()

        /** 用大小为上限的堆保留体积最大的大文件，避免先遍历到的较小大文件挤掉真正更大的文件。 */
        fun keepLarge(record: FileRecord) {
            if (largeHeap.size < limits.maxLargeFiles) {
                largeHeap.add(record)
                return
            }
            val worst = largeHeap.peek() ?: return
            if (StorageRules.fileKeepWorstFirst().compare(record, worst) > 0) {
                largeHeap.poll()
                largeHeap.add(record)
            }
        }

        fun run() {
            visitedCanonical.add(rootCanonical)
            val children = try {
                File(rootPath).listFiles()
            } catch (_: Exception) {
                null
            }
            if (children == null) {
                unreadableDirs++
                return
            }
            walk(File(rootPath), children, isRoot = true, activeCacheIndex = -1, depth = 0)
        }

        fun categorySummaries(): List<CategorySummary> =
            StorageCategory.entries.mapIndexed { index, category ->
                CategorySummary(category, categoryBytes[index], categoryCounts[index])
            }

        private fun walk(
            dir: File,
            children: Array<File>,
            isRoot: Boolean,
            activeCacheIndex: Int,
            depth: Int,
        ) {
            for (entry in children) {
                if (limitReached) return
                if (entry.isDirectory) {
                    val name = entry.name
                    if (isRoot && StorageRules.isProtectedTopLevel(name)) continue
                    if (isRoot && name == "..") continue
                    if (depth + 1 > limits.maxScanDepth) {
                        truncated = true
                        continue
                    }
                    val canonical = try {
                        entry.canonicalPath
                    } catch (_: Exception) {
                        unreadableDirs++
                        continue
                    }
                    if (canonical != rootCanonical && !canonical.startsWith(rootPrefix)) continue
                    // 先跳过符号链接再加入已访问集合，避免链接先被遍历时占了真实目录的规范路径导致漏扫。
                    if (isSymbolicLink(entry)) continue
                    if (!visitedCanonical.add(canonical)) continue

                    val childEntries = try {
                        entry.listFiles()
                    } catch (_: Exception) {
                        null
                    }
                    if (childEntries == null) {
                        unreadableDirs++
                        continue
                    }
                    if (childEntries.isEmpty()) {
                        if (!isRoot) {
                            emptyDirs.add(EmptyDirSuggestion(path = entry.absolutePath, name = name))
                        }
                        continue
                    }

                    val beforeBytes = totalBytes
                    val beforeFiles = totalFiles
                    var childCacheIndex = activeCacheIndex
                    if (activeCacheIndex < 0 && StorageRules.isCacheDirName(name)) {
                        childCacheIndex = cacheDirs.size
                        cacheDirs.add(
                            CacheSuggestion(
                                path = entry.absolutePath,
                                name = name,
                                sizeBytes = 0L,
                                fileCount = 0,
                            ),
                        )
                    }
                    walk(entry, childEntries, isRoot = false, activeCacheIndex = childCacheIndex, depth = depth + 1)
                    if (activeCacheIndex < 0 && childCacheIndex >= 0) {
                        cacheDirs[childCacheIndex] = cacheDirs[childCacheIndex].copy(
                            sizeBytes = totalBytes - beforeBytes,
                            fileCount = totalFiles - beforeFiles,
                        )
                    }
                } else if (entry.isFile) {
                    if (isSymbolicLink(entry)) continue
                    if (totalFiles >= limits.maxScannedFiles) {
                        truncated = true
                        limitReached = true
                        return
                    }
                    val length = entry.length().coerceAtLeast(0L)
                    val name = entry.name
                    val category = StorageRules.classify(name)
                    totalBytes += length
                    totalFiles++
                    categoryBytes[category.ordinal] += length
                    categoryCounts[category.ordinal]++
                    val record = FileRecord(
                        path = entry.absolutePath,
                        name = name,
                        sizeBytes = length,
                        lastModified = entry.lastModified(),
                        category = category,
                    )
                    keepFile(record)
                    if (length >= StorageRules.LARGE_FILE_THRESHOLD_BYTES) {
                        keepLarge(record)
                    }
                }
            }
        }
    }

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
