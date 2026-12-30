package com.zenkit.manager.domain.model

interface ScanCacheStore {
    suspend fun load(): StorageScanResult?
    suspend fun save(result: StorageScanResult)
}

/**
 * 扫描结果缓存编解码：版本化、按行存储、字段做转义以支持任意文件名。
 * 首行 `v1`；`meta` 行缺失或损坏时整体视为无效缓存。
 * 多卷信息以可选 `root` / `vol` 行追加，旧缓存缺少这两类行时按单主卷解析，旧解码器会忽略未知行。
 */
object ScanCacheCodec {
    const val VERSION = "v1"
    private const val TAG_META = "meta"
    private const val TAG_ROOT = "root"
    private const val TAG_VOLUME = "vol"
    private const val TAG_CATEGORY = "cat"
    private const val TAG_LARGE = "large"
    private const val TAG_EMPTY = "empty"
    private const val TAG_CACHE = "cache"
    private const val TAG_FILE = "file"

    fun encode(result: StorageScanResult): String = buildString {
        append(VERSION).append('\n')
        append(
            listOf(
                TAG_META,
                escape(result.rootPath),
                result.totalBytes.toString(),
                result.totalFiles.toString(),
                result.truncated.toString(),
                result.scannedAtMillis.toString(),
                result.unreadableDirs.toString(),
            ).joinToString("\t"),
        ).append('\n')
        result.rootPaths.forEach { root ->
            append(listOf(TAG_ROOT, escape(root)).joinToString("\t")).append('\n')
        }
        result.volumes.forEach { volume ->
            append(
                listOf(
                    TAG_VOLUME,
                    escape(volume.rootPath),
                    volume.totalBytes.toString(),
                    volume.totalFiles.toString(),
                    volume.removable.toString(),
                ).joinToString("\t"),
            ).append('\n')
        }
        result.categories.forEach { summary ->
            append(
                listOf(
                    TAG_CATEGORY,
                    summary.category.name,
                    summary.sizeBytes.toString(),
                    summary.fileCount.toString(),
                ).joinToString("\t"),
            ).append('\n')
        }
        result.largeFiles.forEach { record -> append(recordLine(TAG_LARGE, record)).append('\n') }
        result.emptyDirs.forEach { dir ->
            append(listOf(TAG_EMPTY, escape(dir.path), escape(dir.name)).joinToString("\t")).append('\n')
        }
        result.cacheDirs.forEach { suggestion ->
            append(
                listOf(
                    TAG_CACHE,
                    escape(suggestion.path),
                    escape(suggestion.name),
                    suggestion.sizeBytes.toString(),
                    suggestion.fileCount.toString(),
                    suggestion.isOwnAppCache.toString(),
                    suggestion.outsideSharedRoot.toString(),
                ).joinToString("\t"),
            ).append('\n')
        }
        result.files.forEach { record -> append(recordLine(TAG_FILE, record)).append('\n') }
    }

    fun decode(raw: String?): StorageScanResult? {
        if (raw.isNullOrBlank()) return null
        val lines = raw.split('\n').filter { it.isNotEmpty() }
        if (lines.firstOrNull()?.trimEnd('\r') != VERSION) return null
        var meta: List<String>? = null
        val roots = ArrayList<String>()
        val volumes = ArrayList<StorageVolumeSummary>()
        val categories = ArrayList<CategorySummary>()
        val largeFiles = ArrayList<FileRecord>()
        val emptyDirs = ArrayList<EmptyDirSuggestion>()
        val cacheDirs = ArrayList<CacheSuggestion>()
        val files = ArrayList<FileRecord>()

        for (index in 1 until lines.size) {
            val parts = lines[index].trimEnd('\r').split('\t')
            when (parts.firstOrNull()) {
                TAG_META -> meta = parts
                TAG_ROOT -> parseRoot(parts)?.let(roots::add)
                TAG_VOLUME -> parseVolume(parts)?.let(volumes::add)
                TAG_CATEGORY -> parseCategory(parts)?.let(categories::add)
                TAG_LARGE -> parseRecord(parts)?.let(largeFiles::add)
                TAG_EMPTY -> parseEmptyDir(parts)?.let(emptyDirs::add)
                TAG_CACHE -> parseCache(parts)?.let(cacheDirs::add)
                TAG_FILE -> parseRecord(parts)?.let(files::add)
            }
        }
        val metaParts = meta ?: return null
        if (metaParts.size != 7) return null
        val rootPath = unescape(metaParts[1])
        val totalBytes = metaParts[2].toLongOrNull()?.takeIf { it >= 0L } ?: return null
        val totalFiles = metaParts[3].toIntOrNull()?.takeIf { it >= 0 } ?: return null
        val truncated = metaParts[4].toBooleanStrictOrNull() ?: return null
        val scannedAt = metaParts[5].toLongOrNull() ?: return null
        val unreadable = metaParts[6].toIntOrNull()?.takeIf { it >= 0 } ?: return null
        if (rootPath.isEmpty()) return null
        val rootPaths = if (roots.isEmpty()) listOf(rootPath) else (listOf(rootPath) + roots).distinct()
        return StorageScanResult(
            rootPath = rootPath,
            totalBytes = totalBytes,
            totalFiles = totalFiles,
            categories = categories,
            largeFiles = largeFiles,
            emptyDirs = emptyDirs,
            cacheDirs = cacheDirs,
            truncated = truncated,
            scannedAtMillis = scannedAt,
            unreadableDirs = unreadable,
            files = files,
            rootPaths = rootPaths,
            volumes = volumes,
        )
    }

