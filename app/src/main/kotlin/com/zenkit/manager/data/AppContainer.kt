package com.zenkit.manager.data

import android.content.Context
import android.os.Environment
import com.zenkit.manager.domain.model.CleanupHistoryStore
import com.zenkit.manager.domain.model.DuplicateHasher
import com.zenkit.manager.domain.model.IgnoreListStore
import com.zenkit.manager.domain.model.ManagerSettingsStore
import com.zenkit.manager.domain.model.RecycleBin
import com.zenkit.manager.domain.model.ScanCacheStore
import com.zenkit.manager.domain.model.StorageRules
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
    val ignoreListStore: IgnoreListStore =
        PreferencesIgnoreListStore(keyValueStore)
    val scanCacheStore: ScanCacheStore =
        FileScanCacheStore(File(appContext.cacheDir, FileScanCacheStore.FILE_NAME))
    val storageAccess: StorageAccessController = StorageAccess(appContext)
    val storageScanner: StorageScanner = AndroidStorageScanner(appContext)
    val storageCleaner: StorageCleaner = AndroidStorageCleaner(appContext)
    val appRepository: AppRepository = AndroidAppRepository(appContext) {
        storageAccess.hasUsageAccess()
    }
    val deviceStatusProvider: DeviceStatusProvider = AndroidDeviceStatusProvider(appContext)
    val duplicateHasher: DuplicateHasher = AndroidDuplicateHasher()

    /** 回收站目录按需创建；清单放在应用私有目录，回收站内容本身用「id-原文件名」命名。 */
    val recycleBin: RecycleBin = FileRecycleBin(
        trashDir = File(Environment.getExternalStorageDirectory(), StorageRules.TRASH_DIR_NAME),
        manifestFile = File(appContext.filesDir, FileRecycleBin.MANIFEST_NAME),
    )
}
