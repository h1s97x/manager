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
) {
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
