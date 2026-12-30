package com.zenkit.manager.data

import android.app.usage.StorageStatsManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Process
import android.os.storage.StorageManager
import com.zenkit.manager.R
import com.zenkit.manager.domain.model.AppFilter
import com.zenkit.manager.domain.model.AppLoadResult
import com.zenkit.manager.domain.model.AppSize
import com.zenkit.manager.domain.model.AppSort
import com.zenkit.manager.domain.model.AppSorter
import com.zenkit.manager.domain.model.InstalledAppInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * 已安装应用读取器。
 * 若已授予「使用情况访问」权限，则通过 StorageStatsManager 读取精确的
 * APK/数据/缓存体积；否则回退为安装包文件体积估算，并在界面明确提示。
 */
class AndroidAppRepository(
    private val context: Context,
    private val hasUsageAccess: () -> Boolean,
) : AppRepository {
    override suspend fun loadApps(): AppLoadResult = withContext(Dispatchers.IO) {
        loadAppsBlocking()
    }

    fun loadAppsBlocking(): AppLoadResult {
        val packageManager = context.packageManager
        val statsManager = context.getSystemService(Context.STORAGE_STATS_SERVICE) as? StorageStatsManager
        val canQueryExact = statsManager != null && hasUsageAccess()
        // 读取失败时抛出给上层（ViewModel 会转为明确的应用列表错误态），
        // 避免与「设备确实没有任何应用」混淆而静默显示空列表。
        val applications = try {
            packageManager.getInstalledApplications(0)
        } catch (e: Exception) {
            throw IllegalStateException(context.getString(R.string.error_load_apps), e)
        }
        val apps = applications.map { app ->
            toInstalledApp(packageManager, statsManager, canQueryExact, app)
        }
        return AppLoadResult(
            apps = AppSorter.apply(apps, AppSort.SIZE_DESC, AppFilter.ALL),
            exactSizes = apps.isNotEmpty() && apps.all { it.size.exact },
        )
    }

    private fun toInstalledApp(
        packageManager: PackageManager,
        statsManager: StorageStatsManager?,
        canQueryExact: Boolean,
        app: ApplicationInfo,
    ): InstalledAppInfo {
        val packageName = app.packageName
        val packageInfo = try {
            @Suppress("DEPRECATION")
            packageManager.getPackageInfo(packageName, 0)
        } catch (_: Exception) {
            null
        }
        val apkBytes = estimateApkBytes(app)
        var size = AppSize.apkOnly(apkBytes)
        if (canQueryExact && statsManager != null) {
            val exact = try {
                val stats = statsManager.queryStatsForPackage(
                    StorageManager.UUID_DEFAULT,
                    packageName,
                    Process.myUserHandle(),
                )
                val apk = stats.appBytes.coerceAtLeast(0L)
                val data = stats.dataBytes.coerceAtLeast(0L)
                val cache = stats.cacheBytes.coerceAtLeast(0L)
                AppSize(
                    totalBytes = apk + data,
                    apkBytes = apk,
                    dataBytes = data,
                    cacheBytes = cache,
                    exact = true,
                )
            } catch (_: Exception) {
                null
            }
            if (exact != null) size = exact
        }
        val label = try {
            packageManager.getApplicationLabel(app)?.toString().orEmpty()
        } catch (_: Exception) {
            ""
        }.ifBlank { packageName }
        val isSystem = (app.flags and ApplicationInfo.FLAG_SYSTEM) != 0 &&
            (app.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0
        return InstalledAppInfo(
            packageName = packageName,
            label = label,
            versionName = packageInfo?.versionName?.takeIf { it.isNotBlank() } ?: context.getString(R.string.common_unknown),
            targetSdk = app.targetSdkVersion,
            minSdk = app.minSdkVersion,
            firstInstallTime = packageInfo?.firstInstallTime ?: 0L,
            lastUpdateTime = packageInfo?.lastUpdateTime ?: 0L,
            isSystem = isSystem,
            size = size,
        )
    }

    private fun estimateApkBytes(app: ApplicationInfo): Long {
        val paths = buildList {
            app.sourceDir?.let { add(it) }
            app.splitSourceDirs?.let { addAll(it) }
        }.distinct()
        return paths.sumOf { path ->
            try {
                File(path).length().coerceAtLeast(0L)
            } catch (_: Exception) {
                0L
            }
        }
    }
}
