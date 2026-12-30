package com.zenkit.manager.data

import com.zenkit.manager.domain.model.CleanupItem
import com.zenkit.manager.domain.model.CleanupItemKind
import com.zenkit.manager.domain.model.RecycleBin
import com.zenkit.manager.domain.model.StorageRules
import com.zenkit.manager.domain.model.TrashActionResult
import com.zenkit.manager.domain.model.TrashCodec
import com.zenkit.manager.domain.model.TrashEntry
import com.zenkit.manager.domain.model.TrashEntryKind
import com.zenkit.manager.domain.model.TrashFailure
import com.zenkit.manager.domain.model.TrashFailureReason
import com.zenkit.manager.domain.model.TrashMoveResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.file.Files
import java.util.concurrent.atomic.AtomicLong

/**
 * 基于文件系统的回收站：把可回退的清理项移入 [trashDir]，清单写在 [manifestFile]。
 *
 * 安全边界：
 * - 只接受共享存储根目录内、非受保护目录、非回收站内的普通文件与空文件夹；
 * - 缓存目录不可恢复，直接拒绝，不走回收站；
 * - 移动失败或清单写不进去时把文件搬回原位，不留半截状态；
 * - 永久删除时不跟随符号链接，删不掉的条目保留在清单里等待重试。
 *
 * 清单放在应用私有目录，回收站内容用「id-原文件名」命名，卸载应用后仍可手动找回。
 */