    private fun parseRoot(parts: List<String>): String? {
        if (parts.size != 2) return null
        val path = unescape(parts[1])
        if (path.isEmpty()) return null
        return path
    }

    private fun parseVolume(parts: List<String>): StorageVolumeSummary? {
        if (parts.size != 5) return null
        val rootPath = unescape(parts[1])
        val totalBytes = parts[2].toLongOrNull()?.takeIf { it >= 0L } ?: return null
        val totalFiles = parts[3].toIntOrNull()?.takeIf { it >= 0 } ?: return null
        val removable = parts[4].toBooleanStrictOrNull() ?: return null
        if (rootPath.isEmpty()) return null
        return StorageVolumeSummary(
            rootPath = rootPath,
            totalBytes = totalBytes,
            totalFiles = totalFiles,
            removable = removable,
        )
    }

    private fun recordLine(tag: String, record: FileRecord): String = listOf(
        tag,
        escape(record.path),
        escape(record.name),
        record.sizeBytes.toString(),
        record.lastModified.toString(),
        record.category.name,
    ).joinToString("\t")

    private fun parseCategory(parts: List<String>): CategorySummary? {
        if (parts.size != 4) return null
        val category = StorageCategory.entries.firstOrNull { it.name == parts[1] } ?: return null
        val size = parts[2].toLongOrNull()?.takeIf { it >= 0L } ?: return null
        val count = parts[3].toIntOrNull()?.takeIf { it >= 0 } ?: return null
        return CategorySummary(category, size, count)
    }

    private fun parseRecord(parts: List<String>): FileRecord? {
        if (parts.size != 6) return null
        val path = unescape(parts[1])
        val name = unescape(parts[2])
        val size = parts[3].toLongOrNull()?.takeIf { it >= 0L } ?: return null
        val modified = parts[4].toLongOrNull() ?: return null
        val category = StorageCategory.entries.firstOrNull { it.name == parts[5] } ?: return null
        if (path.isEmpty()) return null
        return FileRecord(path = path, name = name, sizeBytes = size, lastModified = modified, category = category)
    }

    private fun parseEmptyDir(parts: List<String>): EmptyDirSuggestion? {
        if (parts.size != 3) return null
        val path = unescape(parts[1])
        if (path.isEmpty()) return null
        return EmptyDirSuggestion(path = path, name = unescape(parts[2]))
    }

    private fun parseCache(parts: List<String>): CacheSuggestion? {
        if (parts.size != 7) return null
        val path = unescape(parts[1])
        val size = parts[3].toLongOrNull()?.takeIf { it >= 0L } ?: return null
        val count = parts[4].toIntOrNull()?.takeIf { it >= 0 } ?: return null
        val own = parts[5].toBooleanStrictOrNull() ?: return null
        val outside = parts[6].toBooleanStrictOrNull() ?: return null
        if (path.isEmpty()) return null
        return CacheSuggestion(
            path = path,
            name = unescape(parts[2]),
            sizeBytes = size,
            fileCount = count,
            isOwnAppCache = own,
            outsideSharedRoot = outside,
        )
    }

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
