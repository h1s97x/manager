package com.zenkit.manager.domain.model

/**
 * 判定「为什么可以清理」的原因：界面据此向用户解释每条清理建议。
 */
enum class CleanupReason(val label: String) {
    OWN_APP_CACHE("本应用自己的缓存目录"),
    CACHE_DIR_NAME("目录名符合缓存特征"),
    EMPTY_DIRECTORY("目录内没有任何文件"),
    LARGE_FILE("体积达到大文件阈值"),
    INSTALL_PACKAGE("安装包文件（APK / APKS / XAPK / AAB）"),
    USER_SELECTED("手动选择"),
}

/** 清理建议的类别，用于分类查看与逐项结果展示。 */
enum class CleanupItemKind(val label: String) {
    CACHE_DIR("缓存目录"),
    EMPTY_DIR("空文件夹"),
    FILE("文件"),
}

/** 单条建议的执行结果。 */
enum class CleanItemStatus(val label: String) {
    REMOVED("已删除"),
    MOVED_TO_TRASH("已移入回收站"),
    SKIPPED("已跳过"),
    FAILED("失败"),
}

/**
 * 回收站操作失败原因。数据层不依赖 Context，界面按枚举本地化展示。
 */
enum class TrashFailureReason(val label: String) {
    TRASH_UNAVAILABLE("无法创建回收站目录"),
    INVALID_PATH("路径无效或不在共享存储内"),
    PROTECTED_PATH("位于受保护目录，已跳过"),
    INSIDE_TRASH("回收站内的内容不再处理"),
    SYMLINK("符号链接已跳过"),
    MISSING("文件或文件夹已不存在"),
    WRONG_TYPE("不是预期的文件或文件夹类型"),
    NOT_EMPTY("文件夹内还有内容，已跳过"),
    UNSUPPORTED_KIND("该类型不支持移入回收站"),
    MOVE_FAILED("移动失败，可能没有写入权限"),
    ORIGINAL_EXISTS("原位置已存在同名文件"),
    RESTORE_FAILED("恢复失败"),
    PURGE_FAILED("永久删除失败"),
    MANIFEST_FAILED("回收站记录保存失败"),
    UNREADABLE("无法读取文件夹内容"),
}

/**
 * 一条可解释的清理建议：扫到了什么（[name] / [kind]）、在哪（[path]）、
 * 占用多少（[sizeBytes] / [fileCount]）、为什么判定可清（[reason]）、
 * 执行后能否回退（[reversible]）。
 */
data class CleanupItem(
    val id: String,
    val kind: CleanupItemKind,
    val path: String,
    val name: String,
    val sizeBytes: Long,
    val fileCount: Int,
    val reason: CleanupReason,
    val reversible: Boolean,
    val isOwnAppCache: Boolean = false,
    val outsideSharedRoot: Boolean = false,
)

/** 单条建议的执行结果：[freedBytes] 只统计真正释放的空间，移入回收站记为 0。 */
data class CleanItemResult(
    val itemId: String,
    val name: String,
    val kind: CleanupItemKind,
    val status: CleanItemStatus,
    val removedItems: Int = 0,
    val freedBytes: Long = 0L,
    val detail: String? = null,
    val failureReason: TrashFailureReason? = null,
)

/**
 * 把扫描结果整理成可勾选的清理建议，并提供选择与汇总的纯函数。
 * 不依赖 Android 框架，便于单测。
 */
object CleanupPlanner {

    fun itemId(kind: CleanupItemKind, path: String): String = "${kind.name}:$path"

    fun cacheItem(suggestion: CacheSuggestion): CleanupItem = CleanupItem(
        id = itemId(CleanupItemKind.CACHE_DIR, suggestion.path),
        kind = CleanupItemKind.CACHE_DIR,
        path = suggestion.path,
        name = suggestion.name,
        sizeBytes = suggestion.sizeBytes,
        fileCount = suggestion.fileCount,
        reason = if (suggestion.isOwnAppCache) CleanupReason.OWN_APP_CACHE else CleanupReason.CACHE_DIR_NAME,
        // 缓存内容删除后无法恢复，只能重新生成；缓存目录本身会保留。
        reversible = false,
        isOwnAppCache = suggestion.isOwnAppCache,
        outsideSharedRoot = suggestion.outsideSharedRoot,
    )