class FileRecycleBin(
    private val trashDir: File,
    private val manifestFile: File,
    private val clock: () -> Long = System::currentTimeMillis,
    private val idFactory: (() -> String)? = null,
) : RecycleBin {

    private val mutex = Mutex()
    private val sequence = AtomicLong(0L)

    override suspend fun entries(): List<TrashEntry> = withContext(Dispatchers.IO) {
        mutex.withLock {
            val all = readManifest()
            val alive = all.filter { storedFileOf(it).exists() }
            if (alive.size != all.size) saveManifest(alive)
            alive
        }
    }

    override suspend fun moveToTrash(rootPath: String, item: CleanupItem): TrashMoveResult =
        withContext(Dispatchers.IO) {
            mutex.withLock { moveBlocking(rootPath, item) }
        }

    override suspend fun restore(entry: TrashEntry): TrashActionResult = withContext(Dispatchers.IO) {
        mutex.withLock { restoreBlocking(entry) }
    }

    override suspend fun purge(entries: List<TrashEntry>): TrashActionResult = withContext(Dispatchers.IO) {
        mutex.withLock { purgeBlocking(entries) }
    }

    private fun moveBlocking(rootPath: String, item: CleanupItem): TrashMoveResult {
        if (!item.reversible || item.kind == CleanupItemKind.CACHE_DIR) {
            return TrashMoveResult(failureReason = TrashFailureReason.UNSUPPORTED_KIND)
        }
        val root = canonical(rootPath) ?: return TrashMoveResult(failureReason = TrashFailureReason.INVALID_PATH)
        val target = canonical(item.path) ?: return TrashMoveResult(failureReason = TrashFailureReason.INVALID_PATH)
        rejectReason(root, target)?.let { return TrashMoveResult(failureReason = it) }
        if (!target.exists()) return TrashMoveResult(failureReason = TrashFailureReason.MISSING)
        if (isSymbolicLink(target) || isSymbolicLink(File(item.path))) {
            return TrashMoveResult(failureReason = TrashFailureReason.SYMLINK)
        }
        when (item.kind) {
            CleanupItemKind.FILE -> {
                if (!target.isFile) return TrashMoveResult(failureReason = TrashFailureReason.WRONG_TYPE)
            }
            CleanupItemKind.EMPTY_DIR -> {
                if (!target.isDirectory) return TrashMoveResult(failureReason = TrashFailureReason.WRONG_TYPE)
                val children = runCatching { target.listFiles() }.getOrNull()
                    ?: return TrashMoveResult(failureReason = TrashFailureReason.UNREADABLE)
                if (children.isNotEmpty()) return TrashMoveResult(failureReason = TrashFailureReason.NOT_EMPTY)
            }
            CleanupItemKind.CACHE_DIR -> return TrashMoveResult(failureReason = TrashFailureReason.UNSUPPORTED_KIND)
        }
        if (!ensureTrashDir()) return TrashMoveResult(failureReason = TrashFailureReason.TRASH_UNAVAILABLE)

        val id = nextId()
        val entry = TrashEntry(
            id = id,
            kind = if (item.kind == CleanupItemKind.FILE) TrashEntryKind.FILE else TrashEntryKind.DIRECTORY,
            originalPath = target.path,
            rootPath = root.path,
            name = item.name.ifEmpty { target.name },
            sizeBytes = if (item.kind == CleanupItemKind.FILE) lengthOf(target) else 0L,
            fileCount = if (item.kind == CleanupItemKind.FILE) 1 else 0,
            deletedAtMillis = clock(),
        )
        val stored = storedFileOf(entry)
        if (stored.exists()) return TrashMoveResult(failureReason = TrashFailureReason.MOVE_FAILED)
        if (!moveInto(target, stored)) return TrashMoveResult(failureReason = TrashFailureReason.MOVE_FAILED)

        val updated = listOf(entry) + readManifest()
        if (!saveManifest(updated)) {
            // 清单没写成功就把文件搬回去，避免出现无法恢复的孤儿文件。
            moveInto(stored, target)
            return TrashMoveResult(failureReason = TrashFailureReason.MANIFEST_FAILED)
        }
        return TrashMoveResult(entry = entry)
    }

    private fun restoreBlocking(entry: TrashEntry): TrashActionResult {
        val stored = storedFileOf(entry)
        val root = canonical(entry.rootPath)
            ?: return failedAction(entry, TrashFailureReason.INVALID_PATH)
        val original = canonical(entry.originalPath)
            ?: return failedAction(entry, TrashFailureReason.INVALID_PATH)
        val rejected = rejectReason(root, original)
        if (rejected != null) return failedAction(entry, rejected)
        if (!stored.exists()) return failedAction(entry, TrashFailureReason.MISSING)
        if (original.exists()) return failedAction(entry, TrashFailureReason.ORIGINAL_EXISTS)
        val parent = original.parentFile
        if (parent == null || !parent.isDirectory) {
            return failedAction(entry, TrashFailureReason.RESTORE_FAILED)
        }
        if (!moveInto(stored, original)) return failedAction(entry, TrashFailureReason.RESTORE_FAILED)

        val remaining = readManifest().filterNot { it.id == entry.id }
        if (!saveManifest(remaining)) {
            // 文件已经回到原位，只是清单没更新；下次读取时会自动丢弃这条失效记录。
            return failedAction(entry, TrashFailureReason.MANIFEST_FAILED)
        }
        return TrashActionResult(succeeded = 1)
    }

    private fun purgeBlocking(entries: List<TrashEntry>): TrashActionResult {
        if (entries.isEmpty()) return TrashActionResult()
        val failures = ArrayList<TrashFailure>()
        val purgedIds = HashSet<String>()
        var succeeded = 0
        var freed = 0L
        for (entry in entries) {
            val stored = storedFileOf(entry)
            if (!stored.exists()) {
                purgedIds += entry.id
                failures += TrashFailure(entry.id, entry.name, TrashFailureReason.MISSING)
                continue
            }
            if (isSymbolicLink(stored)) {
                failures += TrashFailure(entry.id, entry.name, TrashFailureReason.SYMLINK)
                continue
            }
            val bytes = measure(stored)
            if (!deleteStored(stored)) {
                failures += TrashFailure(entry.id, entry.name, TrashFailureReason.PURGE_FAILED)
                continue
            }
            succeeded++
            freed += bytes
            purgedIds += entry.id
        }
        val remaining = readManifest().filterNot { it.id in purgedIds }
        if (!saveManifest(remaining)) {
            failures += TrashFailure(entryId = "", name = manifestFile.name, reason = TrashFailureReason.MANIFEST_FAILED)
        }
        return TrashActionResult(succeeded = succeeded, freedBytes = freed, failures = failures)
    }

    private fun failedAction(entry: TrashEntry, reason: TrashFailureReason) = TrashActionResult(
        failures = listOf(TrashFailure(entryId = entry.id, name = entry.name, reason = reason)),
    )

    /** 返回拒绝原因；通过校验时返回 null。 */
    private fun rejectReason(root: File, target: File): TrashFailureReason? {
        if (target.path == root.path) return TrashFailureReason.INVALID_PATH
        if (!isWithin(root, target)) return TrashFailureReason.INVALID_PATH
        val segments = relativeSegments(root, target) ?: return TrashFailureReason.INVALID_PATH
        if (segments.isEmpty() || segments.any { it == ".." || it.isEmpty() }) {
            return TrashFailureReason.INVALID_PATH
        }
        if (isInsideTrash(target)) return TrashFailureReason.INSIDE_TRASH
        if (StorageRules.isProtectedTopLevel(segments.first())) return TrashFailureReason.PROTECTED_PATH
        return null
    }

    private fun isInsideTrash(target: File): Boolean {
        val trash = canonical(trashDir.path) ?: return false
        return target.path == trash.path || isWithin(trash, target)
    }

    private fun ensureTrashDir(): Boolean {
        if (trashDir.isDirectory) return true
        if (trashDir.exists()) return false
        return runCatching { trashDir.mkdirs() }.getOrDefault(false) && trashDir.isDirectory
    }

    private fun nextId(): String {
        val provided = idFactory?.invoke()
        if (provided != null && isSafeId(provided)) return provided
        return "${clock()}-${sequence.incrementAndGet()}"
    }

    private fun storedFileOf(entry: TrashEntry): File = File(trashDir, storedNameOf(entry))

    /** 回收站内的文件名：保留原文件名便于手动找回，同时去掉所有路径成分。 */
    private fun storedNameOf(entry: TrashEntry): String {
        val safeName = entry.name
            .map { ch -> if (ch.isLetterOrDigit() || ch == '-' || ch == '_' || ch == '.' || ch == '(' || ch == ')') ch else '_' }
            .joinToString("")
            .trim()
            .take(MAX_NAME_LENGTH)
            .ifEmpty { "item" }
        return "${entry.id}-$safeName"
    }

    private fun isSafeId(id: String): Boolean =
        id.isNotEmpty() &&
            id != "." &&
            id != ".." &&
            id.none { it == '/' || it == '\\' || it == '\u0000' }

    private fun readManifest(): List<TrashEntry> = runCatching {
        if (!manifestFile.isFile) emptyList() else TrashCodec.decode(manifestFile.readText())
    }.getOrDefault(emptyList())

    private fun saveManifest(entries: List<TrashEntry>): Boolean = runCatching {
        val target = manifestFile.absoluteFile
        val parent = target.parentFile
        if (parent != null && !parent.isDirectory && !parent.mkdirs()) return@runCatching false
        val encoded = TrashCodec.encode(entries).toByteArray(Charsets.UTF_8)
        val temp = File(parent, target.name + ".tmp")
        temp.writeBytes(encoded)
        if (!temp.renameTo(target)) {
            target.writeBytes(encoded)
            temp.delete()
        }
        true
    }.getOrDefault(false)

    /** 先尝试改名，跨卷或被占用时退化为「复制后删除源」，失败不留半截文件。 */
    private fun moveInto(source: File, dest: File): Boolean {
        try {
            if (source.renameTo(dest)) return true
            if (source.isDirectory) {
                if (!dest.mkdirs()) return false
                if (!source.delete()) {
                    dest.delete()
                    return false
                }
                return true
            }
            source.copyTo(dest, overwrite = false)
            if (!source.delete()) {
                dest.delete()
                return false
            }
            return true
        } catch (_: Exception) {
            runCatching { if (dest.isFile) dest.delete() }
            return false
        }
    }

    private fun deleteStored(target: File): Boolean {
        if (target.isFile) return runCatching { target.delete() }.getOrDefault(false)
        if (!target.isDirectory) return false
        return deleteChildren(target, 0)
    }

    private fun deleteChildren(dir: File, depth: Int): Boolean {
        if (depth > MAX_DEPTH) return false
        val children = runCatching { dir.listFiles() }.getOrNull() ?: return false
        var complete = true
        for (child in children) {
            // 不跟随符号链接：宁可留下链接并报告失败，也不去删链接指向的真实内容。
            if (isSymbolicLink(child)) {
                complete = false
                continue
            }
            if (child.isDirectory) {
                if (!deleteChildren(child, depth + 1)) complete = false
                if (!runCatching { child.delete() }.getOrDefault(false)) complete = false
            } else if (!runCatching { child.delete() }.getOrDefault(false)) {
                complete = false
            }
        }
        if (!complete) return false
        return runCatching { dir.delete() }.getOrDefault(false)
    }

    private fun measure(target: File): Long {
        if (target.isFile) return lengthOf(target)
        var total = 0L
        fun visit(dir: File, depth: Int) {
            if (depth > MAX_DEPTH) return
            val children = runCatching { dir.listFiles() }.getOrNull() ?: return
            for (child in children) {
                if (isSymbolicLink(child)) continue
                if (child.isDirectory) visit(child, depth + 1) else total += lengthOf(child)
            }
        }
        if (target.isDirectory) visit(target, 0)
        return total
    }

    private fun lengthOf(file: File): Long = runCatching { file.length() }.getOrDefault(0L).coerceAtLeast(0L)

    private fun canonical(path: String): File? {
        if (path.isBlank()) return null
        return try {
            File(path).canonicalFile
        } catch (_: Exception) {
            null
        }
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

    private fun isSymbolicLink(file: File): Boolean = try {
        Files.isSymbolicLink(file.toPath())
    } catch (_: Exception) {
        false
    }

    companion object {
        const val MANIFEST_NAME = "trash_manifest_v1.txt"
        private const val MAX_DEPTH = 32
        private const val MAX_NAME_LENGTH = 80
    }
}
