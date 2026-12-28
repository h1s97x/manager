package com.zenkit.manager.ui.screen

import com.zenkit.manager.domain.model.StorageRules
import com.zenkit.manager.domain.model.StorageCategory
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
