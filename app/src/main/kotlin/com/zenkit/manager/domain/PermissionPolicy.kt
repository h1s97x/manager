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

    /**
     * 传统存储权限路径（Android 8–10）需要同时具备读取与写入权限：
     * Android 10 及以下删除共享存储中的文件依赖 WRITE_EXTERNAL_STORAGE；
     * API 30 起不再使用该路径，只以读取结果作为判断。
     */
    fun hasLegacyGrant(apiLevel: Int, readGranted: Boolean, writeGranted: Boolean): Boolean =
        readGranted && (apiLevel >= ALL_FILES_MIN_API || writeGranted)

    fun isGranted(apiLevel: Int, allFilesGranted: Boolean, legacyGranted: Boolean): Boolean =
        when (requiredModeForApi(apiLevel)) {
            StorageAccessMode.ALL_FILES -> allFilesGranted
            StorageAccessMode.LEGACY -> legacyGranted
            StorageAccessMode.NONE -> false
        }

    fun currentMode(apiLevel: Int, allFilesGranted: Boolean, legacyGranted: Boolean): StorageAccessMode =
        if (isGranted(apiLevel, allFilesGranted, legacyGranted)) requiredModeForApi(apiLevel) else StorageAccessMode.NONE
}
