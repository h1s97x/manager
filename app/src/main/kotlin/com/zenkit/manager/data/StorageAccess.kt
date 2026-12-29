package com.zenkit.manager.data

import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Process
import android.provider.Settings
import com.zenkit.manager.domain.PermissionPolicy
import com.zenkit.manager.domain.StorageAccessMode

/**
 * 存储与系统设置权限入口。Android 11+ 使用「所有文件访问权限」，
 * Android 10 及以下回退到传统存储运行时权限。
 */
class StorageAccess(private val context: Context) : StorageAccessController {
    override fun currentMode(): StorageAccessMode {
        val api = Build.VERSION.SDK_INT
        val allFiles = if (api >= PermissionPolicy.ALL_FILES_MIN_API) {
            runCatching { Environment.isExternalStorageManager() }.getOrDefault(false)
        } else {
            false
        }
        val legacyRead = context.checkSelfPermission(android.Manifest.permission.READ_EXTERNAL_STORAGE) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
        val legacyWrite = context.checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
        return PermissionPolicy.currentMode(
            api,
            allFilesGranted = allFiles,
            legacyGranted = PermissionPolicy.hasLegacyGrant(api, legacyRead, legacyWrite),
        )
    }

    override fun requiredMode(): StorageAccessMode =
        PermissionPolicy.requiredModeForApi(Build.VERSION.SDK_INT)

    override fun usesLegacyRuntimePermission(): Boolean =
        PermissionPolicy.usesLegacyRuntimePermission(Build.VERSION.SDK_INT)

    override fun hasUsageAccess(): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager
        if (appOps != null) {
            val mode = try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    appOps.unsafeCheckOpNoThrow(
                        AppOpsManager.OPSTR_GET_USAGE_STATS,
                        Process.myUid(),
                        context.packageName,
                    )
                } else {
                    @Suppress("DEPRECATION")
                    appOps.checkOpNoThrow(
                        AppOpsManager.OPSTR_GET_USAGE_STATS,
                        Process.myUid(),
                        context.packageName,
                    )
                }
            } catch (_: Exception) {
                null
            }
            if (mode == AppOpsManager.MODE_ALLOWED) return true
        }
        // AppOps 服务不可用或调用异常时，回退到权限授予状态判断，避免已授权却误判为未授权。
        return try {
            context.checkSelfPermission(android.Manifest.permission.PACKAGE_USAGE_STATS) ==
                android.content.pm.PackageManager.PERMISSION_GRANTED
        } catch (_: Exception) {
            false
        }
    }

    override fun openAllFilesSettings() {
        val packageUri = Uri.parse("package:${context.packageName}")
        val appSpecific = Intent(
            Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
            packageUri,
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val fallback = Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(appSpecific) }
            .recoverCatching { context.startActivity(fallback) }
    }

    override fun openUsageAccessSettings() {
        val intent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    override fun openAppDetails(packageName: String) {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:$packageName"),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    override fun openNotificationSettings(packageName: String) {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
            .onFailure { openAppDetails(packageName) }
    }

    override fun openUninstall(packageName: String) {
        val uri = Uri.parse("package:$packageName")
        val intent = Intent(Intent.ACTION_UNINSTALL_PACKAGE, uri)
            .putExtra(Intent.EXTRA_RETURN_RESULT, false)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
            .recoverCatching {
                context.startActivity(
                    Intent(Intent.ACTION_DELETE, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
    }
}
