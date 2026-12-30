package com.zenkit.manager.ui

import com.zenkit.manager.domain.StorageAccessMode
import com.zenkit.manager.domain.model.AppFilter
import com.zenkit.manager.domain.model.AppSort
import com.zenkit.manager.domain.model.AppSorter
import com.zenkit.manager.domain.model.CleanItemResult
import com.zenkit.manager.domain.model.CleanItemStatus
import com.zenkit.manager.domain.model.CleanupHistoryCodec
import com.zenkit.manager.domain.model.CleanupItem
import com.zenkit.manager.domain.model.CleanupKind
import com.zenkit.manager.domain.model.CleanupPlanner
import com.zenkit.manager.domain.model.CleanupRecord
import com.zenkit.manager.domain.model.CleanupStats
import com.zenkit.manager.domain.model.DeviceOverview
import com.zenkit.manager.domain.model.DuplicateFinder
import com.zenkit.manager.domain.model.DuplicateGroup
import com.zenkit.manager.domain.model.FileRecord
import com.zenkit.manager.domain.model.InstalledAppInfo
import com.zenkit.manager.domain.model.ManagerSettings
import com.zenkit.manager.domain.model.StorageCategory
import com.zenkit.manager.domain.model.StorageScanResult
import com.zenkit.manager.domain.model.TrashEntry
import com.zenkit.manager.ui.theme.ManagerGlyph

enum class ManagerTab(val label: String, val glyph: ManagerGlyph) {
    HOME("首页", ManagerGlyph.HOME),
    STORAGE("存储", ManagerGlyph.STORAGE),
    APPS("应用", ManagerGlyph.APPS),
    SETTINGS("设置", ManagerGlyph.SETTINGS),
}

sealed interface ManagerRoute {
    data class CategoryDetail(val category: StorageCategory) : ManagerRoute
    data class FileDetail(val record: FileRecord) : ManagerRoute
    data class AppDetail(val packageName: String) : ManagerRoute
}

data class OverviewState(
    val loading: Boolean = true,
    val overview: DeviceOverview? = null,
    val error: String? = null,
    val errorResId: Int? = null,
)

data class ScanState(
    val scanning: Boolean = false,
    val result: StorageScanResult? = null,
    val error: String? = null,
    val hasScanned: Boolean = false,
    val fromCache: Boolean = false,
    val errorResId: Int? = null,
)

/** 重复文件查找状态：由用户触发，按当前扫描结果比对文件内容指纹。 */
data class DuplicateState(
    val scanning: Boolean = false,
    val hasSearched: Boolean = false,
    val groups: List<DuplicateGroup> = emptyList(),
    val error: String? = null,
    val errorResId: Int? = null,
) {
    val totalFiles: Int get() = DuplicateFinder.totalFiles(groups)
    val wastedBytes: Long get() = DuplicateFinder.wastedBytes(groups)
}

data class AppsState(
    val loading: Boolean = true,
    val apps: List<InstalledAppInfo> = emptyList(),
    val exactSizes: Boolean = false,
    val sort: AppSort = AppSort.SIZE_DESC,
    val filter: AppFilter = AppFilter.ALL,
    val query: String = "",
    val error: String? = null,
    val errorResId: Int? = null,
) {
    val visibleApps: List<InstalledAppInfo> get() = AppSorter.apply(apps, sort, filter, query)
    val searching: Boolean get() = query.isNotBlank()
    val totalBytes: Long get() = apps.sumOf { it.size.totalBytes }
    val totalApkBytes: Long get() = apps.sumOf { it.size.apkBytes }
    val totalDataBytes: Long get() = apps.sumOf { it.size.dataBytes }
    val totalCacheBytes: Long get() = apps.sumOf { it.size.cacheBytes }
    val userCount: Int get() = apps.count { !it.isSystem }
    val systemCount: Int get() = apps.count { it.isSystem }
}

data class UiMessage(
    val id: Long,
    val text: String,
    val isError: Boolean = false,
    val resourceId: Int? = null,
    val args: List<Any> = emptyList(),
    /** 需要本地化的补充原因（如回收站失败原因），界面在正文后追加。 */
    val reasonResId: Int? = null,
)

/**
 * 一次「按选择清理」的执行结果：逐项结果解释每一项到底怎么了，
 * [freedBytes] 只统计真正释放的空间（移入回收站记为 0）。
 */
data class CleanupOutcome(
    val itemResults: List<CleanItemResult>,
    val freedBytes: Long,
    val finishedAtMillis: Long,
) {
    val removedCount: Int get() = itemResults.count { it.status == CleanItemStatus.REMOVED }
    val trashedCount: Int get() = itemResults.count { it.status == CleanItemStatus.MOVED_TO_TRASH }
    val skippedCount: Int get() = itemResults.count { it.status == CleanItemStatus.SKIPPED }
    val failedCount: Int get() = itemResults.count { it.status == CleanItemStatus.FAILED }
    val handledCount: Int get() = removedCount + trashedCount
    val totalCount: Int get() = itemResults.size
    val hasFailures: Boolean get() = failedCount > 0
}

data class ManagerUiState(
    val tab: ManagerTab = ManagerTab.HOME,
    val route: ManagerRoute? = null,
    val settings: ManagerSettings = ManagerSettings(),
    val accessMode: StorageAccessMode = StorageAccessMode.NONE,
    val requiredMode: StorageAccessMode = StorageAccessMode.ALL_FILES,
    val hasUsageAccess: Boolean = false,
    val overview: OverviewState = OverviewState(),
    val scan: ScanState = ScanState(),
    val duplicates: DuplicateState = DuplicateState(),
    val apps: AppsState = AppsState(),
    val cleaningKind: CleanupKind? = null,
    val cleanupHistory: List<CleanupRecord> = emptyList(),
    /** 用户从清理建议里忽略的路径（前缀语义），持久化在本机。 */
    val ignoredPaths: List<String> = emptyList(),
    val selectedCleanupIds: Set<String> = emptySet(),
    val cleanupOutcome: CleanupOutcome? = null,
    val trashEntries: List<TrashEntry> = emptyList(),
    val trashBusy: Boolean = false,
    val message: UiMessage? = null,
) {
    val cleaning: Boolean get() = cleaningKind != null
    val cleanupStats: CleanupStats get() = CleanupHistoryCodec.stats(cleanupHistory)

    /** 当前扫描结果对应的全部可解释清理建议（已隐藏命中忽略名单的项）。 */
    val cleanupItems: List<CleanupItem> get() =
        scan.result?.let { CleanupPlanner.visibleItems(it, ignoredPaths) } ?: emptyList()
    val selectedItems: List<CleanupItem> get() = CleanupPlanner.selected(cleanupItems, selectedCleanupIds)
    val selectedBytes: Long get() = CleanupPlanner.totalBytes(selectedItems)
    val trashCount: Int get() = trashEntries.size
    val trashBytes: Long get() = trashEntries.sumOf { it.sizeBytes.coerceAtLeast(0L) }
}
