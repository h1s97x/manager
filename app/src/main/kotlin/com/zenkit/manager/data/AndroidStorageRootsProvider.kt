package com.zenkit.manager.data

import android.content.Context
import android.os.Build
import android.os.Environment
import android.os.storage.StorageManager
import com.zenkit.manager.domain.StorageRootPaths
import com.zenkit.manager.domain.model.StorageRoot
import com.zenkit.manager.domain.model.StorageRules

/**
 * 发现共享存储卷根目录：主卷固定在前，可移动卷（SD 卡等）在后。
 * Android 11+ 通过 [StorageManager.getStorageVolumes] 获取已挂载的可移动卷；
 * Android 8–10 回退为从应用专属外部目录反推卷根目录。
 */
class AndroidStorageRootsProvider(private val context: Context) : StorageRootsProvider {
    override fun volumeRoots(): List<StorageRoot> {
        val primary = runCatching { Environment.getExternalStorageDirectory() }
            .getOrNull()
            ?.absolutePath
            ?.let(StorageRules::normalizePath)
            ?.takeIf { it.isNotEmpty() }
        val candidates = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            removableVolumesFromStorageManager()
        } else {
            removableVolumesFromAppDirs()
        }
        val merged = StorageRootPaths.merge(primary, candidates)
        return merged.map { path ->
            StorageRoot(rootPath = path, removable = path != primary)
        }
    }

    private fun removableVolumesFromStorageManager(): List<String> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return emptyList()
        val manager = runCatching { context.getSystemService(StorageManager::class.java) }.getOrNull()
            ?: return emptyList()
        val volumes = runCatching { manager.storageVolumes }.getOrNull().orEmpty()
        return volumes.filter { it.isRemovable }
            .mapNotNull { volume -> runCatching { volume.directory }.getOrNull()?.absolutePath }
    }

    private fun removableVolumesFromAppDirs(): List<String> {
        val dirs = runCatching { context.getExternalFilesDirs(null) }.getOrNull().orEmpty()
        return dirs.mapNotNull { dir -> StorageRootPaths.rootFromAppDir(dir?.absolutePath) }
    }
}
