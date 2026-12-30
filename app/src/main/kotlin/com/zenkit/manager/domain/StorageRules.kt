package com.zenkit.manager.domain.model

sealed interface FileClassification {
    data class Classified(val category: StorageCategory) : FileClassification
    data class Skipped(val reason: SkippedReason) : FileClassification
}

enum class SkippedReason(val label: String) {
    PROTECTED("受系统保护的目录"),
    CACHE("缓存目录，建议整体清理"),
    OUTSIDE_ROOT("不在扫描根目录内"),
    INVALID_PATH("无效路径"),
}

data class CategoryGroup(
    val directory: FileRecord,
    val files: List<FileRecord>,
    val totalBytes: Long,
)

/**
 * 存储分析的纯规则集合：分类、受保护目录、大文件阈值与清理挑选逻辑。
 * 不依赖 Android 框架，便于单测。
 */
object StorageRules {
    const val LARGE_FILE_THRESHOLD_BYTES: Long = 50L * 1024 * 1024
    const val MAX_SCANNED_FILES: Int = ScanLimits.DEFAULT_MAX_SCANNED_FILES
    const val MAX_LARGE_FILES: Int = ScanLimits.DEFAULT_MAX_LARGE_FILES
    const val MAX_FILES_KEPT: Int = ScanLimits.DEFAULT_MAX_FILES_KEPT
    const val MAX_CACHE_SUGGESTIONS: Int = ScanLimits.DEFAULT_MAX_CACHE_SUGGESTIONS
    const val MAX_EMPTY_DIR_SUGGESTIONS: Int = ScanLimits.DEFAULT_MAX_EMPTY_DIR_SUGGESTIONS
    const val MAX_SCAN_DEPTH: Int = ScanLimits.DEFAULT_MAX_SCAN_DEPTH

    /** 回收站目录名：位于共享存储根目录下，扫描与清理都会跳过它。 */
    const val TRASH_DIR_NAME: String = ".zenkit-trash"

    private val PROTECTED_TOP_LEVEL = setOf("android", ".android_secure", "lost.dir", TRASH_DIR_NAME)

    private val CACHE_DIR_NAMES = setOf(
        "cache", ".cache", "caches", ".caches",
        "temp", ".temp", "tmp", ".tmp",
        "thumbnails", ".thumbnails",
        "log", ".log", "logs", ".logs",
    )

    private val IMAGE_EXTENSIONS = setOf(
        "jpg", "jpeg", "png", "gif", "webp", "bmp", "tif", "tiff",
        "heic", "heif", "avif", "raw", "dng", "svg",
    )
    private val VIDEO_EXTENSIONS = setOf(
        "mp4", "mkv", "avi", "mov", "wmv", "flv", "webm", "3gp",
        "m4v", "ts", "mpg", "mpeg", "rmvb", "rm",
    )
    private val AUDIO_EXTENSIONS = setOf(
        "mp3", "wav", "flac", "aac", "ogg", "m4a", "wma", "amr",
        "ape", "opus", "mid", "midi",
    )
    private val DOCUMENT_EXTENSIONS = setOf(
        "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx",
        "txt", "md", "rtf", "csv", "json", "xml", "html", "htm",
        "epub", "mobi", "odt", "ods", "odp",
    )
    private val PACKAGE_EXTENSIONS = setOf("apk", "apks", "xapk", "aab")

    fun classify(fileName: String): StorageCategory {
        val trimmed = fileName.trim()
        val dot = trimmed.lastIndexOf('.')
        if (dot <= 0 || dot == trimmed.length - 1) return StorageCategory.OTHER
        val extension = trimmed.substring(dot + 1).lowercase()
        return when (extension) {
            in IMAGE_EXTENSIONS -> StorageCategory.IMAGES
            in VIDEO_EXTENSIONS -> StorageCategory.VIDEOS
            in AUDIO_EXTENSIONS -> StorageCategory.AUDIOS
            in DOCUMENT_EXTENSIONS -> StorageCategory.DOCUMENTS
            in PACKAGE_EXTENSIONS -> StorageCategory.PACKAGES
            else -> StorageCategory.OTHER
        }
    }

    fun isProtectedTopLevel(name: String): Boolean =
        name.lowercase() in PROTECTED_TOP_LEVEL || name.lowercase().startsWith(".android_secure")

    fun isCacheDirName(name: String): Boolean = name.lowercase() in CACHE_DIR_NAMES

    fun normalizePath(path: String): String = path.replace('\\', '/').trimEnd('/')

    fun relativeTo(rootPath: String, path: String): String? {
        val root = normalizePath(rootPath)
        val normalized = normalizePath(path)
        if (root.isEmpty() || normalized.isEmpty()) return null
        if (normalized.split('/').any { it == ".." }) return null
        if (normalized == root) return ""
        val prefix = "$root/"
        if (!normalized.startsWith(prefix)) return null
        return normalized.removePrefix(prefix)
    }

    fun relativeSegments(rootPath: String, path: String): List<String>? {
        val relative = relativeTo(rootPath, path) ?: return null
        if (relative.isEmpty()) return emptyList()
        return relative.split('/').filter { it.isNotEmpty() }
    }

    fun isInsideRoot(rootPath: String, path: String): Boolean = relativeTo(rootPath, path) != null

