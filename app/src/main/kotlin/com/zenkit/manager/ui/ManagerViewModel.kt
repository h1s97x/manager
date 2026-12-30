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
import com.zenkit.manager.domain.model.CleanItemResult
import com.zenkit.manager.domain.model.CleanItemStatus
import com.zenkit.manager.domain.model.CleanResult
import com.zenkit.manager.domain.model.CleanupHistoryCodec
import com.zenkit.manager.domain.model.CleanupHistoryStore
import com.zenkit.manager.domain.model.CleanupItem
import com.zenkit.manager.domain.model.CleanupItemKind
import com.zenkit.manager.domain.model.CleanupKind
import com.zenkit.manager.domain.model.CleanupPlanner
import com.zenkit.manager.domain.model.CleanupRecord
import com.zenkit.manager.domain.model.DuplicateFinder
import com.zenkit.manager.domain.model.DuplicateHasher
import com.zenkit.manager.domain.model.EmptyDirSuggestion
import com.zenkit.manager.domain.model.FileRecord
import com.zenkit.manager.domain.model.IgnoreListCodec
import com.zenkit.manager.domain.model.IgnoreListStore
import com.zenkit.manager.domain.model.ManagerSettings
import com.zenkit.manager.domain.model.ManagerSettingsStore
import com.zenkit.manager.domain.model.RecycleBin
import com.zenkit.manager.domain.model.ScanCacheStore
import com.zenkit.manager.domain.model.ScanMode
import com.zenkit.manager.domain.model.StorageRules
import com.zenkit.manager.domain.model.StorageScanResult
import com.zenkit.manager.domain.model.ThemeMode
import com.zenkit.manager.domain.model.TrashActionResult
import com.zenkit.manager.domain.model.TrashEntry
import com.zenkit.manager.domain.model.TrashFailureReason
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
    private val ignoreListStore: IgnoreListStore,
    private val scanCacheStore: ScanCacheStore,
    private val recycleBin: RecycleBin,
    private val duplicateHasher: DuplicateHasher,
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
    private var duplicatesRequestSeq = 0L

    init {
        loadSettings()
        loadCleanupHistory()
        loadIgnoreList()
        loadCachedScan()
        refreshOverview()
        refreshApps()
        refreshTrash()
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

    /** 读入本机的清理忽略名单；读取失败按空名单处理，不阻塞启动。 */
    private fun loadIgnoreList() {
        scope.launch {
            val loaded = runCatching { ignoreListStore.load() }.getOrDefault(emptyList())
            val sanitized = IgnoreListCodec.sanitize(loaded)
            _state.update { current ->
                val updated = current.copy(ignoredPaths = sanitized)
                val result = current.scan.result ?: return@update updated
                updated.copy(selectedCleanupIds = pruneSelection(updated, result))
            }
        }
    }

    /** 启动时读入上次扫描结果缓存，避免进入存储页时先等待全盘扫描。 */
    private fun loadCachedScan() {
        scope.launch {
            val cached = runCatching { scanCacheStore.load() }.getOrNull() ?: return@launch
            _state.update { current ->
                if (current.scan.result == null && !current.scan.scanning && !current.scan.hasScanned) {
                    duplicatesRequestSeq += 1
                    current.copy(
                        scan = ScanState(
                            scanning = false,
                            result = cached,
                            error = null,
                            hasScanned = true,
                            fromCache = true,
                        ),
                        duplicates = DuplicateState(),
                        selectedCleanupIds = pruneSelection(current, cached),
                    )
                } else {
                    current
                }
            }
        }
    }

    /** 扫描结果变化后丢弃已不存在的勾选项，避免勾选数量与列表对不上。 */
    private fun pruneSelection(current: ManagerUiState, result: StorageScanResult): Set<String> {
        val selected = current.selectedCleanupIds
        if (selected.isEmpty()) return selected
        return selected.intersect(
            CleanupPlanner.visibleItems(result, current.ignoredPaths).map { it.id }.toSet(),
        )
    }

    /** 读取回收站清单；读取失败时静默保持空列表，不打扰用户。 */
    fun refreshTrash() {
        scope.launch {
            val entries = runCatching { recycleBin.entries() }.getOrDefault(emptyList())
            _state.update { it.copy(trashEntries = entries) }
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
        duplicatesRequestSeq += 1
        _state.update {
            it.copy(
                accessMode = mode,
                scan = it.scan.copy(scanning = true, error = null, errorResId = null),
                duplicates = DuplicateState(),
            )
        }
        val limits = _state.value.settings.scanMode.limits
        scope.launch {
            val result = runCatching { storageScanner.scan(limits) }
            result.onSuccess { scanResult ->
                _state.update { current ->
                    current.copy(
                        scan = ScanState(
                            scanning = false,
                            result = scanResult,
                            error = null,
                            hasScanned = true,
                            fromCache = false,
                        ),
                        selectedCleanupIds = pruneSelection(current, scanResult),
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

    /**
     * 按当前扫描结果查找重复文件：先按大小筛出可能重复的候选，再比对内容指纹。
     * 同一时间只允许一次查找；重新扫描会使旧结果失效，进行中的查找结果也会被丢弃。
     */
    fun findDuplicates() {
        val current = _state.value
        if (current.duplicates.scanning || current.cleaning || current.scan.scanning) return
        val result = current.scan.result ?: return
        val requestId = ++duplicatesRequestSeq
        val candidates = DuplicateFinder.candidates(result.files)
        if (candidates.isEmpty()) {
            _state.update { it.copy(duplicates = DuplicateState(hasSearched = true)) }
            return
        }
        _state.update { it.copy(duplicates = DuplicateState(scanning = true, hasSearched = true)) }
        scope.launch {
            val outcome = runCatching { duplicateHasher.hashes(candidates) }
            if (requestId != duplicatesRequestSeq) return@launch
            outcome.onSuccess { digests ->
                val groups = DuplicateFinder.groups(result.files, digests)
                _state.update {
                    it.copy(duplicates = DuplicateState(hasSearched = true, groups = groups))
                }
            }.onFailure { error ->
                _state.update {
                    it.copy(
                        duplicates = DuplicateState(
                            hasSearched = true,
                            error = errorMessage(error, "重复文件查找失败"),
                            errorResId = errorFallbackId(error, R.string.error_duplicate_scan_failed),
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
            val result = runCatching { storageCleaner.deleteFile(scanResult.rootFor(record.path), record.path) }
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
            val outcome = runCatching {
                cleanByOwnerRoot(result, targets, { it.path }) { root, group ->
                    storageCleaner.cleanCache(root, group)
                }
            }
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
            val outcome = runCatching {
                cleanByOwnerRoot(result, targets, { it.path }) { root, group ->
                    storageCleaner.cleanEmptyDirs(root, group)
                }
            }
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

    /** 勾选或取消勾选一条清理建议；扫描结果变化后会自动丢弃已不存在的项。 */
    fun toggleCleanupSelection(itemId: String) {
        _state.update { current ->
            val ids = current.selectedCleanupIds
            val next = if (itemId in ids) ids - itemId else ids + itemId
            current.copy(selectedCleanupIds = next)
        }
    }

    /** 全选当前扫描结果中的建议；传入 [kind] 时只全选该类别。 */
    fun selectAllCleanupItems(kind: CleanupItemKind? = null) {
        _state.update { current ->
            val items = current.cleanupItems
            val targets = if (kind == null) items else items.filter { it.kind == kind }
            current.copy(selectedCleanupIds = current.selectedCleanupIds + targets.map { it.id })
        }
    }

    fun clearCleanupSelection() {
        if (_state.value.selectedCleanupIds.isEmpty()) return
        _state.update { it.copy(selectedCleanupIds = emptySet()) }
    }

    /**
     * 把一条清理建议加入忽略名单：后续扫描不再推荐它（含其子路径），
     * 同时把它从当前勾选中移除并持久化到本机。
     */
    fun ignoreCleanupItem(path: String) {
        val current = _state.value
        val normalized = IgnoreListCodec.normalizePath(path)
        if (!IgnoreListCodec.isAcceptable(normalized)) return
        val updated = IgnoreListCodec.add(current.ignoredPaths, normalized)
        if (updated == current.ignoredPaths) return
        val result = current.scan.result
        val selected = if (result == null) {
            current.selectedCleanupIds
        } else {
            val visibleIds = CleanupPlanner.visibleItems(result, updated).map { it.id }.toSet()
            current.selectedCleanupIds.intersect(visibleIds)
        }
        _state.update { it.copy(ignoredPaths = updated, selectedCleanupIds = selected) }
        showMessage(
            text = "已忽略 $normalized，后续扫描不再推荐",
            resourceId = R.string.msg_ignore_added,
            args = listOf(normalized),
        )
        persistIgnoreList(updated)
    }

    /** 把路径移出忽略名单：后续扫描会重新推荐它；没有变化时不提示。 */
    fun removeIgnoredPath(path: String) {
        val current = _state.value
        val updated = IgnoreListCodec.remove(current.ignoredPaths, path)
        if (updated == current.ignoredPaths) return
        _state.update { it.copy(ignoredPaths = updated) }
        showMessage(
            text = "已移出忽略名单，后续会重新推荐",
            resourceId = R.string.msg_ignore_removed,
        )
        persistIgnoreList(updated)
    }

    private fun persistIgnoreList(paths: List<String>) {
        scope.launch {
            runCatching { ignoreListStore.save(paths) }.onFailure { error ->
                showSaveError(
                    error,
                    "忽略名单保存失败",
                    R.string.msg_ignore_save_failed_unknown,
                    R.string.msg_ignore_save_failed_reason,
                )
            }
        }
    }

    fun dismissCleanupOutcome() {
        if (_state.value.cleanupOutcome == null) return
        _state.update { it.copy(cleanupOutcome = null) }
    }

    /**
     * 按勾选执行清理：缓存目录直接清内容（不可恢复），文件与空文件夹移入回收站（可恢复）。
     * 执行后给出逐项结果与实际释放量，并刷新回收站与扫描结果。
     */
    fun runSelectedCleanup() {
        val current = _state.value
        if (current.cleaning || current.scan.scanning || current.trashBusy) return
        val scanResult = current.scan.result ?: return
        val items = CleanupPlanner.selected(
            CleanupPlanner.visibleItems(scanResult, current.ignoredPaths),
            current.selectedCleanupIds,
        )
        if (items.isEmpty()) {
            showMessage(
                text = "请先勾选要清理的项目",
                isError = true,
                resourceId = R.string.msg_selection_empty,
            )
            return
        }
        _state.update { it.copy(cleaningKind = CleanupKind.MIXED) }
        scope.launch {
            val byId = LinkedHashMap<String, CleanItemResult>(items.size)
            var freed = 0L
            val cacheItems = items.filter { it.kind == CleanupItemKind.CACHE_DIR }
            if (cacheItems.isNotEmpty()) {
                val groups = StorageRules.groupByOwnerRoot(
                    scanResult.rootPath,
                    scanResult.effectiveRoots,
                    cacheItems,
                    { it.path },
                )
                for ((root, group) in groups) {
                    val cleaned = runCatching {
                        storageCleaner.cleanCache(root, group.map(CleanupPlanner::toCacheSuggestion))
                    }
                    cleaned.onSuccess { outcome ->
                        freed += outcome.freedBytes.coerceAtLeast(0L)
                        cacheResults(group, outcome).forEach { byId[it.itemId] = it }
                    }.onFailure { error ->
                        val detail = errorDetail(error) ?: "未知错误"
                        group.forEach { byId[it.id] = failedResult(it, detail) }
                    }
                }
            }
            for (item in items.filter { it.kind != CleanupItemKind.CACHE_DIR }) {
                val moved = runCatching { recycleBin.moveToTrash(scanResult.rootFor(item.path), item) }
                moved.onSuccess { outcome ->
                    byId[item.id] = if (outcome.entry != null) {
                        CleanItemResult(
                            itemId = item.id,
                            name = item.name,
                            kind = item.kind,
                            status = CleanItemStatus.MOVED_TO_TRASH,
                        )
                    } else {
                        CleanItemResult(
                            itemId = item.id,
                            name = item.name,
                            kind = item.kind,
                            status = CleanItemStatus.FAILED,
                            detail = outcome.failureReason?.label,
                            failureReason = outcome.failureReason,
                        )
                    }
                }.onFailure { error ->
                    byId[item.id] = failedResult(item, errorDetail(error) ?: "未知错误")
                }
            }
            val outcome = CleanupOutcome(
                itemResults = items.mapNotNull { byId[it.id] },
                freedBytes = freed,
                finishedAtMillis = clock(),
            )
            _state.update {
                it.copy(
                    cleaningKind = null,
                    cleanupOutcome = outcome,
                    selectedCleanupIds = emptySet(),
                )
            }
            recordCleanup(CleanupKind.MIXED, outcome.handledCount, outcome.freedBytes)
            showSelectedCleanupMessage(outcome)
            refreshTrash()
            if (outcome.handledCount > 0) startScan()
        }
    }

    /** 文件详情页的默认动作：移入回收站而不是直接删除，误删后可以恢复。 */
    fun moveFileToTrash(record: FileRecord) {
        val current = _state.value
        if (current.cleaning || current.scan.scanning || current.trashBusy) return
        val scanResult = current.scan.result ?: return
        _state.update { it.copy(cleaningKind = CleanupKind.TRASH_MOVE) }
        scope.launch {
            val item = CleanupPlanner.fileItem(record)
            val moved = runCatching { recycleBin.moveToTrash(scanResult.rootFor(item.path), item) }
            _state.update { it.copy(cleaningKind = null) }
            moved.onSuccess { outcome ->
                if (outcome.entry != null) {
                    val route = _state.value.route
                    if (route is ManagerRoute.FileDetail && route.record.path == record.path) {
                        _state.update { it.copy(route = null) }
                    }
                    recordCleanup(CleanupKind.TRASH_MOVE, 1, 0L)
                    showMessage(
                        text = "已将 ${record.name} 移入回收站，可随时恢复",
                        resourceId = R.string.msg_trash_moved,
                        args = listOf(record.name),
                    )
                    refreshTrash()
                    startScan()
                } else {
                    val reason = outcome.failureReason
                    showTrashFailure(
                        text = "移入回收站失败：${reason?.label ?: "未知错误"}",
                        resourceId = R.string.msg_trash_move_failed,
                        reason = reason,
                    )
                }
            }.onFailure { error ->
                showCleanupError(error)
            }
        }
    }

    /** 把回收站中的一条内容恢复到原位置；成功后重扫刷新占用。 */
    fun restoreTrashEntry(entry: TrashEntry) {
        if (_state.value.trashBusy || _state.value.cleaning) return
        _state.update { it.copy(trashBusy = true) }
        scope.launch {
            val restored = runCatching { recycleBin.restore(entry) }
            _state.update { it.copy(trashBusy = false) }
            restored.onSuccess { outcome ->
                refreshTrash()
                if (outcome.succeeded > 0) {
                    showMessage(
                        text = "已恢复 ${entry.name}",
                        resourceId = R.string.msg_trash_restore_done,
                        args = listOf(entry.name),
                    )
                    startScan()
                } else {
                    val reason = outcome.failures.firstOrNull()?.reason
                    showTrashFailure(
                        text = "恢复失败：${reason?.label ?: "未知错误"}",
                        resourceId = R.string.msg_trash_restore_failed,
                        reason = reason,
                    )
                }
            }.onFailure { error ->
                showCleanupError(error)
            }
        }
    }

    /** 永久删除回收站中的一条内容：不可恢复，执行后记录实际释放量。 */
    fun purgeTrashEntry(entry: TrashEntry) {
        if (_state.value.trashBusy || _state.value.cleaning) return
        _state.update { it.copy(trashBusy = true) }
        scope.launch {
            val purged = runCatching { recycleBin.purge(listOf(entry)) }
            _state.update { it.copy(trashBusy = false) }
            purged.onSuccess { outcome -> handlePurge(outcome, singleName = entry.name) }
                .onFailure { error -> showCleanupError(error) }
        }
    }

    /** 清空回收站：逐条永久删除，删不掉的条目保留在清单里等待重试。 */
    fun emptyTrash() {
        val current = _state.value
        if (current.trashEntries.isEmpty() || current.trashBusy || current.cleaning) return
        _state.update { it.copy(trashBusy = true) }
        scope.launch {
            val purged = runCatching { recycleBin.purge(current.trashEntries) }
            _state.update { it.copy(trashBusy = false) }
            purged.onSuccess { outcome -> handlePurge(outcome, singleName = null) }
                .onFailure { error -> showCleanupError(error) }
        }
    }

    /** 永久删除后的统一收尾：刷新清单、记录实际释放量并给出提示。 */
    private suspend fun handlePurge(outcome: TrashActionResult, singleName: String?) {
        refreshTrash()
        if (outcome.succeeded > 0) {
            recordCleanup(CleanupKind.TRASH_PURGE, outcome.succeeded, outcome.freedBytes)
        }
        val freedText = Formatters.formatBytes(outcome.freedBytes)
        when {
            outcome.succeeded > 0 && outcome.failures.isEmpty() && singleName != null -> showMessage(
                text = "已永久删除 $singleName，释放 $freedText",
                resourceId = R.string.msg_trash_purged,
                args = listOf(singleName, freedText),
            )
            outcome.succeeded > 0 && outcome.failures.isEmpty() -> showMessage(
                text = "已清空回收站，释放 $freedText",
                resourceId = R.string.msg_trash_empty_done,
                args = listOf(freedText),
            )
            outcome.succeeded > 0 -> showMessage(
                text = "已永久删除 ${outcome.succeeded} 项，释放 $freedText，${outcome.failures.size} 项未处理",
                resourceId = R.string.msg_trash_purge_partial,
                args = listOf(outcome.succeeded, freedText, outcome.failures.size),
            )
            else -> {
                val reason = outcome.failures.firstOrNull()?.reason
                showTrashFailure(
                    text = if (singleName != null) {
                        "永久删除失败：${reason?.label ?: "未知错误"}"
                    } else {
                        "清空回收站失败：${reason?.label ?: "未知错误"}"
                    },
                    resourceId = if (singleName != null) R.string.msg_trash_purge_failed else R.string.msg_trash_empty_failed,
                    reason = reason,
                )
            }
        }
    }

    /**
     * 按所属存储卷分批执行清理并合并结果，保持卷的出现顺序。
     * 单卷抛出异常时记入 failures（不中断其他卷），异常信息为空时保留空串交由上层回退为「未知错误」。
     */
    private suspend fun <T> cleanByOwnerRoot(
        scanResult: StorageScanResult,
        targets: List<T>,
        pathOf: (T) -> String,
        clean: suspend (rootPath: String, group: List<T>) -> CleanResult,
    ): CleanResult {
        val groups = StorageRules.groupByOwnerRoot(scanResult.rootPath, scanResult.effectiveRoots, targets, pathOf)
        var removed = 0
        var freed = 0L
        val failures = ArrayList<String>()
        val itemResults = ArrayList<CleanItemResult>()
        for ((root, group) in groups) {
            val outcome = runCatching { clean(root, group) }
            outcome.onSuccess { cleaned ->
                removed += cleaned.removedItems
                freed += cleaned.freedBytes.coerceAtLeast(0L)
                failures += cleaned.failures
                itemResults += cleaned.itemResults
            }.onFailure { error ->
                failures += errorDetail(error) ?: ""
            }
        }
        return CleanResult(
            removedItems = removed,
            freedBytes = freed,
            failures = failures,
            itemResults = itemResults,
        )
    }

    /** 缓存批次结果按条目 id 对齐；清理器没给逐项结果时按批次汇总推断，避免界面出现空结果。 */
    private fun cacheResults(items: List<CleanupItem>, cleaned: CleanResult): List<CleanItemResult> {
        val byId = cleaned.itemResults.associateBy { it.itemId }
        val fallbackStatus = when {
            cleaned.failures.isNotEmpty() && cleaned.removedItems == 0 -> CleanItemStatus.FAILED
            cleaned.removedItems > 0 || cleaned.freedBytes > 0L -> CleanItemStatus.REMOVED
            else -> CleanItemStatus.SKIPPED
        }
        val fallbackDetail = if (fallbackStatus == CleanItemStatus.FAILED) cleaned.failures.firstOrNull() else null
        return items.map { item ->
            byId[item.id] ?: CleanItemResult(
                itemId = item.id,
                name = item.name,
                kind = item.kind,
                status = fallbackStatus,
                detail = fallbackDetail,
            )
        }
    }

    private fun failedResult(item: CleanupItem, detail: String): CleanItemResult = CleanItemResult(
        itemId = item.id,
        name = item.name,
        kind = item.kind,
        status = CleanItemStatus.FAILED,
        detail = detail,
    )

    private fun showSelectedCleanupMessage(outcome: CleanupOutcome) {
        val detail = outcome.itemResults.firstOrNull { it.status == CleanItemStatus.FAILED }?.detail
        val freedText = Formatters.formatBytes(outcome.freedBytes)
        val notHandled = outcome.failedCount + outcome.skippedCount
        when {
            outcome.handledCount == 0 && outcome.hasFailures -> {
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
            outcome.handledCount == 0 -> showMessage(
                text = "所选项目没有可清理的内容",
                resourceId = R.string.msg_cleanup_selected_nothing,
            )
            notHandled > 0 -> showMessage(
                text = "已处理 ${outcome.handledCount} 项，释放 $freedText，$notHandled 项未成功",
                resourceId = R.string.msg_cleanup_selected_partial,
                args = listOf(outcome.handledCount, freedText, notHandled),
            )
            outcome.freedBytes > 0L -> showMessage(
                text = "已清理 ${outcome.handledCount} 项，实际释放 $freedText",
                resourceId = R.string.msg_cleanup_selected_done,
                args = listOf(outcome.handledCount, freedText),
            )
            else -> showMessage(
                text = "已将 ${outcome.trashedCount} 项移入回收站，可随时恢复",
                resourceId = R.string.msg_cleanup_selected_trashed,
                args = listOf(outcome.trashedCount),
            )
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
        if (idle) duplicatesRequestSeq += 1
        _state.update {
            if (idle) {
                it.copy(
                    settings = updated,
                    scan = ScanState(),
                    duplicates = DuplicateState(),
                    selectedCleanupIds = emptySet(),
                    cleanupOutcome = null,
                )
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
        reasonResId: Int? = null,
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
                    reasonResId = reasonResId,
                ),
            )
        }
    }

    /** 回收站操作失败：正文保留中文兜底，界面按 [reasonResId] 追加本地化原因。 */
    private fun showTrashFailure(text: String, resourceId: Int, reason: TrashFailureReason?) {
        showMessage(
            text = text,
            isError = true,
            resourceId = resourceId,
            reasonResId = reason?.let(::trashFailureResId),
        )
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
                    ignoreListStore = container.ignoreListStore,
                    scanCacheStore = container.scanCacheStore,
                    recycleBin = container.recycleBin,
                    duplicateHasher = container.duplicateHasher,
                )
            }
        }
    }
}
