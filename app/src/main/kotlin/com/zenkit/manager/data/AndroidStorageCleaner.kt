package com.zenkit.manager.data

import android.content.Context
import com.zenkit.manager.domain.model.CacheSuggestion
import com.zenkit.manager.domain.model.CleanResult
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
        deleteFileBlocking(rootPath, path)
    }

    override suspend fun cleanCache(rootPath: String, suggestions: List<CacheSuggestion>): CleanResult =
        withContext(Dispatchers.IO) {
            val failures = ArrayList<String>()
            var removed = 0
            var freed = 0L
            val root = canonical(rootPath)
            if (root == null) {
                return@withContext CleanResult(0, 0L, listOf("无法解析存储根目录"))
            }
            for (suggestion in suggestions) {
                if (suggestion.isOwnAppCache) {
                    val target = canonical(suggestion.path)
                    val allowed = ownCachePaths()
                    if (target == null || allowed.none { it.path == target.path } || !File(target.path).isDirectory) {
                        failures.add("${suggestion.name}：不是本应用缓存目录")
                        continue
                    }
                    if (isSymbolicLink(File(target.path))) {
                        failures.add("${suggestion.name}：跳过符号链接")
                        continue
                    }
                    val result = deleteContents(File(target.path), target)
                    removed += result.removedItems
                    freed += result.freedBytes
                    failures += result.failures
                } else {
                    val target = validateCacheDir(root, suggestion.path)
                    if (target == null) {
                        failures.add("${suggestion.name}：目录无效或受保护")
                        continue
                    }
                    val result = deleteContents(File(target.path), target)
                    removed += result.removedItems
                    freed += result.freedBytes
                    failures += result.failures
                }
            }
            CleanResult(removed, freed, failures)
        }

    override suspend fun cleanEmptyDirs(rootPath: String, dirs: List<EmptyDirSuggestion>): CleanResult =
        withContext(Dispatchers.IO) {
            val failures = ArrayList<String>()
            var removed = 0
            val root = canonical(rootPath) ?: return@withContext CleanResult(0, 0L, listOf("无法解析存储根目录"))
            val ordered = dirs.sortedWith(compareByDescending<EmptyDirSuggestion> { it.path.length }.thenBy { it.path })
            for (suggestion in ordered) {
                val target = canonical(suggestion.path)
                if (target == null || !isSafeSharedPath(root, target)) {
                    failures.add("${suggestion.name}：目录无效或受保护")
                    continue
                }
                val file = File(target.path)
                if (!file.isDirectory || isSymbolicLink(file)) {
                    failures.add("${suggestion.name}：不是普通目录")
                    continue
                }
                val children = runCatching { file.listFiles() }.getOrNull()
                if (children == null) {
                    failures.add("${suggestion.name}：无法读取目录")
                    continue
                }
                if (children.isNotEmpty()) {
                    // 清理过程中目录里又出现了新文件，保守跳过，不算失败。
                    continue
                }
                if (file.delete()) {
                    removed++
                } else {
                    failures.add("${suggestion.name}：删除失败")
                }
            }
            CleanResult(removed, 0L, failures)
        }

    private fun deleteFileBlocking(rootPath: String, path: String): CleanResult {
        if (path.isBlank()) return CleanResult(0, 0L, listOf("无效文件路径"))
        val root = canonical(rootPath) ?: return CleanResult(0, 0L, listOf("无法解析存储根目录"))
        val raw = File(path)
        val target = canonical(path) ?: return CleanResult(0, 0L, listOf("无法解析文件路径"))
        if (!isSafeSharedPath(root, target)) {
            return CleanResult(0, 0L, listOf("文件不在可清理的共享存储范围内"))
        }
        val file = File(target.path)
        if (isSymbolicLink(file) || isSymbolicLink(raw)) {
            return CleanResult(0, 0L, listOf("跳过符号链接"))
        }
        if (!file.exists()) return CleanResult(0, 0L, listOf("文件不存在"))
        if (!file.isFile) return CleanResult(0, 0L, listOf("不是普通文件"))
        val size = file.length().coerceAtLeast(0L)
        return if (file.delete()) {
            CleanResult(1, size, emptyList())
        } else {
            CleanResult(0, 0L, listOf("删除失败，可能没有写入权限"))
        }
    }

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
            failures.add("${dir.name}：目录层级过深")
            return
        }
        val children = runCatching { dir.listFiles() }.getOrNull()
        if (children == null) {
            failures.add("${dir.name}：无法读取目录")
            return
        }
        for (child in children) {
            val canonical = canonical(child.path)
            if (canonical == null || !isWithin(allowedRoot, canonical)) {
                failures.add("${child.name}：路径越界")
                continue
            }
            if (isSymbolicLink(child)) {
                failures.add("${child.name}：跳过符号链接")
                continue
            }
            if (child.isDirectory) {
                deleteChildren(child, allowedRoot, depth + 1, removed, freed, failures)
                if (child.delete()) {
                    removed[0]++
                } else {
                    failures.add("${child.name}：目录删除失败")
                }
            } else {
                val size = child.length().coerceAtLeast(0L)
                if (child.delete()) {
                    removed[0]++
                    freed[0] += size
                } else {
                    failures.add("${child.name}：删除失败")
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
