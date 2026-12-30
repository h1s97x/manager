package com.zenkit.manager.data

import com.zenkit.manager.domain.StorageAccessMode
import com.zenkit.manager.domain.model.AppLoadResult
import com.zenkit.manager.domain.model.CacheSuggestion
import com.zenkit.manager.domain.model.CleanResult
import com.zenkit.manager.domain.model.DeviceOverview
import com.zenkit.manager.domain.model.EmptyDirSuggestion
import com.zenkit.manager.domain.model.ScanLimits
import com.zenkit.manager.domain.model.StorageRoot
import com.zenkit.manager.domain.model.StorageScanResult

/** 数据层对外契约，便于 ViewModel 单测注入内存实现。 */
interface StorageScanner {
    suspend fun scan(limits: ScanLimits = ScanLimits.ENHANCED): StorageScanResult
}

/** 共享存储卷根目录提供者：主卷在前，可移动卷（如 SD 卡）在后。 */
interface StorageRootsProvider {
    fun volumeRoots(): List<StorageRoot>
}

interface StorageCleaner {
    suspend fun deleteFile(rootPath: String, path: String): CleanResult
    suspend fun cleanCache(rootPath: String, suggestions: List<CacheSuggestion>): CleanResult
    suspend fun cleanEmptyDirs(rootPath: String, dirs: List<EmptyDirSuggestion>): CleanResult
}

interface AppRepository {
    suspend fun loadApps(): AppLoadResult
}

interface DeviceStatusProvider {
    suspend fun loadOverview(
        installedAppCount: Int,
        userAppCount: Int,
        exactAppSizes: Boolean,
    ): DeviceOverview
}

interface StorageAccessController {
    fun currentMode(): StorageAccessMode
    fun requiredMode(): StorageAccessMode
    fun usesLegacyRuntimePermission(): Boolean
    fun hasUsageAccess(): Boolean
    fun openAllFilesSettings()
    fun openUsageAccessSettings()
    fun openAppDetails(packageName: String)
    fun openNotificationSettings(packageName: String)
    fun openUninstall(packageName: String)
}