    fun emptyDirItem(suggestion: EmptyDirSuggestion): CleanupItem = CleanupItem(
        id = itemId(CleanupItemKind.EMPTY_DIR, suggestion.path),
        kind = CleanupItemKind.EMPTY_DIR,
        path = suggestion.path,
        name = suggestion.name,
        sizeBytes = 0L,
        fileCount = 0,
        reason = CleanupReason.EMPTY_DIRECTORY,
        reversible = true,
    )

    fun fileItem(record: FileRecord): CleanupItem = CleanupItem(
        id = itemId(CleanupItemKind.FILE, record.path),
        kind = CleanupItemKind.FILE,
        path = record.path,
        name = record.name,
        sizeBytes = record.sizeBytes,
        fileCount = 1,
        reason = if (record.sizeBytes >= StorageRules.LARGE_FILE_THRESHOLD_BYTES) {
            CleanupReason.LARGE_FILE
        } else {
            CleanupReason.USER_SELECTED
        },
        reversible = true,
    )

    /** 安装包文件的清理建议：与 [fileItem] 同属可回退的文件项，只是判定原因不同。 */
    fun packageItem(record: FileRecord): CleanupItem = fileItem(record).copy(
        reason = CleanupReason.INSTALL_PACKAGE,
    )

    /**
     * 汇总清理建议：缓存目录、空文件夹、大文件，以及未单独列入大文件的安装包。
     * 已在缓存目录内或已作为大文件列出的安装包不重复生成建议。
     */
    fun items(result: StorageScanResult): List<CleanupItem> {
        val large = result.largeFiles.map(::fileItem)
        val largePaths = large.map { it.path }.toSet()
        val cachePaths = result.cacheDirs.map { it.path }
        val packages = result.files
            .asSequence()
            .filter { it.category == StorageCategory.PACKAGES }
            .filter { it.path !in largePaths }
            .filter { file -> cachePaths.none { StorageRules.isInsideRoot(it, file.path) } }
            .sortedWith(
                compareByDescending<FileRecord> { it.sizeBytes }
                    .thenBy { it.name.lowercase() }
                    .thenBy { it.path },
            )
            .map(::packageItem)
            .toList()
        return result.cacheDirs.map(::cacheItem) +
            result.emptyDirs.map(::emptyDirItem) +
            large +
            packages
    }

    fun itemsOfKind(result: StorageScanResult, kind: CleanupItemKind): List<CleanupItem> =
        items(result).filter { it.kind == kind }

    /** 过滤掉命中忽略名单（[ignoredPaths]）的建议，其余规则与 [items] 一致。 */
    fun visibleItems(result: StorageScanResult, ignoredPaths: List<String>): List<CleanupItem> =
        items(result).filterNot { IgnoreListCodec.isIgnored(ignoredPaths, it.path) }

    fun selected(items: List<CleanupItem>, ids: Set<String>): List<CleanupItem> =
        items.filter { it.id in ids }

    fun totalBytes(items: List<CleanupItem>): Long = items.sumOf { it.sizeBytes.coerceAtLeast(0L) }

    fun countsByKind(items: List<CleanupItem>): Map<CleanupItemKind, Int> =
        CleanupItemKind.entries.associateWith { kind -> items.count { it.kind == kind } }

    fun toCacheSuggestion(item: CleanupItem): CacheSuggestion = CacheSuggestion(
        path = item.path,
        name = item.name,
        sizeBytes = item.sizeBytes,
        fileCount = item.fileCount,
        isOwnAppCache = item.isOwnAppCache,
        outsideSharedRoot = item.outsideSharedRoot,
    )

    fun toEmptyDirSuggestion(item: CleanupItem): EmptyDirSuggestion = EmptyDirSuggestion(
        path = item.path,
        name = item.name,
    )
}
