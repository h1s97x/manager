package com.zenkit.manager.domain.model

data class AppSize(
    val totalBytes: Long,
    val apkBytes: Long,
    val dataBytes: Long,
    val cacheBytes: Long,
    val exact: Boolean,
) {
    init {
        require(totalBytes >= 0L) { "totalBytes must be >= 0" }
        require(apkBytes >= 0L) { "apkBytes must be >= 0" }
        require(dataBytes >= 0L) { "dataBytes must be >= 0" }
        require(cacheBytes >= 0L) { "cacheBytes must be >= 0" }
    }

    companion object {
        fun apkOnly(bytes: Long): AppSize = AppSize(
            totalBytes = bytes.coerceAtLeast(0L),
            apkBytes = bytes.coerceAtLeast(0L),
            dataBytes = 0L,
            cacheBytes = 0L,
            exact = false,
        )
    }
}

data class InstalledAppInfo(
    val packageName: String,
    val label: String,
    val versionName: String,
    val targetSdk: Int,
    val minSdk: Int,
    val firstInstallTime: Long,
    val lastUpdateTime: Long,
    val isSystem: Boolean,
    val size: AppSize,
)

enum class AppSort(val label: String) {
    SIZE_DESC("按大小"),
    CACHE_DESC("按缓存"),
    DATA_DESC("按数据"),
    NAME("按名称"),
    INSTALL_TIME_DESC("按安装时间"),
}

enum class AppFilter(val label: String) {
    ALL("全部"),
    USER("第三方"),
    SYSTEM("系统"),
}

data class AppLoadResult(
    val apps: List<InstalledAppInfo>,
    val exactSizes: Boolean,
)

object AppSorter {
    fun apply(
        apps: List<InstalledAppInfo>,
        sort: AppSort = AppSort.SIZE_DESC,
        filter: AppFilter = AppFilter.ALL,
        query: String = "",
    ): List<InstalledAppInfo> {
        val filtered = when (filter) {
            AppFilter.ALL -> apps
            AppFilter.USER -> apps.filter { !it.isSystem }
            AppFilter.SYSTEM -> apps.filter { it.isSystem }
        }
        val keyword = query.trim()
        val matched = if (keyword.isEmpty()) {
            filtered
        } else {
            filtered.filter { app ->
                app.label.contains(keyword, ignoreCase = true) ||
                    app.packageName.contains(keyword, ignoreCase = true)
            }
        }
        val comparator: Comparator<InstalledAppInfo> = when (sort) {
            AppSort.SIZE_DESC -> compareByDescending<InstalledAppInfo> { it.size.totalBytes }
                .thenBy { it.label.lowercase() }
                .thenBy { it.packageName }
            AppSort.CACHE_DESC -> compareByDescending<InstalledAppInfo> { it.size.cacheBytes }
                .thenByDescending { it.size.totalBytes }
                .thenBy { it.label.lowercase() }
                .thenBy { it.packageName }
            AppSort.DATA_DESC -> compareByDescending<InstalledAppInfo> { it.size.dataBytes }
                .thenByDescending { it.size.totalBytes }
                .thenBy { it.label.lowercase() }
                .thenBy { it.packageName }
            AppSort.NAME -> compareBy<InstalledAppInfo> { it.label.lowercase() }
                .thenBy { it.packageName }
            AppSort.INSTALL_TIME_DESC -> compareByDescending<InstalledAppInfo> { it.firstInstallTime }
                .thenBy { it.label.lowercase() }
                .thenBy { it.packageName }
        }
        return matched.sortedWith(comparator)
    }
}
