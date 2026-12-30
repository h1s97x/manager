package com.zenkit.manager.ui.screen

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import com.zenkit.manager.R
import com.zenkit.manager.domain.model.StorageCategory
import com.zenkit.manager.domain.model.StorageRules
import com.zenkit.manager.domain.model.StorageScanResult
import com.zenkit.manager.ui.theme.ManagerGlyph

fun categoryGlyph(category: StorageCategory): ManagerGlyph = when (category) {
    StorageCategory.IMAGES -> ManagerGlyph.IMAGE
    StorageCategory.VIDEOS -> ManagerGlyph.VIDEO
    StorageCategory.AUDIOS -> ManagerGlyph.AUDIO
    StorageCategory.DOCUMENTS -> ManagerGlyph.DOCUMENT
    StorageCategory.PACKAGES -> ManagerGlyph.PACKAGE
    StorageCategory.OTHER -> ManagerGlyph.OTHER
}

fun relativeDisplayPath(rootPath: String, path: String): String {
    val relative = StorageRules.relativeTo(rootPath, path)
    return when {
        relative == null -> path
        relative.isEmpty() -> "/"
        else -> relative
    }
}

/**
 * 为多卷扫描的每个根目录分配显示标签：主卷显示内部存储，外置卷显示外置存储卡。
 * 卷信息缺失但存在额外根目录时，非主卷按外置处理。
 */
fun volumeLabels(
    result: StorageScanResult,
    internalLabel: String,
    removableLabel: String,
): Map<String, String> {
    val primary = StorageRules.normalizePath(result.rootPath)
    val removableRoots = result.volumes.filter { it.removable }.map { it.rootPath }.toSet()
    return result.effectiveRoots.associateWith { root ->
        val isRemovable = root in removableRoots || (removableRoots.isEmpty() && root != primary)
        if (isRemovable) removableLabel else internalLabel
    }
}

/**
 * 多卷场景的路径显示名：卷根目录显示卷标签，卷内路径显示「卷标签/相对路径」。
 * 仅一个存储卷时返回 null，调用方沿用原有的相对路径与「根目录」文案。
 */
fun volumePathPrefix(
    rootPaths: List<String>,
    labels: Map<String, String>,
    singleRootPath: String,
    path: String,
): String? {
    val roots = rootPaths.ifEmpty { listOf(singleRootPath) }
    if (roots.size <= 1) return null
    val owner = StorageRules.resolveRoot(roots, path) ?: return null
    val label = labels[owner] ?: owner
    val relative = relativeDisplayPath(owner, path)
    return if (relative == "/") label else "$label/$relative"
}

@Composable
fun rememberVolumeLabels(result: StorageScanResult?): Map<String, String> {
    val internalLabel = stringResource(R.string.storage_volume_internal)
    val removableLabel = stringResource(R.string.storage_volume_removable)
    return remember(result, internalLabel, removableLabel) {
        if (result == null) emptyMap() else volumeLabels(result, internalLabel, removableLabel)
    }
}
