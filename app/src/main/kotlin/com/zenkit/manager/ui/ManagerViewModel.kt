package com.zenkit.manager.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.zenkit.manager.R
import com.zenkit.manager.data.AppContainer
import com.zenkit.manager.data.AppRepository
import com.zenkit.manager.data.DeviceStatusProvider
import com.zenkit.manager.data.StorageAccessController
import com.zenkit.manager.data.StorageCleaner
import com.zenkit.manager.data.StorageScanner
import com.zenkit.manager.domain.Formatters
import com.zenkit.manager.domain.StorageAccessMode
import com.zenkit.manager.domain.model.AppFilter
import com.zenkit.manager.domain.model.AppSort
import com.zenkit.manager.domain.model.CacheSuggestion
import com.zenkit.manager.domain.model.CleanupHistoryCodec
import com.zenkit.manager.domain.model.CleanupHistoryStore
import com.zenkit.manager.domain.model.CleanupKind
import com.zenkit.manager.domain.model.CleanupRecord
import com.zenkit.manager.domain.model.EmptyDirSuggestion
import com.zenkit.manager.domain.model.FileRecord
import com.zenkit.manager.domain.model.ManagerSettings
import com.zenkit.manager.domain.model.ManagerSettingsStore
import com.zenkit.manager.domain.model.ScanCacheStore
import com.zenkit.manager.domain.model.ScanMode
import com.zenkit.manager.domain.model.ThemeMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class ManagerViewModel(
    private val settingsStore: ManagerSettingsStore,
    private val storageAccess: StorageAccessController,
    private val storageScanner: StorageScanner,
    private val storageCleaner: StorageCleaner,
    private val appRepository: AppRepository,
    private val deviceStatusProvider: DeviceStatusProvider,
    private val cleanupHistoryStore: CleanupHistoryStore,
    private val scanCacheStore: ScanCacheStore,
    private val clock: () -> Long = System::currentTimeMillis,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
    private val ownsScope: Boolean = true,
) : ViewModel() {

    private val _state = MutableStateFlow(
        ManagerUiState(
            accessMode = runCatching { storageAccess.currentMode() }.getOrDefault(StorageAccessMode.NONE),
            requiredMode = runCatching { storageAccess.requiredMode() }.getOrDefault(StorageAccessMode.ALL_FILES),
            hasUsageAccess = runCatching { storageAccess.hasUsageAccess() }.getOrDefault(false),
        ),
    )
    val state: StateFlow<ManagerUiState> = _state.asStateFlow()

    private var messageSeq = 0L
    private var appsRequestSeq = 0L
    private var overviewRequestSeq = 0L

    init {
        loadSettings()
        loadCleanupHistory()
        loadCachedScan()
        refreshOverview()
        refreshApps()
    }

    override fun onCleared() {
        if (ownsScope) scope.cancel()
        super.onCleared()
    }

    private fun loadSettings() {
        scope.launch {
            val loaded = runCatching { settingsStore.load() }.getOrDefault(ManagerSettings())
            _state.update { it.copy(settings = loaded) }
        }
    }

    private fun loadCleanupHistory() {
        scope.launch {
            val loaded = runCatching { cleanupHistoryStore.load() }.getOrDefault(emptyList())
            _state.update { it.copy(cleanupHistory = loaded) }
        }
    }

    /** 启动时读入上次扫描结果缓存，避免进入存储页时先等待全盘扫描。 */
    private fun loadCachedScan() {
        scope.launch {
            val cached = runCatching { scanCacheStore.load() }.getOrNull() ?: return@launch
            _state.update { current ->
                if (current.scan.result == null && !current.scan.scanning && !current.scan.hasScanned) {
                    current.copy(
                        scan = ScanState(
                            scanning = false,
                            result = cached,
                            error = null,
                            hasScanned = true,
                            fromCache = true,
                        ),
                    )
                } else {
                    current
                }
            }
        }
    }

    /** 清理成功后追加一条本地记录并持久化；无实际处理项时忽略。 */
    private suspend fun recordCleanup(kind: CleanupKind, removedItems: Int, freedBytes: Long) {
        if (removedItems <= 0 && freedBytes <= 0L) return
        val record = CleanupRecord(
            kind = kind,
            timestampMillis = clock(),
            removedItems = removedItems,
            freedBytes = freedBytes,
        )
        val updated = CleanupHistoryCodec.append(_state.value.cleanupHistory, record)
        _state.update { it.copy(cleanupHistory = updated) }
        runCatching { cleanupHistoryStore.save(updated) }
    }

    /** 从系统设置页返回时刷新权限、设备状态与应用列表；必要时自动开始存储分析。 */
    fun onResume() {
        val previousMode = _state.value.accessMode
        val mode = runCatching { storageAccess.currentMode() }.getOrDefault(StorageAccessMode.NONE)
        val required = runCatching { storageAccess.requiredMode() }.getOrDefault(StorageAccessMode.ALL_FILES)
        val usage = runCatching { storageAccess.hasUsageAccess() }.getOrDefault(false)
        _state.update {
            it.copy(accessMode = mode, requiredMode = required, hasUsageAccess = usage)
        }
        refreshOverview()
        refreshApps()
        val current = _state.value
        if (current.tab == ManagerTab.STORAGE && mode != StorageAccessMode.NONE &&
            (previousMode == StorageAccessMode.NONE || current.scan.result == null) &&
            !current.scan.scanning && !current.cleaning
        ) {
            startScan()
        }
    }

    fun selectTab(tab: ManagerTab) {
        _state.update { it.copy(tab = tab, route = null) }
        when (tab) {
            ManagerTab.STORAGE -> {
                refreshAccessState()
                val current = _state.value
                if (current.accessMode != StorageAccessMode.NONE &&
                    current.scan.result == null && !current.scan.scanning && !current.cleaning
                ) {
                    startScan()
                }
            }
            ManagerTab.APPS -> {
                val current = _state.value
                if (current.apps.apps.isEmpty() && !current.apps.loading) refreshApps()
            }
            else -> Unit
        }
    }

    fun refreshAccessState() {
        val mode = runCatching { storageAccess.currentMode() }.getOrDefault(StorageAccessMode.NONE)
        val required = runCatching { storageAccess.requiredMode() }.getOrDefault(StorageAccessMode.ALL_FILES)
        val usage = runCatching { storageAccess.hasUsageAccess() }.getOrDefault(false)
        _state.update { it.copy(accessMode = mode, requiredMode = required, hasUsageAccess = usage) }
    }

    fun openRoute(route: ManagerRoute) {
        _state.update { it.copy(route = route) }
    }

    fun closeRoute() {
        _state.update { it.copy(route = null) }
    }

    fun openAllFilesSettings() {
        runCatching { storageAccess.openAllFilesSettings() }
    }

    fun openUsageAccessSettings() {
        runCatching { storageAccess.openUsageAccessSettings() }
    }

    fun openAppDetails(packageName: String) {
        runCatching { storageAccess.openAppDetails(packageName) }
    }

    fun openNotificationSettings(packageName: String) {
        runCatching { storageAccess.openNotificationSettings(packageName) }
    }

    fun uninstallApp(packageName: String) {
        runCatching { storageAccess.openUninstall(packageName) }
    }

    /** 首页右上角刷新：同时刷新设备状态与应用列表，避免应用安装或卸载后首页数量停留在旧值。 */
    fun refreshHome() {
        refreshApps()
        refreshOverview()
    }

    fun refreshOverview() {
        val requestId = ++overviewRequestSeq
        _state.update { it.copy(overview = it.overview.copy(loading = true, error = null)) }
        scope.launch {
            val apps = _state.value.apps
            val result = runCatching {
                deviceStatusProvider.loadOverview(
                    installedAppCount = apps.apps.size,
                    userAppCount = apps.userCount,
                    exactAppSizes = apps.exactSizes,
                )
            }
            // 多次刷新并发时只采纳最后一次请求的结果，避免较慢的旧快照覆盖新状态。
            if (requestId != overviewRequestSeq) return@launch
            result.onSuccess { overview ->
                _state.update { current ->
                    // 应用数量与精确大小以当前应用列表状态为准，避免并发刷新时被旧参数覆盖。
                    val apps = current.apps
                    val merged = overview.copy(
                        installedAppCount = apps.apps.size,
                        userAppCount = apps.userCount,
                        exactAppSizes = apps.exactSizes,
                    )
                    current.copy(overview = OverviewState(loading = false, overview = merged, error = null))
                }
            }.onFailure { error ->
                _state.update {
                    it.copy(
                        overview = it.overview.copy(
                            loading = false,
                            error = errorMessage(error, "设备状态读取失败"),
                            errorResId = errorFallbackId(error, R.string.error_device_status),
                        ),
                    )
                }
            }
        }
    }

    fun refreshApps() {
        val requestId = ++appsRequestSeq
        _state.update { it.copy(apps = it.apps.copy(loading = true, error = null, errorResId = null)) }
        scope.launch {
            val result = runCatching { appRepository.loadApps() }
            // 多次刷新并发时只采纳最后一次请求的结果，避免旧结果覆盖新列表。
            if (requestId != appsRequestSeq) return@launch
            result.onSuccess { loaded ->
                _state.update { current ->
                    val currentRoute = current.route
                    // 从系统卸载流程返回后应用已不在列表中，自动关闭详情页回到列表，
                    // 避免停留在「应用不存在或已卸载」的空态。
                    val staleAppDetail = currentRoute is ManagerRoute.AppDetail &&
                        loaded.apps.none { it.packageName == currentRoute.packageName }
                    val overview = current.overview.overview?.copy(
                        installedAppCount = loaded.apps.size,
                        userAppCount = loaded.apps.count { !it.isSystem },
                        exactAppSizes = loaded.exactSizes,
                    )
                    current.copy(
                        apps = current.apps.copy(
                            loading = false,
                            apps = loaded.apps,
                            exactSizes = loaded.exactSizes,
                            error = null,
                            errorResId = null,
                        ),
                        overview = if (overview != null) current.overview.copy(overview = overview) else current.overview,
                        route = if (staleAppDetail) null else currentRoute,
                    )
                }
            }.onFailure { error ->
                _state.update {
                    it.copy(
                        apps = it.apps.copy(
                            loading = false,
                            error = errorMessage(error, "应用列表读取失败"),
                            errorResId = errorFallbackId(error, R.string.error_load_apps),
                        ),
                    )
                }
            }
        }
    }

    fun startScan() {
        val current = _state.value
        if (current.scan.scanning || current.cleaning) return
        val mode = runCatching { storageAccess.currentMode() }.getOrDefault(StorageAccessMode.NONE)
        if (mode == StorageAccessMode.NONE) {
            _state.update {
                it.copy(accessMode = StorageAccessMode.NONE, scan = it.scan.copy(scanning = false, error = null, errorResId = null))
            }
            return
        }
        _state.update {
            it.copy(
                accessMode = mode,
                scan = it.scan.copy(scanning = true, error = null, errorResId = null),
            )
        }
        val limits = _state.value.settings.scanMode.limits
        scope.launch {
            val result = runCatching { storageScanner.scan(limits) }
            result.onSuccess { scanResult ->
                _state.update {
                    it.copy(
                        scan = ScanState(
                            scanning = false,
                            result = scanResult,
                            error = null,
                            hasScanned = true,
                            fromCache = false,
                        ),
                    )
                }
                runCatching { scanCacheStore.save(scanResult) }
            }.onFailure { error ->
                _state.update {
                    it.copy(
                        scan = it.scan.copy(
                            scanning = false,
                            error = errorMessage(error, "扫描失败，请稍后重试"),
                            hasScanned = true,
                            errorResId = errorFallbackId(error, R.string.error_scan_failed),
                        ),
                    )
                }
            }
        }
    }

    fun deleteFile(record: FileRecord) {
        val current = _state.value
        if (current.cleaning || current.scan.scanning) return
        val scanResult = current.scan.result ?: return
        _state.update { it.copy(cleaningKind = CleanupKind.FILE_DELETE) }
        scope.launch {
            val result = runCatching { storageCleaner.deleteFile(scanResult.rootPath, record.path) }
            _state.update { it.copy(cleaningKind = null) }
            result.onSuccess { outcome ->
                if (outcome.removedItems > 0) {
                    val route = _state.value.route
                    if (route is ManagerRoute.FileDetail && route.record.path == record.path) {
                        _state.update { it.copy(route = null) }
                    }
                    recordCleanup(CleanupKind.FILE_DELETE, outcome.removedItems, outcome.freedBytes)
                    showMessage(
                        text = "已删除 ${record.name}，释放 ${Formatters.formatBytes(outcome.freedBytes)}",
                        resourceId = R.string.msg_deleted_file,
                        args = listOf(record.name, Formatters.formatBytes(outcome.freedBytes)),
                    )
                    startScan()
                } else {
                    val failure = firstFailureOrNull(outcome.failures)
                    if (failure == null) {
                        showMessage(
                            text = "删除失败：可能没有写入权限",
                            isError = true,
                            resourceId = R.string.msg_delete_failed_no_permission,
                        )
                    } else {
                        showMessage(
                            text = "删除失败：$failure",
                            isError = true,
                            resourceId = R.string.msg_delete_failed_reason,
                            args = listOf(failure),
                        )
                    }
                }
            }.onFailure { error ->
                val detail = errorDetail(error)
                if (detail == null) {
                    showMessage(
                        text = "删除失败：未知错误",
                        isError = true,
                        resourceId = R.string.msg_delete_failed_unknown,
                    )
                } else {
                    showMessage(
                        text = "删除失败：$detail",
                        isError = true,
                        resourceId = R.string.msg_delete_failed_reason,
                        args = listOf(detail),
                    )
                }
            }
        }
    }

    fun cleanCache(suggestions: List<CacheSuggestion>? = null) {
        val current = _state.value
        if (current.cleaning || current.scan.scanning) return
        val result = current.scan.result ?: return
        val targets = suggestions ?: result.cacheDirs
        if (targets.isEmpty()) return
        _state.update { it.copy(cleaningKind = CleanupKind.CACHE) }
        scope.launch {
            val outcome = runCatching { storageCleaner.cleanCache(result.rootPath, targets) }
            _state.update { it.copy(cleaningKind = null) }
            outcome.onSuccess { cleaned ->
                if (cleaned.removedItems == 0 && cleaned.failures.isNotEmpty()) {
                    showCleanupFailure(cleaned.failures)
                } else if (cleaned.removedItems == 0 && cleaned.freedBytes <= 0L) {
                    // 缓存建议可能已过期（内容被其他应用清空），重扫刷新列表并避免提示「已清理 0 项」。
                    showMessage(
                        text = "没有可清理的缓存",
                        resourceId = R.string.msg_no_cache,
                    )
                    startScan()
                } else {
                    val suffix = if (cleaned.failures.isNotEmpty()) "，${cleaned.failures.size} 项未处理" else ""
                    recordCleanup(CleanupKind.CACHE, cleaned.removedItems, cleaned.freedBytes)
                    if (cleaned.failures.isNotEmpty()) {
                        showMessage(
                            text = "已清理 ${cleaned.removedItems} 项缓存，释放 ${Formatters.formatBytes(cleaned.freedBytes)}$suffix",
                            resourceId = R.string.msg_cache_cleaned_with_failures,
                            args = listOf(
                                cleaned.removedItems,
                                Formatters.formatBytes(cleaned.freedBytes),
                                cleaned.failures.size,
                            ),
                        )
                    } else {
                        showMessage(
                            text = "已清理 ${cleaned.removedItems} 项缓存，释放 ${Formatters.formatBytes(cleaned.freedBytes)}",
                            resourceId = R.string.msg_cache_cleaned,
                            args = listOf(cleaned.removedItems, Formatters.formatBytes(cleaned.freedBytes)),
                        )
                    }
                    if (cleaned.removedItems > 0 || cleaned.freedBytes > 0L) startScan()
                }
            }.onFailure { error ->
                showCleanupError(error)
            }
        }
    }

    fun cleanEmptyDirs(dirs: List<EmptyDirSuggestion>? = null) {
        val current = _state.value
        if (current.cleaning || current.scan.scanning) return
        val result = current.scan.result ?: return
        val targets = dirs ?: result.emptyDirs
        if (targets.isEmpty()) return
        _state.update { it.copy(cleaningKind = CleanupKind.EMPTY_DIRS) }
        scope.launch {
            val outcome = runCatching { storageCleaner.cleanEmptyDirs(result.rootPath, targets) }
            _state.update { it.copy(cleaningKind = null) }
            outcome.onSuccess { cleaned ->
                if (cleaned.removedItems == 0 && cleaned.failures.isNotEmpty()) {
                    showCleanupFailure(cleaned.failures)
                } else if (cleaned.removedItems == 0) {
                    // 空文件夹建议可能已过期（目录里又有新文件，清理器会保守跳过），重扫刷新列表。
                    showMessage(
                        text = "没有可移除的空文件夹",
                        resourceId = R.string.msg_no_empty_dirs,
                    )
                    startScan()
                } else {
                    val suffix = if (cleaned.failures.isNotEmpty()) "，${cleaned.failures.size} 项未处理" else ""
                    recordCleanup(CleanupKind.EMPTY_DIRS, cleaned.removedItems, cleaned.freedBytes)
                    if (cleaned.failures.isNotEmpty()) {
                        showMessage(
                            text = "已移除 ${cleaned.removedItems} 个空文件夹$suffix",
                            resourceId = R.string.msg_empty_dirs_removed_with_failures,
                            args = listOf(cleaned.removedItems, cleaned.failures.size),
                        )
                    } else {
                        showMessage(
                            text = "已移除 ${cleaned.removedItems} 个空文件夹",
                            resourceId = R.string.msg_empty_dirs_removed,
                            args = listOf(cleaned.removedItems),
                        )
                    }
                    if (cleaned.removedItems > 0) startScan()
                }
            }.onFailure { error ->
                showCleanupError(error)
            }
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        val current = _state.value.settings
        if (current.themeMode == mode) return
        val updated = current.copy(themeMode = mode)
        _state.update { it.copy(settings = updated) }
        scope.launch {
            runCatching { settingsStore.save(updated) }.onFailure { error ->
                showSaveError(error, "设置保存失败", R.string.msg_settings_save_failed_unknown, R.string.msg_settings_save_failed_reason)
            }
        }
    }

    /**
     * 切换扫描上限档位：保存设置；空闲且有权限时清空旧结果并按新档位重新扫描。
     * 扫描进行中只更新设置，当前扫描结果保留，新上限在下次扫描生效。
     */
    fun setScanMode(mode: ScanMode) {
        val current = _state.value
        if (current.settings.scanMode == mode) return
        val updated = current.settings.copy(scanMode = mode)
        val idle = !current.scan.scanning && !current.cleaning
        _state.update {
            if (idle) {
                it.copy(settings = updated, scan = ScanState())
            } else {
                it.copy(settings = updated)
            }
        }
        scope.launch {
            runCatching { settingsStore.save(updated) }.onFailure { error ->
                showSaveError(error, "设置保存失败", R.string.msg_settings_save_failed_unknown, R.string.msg_settings_save_failed_reason)
            }
        }
        val afterUpdate = _state.value
        if (idle && afterUpdate.accessMode != StorageAccessMode.NONE) {
            startScan()
        }
    }

    fun changeAppSort(sort: AppSort) {
        _state.update { it.copy(apps = it.apps.copy(sort = sort)) }
    }

    fun clearCleanupHistory() {
        if (_state.value.cleanupHistory.isEmpty()) return
        _state.update { it.copy(cleanupHistory = emptyList()) }
        scope.launch {
            runCatching { cleanupHistoryStore.save(emptyList()) }.onFailure { error ->
                showSaveError(
                    error,
                    "清理记录保存失败",
                    R.string.msg_cleanup_history_save_failed_unknown,
                    R.string.msg_cleanup_history_save_failed_reason,
                )
            }
        }
    }

    fun changeAppFilter(filter: AppFilter) {
        _state.update { it.copy(apps = it.apps.copy(filter = filter)) }
    }

    fun changeAppQuery(query: String) {
        val trimmed = query.take(MAX_APP_QUERY_LENGTH)
        if (_state.value.apps.query == trimmed) return
        _state.update { it.copy(apps = it.apps.copy(query = trimmed)) }
    }

    fun dismissMessage(id: Long) {
        _state.update { current ->
            if (current.message?.id == id) current.copy(message = null) else current
        }
    }

    private fun showMessage(
        text: String,
        isError: Boolean = false,
        resourceId: Int? = null,
        args: List<Any> = emptyList(),
    ) {
        messageSeq += 1
        _state.update {
            it.copy(
                message = UiMessage(
                    id = messageSeq,
                    text = text,
                    isError = isError,
                    resourceId = resourceId,
                    args = args,
                ),
            )
        }
    }

    private fun showCleanupFailure(failures: List<String>) {
        val failure = firstFailureOrNull(failures)
        if (failure == null) {
            showMessage(
                text = "清理失败：未知错误",
                isError = true,
                resourceId = R.string.msg_cleanup_failed_unknown,
            )
        } else {
            showMessage(
                text = "清理失败：$failure",
                isError = true,
                resourceId = R.string.msg_cleanup_failed_reason,
                args = listOf(failure),
            )
        }
    }

    private fun showCleanupError(error: Throwable) {
        val detail = errorDetail(error)
        if (detail == null) {
            showMessage(
                text = "清理失败：未知错误",
                isError = true,
                resourceId = R.string.msg_cleanup_failed_unknown,
            )
        } else {
            showMessage(
                text = "清理失败：$detail",
                isError = true,
                resourceId = R.string.msg_cleanup_failed_reason,
                args = listOf(detail),
            )
        }
    }

    private fun showSaveError(
        error: Throwable,
        prefix: String,
        unknownResId: Int,
        reasonResId: Int,
    ) {
        val detail = errorDetail(error)
        if (detail == null) {
            showMessage(
                text = "$prefix：未知错误",
                isError = true,
                resourceId = unknownResId,
            )
        } else {
            showMessage(
                text = "$prefix：$detail",
                isError = true,
                resourceId = reasonResId,
                args = listOf(detail),
            )
        }
    }

    /** 异常信息为空或仅空白时回退到可读的默认文案，避免界面出现空白错误提示。 */
    private fun errorMessage(error: Throwable, fallback: String): String =
        errorDetail(error) ?: fallback

    private fun errorDetail(error: Throwable): String? = error.message?.takeIf { it.isNotBlank() }

    /** 异常正文为空时才回退到本地化默认文案；有正文时界面直接展示正文。 */
    private fun errorFallbackId(error: Throwable, fallbackResId: Int): Int? =
        if (errorDetail(error) == null) fallbackResId else null

    private fun firstFailure(failures: List<String>, fallback: String): String =
        firstFailureOrNull(failures) ?: fallback

    private fun firstFailureOrNull(failures: List<String>): String? =
        failures.firstOrNull { it.isNotBlank() }

    companion object {
        private const val MAX_APP_QUERY_LENGTH = 64
        fun factory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                ManagerViewModel(
                    settingsStore = container.settingsStore,
                    storageAccess = container.storageAccess,
                    storageScanner = container.storageScanner,
                    storageCleaner = container.storageCleaner,
                    appRepository = container.appRepository,
                    deviceStatusProvider = container.deviceStatusProvider,
                    cleanupHistoryStore = container.cleanupHistoryStore,
                    scanCacheStore = container.scanCacheStore,
                )
            }
        }
    }
}
