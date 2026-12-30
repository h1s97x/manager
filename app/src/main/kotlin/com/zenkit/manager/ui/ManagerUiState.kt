package com.zenkit.manager.ui

import com.zenkit.manager.domain.StorageAccessMode
import com.zenkit.manager.domain.model.AppFilter
import com.zenkit.manager.domain.model.AppSort
import com.zenkit.manager.domain.model.AppSorter
import com.zenkit.manager.domain.model.CleanupHistoryCodec
import com.zenkit.manager.domain.model.CleanupKind
import com.zenkit.manager.domain.model.CleanupRecord
import com.zenkit.manager.domain.model.CleanupStats
import com.zenkit.manager.domain.model.DeviceOverview
import com.zenkit.manager.domain.model.FileRecord
import com.zenkit.manager.domain.model.InstalledAppInfo
import com.zenkit.manager.domain.model.ManagerSettings
import com.zenkit.manager.domain.model.StorageCategory
import com.zenkit.manager.domain.model.StorageScanResult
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
    val userCount: Int get() = apps.count { !it.isSystem }
    val systemCount: Int get() = apps.count { it.isSystem }
}

data class UiMessage(
    val id: Long,
    val text: String,
    val isError: Boolean = false,
    val resourceId: Int? = null,
    val args: List<Any> = emptyList(),
)

data class ManagerUiState(
    val tab: ManagerTab = ManagerTab.HOME,
    val route: ManagerRoute? = null,
    val settings: ManagerSettings = ManagerSettings(),
    val accessMode: StorageAccessMode = StorageAccessMode.NONE,
    val requiredMode: StorageAccessMode = StorageAccessMode.ALL_FILES,
    val hasUsageAccess: Boolean = false,
    val overview: OverviewState = OverviewState(),
    val scan: ScanState = ScanState(),
    val apps: AppsState = AppsState(),
    val cleaningKind: CleanupKind? = null,
    val cleanupHistory: List<CleanupRecord> = emptyList(),
    val message: UiMessage? = null,
) {
    val cleaning: Boolean get() = cleaningKind != null
    val cleanupStats: CleanupStats get() = CleanupHistoryCodec.stats(cleanupHistory)
}
