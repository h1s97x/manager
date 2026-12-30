package com.zenkit.manager.domain

import com.zenkit.manager.domain.model.StorageRules

/**
 * 存储卷根目录路径的纯字符串规则：不依赖 Android 框架，便于单测。
 */
object StorageRootPaths {
    private const val APP_DATA_MARKER = "/Android/data/"

    /**
     * 从应用专属外部目录（如 `/storage/9C33-6BBD/Android/data/com.example/files`）
     * 反推其所属共享存储卷的根目录；不符合该结构时返回 null。
     * 用于 Android 8–10 在缺少公开多卷 API 时发现外置存储卡。
     */
    fun rootFromAppDir(appDir: String?): String? {
        if (appDir.isNullOrBlank()) return null
        val normalized = StorageRules.normalizePath(appDir)
        val markerIndex = normalized.indexOf(APP_DATA_MARKER, ignoreCase = true)
        if (markerIndex <= 0) return null
        val root = normalized.substring(0, markerIndex)
        if (root.isEmpty() || root == "/") return null
        return root
    }

    /**
     * 合并主卷与候选卷：规范化路径、去空、去重；主卷固定排第一，其余保持传入顺序。
     * 与已接受卷相同、互为父子目录（会导致重复扫描或越界）的候选会被丢弃。
     */
    fun merge(primary: String?, candidates: List<String>): List<String> {
        val accepted = ArrayList<String>()
        fun accept(raw: String?) {
            val normalized = raw?.let(StorageRules::normalizePath).orEmpty()
            if (normalized.isEmpty() || !isAbsolute(normalized)) return
            if (normalized.split('/').any { it == ".." }) return
            if (accepted.any { isSameOrNested(it, normalized) }) return
            accepted.add(normalized)
        }
        accept(primary)
        candidates.forEach(::accept)
        return accepted
    }

    private fun isSameOrNested(first: String, second: String): Boolean =
        StorageRules.relativeTo(first, second) != null || StorageRules.relativeTo(second, first) != null

    /** 接受 POSIX 绝对路径与 Windows 盘符绝对路径（单测在 Windows 上运行临时目录）。 */
    private fun isAbsolute(path: String): Boolean =
        path.startsWith("/") ||
            (path.length >= 3 && path[0].isLetter() && path[1] == ':' && path[2] == '/')
}
