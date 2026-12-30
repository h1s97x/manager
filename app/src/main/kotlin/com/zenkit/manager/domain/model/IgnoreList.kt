package com.zenkit.manager.domain.model

/** 清理忽略名单的持久化接口：保存用户不想再被推荐清理的文件或目录路径。 */
interface IgnoreListStore {
    suspend fun load(): List<String>

    suspend fun save(paths: List<String>)
}

/**
 * 清理忽略名单的纯规则：规范化、校验、去重、编码与匹配。
 * 名单是「路径前缀」语义：忽略一个目录时，目录内的所有建议也一并隐藏。
 */
object IgnoreListCodec {
    const val VERSION: String = "v1"
    const val MAX_PATHS: Int = 200
    const val MAX_PATH_LENGTH: Int = 512

    fun normalizePath(path: String): String = StorageRules.normalizePath(path.trim())

    /** 只接受共享存储的绝对路径：非空、以 `/` 开头、不含 `..`、不是根目录本身且长度受限。 */
    fun isAcceptable(path: String): Boolean {
        val normalized = normalizePath(path)
        if (normalized.length <= 1 || normalized.length > MAX_PATH_LENGTH) return false
        if (!normalized.startsWith("/")) return false
        return normalized.split('/').none { it == ".." }
    }

    /** 清洗路径列表：规范化、过滤无效项、去重并限制条数，保留首次出现的顺序。 */
    fun sanitize(paths: List<String>): List<String> = paths.asSequence()
        .map(::normalizePath)
        .filter(::isAcceptable)
        .distinct()
        .take(MAX_PATHS)
        .toList()

    fun encode(paths: List<String>): String {
        val clean = sanitize(paths)
        if (clean.isEmpty()) return ""
        return buildString {
            append(VERSION).append('\n')
            for (path in clean) {
                append(escape(path)).append('\n')
            }
        }
    }

    fun decode(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        val lines = raw.split('\n')
        if (lines.firstOrNull()?.trimEnd('\r') != VERSION) return emptyList()
        return sanitize(lines.drop(1).map(::unescape))
    }

    /** [path] 是否命中忽略名单（等于某个已忽略路径或位于其下）。 */
    fun isIgnored(paths: List<String>, path: String): Boolean =
        paths.any { StorageRules.isInsideRoot(it, path) }

    /** 把 [path] 加入名单；重复或命中已有前缀时保持原样，无效路径也保持原样。 */
    fun add(paths: List<String>, path: String): List<String> {
        val clean = sanitize(paths)
        val normalized = normalizePath(path)
        if (!isAcceptable(normalized) || isIgnored(clean, normalized)) return clean
        // 新加入的是更靠前的目录时，收拢其下已有的子路径，避免名单冗余。
        val remaining = clean.filterNot { StorageRules.isInsideRoot(normalized, it) }
        return sanitize(remaining + normalized)
    }

    /** 按精确路径移除（不影响其下的其他条目）；不存在时保持原样。 */
    fun remove(paths: List<String>, path: String): List<String> {
        val target = normalizePath(path)
        return sanitize(paths).filterNot { it == target }
    }

    private fun escape(path: String): String = buildString(path.length) {
        for (ch in path) {
            when (ch) {
                '\\' -> append("\\\\")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                else -> append(ch)
            }
        }
    }

    private fun unescape(line: String): String = buildString(line.length) {
        var index = 0
        while (index < line.length) {
            val ch = line[index]
            if (ch == '\\' && index + 1 < line.length) {
                when (line[index + 1]) {
                    '\\' -> append('\\')
                    'n' -> append('\n')
                    'r' -> append('\r')
                    else -> append(ch)
                }
                index += 2
            } else {
                append(ch)
                index += 1
            }
        }
    }
}
