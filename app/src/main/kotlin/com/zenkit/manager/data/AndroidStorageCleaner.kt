package com.zenkit.manager.data

import android.content.Context
import com.zenkit.manager.R
import com.zenkit.manager.domain.model.CacheSuggestion
import com.zenkit.manager.domain.model.CleanItemResult
import com.zenkit.manager.domain.model.CleanItemStatus
import com.zenkit.manager.domain.model.CleanResult
import com.zenkit.manager.domain.model.CleanupItemKind
import com.zenkit.manager.domain.model.CleanupPlanner
import com.zenkit.manager.domain.model.EmptyDirSuggestion
import com.zenkit.manager.domain.model.StorageRules
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.file.Files

/**
 * 清理执行器：所有删除都限定在共享存储根目录（或本应用自己的缓存目录）内，
 * 跳过受保护目录与符号链接，并且只删除缓存目录的内容、保留缓存目录本身。
 * 调用前界面必须已经向用户确认。
 */
class AndroidStorageCleaner(private val context: Context) : StorageCleaner {
    override suspend fun deleteFile(rootPath: String, path: String): CleanResult = withContext(Dispatchers.IO) {
        val raw = deleteFileBlocking(rootPath, path)
        raw.copy(
            itemResults = listOf(
                itemResult(
                    itemId = CleanupPlanner.itemId(CleanupItemKind.FILE, path),
                    name = File(path).name.ifEmpty { path },
                    kind = CleanupItemKind.FILE,
                    result = raw,
                ),
            ),
        )
    }

    override suspend fun cleanCache(rootPath: String, suggestions: List<CacheSuggestion>): CleanResult =
        withContext(Dispatchers.IO) {
            val failures = ArrayList<String>()
            val itemResults = ArrayList<CleanItemResult>()
            var removed = 0
            var freed = 0L
            val root = canonical(rootPath)
            if (root == null) {
                return@withContext CleanResult(0, 0L, listOf(context.getString(R.string.cleaner_invalid_root)))
            }
            for (suggestion in suggestions) {
                val itemId = CleanupPlanner.itemId(CleanupItemKind.CACHE_DIR, suggestion.path)
                if (suggestion.isOwnAppCache) {
                    val target = canonical(suggestion.path)
                    val allowed = ownCachePaths()
                    if (target == null || allowed.none { it.path == target.path } || !File(target.path).isDirectory) {
                        val message = context.getString(R.string.cleaner_not_own_cache, suggestion.name)
                        failures.add(message)
                        itemResults.add(failedItem(itemId, suggestion.name, CleanupItemKind.CACHE_DIR, message))
                        continue
                    }
                    if (isSymbolicLink(File(target.path))) {
                        val message = context.getString(R.string.cleaner_skip_symlink, suggestion.name)
                        failures.add(message)
                        itemResults.add(failedItem(itemId, suggestion.name, CleanupItemKind.CACHE_DIR, message))
                        continue
                    }
                    val result = deleteContents(File(target.path), target)
                    removed += result.removedItems
                    freed += result.freedBytes
                    failures += result.failures
                    itemResults.add(itemResult(itemId, suggestion.name, CleanupItemKind.CACHE_DIR, result))
                } else {
                    val target = validateCacheDir(root, suggestion.path)
                    if (target == null) {
                        val message = context.getString(R.string.cleaner_invalid_or_protected, suggestion.name)
                        failures.add(message)
                        itemResults.add(failedItem(itemId, suggestion.name, CleanupItemKind.CACHE_DIR, message))
                        continue
                    }
                    val result = deleteContents(File(target.path), target)
                    removed += result.removedItems
                    freed += result.freedBytes
                    failures += result.failures
                    itemResults.add(itemResult(itemId, suggestion.name, CleanupItemKind.CACHE_DIR, result))
                }
            }
            CleanResult(removed, freed, failures, itemResults)
        }

