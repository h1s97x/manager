package com.zenkit.manager.domain.model

/** 一组内容相同的重复文件：[wastedBytes] 为除保留一份外可释放的空间。 */
data class DuplicateGroup(
    val name: String,
    val sizeBytes: Long,
    val files: List<FileRecord>,
) {
    val count: Int get() = files.size
    val wastedBytes: Long get() = sizeBytes.coerceAtLeast(0L) * (files.size - 1).coerceAtLeast(0)
}

/** 重复文件内容指纹：按路径返回指纹，读取失败或文件已不存在的路径可缺省。 */
interface DuplicateHasher {
    suspend fun hashes(files: List<FileRecord>): Map<String, String>
}

/**
 * 重复文件查找的纯规则：
 * 先按大小筛出「同大小至少两份」的候选（避免读取全部文件内容），
 * 再由数据层计算内容指纹，按「大小 + 指纹」相同分组。
 */
object DuplicateFinder {
    /** 最多比对的文件数（按体积从大到小优先），避免大目录下比对耗时过长。 */
    const val MAX_CANDIDATES: Int = 2000

    fun candidates(files: List<FileRecord>, maxCandidates: Int = MAX_CANDIDATES): List<FileRecord> {
        if (maxCandidates <= 0) return emptyList()
        val bySize = files.filter { it.sizeBytes > 0L }.groupBy { it.sizeBytes }
        return bySize.entries.asSequence()
            .filter { it.value.size > 1 }
            .sortedByDescending { it.key }
            .flatMap { entry -> entry.value.sortedBy { it.path } }
            .take(maxCandidates)
            .toList()
    }

    fun groups(
        files: List<FileRecord>,
        digests: Map<String, String>,
        maxCandidates: Int = MAX_CANDIDATES,
    ): List<DuplicateGroup> {
        val eligible = candidates(files, maxCandidates)
        if (eligible.isEmpty()) return emptyList()
        val grouped = LinkedHashMap<Pair<Long, String>, MutableList<FileRecord>>()
        for (file in eligible) {
            val digest = digests[file.path]?.trim().orEmpty()
            if (digest.isEmpty()) continue
            grouped.getOrPut(file.sizeBytes to digest) { ArrayList() }.add(file)
        }
        return grouped.values
            .filter { it.size > 1 }
            .map { group ->
                val sorted = group.sortedWith(compareBy<FileRecord> { it.name.lowercase() }.thenBy { it.path })
                DuplicateGroup(name = sorted.first().name, sizeBytes = sorted.first().sizeBytes, files = sorted)
            }
            .sortedWith(
                compareByDescending<DuplicateGroup> { it.wastedBytes }
                    .thenByDescending { it.sizeBytes }
                    .thenBy { it.name.lowercase() },
            )
    }

    fun totalFiles(groups: List<DuplicateGroup>): Int = groups.sumOf { it.count }

    fun wastedBytes(groups: List<DuplicateGroup>): Long = groups.sumOf { it.wastedBytes }
}
