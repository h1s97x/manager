package com.zenkit.manager.data

import android.content.Context
import com.zenkit.manager.domain.model.CleanupHistoryStore
import com.zenkit.manager.domain.model.ManagerSettingsStore
import com.zenkit.manager.domain.model.ScanCacheStore
import java.io.File

/**
 * 应用级依赖容器：集中创建数据层实现，界面与 ViewModel 只依赖接口。
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    private val keyValueStore = SharedPreferencesStore.create(appContext)

    val settingsStore: ManagerSettingsStore =
        PreferencesManagerSettingsStore(keyValueStore)
    val cleanupHistoryStore: CleanupHistoryStore =
        PreferencesCleanupHistoryStore(keyValueStore)
    val scanCacheStore: ScanCacheStore =
        FileScanCacheStore(File(appContext.cacheDir, FileScanCacheStore.FILE_NAME))
    val storageAccess: StorageAccessController = StorageAccess(appContext)
    val storageScanner: StorageScanner = AndroidStorageScanner(appContext)
    val storageCleaner: StorageCleaner = AndroidStorageCleaner(appContext)
    val appRepository: AppRepository = AndroidAppRepository(appContext) {
        storageAccess.hasUsageAccess()
    }
    val deviceStatusProvider: DeviceStatusProvider = AndroidDeviceStatusProvider(appContext)
}