    override suspend fun cleanEmptyDirs(rootPath: String, dirs: List<EmptyDirSuggestion>): CleanResult =
        withContext(Dispatchers.IO) {
            val failures = ArrayList<String>()
            val itemResults = ArrayList<CleanItemResult>()
            var removed = 0
            val root = canonical(rootPath) ?: return@withContext CleanResult(0, 0L, listOf(context.getString(R.string.cleaner_invalid_root)))
            val ordered = dirs.sortedWith(compareByDescending<EmptyDirSuggestion> { it.path.length }.thenBy { it.path })
            for (suggestion in ordered) {
                val itemId = CleanupPlanner.itemId(CleanupItemKind.EMPTY_DIR, suggestion.path)
                val target = canonical(suggestion.path)
                if (target == null || !isSafeSharedPath(root, target)) {
                    val message = context.getString(R.string.cleaner_invalid_or_protected, suggestion.name)
                    failures.add(message)
                    itemResults.add(failedItem(itemId, suggestion.name, CleanupItemKind.EMPTY_DIR, message))
                    continue
                }
                val file = File(target.path)
                if (!file.isDirectory || isSymbolicLink(file)) {
                    val message = context.getString(R.string.cleaner_not_directory, suggestion.name)
                    failures.add(message)
                    itemResults.add(failedItem(itemId, suggestion.name, CleanupItemKind.EMPTY_DIR, message))
                    continue
                }
                val children = runCatching { file.listFiles() }.getOrNull()
                if (children == null) {
                    val message = context.getString(R.string.cleaner_unreadable_dir, suggestion.name)
                    failures.add(message)
                    itemResults.add(failedItem(itemId, suggestion.name, CleanupItemKind.EMPTY_DIR, message))
                    continue
                }
                if (children.isNotEmpty()) {
                    // 清理过程中目录里又出现了新文件，保守跳过，不算失败。
                    itemResults.add(
                        CleanItemResult(
                            itemId = itemId,
                            name = suggestion.name,
                            kind = CleanupItemKind.EMPTY_DIR,
                            status = CleanItemStatus.SKIPPED,
                        ),
                    )
                    continue
                }
                if (file.delete()) {
                    removed++
                    itemResults.add(
                        CleanItemResult(
                            itemId = itemId,
                            name = suggestion.name,
                            kind = CleanupItemKind.EMPTY_DIR,
                            status = CleanItemStatus.REMOVED,
                            removedItems = 1,
                        ),
                    )
                } else {
                    val message = context.getString(R.string.cleaner_delete_failed, suggestion.name)
                    failures.add(message)
                    itemResults.add(failedItem(itemId, suggestion.name, CleanupItemKind.EMPTY_DIR, message))
                }
            }
            CleanResult(removed, 0L, failures, itemResults)
        }

    private fun deleteFileBlocking(rootPath: String, path: String): CleanResult {
        if (path.isBlank()) return CleanResult(0, 0L, listOf(context.getString(R.string.cleaner_invalid_file_path)))
        val root = canonical(rootPath) ?: return CleanResult(0, 0L, listOf(context.getString(R.string.cleaner_invalid_root)))
        val raw = File(path)
        val target = canonical(path) ?: return CleanResult(0, 0L, listOf(context.getString(R.string.cleaner_invalid_path)))
        if (!isSafeSharedPath(root, target)) {
            return CleanResult(0, 0L, listOf(context.getString(R.string.cleaner_outside_shared)))
        }
        val file = File(target.path)
        if (isSymbolicLink(file) || isSymbolicLink(raw)) {
            return CleanResult(0, 0L, listOf(context.getString(R.string.cleaner_skip_symlink_plain)))
        }
        if (!file.exists()) return CleanResult(0, 0L, listOf(context.getString(R.string.cleaner_missing_file)))
        if (!file.isFile) return CleanResult(0, 0L, listOf(context.getString(R.string.cleaner_not_regular_file)))
        val size = file.length().coerceAtLeast(0L)
        return if (file.delete()) {
            CleanResult(1, size, emptyList())
        } else {
            CleanResult(0, 0L, listOf(context.getString(R.string.cleaner_delete_write_failed)))
        }
    }

    /** 汇总单项执行结果：没有失败记为已删除，有失败则记为失败并保留已释放的体积。 */
    private fun itemResult(
        itemId: String,
        name: String,
        kind: CleanupItemKind,
        result: CleanResult,
    ): CleanItemResult = CleanItemResult(
        itemId = itemId,
        name = name,
        kind = kind,
        status = if (result.failures.isEmpty()) CleanItemStatus.REMOVED else CleanItemStatus.FAILED,
        removedItems = result.removedItems,
        freedBytes = result.freedBytes,
        detail = result.failures.firstOrNull(),
    )

