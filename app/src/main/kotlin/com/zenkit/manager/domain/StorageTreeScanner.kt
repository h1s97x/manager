package com.zenkit.manager.domain

import com.zenkit.manager.domain.model.CacheSuggestion
import com.zenkit.manager.domain.model.CategorySummary
import com.zenkit.manager.domain.model.EmptyDirSuggestion
import com.zenkit.manager.domain.model.FileRecord
import com.zenkit.manager.domain.model.ScanLimits
import com.zenkit.manager.domain.model.StorageCategory
import com.zenkit.manager.domain.model.StorageRoot
import com.zenkit.manager.domain.model.StorageRules
import com.zenkit.manager.domain.model.StorageVolumeSummary
import java.io.File
import java.nio.file.Files
import java.util.Locale
import java.util.PriorityQueue

/** 多卷目录树扫描的原始汇总（不含本应用自身缓存与最终整理）。 */
data class StorageTreeScan(
    val volumes: List<StorageVolumeSummary>,
    val totalBytes: Long,
    val totalFiles: Int,
    val categories: List<CategorySummary>,
    val largeFiles: List<FileRecord>,
    val emptyDirs: List<EmptyDirSuggestion>,
    val cacheDirs: List<CacheSuggestion>,
    val truncated: Boolean,
    val unreadableDirs: Int,
    val files: List<FileRecord>,
)

/**
 * 多卷共享存储目录树扫描：只用 java.io / java.nio，不依赖 Android 框架，便于单测。
 * 各卷共享同一组扫描上限与有界堆；主卷（列表第一个）始终保留在 [StorageTreeScan.volumes] 中，
 * 其余卷仅在可读（能列出根目录）时计入，避免已卸载或不可访问的卷显示为 0 字节。
 */
object StorageTreeScanner {
    fun scan(
        roots: List<StorageRoot>,
        limits: ScanLimits = ScanLimits.ENHANCED,
        largeFileThreshold: Long = StorageRules.LARGE_FILE_THRESHOLD_BYTES,
    ): StorageTreeScan = Session(limits, largeFileThreshold).run(roots)

    private class Session(
        private val limits: ScanLimits,
        private val largeFileThreshold: Long,
    ) {
        private val fileHeap = PriorityQueue<FileRecord>(
            limits.maxFilesKept + 1,
            StorageRules.fileKeepWorstFirst(),
        )
        private val largeHeap = PriorityQueue<FileRecord>(
            limits.maxLargeFiles + 1,
            StorageRules.fileKeepWorstFirst(),
        )
        private val emptyDirs = ArrayList<EmptyDirSuggestion>()
        private val cacheDirs = ArrayList<CacheSuggestion>()
        private val categoryBytes = LongArray(StorageCategory.entries.size)
        private val categoryCounts = IntArray(StorageCategory.entries.size)
        private val visitedCanonical = HashSet<String>()

        private var totalBytes = 0L
        private var totalFiles = 0
        private var unreadableDirs = 0
        private var truncated = false
        private var limitReached = false
        private var droppedFiles = 0

        fun run(roots: List<StorageRoot>): StorageTreeScan {
            val effectiveRoots = effectiveRoots(roots)
            val volumes = ArrayList<StorageVolumeSummary>()
            for ((index, root) in effectiveRoots.withIndex()) {
                val isPrimary = index == 0
                if (limitReached && !isPrimary) break
                val rootPath = root.rootPath
                val rootDir = File(rootPath)
                val rootCanonical = runCatching { rootDir.canonicalPath }.getOrDefault(rootPath)
                val rootPrefix = if (rootCanonical.endsWith(File.separator)) {
                    rootCanonical
                } else {
                    rootCanonical + File.separator
                }
                val beforeBytes = totalBytes
                val beforeFiles = totalFiles
                visitedCanonical.add(rootCanonical)
                val children = try {
                    rootDir.listFiles()
                } catch (_: Exception) {
                    null
                }
                if (children == null) {
                    unreadableDirs++
                    if (isPrimary) {
                        volumes.add(StorageVolumeSummary(rootPath, 0L, 0, root.removable))
                    }
                    continue
                }
                walk(rootCanonical, rootPrefix, children, isRoot = true, activeCacheIndex = -1, depth = 0)
                volumes.add(
                    StorageVolumeSummary(
                        rootPath = rootPath,
                        totalBytes = totalBytes - beforeBytes,
                        totalFiles = totalFiles - beforeFiles,
                        removable = root.removable,
                    ),
                )
            }
            return StorageTreeScan(
                volumes = volumes,
                totalBytes = totalBytes,
                totalFiles = totalFiles,
                categories = StorageCategory.entries.mapIndexed { index, category ->
                    CategorySummary(category, categoryBytes[index], categoryCounts[index])
                },
                largeFiles = StorageRules.largeFiles(
                    largeHeap.toList(),
                    threshold = largeFileThreshold,
                    limit = limits.maxLargeFiles,
                ),
                emptyDirs = emptyDirs
                    .sortedBy { it.path.lowercase(Locale.ROOT) }
                    .take(limits.maxEmptyDirSuggestions),
                cacheDirs = cacheDirs
                    .filter { it.sizeBytes > 0L || it.fileCount > 0 }
                    .sortedWith(compareByDescending<CacheSuggestion> { it.sizeBytes }.thenBy { it.name })
                    .take(limits.maxCacheSuggestions),
                truncated = truncated || droppedFiles > 0,
                unreadableDirs = unreadableDirs,
                files = fileHeap.sortedWith(StorageRules.fileKeepWorstFirst().reversed()),
            )
        }

        /** 规范化、去重并把主卷放到最前；与已接受卷相同或互为父子的候选会被丢弃。 */
        private fun effectiveRoots(roots: List<StorageRoot>): List<StorageRoot> {
            if (roots.isEmpty()) return emptyList()
            val merged = StorageRootPaths.merge(roots.first().rootPath, roots.drop(1).map { it.rootPath })
            return merged.map { path ->
                val original = roots.firstOrNull { StorageRules.normalizePath(it.rootPath) == path }
                StorageRoot(rootPath = path, removable = original?.removable ?: false)
            }
        }

        /** 用大小为上限的堆保留体积最大的文件记录，避免记录全部驻留内存。 */
        private fun keepFile(record: FileRecord) {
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

        /** 用大小为上限的堆保留体积最大的大文件，避免先遍历到的较小大文件挤掉真正更大的文件。 */
        private fun keepLarge(record: FileRecord) {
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

        private fun walk(
            rootCanonical: String,
            rootPrefix: String,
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
                    walk(rootCanonical, rootPrefix, childEntries, isRoot = false, activeCacheIndex = childCacheIndex, depth = depth + 1)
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
                    if (length >= largeFileThreshold) {
                        keepLarge(record)
                    }
                }
            }
        }

        private fun isSymbolicLink(file: File): Boolean = try {
            Files.isSymbolicLink(file.toPath())
        } catch (_: Exception) {
            false
        }
    }
}
