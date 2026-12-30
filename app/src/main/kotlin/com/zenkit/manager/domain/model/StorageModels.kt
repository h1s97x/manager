package com.zenkit.manager.domain.model

enum class StorageCategory(val label: String) {
    IMAGES("图片"),
    VIDEOS("视频"),
    AUDIOS("音频"),
    DOCUMENTS("文档"),
    PACKAGES("安装包"),
    OTHER("其他"),
}

data class FileRecord(
    val path: String,
    val name: String,
    val sizeBytes: Long,
    val lastModified: Long,
    val category: StorageCategory,
)

data class CategorySummary(
    val category: StorageCategory,
    val sizeBytes: Long,
    val fileCount: Int,
)

data class CacheSuggestion(
    val path: String,
    val name: String,
    val sizeBytes: Long,
    val fileCount: Int,
    val isOwnAppCache: Boolean = false,
    val outsideSharedRoot: Boolean = false,
)

data class EmptyDirSuggestion(
    val path: String,
    val name: String,
)

/** 一个共享存储卷的根目录：主卷（内部存储）在前，可移动卷（如 SD 卡）在后。 */
data class StorageRoot(
    val rootPath: String,
    val removable: Boolean = false,
)

/** 单卷的扫描汇总，用于多卷时的分卷展示。 */
data class StorageVolumeSummary(
    val rootPath: String,
    val totalBytes: Long,
    val totalFiles: Int,
    val removable: Boolean = false,
)

data class StorageScanResult(
    val rootPath: String,
    val totalBytes: Long,
    val totalFiles: Int,
    val categories: List<CategorySummary>,
    val largeFiles: List<FileRecord>,
    val emptyDirs: List<EmptyDirSuggestion>,
    val cacheDirs: List<CacheSuggestion>,
    val truncated: Boolean,
    val scannedAtMillis: Long,
    val unreadableDirs: Int = 0,
    val files: List<FileRecord> = emptyList(),
    /** 本次扫描覆盖的全部存储卷根目录，第一个为主卷；旧缓存缺省时仅含主卷。 */
    val rootPaths: List<String> = listOf(rootPath),
    /** 各存储卷的汇总（多卷扫描时包含主卷与可移动卷）；旧缓存可为空。 */
    val volumes: List<StorageVolumeSummary> = emptyList(),
) {
    /** 本次扫描覆盖的全部存储卷根目录，保证至少包含主卷 [rootPath]。 */
    val effectiveRoots: List<String>
        get() = rootPaths.ifEmpty { listOf(rootPath) }

    /** 找出 [path] 所属的存储卷根目录；不在任何卷内时回退到主卷。 */
    fun rootFor(path: String): String = StorageRules.resolveRoot(effectiveRoots, path) ?: rootPath

    fun filesIn(category: StorageCategory): List<FileRecord> =
        files.filter { it.category == category }.sortedWith(
            compareByDescending<FileRecord> { it.sizeBytes }.thenBy { it.name.lowercase() },
        )
}

data class CleanResult(
    val removedItems: Int,
    val freedBytes: Long,
    val failures: List<String> = emptyList(),
    /** 逐项执行结果；旧实现或内存假实现可以留空。 */
    val itemResults: List<CleanItemResult> = emptyList(),
)
