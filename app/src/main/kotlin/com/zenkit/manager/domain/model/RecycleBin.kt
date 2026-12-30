package com.zenkit.manager.domain.model

/** 回收站条目的类型：单个文件或整个文件夹。 */
enum class TrashEntryKind {
    FILE,
    DIRECTORY,
}

/**
 * 回收站里的一条记录：原位置 [originalPath]、所属共享根目录 [rootPath]、
 * 占用 [sizeBytes] / [fileCount]，以及移入时间 [deletedAtMillis]。
 * 恢复时只需要这条记录，不必再依赖扫描结果。
 */
data class TrashEntry(
    val id: String,
    val kind: TrashEntryKind,
    val originalPath: String,
    val rootPath: String,
    val name: String,
    val sizeBytes: Long,
    val fileCount: Int,
    val deletedAtMillis: Long,
)

/** 回收站操作失败明细，界面按 [reason] 本地化展示。 */
data class TrashFailure(
    val entryId: String,
    val name: String,
    val reason: TrashFailureReason,
)

/** 移入回收站的结果：成功时带 [entry]，失败时带 [failureReason]。 */
data class TrashMoveResult(
    val entry: TrashEntry? = null,
    val failureReason: TrashFailureReason? = null,
) {
    val isSuccess: Boolean get() = entry != null && failureReason == null
}

/** 恢复或永久删除的汇总结果：[freedBytes] 只统计真正释放的空间。 */
data class TrashActionResult(
    val succeeded: Int = 0,
    val freedBytes: Long = 0L,
    val failures: List<TrashFailure> = emptyList(),
)

/**
 * 回收站契约：把可回退的清理项移入回收站，并支持恢复与永久删除。
 * 实现必须只在自己的回收站目录内搬运或删除文件。
 */
interface RecycleBin {
    suspend fun entries(): List<TrashEntry>

    suspend fun moveToTrash(rootPath: String, item: CleanupItem): TrashMoveResult

    suspend fun restore(entry: TrashEntry): TrashActionResult

    suspend fun purge(entries: List<TrashEntry>): TrashActionResult
}

/**
 * 回收站清单编解码：版本化、按行存储、字段转义以支持任意文件名。
 * 首行 `v1`，其后每行是 8 个以制表符分隔的字段；损坏或可疑的行直接丢弃。
 */
object TrashCodec {
    const val VERSION = "v1"
    private const val SEPARATOR = "\t"
    private const val FIELD_COUNT = 8

    fun encode(entries: List<TrashEntry>): String {
        if (entries.isEmpty()) return VERSION
        return (
            listOf(VERSION) + entries.map { entry ->
                listOf(
                    escape(entry.id),
                    entry.kind.name,
                    escape(entry.originalPath),
                    escape(entry.rootPath),
                    escape(entry.name),
                    entry.sizeBytes.toString(),
                    entry.fileCount.toString(),
                    entry.deletedAtMillis.toString(),
                ).joinToString(SEPARATOR)
            }
            ).joinToString("\n")
    }

    fun decode(raw: String?): List<TrashEntry> {
        if (raw.isNullOrBlank()) return emptyList()
        val lines = raw.split('\n').map { it.trimEnd('\r') }.filter { it.isNotEmpty() }
        if (lines.firstOrNull()?.trim() != VERSION) return emptyList()
        return lines.drop(1).mapNotNull { parseLine(it) }
    }

    private fun parseLine(line: String): TrashEntry? {
        val parts = line.split(SEPARATOR)
        if (parts.size != FIELD_COUNT) return null
        val id = unescape(parts[0])
        if (!isSafeId(id)) return null
        val kind = TrashEntryKind.entries.firstOrNull { it.name == parts[1] } ?: return null
        val originalPath = unescape(parts[2])
        val rootPath = unescape(parts[3])
        if (originalPath.isEmpty() || rootPath.isEmpty()) return null
        val sizeBytes = parts[5].toLongOrNull()?.takeIf { it >= 0L } ?: return null
        val fileCount = parts[6].toIntOrNull()?.takeIf { it >= 0 } ?: return null
        val deletedAt = parts[7].toLongOrNull() ?: return null
        return TrashEntry(
            id = id,
            kind = kind,
            originalPath = originalPath,
            rootPath = rootPath,
            name = unescape(parts[4]),
            sizeBytes = sizeBytes,
            fileCount = fileCount,
            deletedAtMillis = deletedAt,
        )
    }

    /** 清单里的 id 会直接拼成回收站内的文件名，必须拒绝任何路径成分。 */
    private fun isSafeId(id: String): Boolean =
        id.isNotEmpty() &&
            id != "." &&
            id != ".." &&
            id.none { it == '/' || it == '\\' || it == '\u0000' }

    private fun escape(value: String): String = buildString {
        for (ch in value) {
            when (ch) {
                '\\' -> append("\\\\")
                '\t' -> append("\\t")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                else -> append(ch)
            }
        }
    }

    private fun unescape(value: String): String = buildString {
        var index = 0
        while (index < value.length) {
            val ch = value[index]
            if (ch == '\\' && index + 1 < value.length) {
                when (value[index + 1]) {
                    '\\' -> append('\\')
                    't' -> append('\t')
                    'n' -> append('\n')
                    'r' -> append('\r')
                    else -> append(value[index + 1])
                }
                index += 2
            } else {
                append(ch)
                index += 1
            }
        }
    }
}