    /**
     * 在多个存储卷根目录中找出 [path] 所属的卷：取匹配最长的一个（避免前缀相近的卷互相覆盖），
     * 并列时取列表靠前者；不在任何卷内返回 null。
     */
    fun resolveRoot(rootPaths: List<String>, path: String): String? {
        var best: String? = null
        var bestLength = -1
        for (root in rootPaths) {
            if (relativeTo(root, path) == null) continue
            val length = normalizePath(root).length
            if (length > bestLength) {
                best = root
                bestLength = length
            }
        }
        return best
    }

    /** 相对任意一个存储卷根目录的路径，规则同 [relativeTo]（取匹配最长的卷）。 */
    fun relativeToAnyRoot(rootPaths: List<String>, path: String): String? {
        val root = resolveRoot(rootPaths, path) ?: return null
        return relativeTo(root, path)
    }

    /** 按所属存储卷分组，保持卷的出现顺序；不属于任何卷的项归入 [primaryRoot]。 */
    fun <T> groupByOwnerRoot(
        primaryRoot: String,
        rootPaths: List<String>,
        items: List<T>,
        pathOf: (T) -> String,
    ): List<Pair<String, List<T>>> {
        val roots = rootPaths.ifEmpty { listOf(primaryRoot) }
        val grouped = LinkedHashMap<String, MutableList<T>>()
        for (item in items) {
            val owner = resolveRoot(roots, pathOf(item)) ?: primaryRoot
            grouped.getOrPut(owner) { ArrayList() }.add(item)
        }
        return grouped.map { (root, group) -> root to group.toList() }
    }

    /**
     * 判断扫描到的文件/目录是否需要跳过。
     * - 根目录之外、含 `..` 的路径、根下受保护目录（如 Android/）均跳过；
     * - 位于缓存目录名之下的内容归入缓存建议，不再重复计入普通文件。
     */
    fun scanSkipReason(rootPath: String, path: String): SkippedReason? {
        if (normalizePath(path).split('/').any { it == ".." }) return SkippedReason.INVALID_PATH
        val segments = relativeSegments(rootPath, path) ?: return SkippedReason.OUTSIDE_ROOT
        if (segments.isEmpty()) return SkippedReason.INVALID_PATH
        if (isProtectedTopLevel(segments.first())) return SkippedReason.PROTECTED
        if (segments.any { isCacheDirName(it) }) return SkippedReason.CACHE
        return null
    }

    fun summarize(files: List<FileRecord>): List<CategorySummary> {
        val totals = files.groupBy { it.category }
        return StorageCategory.entries.map { category ->
            val group = totals[category].orEmpty()
            CategorySummary(
                category = category,
                sizeBytes = group.sumOf { it.sizeBytes },
                fileCount = group.size,
            )
        }
    }

    fun largeFiles(
        files: List<FileRecord>,
        threshold: Long = LARGE_FILE_THRESHOLD_BYTES,
        limit: Int = MAX_LARGE_FILES,
    ): List<FileRecord> {
        if (limit <= 0) return emptyList()
        return files.asSequence()
            .filter { it.sizeBytes >= threshold }
            .sortedWith(compareByDescending<FileRecord> { it.sizeBytes }.thenBy { it.name.lowercase() })
            .take(limit)
            .toList()
    }

    /**
     * 文件记录的淘汰顺序：体积小的先淘汰，体积相同时名称大、路径大的先淘汰，
     * 因此保留下来的是「体积降序、名称升序、路径升序」的前 limit（默认 [MAX_FILES_KEPT]）条。
     */
    fun fileKeepWorstFirst(): Comparator<FileRecord> = FILE_KEEP_WORST_FIRST

    private val FILE_KEEP_WORST_FIRST: Comparator<FileRecord> =
        compareBy<FileRecord> { it.sizeBytes }
            .thenByDescending { it.name.lowercase() }
            .thenByDescending { it.path }

    /** 只保留体积最大的若干条文件记录，避免文件过多时先遍历到的文件挤掉更大的文件。 */
    fun selectFileRecords(files: List<FileRecord>, limit: Int = MAX_FILES_KEPT): List<FileRecord> {
        if (limit <= 0) return emptyList()
        return files.sortedWith(fileKeepWorstFirst().reversed()).take(limit)
    }

    /**
     * 将同一目录下的同类文件归档，用于类别详情页展示。
     */
    fun groupByDirectory(files: List<FileRecord>, rootPath: String): List<CategoryGroup> =
        groupByDirectory(files, listOf(rootPath))

    /** 多卷版本：[rootPaths] 为本次扫描覆盖的全部卷根目录，第一个作为兜底根。 */
    fun groupByDirectory(files: List<FileRecord>, rootPaths: List<String>): List<CategoryGroup> {
        val root = rootPaths.firstOrNull()?.let(::normalizePath).orEmpty()
        val mapped = files.groupBy { file ->
            val normalized = normalizePath(file.path)
            val parent = normalized.substringBeforeLast('/', missingDelimiterValue = root)
            parent.ifEmpty { root }
        }
        return mapped.entries.map { (parent, items) ->
            val dirName = parent.substringAfterLast('/').ifEmpty { parent }
            CategoryGroup(
                directory = FileRecord(
                    path = parent,
                    name = dirName,
                    sizeBytes = items.sumOf { it.sizeBytes },
                    lastModified = items.maxOfOrNull { it.lastModified } ?: 0L,
                    category = items.first().category,
                ),
                files = items.sortedWith(compareByDescending<FileRecord> { it.sizeBytes }.thenBy { it.name.lowercase() }),
                totalBytes = items.sumOf { it.sizeBytes },
            )
        }.sortedWith(compareByDescending<CategoryGroup> { it.totalBytes }.thenBy { it.directory.path })
    }
}