    private fun failedItem(
        itemId: String,
        name: String,
        kind: CleanupItemKind,
        detail: String,
    ): CleanItemResult = CleanItemResult(
        itemId = itemId,
        name = name,
        kind = kind,
        status = CleanItemStatus.FAILED,
        detail = detail,
    )

    private fun validateCacheDir(root: File, path: String): File? {
        val target = canonical(path) ?: return null
        if (!isSafeSharedPath(root, target)) return null
        val relative = relativeSegments(root, target) ?: return null
        if (relative.isEmpty()) return null
        if (relative.none { StorageRules.isCacheDirName(it) }) return null
        val file = File(target.path)
        if (!file.isDirectory || isSymbolicLink(file)) return null
        return target
    }

    private fun isSafeSharedPath(root: File, target: File): Boolean {
        if (target.path == root.path) return false
        if (!isWithin(root, target)) return false
        val segments = relativeSegments(root, target) ?: return false
        if (segments.isEmpty()) return false
        if (segments.any { it == ".." || it.isEmpty() }) return false
        if (StorageRules.isProtectedTopLevel(segments.first())) return false
        return true
    }

    private fun isWithin(root: File, target: File): Boolean {
        val rootPath = root.path.trimEnd(File.separatorChar)
        return target.path.startsWith(rootPath + File.separator)
    }

    private fun relativeSegments(root: File, target: File): List<String>? {
        val rootPath = root.path.trimEnd(File.separatorChar)
        val prefix = rootPath + File.separator
        if (!target.path.startsWith(prefix)) return null
        return target.path.removePrefix(prefix).split(File.separatorChar).filter { it.isNotEmpty() }
    }

    private fun deleteContents(dir: File, allowedRoot: File): CleanResult {
        val failures = ArrayList<String>()
        val removed = intArrayOf(0)
        val freed = longArrayOf(0L)
        deleteChildren(dir, allowedRoot, 0, removed, freed, failures)
        return CleanResult(removed[0], freed[0], failures)
    }

    private fun deleteChildren(
        dir: File,
        allowedRoot: File,
        depth: Int,
        removed: IntArray,
        freed: LongArray,
        failures: MutableList<String>,
    ) {
        if (depth > MAX_DEPTH) {
            failures.add(context.getString(R.string.cleaner_too_deep, dir.name))
            return
        }
        val children = runCatching { dir.listFiles() }.getOrNull()
        if (children == null) {
            failures.add(context.getString(R.string.cleaner_unreadable_dir, dir.name))
            return
        }
        for (child in children) {
            val canonical = canonical(child.path)
            if (canonical == null || !isWithin(allowedRoot, canonical)) {
                failures.add(context.getString(R.string.cleaner_path_out_of_bounds, child.name))
                continue
            }
            if (isSymbolicLink(child)) {
                failures.add(context.getString(R.string.cleaner_skip_symlink, child.name))
                continue
            }
            if (child.isDirectory) {
                deleteChildren(child, allowedRoot, depth + 1, removed, freed, failures)
                if (child.delete()) {
                    removed[0]++
                } else {
                    failures.add(context.getString(R.string.cleaner_dir_delete_failed, child.name))
                }
            } else {
                val size = child.length().coerceAtLeast(0L)
                if (child.delete()) {
                    removed[0]++
                    freed[0] += size
                } else {
                    failures.add(context.getString(R.string.cleaner_delete_failed, child.name))
                }
            }
        }
    }

    private fun ownCachePaths(): List<File> {
        val result = ArrayList<File>()
        canonical(runCatching { context.cacheDir }.getOrNull()?.absolutePath ?: "")?.let { result.add(it) }
        canonical(runCatching { context.externalCacheDir }.getOrNull()?.absolutePath ?: "")?.let { result.add(it) }
        return result
    }

    private fun canonical(path: String): File? {
        if (path.isBlank()) return null
        return try {
            File(path).canonicalFile
        } catch (_: Exception) {
            null
        }
    }

    private fun isSymbolicLink(file: File): Boolean = try {
        Files.isSymbolicLink(file.toPath())
    } catch (_: Exception) {
        false
    }

    private companion object {
        const val MAX_DEPTH = 32
    }
}
