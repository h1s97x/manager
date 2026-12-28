package com.zenkit.manager.domain

enum class StorageAccessMode(val label: String) {
    NONE("未授权"),
    LEGACY("传统存储权限"),
    ALL_FILES("所有文件访问权限"),
}

/**
 * 按 Android 版本决定需要的存储权限形态：
 * - Android 11+（API 30 及以上）使用所有文件访问权限；
 * - Android 10 及以下使用传统运行时存储权限。
 */
object PermissionPolicy {
    const val ALL_FILES_MIN_API = 30

    fun requiredModeForApi(apiLevel: Int): StorageAccessMode =
        if (apiLevel >= ALL_FILES_MIN_API) StorageAccessMode.ALL_FILES else StorageAccessMode.LEGACY

    fun usesLegacyRuntimePermission(apiLevel: Int): Boolean =
        apiLevel < ALL_FILES_MIN_API

    fun isGranted(apiLevel: Int, allFilesGranted: Boolean, legacyGranted: Boolean): Boolean =
        when (requiredModeForApi(apiLevel)) {
            StorageAccessMode.ALL_FILES -> allFilesGranted
            StorageAccessMode.LEGACY -> legacyGranted
            StorageAccessMode.NONE -> false
        }

    fun currentMode(apiLevel: Int, allFilesGranted: Boolean, legacyGranted: Boolean): StorageAccessMode =
        if (isGranted(apiLevel, allFilesGranted, legacyGranted)) requiredModeForApi(apiLevel) else StorageAccessMode.NONE
}
