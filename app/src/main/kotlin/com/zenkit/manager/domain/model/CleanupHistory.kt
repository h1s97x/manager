package com.zenkit.manager.domain.model

enum class CleanupKind(val label: String) {
    FILE_DELETE("删除文件"),
    CACHE("清理缓存"),
    EMPTY_DIRS("移除空文件夹"),
    TRASH_MOVE("移入回收站"),
    TRASH_PURGE("清空回收站"),
    MIXED("按选择清理"),
}

data class CleanupRecord(
    val kind: CleanupKind,
    val timestampMillis: Long,
    val removedItems: Int,
    val freedBytes: Long,
)

data class CleanupStats(
    val totalCount: Int,
    val totalRemovedItems: Int,
    val totalFreedBytes: Long,
    val lastCleanupAtMillis: Long?,
)

interface CleanupHistoryStore {
    suspend fun load(): List<CleanupRecord>
    suspend fun save(records: List<CleanupRecord>)
}

/**
 * 版本化、容错的清理历史编码，按时间从新到旧保存最近 [MAX_RECORDS] 条。
 * 格式：首行 `v1`，其后每行 `KIND|timestampMillis|removedItems|freedBytes`。
 */
object CleanupHistoryCodec {
    const val VERSION = "v1"
    const val MAX_RECORDS = 20
    private const val FIELD_SEPARATOR = "|"

    fun encode(records: List<CleanupRecord>): String {
        if (records.isEmpty()) return VERSION
        return (
            listOf(VERSION) + records.take(MAX_RECORDS).map { record ->
                listOf(
                    record.kind.name,
                    record.timestampMillis.toString(),
                    record.removedItems.toString(),
                    record.freedBytes.toString(),
                ).joinToString(FIELD_SEPARATOR)
            }
            ).joinToString("\n")
    }

    fun decode(raw: String?): List<CleanupRecord> {
        if (raw.isNullOrBlank()) return emptyList()
        val lines = raw.split('\n').map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.firstOrNull() != VERSION) return emptyList()
        return lines.drop(1).mapNotNull { parseLine(it) }.take(MAX_RECORDS)
    }

    fun append(
        records: List<CleanupRecord>,
        record: CleanupRecord,
        maxRecords: Int = MAX_RECORDS,
    ): List<CleanupRecord> {
        if (maxRecords <= 0) return emptyList()
        return (listOf(record) + records).take(maxRecords)
    }

    fun stats(records: List<CleanupRecord>): CleanupStats = CleanupStats(
        totalCount = records.size,
        totalRemovedItems = records.sumOf { it.removedItems },
        totalFreedBytes = records.sumOf { it.freedBytes },
        lastCleanupAtMillis = records.maxOfOrNull { it.timestampMillis },
    )

    private fun parseLine(line: String): CleanupRecord? {
        val parts = line.split(FIELD_SEPARATOR)
        if (parts.size != 4) return null
        val kind = CleanupKind.entries.firstOrNull { it.name == parts[0] } ?: return null
        val timestamp = parts[1].toLongOrNull() ?: return null
        val removed = parts[2].toIntOrNull()?.takeIf { it >= 0 } ?: return null
        val freed = parts[3].toLongOrNull()?.takeIf { it >= 0 } ?: return null
        return CleanupRecord(
            kind = kind,
            timestampMillis = timestamp,
            removedItems = removed,
            freedBytes = freed,
        )
    }
}
