package com.zenkit.manager.ui

import com.zenkit.manager.R
import com.zenkit.manager.data.AppRepository
import com.zenkit.manager.data.DeviceStatusProvider
import com.zenkit.manager.data.StorageAccessController
import com.zenkit.manager.data.StorageCleaner
import com.zenkit.manager.data.StorageScanner
import com.zenkit.manager.domain.Formatters
import com.zenkit.manager.domain.StorageAccessMode
import com.zenkit.manager.domain.model.AppFilter
import com.zenkit.manager.domain.model.AppLoadResult
import com.zenkit.manager.domain.model.AppSize
import com.zenkit.manager.domain.model.AppSort
import com.zenkit.manager.domain.model.BatteryState
import com.zenkit.manager.domain.model.BatteryStatus
import com.zenkit.manager.domain.model.CacheSuggestion
import com.zenkit.manager.domain.model.CategorySummary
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
import com.zenkit.manager.domain.model.DeviceOverview
import com.zenkit.manager.domain.model.DeviceStorageStatus
import com.zenkit.manager.domain.model.DuplicateHasher
import com.zenkit.manager.domain.model.EmptyDirSuggestion
import com.zenkit.manager.domain.model.FileRecord
import com.zenkit.manager.domain.model.IgnoreListStore
import com.zenkit.manager.domain.model.InstalledAppInfo
import com.zenkit.manager.domain.model.ManagerSettings
import com.zenkit.manager.domain.model.ManagerSettingsStore
import com.zenkit.manager.domain.model.MemoryStatus
import com.zenkit.manager.domain.model.RecycleBin
import com.zenkit.manager.domain.model.ScanCacheStore
import com.zenkit.manager.domain.model.ScanLimits
import com.zenkit.manager.domain.model.ScanMode
import com.zenkit.manager.domain.model.StorageCategory
import com.zenkit.manager.domain.model.StorageScanResult
import com.zenkit.manager.domain.model.StorageVolumeSummary
import com.zenkit.manager.domain.model.ThemeMode
import com.zenkit.manager.domain.model.TrashActionResult
import com.zenkit.manager.domain.model.TrashEntry
import com.zenkit.manager.domain.model.TrashEntryKind
import com.zenkit.manager.domain.model.TrashFailure
import com.zenkit.manager.domain.model.TrashFailureReason
import com.zenkit.manager.domain.model.TrashMoveResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ManagerViewModelTest {

    private class FakeSettingsStore(var stored: ManagerSettings = ManagerSettings()) : ManagerSettingsStore {
        var failLoad = false
        var failSave = false
        var saveFailure: Throwable? = null
        var saveCount = 0
        override suspend fun load(): ManagerSettings {
            if (failLoad) error("读取失败")
            return stored
        }
        override suspend fun save(settings: ManagerSettings) {
            saveCount += 1
            saveFailure?.let { throw it }
            if (failSave) error("写入失败")
            stored = settings
        }
    }

    private class FakeCleanupHistoryStore(
        var stored: List<CleanupRecord> = emptyList(),
    ) : CleanupHistoryStore {
        var failLoad = false
        var saveCount = 0
        var failSave = false
        var saveFailure: Throwable? = null
        override suspend fun load(): List<CleanupRecord> {
            if (failLoad) error("读取失败")
            return stored
        }
        override suspend fun save(records: List<CleanupRecord>) {
            saveCount += 1
            saveFailure?.let { throw it }
            if (failSave) error("写入失败")
            stored = records
        }
    }

    private class FakeDuplicateHasher(var digests: Map<String, String> = emptyMap()) : DuplicateHasher {
        var failure: Throwable? = null
        var calls = 0
        val requested = mutableListOf<List<String>>()
        override suspend fun hashes(files: List<FileRecord>): Map<String, String> {
            calls += 1
            requested += files.map { it.path }
            failure?.let { throw it }
            return digests
        }
    }

    private class FakeIgnoreListStore(
        var stored: List<String> = emptyList(),
    ) : IgnoreListStore {
        var failLoad = false
        var saveCount = 0
        var saveFailure: Throwable? = null
        override suspend fun load(): List<String> {
            if (failLoad) error("读取失败")
            return stored
        }
        override suspend fun save(paths: List<String>) {
            saveCount += 1
            saveFailure?.let { throw it }
            stored = paths
        }
    }

    private class FakeScanCacheStore(
        var stored: StorageScanResult? = null,
        var loadGate: kotlinx.coroutines.CompletableDeferred<Unit>? = null,
    ) : ScanCacheStore {
        var loadCount = 0
        var saveCount = 0
        var failLoad = false
        override suspend fun load(): StorageScanResult? {
            loadCount += 1
            if (failLoad) error("读取失败")
            loadGate?.await()
            return stored
        }
        override suspend fun save(result: StorageScanResult) {
            saveCount += 1
            stored = result
        }
    }

    private class FakeAccess(
        var mode: StorageAccessMode = StorageAccessMode.NONE,
        var required: StorageAccessMode = StorageAccessMode.ALL_FILES,
        var usage: Boolean = false,
    ) : StorageAccessController {
        val opened = mutableListOf<String>()
        override fun currentMode(): StorageAccessMode = mode
        override fun requiredMode(): StorageAccessMode = required
        override fun usesLegacyRuntimePermission(): Boolean = required == StorageAccessMode.LEGACY
        override fun hasUsageAccess(): Boolean = usage
        override fun openAllFilesSettings() {
            opened += "all_files"
        }
        override fun openUsageAccessSettings() {
            opened += "usage"
        }
        override fun openAppDetails(packageName: String) {
            opened += "details:$packageName"
        }
        override fun openNotificationSettings(packageName: String) {
            opened += "notifications:$packageName"
        }
        override fun openUninstall(packageName: String) {
            opened += "uninstall:$packageName"
        }
    }

    private class FakeScanner(var result: StorageScanResult) : StorageScanner {
        var calls = 0
        val requestedLimits = mutableListOf<ScanLimits>()
        var failure: Throwable? = null
        var gate: kotlinx.coroutines.CompletableDeferred<Unit>? = null
        override suspend fun scan(limits: ScanLimits): StorageScanResult {
            calls += 1
            requestedLimits += limits
            gate?.await()
            failure?.let { throw it }
            return result
        }
    }

    private class FakeCleaner : StorageCleaner {
        var deleteResult = CleanResult(removedItems = 1, freedBytes = 1024L)
        var cacheResult = CleanResult(removedItems = 2, freedBytes = 2048L)
        var emptyResult = CleanResult(removedItems = 1, freedBytes = 0L)
        var cacheItemResults: List<CleanItemResult> = emptyList()
        var failure: Throwable? = null
        var failRootFor: String? = null
        var rootFailure: Throwable? = null
        val deleted = mutableListOf<String>()
        val deletedRoots = mutableListOf<String>()
        var cacheCalls = 0
        var emptyCalls = 0
        val cacheRoots = mutableListOf<String>()
        val cacheBatches = mutableListOf<List<String>>()
        val emptyRoots = mutableListOf<String>()
        val emptyBatches = mutableListOf<List<String>>()
        var cacheGate: kotlinx.coroutines.CompletableDeferred<Unit>? = null
        var emptyGate: kotlinx.coroutines.CompletableDeferred<Unit>? = null

        private fun failIfNeeded(rootPath: String) {
            failure?.let { throw it }
            if (rootPath == failRootFor) rootFailure?.let { throw it }
        }

        override suspend fun deleteFile(rootPath: String, path: String): CleanResult {
            deletedRoots += rootPath
            failIfNeeded(rootPath)
            deleted += path
            return deleteResult
        }

        override suspend fun cleanCache(rootPath: String, suggestions: List<CacheSuggestion>): CleanResult {
            cacheCalls += 1
            cacheRoots += rootPath
            cacheBatches += suggestions.map { it.path }
            failIfNeeded(rootPath)
            cacheGate?.await()
            return cacheResult.copy(itemResults = cacheItemResults)
        }

        override suspend fun cleanEmptyDirs(rootPath: String, dirs: List<EmptyDirSuggestion>): CleanResult {
            emptyCalls += 1
            emptyRoots += rootPath
            emptyBatches += dirs.map { it.path }
            failIfNeeded(rootPath)
            emptyGate?.await()
            return emptyResult
        }
    }

    private class FakeApps(var result: AppLoadResult) : AppRepository {
        var failure: Throwable? = null
        var calls = 0
        val gates = ArrayDeque<kotlinx.coroutines.CompletableDeferred<Unit>?>()
        val results = ArrayDeque<AppLoadResult>()
        override suspend fun loadApps(): AppLoadResult {
            calls += 1
            val gate = if (gates.isNotEmpty()) gates.removeFirst() else null
            val result = if (results.isNotEmpty()) results.removeFirst() else this.result
            gate?.await()
            failure?.let { throw it }
            return result
        }
    }

    private class FakeRecycleBin(initial: List<TrashEntry> = emptyList()) : RecycleBin {
        val entriesList = initial.toMutableList()
        val moved = mutableListOf<CleanupItem>()
        val movedRoots = mutableListOf<String>()
        var entriesCalls = 0
        var moveFailure: TrashFailureReason? = null
        var moveThrow: Throwable? = null
        var entriesFailure: Throwable? = null
        var restoreResult: TrashActionResult? = null
        var purgeResult: TrashActionResult? = null
        private var idSeq = 0

        override suspend fun entries(): List<TrashEntry> {
            entriesCalls += 1
            entriesFailure?.let { throw it }
            return entriesList.toList()
        }

        override suspend fun moveToTrash(rootPath: String, item: CleanupItem): TrashMoveResult {
            moved += item
            movedRoots += rootPath
            moveThrow?.let { throw it }
            moveFailure?.let { return TrashMoveResult(failureReason = it) }
            val entry = TrashEntry(
                id = "t${++idSeq}",
                kind = if (item.kind == CleanupItemKind.FILE) TrashEntryKind.FILE else TrashEntryKind.DIRECTORY,
                originalPath = item.path,
                rootPath = rootPath,
                name = item.name,
                sizeBytes = item.sizeBytes,
                fileCount = item.fileCount,
                deletedAtMillis = 1_700_000_000_000L,
            )
            entriesList.add(0, entry)
            return TrashMoveResult(entry = entry)
        }

        override suspend fun restore(entry: TrashEntry): TrashActionResult {
            restoreResult?.let { return it }
            entriesList.removeAll { it.id == entry.id }
            return TrashActionResult(succeeded = 1)
        }

        override suspend fun purge(entries: List<TrashEntry>): TrashActionResult {
            purgeResult?.let { return it }
            val ids = entries.map { it.id }.toSet()
            val freed = entries.sumOf { it.sizeBytes }
            entriesList.removeAll { it.id in ids }
            return TrashActionResult(succeeded = entries.size, freedBytes = freed)
        }
    }

    private class FakeDevice(var overview: DeviceOverview) : DeviceStatusProvider {
        var failure: Throwable? = null
        var lastInstalled = -1
        var lastUser = -1
        val gates = ArrayDeque<kotlinx.coroutines.CompletableDeferred<Unit>?>()
        val results = ArrayDeque<DeviceOverview>()
        override suspend fun loadOverview(
            installedAppCount: Int,
            userAppCount: Int,
            exactAppSizes: Boolean,
        ): DeviceOverview {
            lastInstalled = installedAppCount
            lastUser = userAppCount
            val gate = if (gates.isNotEmpty()) gates.removeFirst() else null
            val result = if (results.isNotEmpty()) results.removeFirst() else overview
            gate?.await()
            failure?.let { throw it }
            return result
        }
    }

    private fun app(
        pkg: String,
        label: String,
        size: Long,
        system: Boolean = false,
        installed: Long = 1000L,
        exact: Boolean = true,
    ): InstalledAppInfo = InstalledAppInfo(
        packageName = pkg,
        label = label,
        versionName = "1.0",
        targetSdk = 35,
        minSdk = 26,
        firstInstallTime = installed,
        lastUpdateTime = installed,
        isSystem = system,
        size = AppSize(
            totalBytes = size,
            apkBytes = if (exact) size / 2 else size,
            dataBytes = if (exact) size / 4 else 0L,
            cacheBytes = if (exact) size / 8 else 0L,
            exact = exact,
        ),
    )

    private val overview = DeviceOverview(
        storage = DeviceStorageStatus(totalBytes = 1000L, availableBytes = 400L),
        memory = MemoryStatus(totalBytes = 500L, availableBytes = 200L),
        battery = BatteryStatus(percent = 80, state = BatteryState.CHARGING),
        installedAppCount = 0,
        userAppCount = 0,
        exactAppSizes = false,
    )

    private val sampleFile = FileRecord(
        path = "/storage/emulated/0/Download/big.zip",
        name = "big.zip",
        sizeBytes = 60L * 1024 * 1024,
        lastModified = 1_700_000_000_000L,
        category = StorageCategory.PACKAGES,
    )

    private val sampleScan = StorageScanResult(
        rootPath = "/storage/emulated/0",
        totalBytes = 100L * 1024 * 1024,
        totalFiles = 3,
        categories = listOf(CategorySummary(StorageCategory.PACKAGES, 60L * 1024 * 1024, 1)),
        largeFiles = listOf(sampleFile),
        emptyDirs = listOf(EmptyDirSuggestion("/storage/emulated/0/empty", "empty")),
        cacheDirs = listOf(CacheSuggestion("/storage/emulated/0/Download/cache", "cache", 4096L, 2)),
        truncated = false,
        scannedAtMillis = 1_700_000_000_000L,
        files = listOf(sampleFile),
    )

    private val cardRoot = "/storage/9C33-6BBD"

    private fun cardFileRecord(
        relative: String,
        name: String,
        sizeBytes: Long = 10L * 1024 * 1024,
        category: StorageCategory = StorageCategory.IMAGES,
    ) = FileRecord(
        path = "$cardRoot/$relative",
        name = name,
        sizeBytes = sizeBytes,
        lastModified = 1_700_000_000_000L,
        category = category,
    )

    private fun multiVolumeScan() = sampleScan.copy(
        rootPaths = listOf(sampleScan.rootPath, cardRoot),
        volumes = listOf(
            StorageVolumeSummary(sampleScan.rootPath, 80L * 1024 * 1024, 2, removable = false),
            StorageVolumeSummary(cardRoot, 20L * 1024 * 1024, 1, removable = true),
        ),
    )

    private class Fixture(
        val viewModel: ManagerViewModel,
        val settings: FakeSettingsStore,
        val access: FakeAccess,
        val scanner: FakeScanner,
        val cleaner: FakeCleaner,
        val apps: FakeApps,
        val device: FakeDevice,
        val history: FakeCleanupHistoryStore,
        val ignore: FakeIgnoreListStore,
        val cache: FakeScanCacheStore,
        val bin: FakeRecycleBin,
        val hasher: FakeDuplicateHasher,
    )

    private fun fixture(
        initialSettings: ManagerSettings = ManagerSettings(),
        initialMode: StorageAccessMode = StorageAccessMode.ALL_FILES,
        usage: Boolean = false,
        appList: List<InstalledAppInfo> = listOf(
            app("com.example.user", "用户应用", 300L),
            app("com.android.settings", "系统设置", 500L, system = true, installed = 500L),
        ),
        exact: Boolean = true,
        initialHistory: List<CleanupRecord> = emptyList(),
        initialIgnored: List<String> = emptyList(),
        initialCached: StorageScanResult? = null,
        initialTrash: List<TrashEntry> = emptyList(),
        failCacheLoad: Boolean = false,
        cacheLoadGate: kotlinx.coroutines.CompletableDeferred<Unit>? = null,
        now: Long = 1_700_000_500_000L,
    ): Fixture {
        val settings = FakeSettingsStore(initialSettings)
        val access = FakeAccess(mode = initialMode, usage = usage)
        val scanner = FakeScanner(sampleScan)
        val cleaner = FakeCleaner()
        val apps = FakeApps(AppLoadResult(appList, exact))
        val device = FakeDevice(overview)
        val history = FakeCleanupHistoryStore(initialHistory)
        val ignore = FakeIgnoreListStore(initialIgnored)
        val cache = FakeScanCacheStore(initialCached, cacheLoadGate).apply { failLoad = failCacheLoad }
        val bin = FakeRecycleBin(initialTrash)
        val hasher = FakeDuplicateHasher()
        val vm = ManagerViewModel(
            settingsStore = settings,
            storageAccess = access,
            storageScanner = scanner,
            storageCleaner = cleaner,
            appRepository = apps,
            deviceStatusProvider = device,
            cleanupHistoryStore = history,
            ignoreListStore = ignore,
            scanCacheStore = cache,
            recycleBin = bin,
            duplicateHasher = hasher,
            clock = { now },
            scope = CoroutineScope(Dispatchers.Unconfined),
            ownsScope = false,
        )
        return Fixture(vm, settings, access, scanner, cleaner, apps, device, history, ignore, cache, bin, hasher)
    }

    @Test
    fun initLoadsSettingsOverviewAndApps() {
        val f = fixture(initialSettings = ManagerSettings(ThemeMode.DARK), usage = true)
        val state = f.viewModel.state.value
        assertEquals(ThemeMode.DARK, state.settings.themeMode)
        assertEquals(StorageAccessMode.ALL_FILES, state.accessMode)
        assertTrue(state.hasUsageAccess)
        assertFalse(state.overview.loading)
        assertNotNull(state.overview.overview)
        assertEquals(1000L, state.overview.overview!!.storage.totalBytes)
        assertFalse(state.apps.loading)
        assertEquals(2, state.apps.apps.size)
        assertTrue(state.apps.exactSizes)
        assertEquals(1, state.apps.userCount)
        assertEquals(1, state.apps.systemCount)
        assertEquals(800L, state.apps.totalBytes)
        // 概览中的应用数量应随应用列表同步
        assertEquals(2, state.overview.overview!!.installedAppCount)
        assertEquals(1, state.overview.overview!!.userAppCount)
        assertTrue(state.overview.overview!!.exactAppSizes)
    }

    @Test
    fun overviewRefreshUsesLatestAppCountsFromAppsState() {
        val f = fixture()
        // FakeDevice 返回的概览固定为 0/0/false，模拟设备状态在应用列表加载前完成读取。
        f.viewModel.refreshOverview()
        val merged = f.viewModel.state.value.overview.overview
        assertNotNull(merged)
        assertEquals(2, merged.installedAppCount)
        assertEquals(1, merged.userAppCount)
        assertTrue(merged.exactAppSizes)
    }

    @Test
    fun refreshHomeRefreshesDeviceAndAppListTogether() {
        val f = fixture()
        assertEquals(2, f.viewModel.state.value.apps.apps.size)
        assertEquals(1, f.apps.calls)
        f.apps.result = AppLoadResult(
            apps = listOf(app("com.android.settings", "系统设置", 500L, system = true, installed = 500L)),
            exactSizes = true,
        )
        f.viewModel.refreshHome()
        val state = f.viewModel.state.value
        assertEquals(2, f.apps.calls)
        assertEquals(1, state.apps.apps.size)
        assertFalse(state.apps.loading)
        assertFalse(state.overview.loading)
        assertEquals(1, state.overview.overview!!.installedAppCount)
        assertEquals(0, state.overview.overview!!.userAppCount)
    }

    @Test
    fun refreshHomeSurfacesAppsErrorWhileStillRefreshingOverview() {
        val f = fixture()
        f.apps.failure = IllegalStateException("读取失败")
        f.viewModel.refreshHome()
        val state = f.viewModel.state.value
        assertEquals("读取失败", state.apps.error)
        assertFalse(state.apps.loading)
        assertFalse(state.overview.loading)
        assertNotNull(state.overview.overview)
    }

    @Test
    fun storageTabWithoutPermissionDoesNotScanAndShowsPermissionMode() {
        val f = fixture(initialMode = StorageAccessMode.NONE)
        f.viewModel.selectTab(ManagerTab.STORAGE)
        val state = f.viewModel.state.value
        assertEquals(ManagerTab.STORAGE, state.tab)
        assertEquals(StorageAccessMode.NONE, state.accessMode)
        assertEquals(0, f.scanner.calls)
        assertNull(state.scan.result)
        assertFalse(state.scan.scanning)
    }

    @Test
    fun grantingPermissionOnStorageTabAutoStartsScan() {
        val f = fixture(initialMode = StorageAccessMode.NONE)
        f.viewModel.selectTab(ManagerTab.STORAGE)
        assertEquals(0, f.scanner.calls)
        f.access.mode = StorageAccessMode.ALL_FILES
        f.viewModel.onResume()
        val state = f.viewModel.state.value
        assertEquals(StorageAccessMode.ALL_FILES, state.accessMode)
        assertEquals(1, f.scanner.calls)
        assertNotNull(state.scan.result)
        assertTrue(state.scan.hasScanned)
        assertFalse(state.scan.scanning)
        assertNull(state.scan.error)
    }

    @Test
    fun selectStorageTabWithPermissionScansImmediately() {
        val f = fixture(initialMode = StorageAccessMode.ALL_FILES)
        f.viewModel.openRoute(ManagerRoute.CategoryDetail(StorageCategory.PACKAGES))
        f.viewModel.selectTab(ManagerTab.STORAGE)
        val state = f.viewModel.state.value
        assertEquals(ManagerTab.STORAGE, state.tab)
        assertNull(state.route)
        assertEquals(1, f.scanner.calls)
        assertNotNull(state.scan.result)
    }

    @Test
    fun scanFailureKeepsErrorAndMarksScanned() {
        val f = fixture(initialMode = StorageAccessMode.ALL_FILES)
        f.scanner.failure = IllegalStateException("目录无法读取")
        f.viewModel.startScan()
        val state = f.viewModel.state.value
        assertEquals(1, f.scanner.calls)
        assertFalse(state.scan.scanning)
        assertEquals("目录无法读取", state.scan.error)
        assertTrue(state.scan.hasScanned)
        assertNull(state.scan.result)
    }

    @Test
    fun deleteFileSuccessClosesDetailRescansAndReportsMessage() {
        val f = fixture(initialMode = StorageAccessMode.ALL_FILES)
        f.viewModel.startScan()
        f.viewModel.openRoute(ManagerRoute.FileDetail(sampleFile))
        val before = f.scanner.calls
        f.viewModel.deleteFile(sampleFile)
        val state = f.viewModel.state.value
        assertEquals(listOf(sampleFile.path), f.cleaner.deleted)
        assertNull(state.route)
        assertFalse(state.cleaning)
        assertNotNull(state.message)
        assertTrue(state.message!!.text.startsWith("已删除 big.zip"))
        assertFalse(state.message!!.isError)
        assertEquals(before + 1, f.scanner.calls)
    }

    @Test
    fun deleteFileFailureKeepsRouteAndShowsError() {
        val f = fixture(initialMode = StorageAccessMode.ALL_FILES)
        f.viewModel.startScan()
        f.viewModel.openRoute(ManagerRoute.FileDetail(sampleFile))
        f.cleaner.deleteResult = CleanResult(0, 0L, listOf("没有写入权限"))
        val before = f.scanner.calls
        f.viewModel.deleteFile(sampleFile)
        val state = f.viewModel.state.value
        assertEquals(ManagerRoute.FileDetail(sampleFile), state.route)
        assertEquals("删除失败：没有写入权限", state.message?.text)
        assertTrue(state.message!!.isError)
        assertEquals(before, f.scanner.calls)
    }

    @Test
    fun deleteFileDoesNothingWithoutScanResult() {
        val f = fixture(initialMode = StorageAccessMode.ALL_FILES)
        f.viewModel.deleteFile(sampleFile)
        assertTrue(f.cleaner.deleted.isEmpty())
        assertNull(f.viewModel.state.value.message)
    }

    @Test
    fun cleanCacheSuccessRescansAndReportsFreedBytes() {
        val f = fixture(initialMode = StorageAccessMode.ALL_FILES)
        f.viewModel.startScan()
        val before = f.scanner.calls
        f.viewModel.cleanCache()
        val state = f.viewModel.state.value
        assertEquals(1, f.cleaner.cacheCalls)
        assertFalse(state.cleaning)
        assertNotNull(state.message)
        assertTrue(state.message!!.text.startsWith("已清理 2 项缓存"))
        assertFalse(state.message!!.isError)
        assertEquals(before + 1, f.scanner.calls)
    }

    @Test
    fun cleanCacheOnlyFailuresShowsErrorAndDoesNotRescan() {
        val f = fixture(initialMode = StorageAccessMode.ALL_FILES)
        f.viewModel.startScan()
        f.cleaner.cacheResult = CleanResult(0, 0L, listOf("缓存目录不可写"))
        val before = f.scanner.calls
        f.viewModel.cleanCache()
        val state = f.viewModel.state.value
        assertEquals("清理失败：缓存目录不可写", state.message?.text)
        assertTrue(state.message!!.isError)
        assertEquals(before, f.scanner.calls)
    }

    @Test
    fun cleanEmptyDirsSuccessRescans() {
        val f = fixture(initialMode = StorageAccessMode.ALL_FILES)
        f.viewModel.startScan()
        val before = f.scanner.calls
        f.viewModel.cleanEmptyDirs()
        val state = f.viewModel.state.value
        assertEquals(1, f.cleaner.emptyCalls)
        assertEquals("已移除 1 个空文件夹", state.message?.text)
        assertEquals(before + 1, f.scanner.calls)
    }

    @Test
    fun cleanCacheWithNothingRemovedShowsNoOpMessageAndRescans() {
        val f = fixture(initialMode = StorageAccessMode.ALL_FILES)
        f.viewModel.startScan()
        // 缓存目录已被其他应用清空：没有失败项，也没有删除任何条目。
        f.cleaner.cacheResult = CleanResult(0, 0L, emptyList())
        val before = f.scanner.calls
        f.viewModel.cleanCache()
        val state = f.viewModel.state.value
        assertEquals("没有可清理的缓存", state.message?.text)
        assertFalse(state.message!!.isError)
        assertEquals(before + 1, f.scanner.calls)
        assertTrue(state.cleanupHistory.isEmpty())
        assertEquals(0, f.history.saveCount)
    }

    @Test
    fun cleanEmptyDirsWithNothingRemovedShowsNoOpMessageAndRescans() {
        val f = fixture(initialMode = StorageAccessMode.ALL_FILES)
        f.viewModel.startScan()
        // 清理器保守跳过了已重新出现文件或已不存在的目录，既没移除目录也没记失败。
        f.cleaner.emptyResult = CleanResult(0, 0L, emptyList())
        val before = f.scanner.calls
        f.viewModel.cleanEmptyDirs()
        val state = f.viewModel.state.value
        assertEquals("没有可移除的空文件夹", state.message?.text)
        assertFalse(state.message!!.isError)
        assertEquals(before + 1, f.scanner.calls)
        assertTrue(state.cleanupHistory.isEmpty())
        assertEquals(0, f.history.saveCount)
    }

    @Test
    fun deleteFileOnRemovableVolumeUsesOwningRoot() {
        val cardFile = cardFileRecord("DCIM/card.jpg", "card.jpg")
        val f = fixture(initialMode = StorageAccessMode.ALL_FILES)
        f.scanner.result = multiVolumeScan().copy(
            largeFiles = listOf(sampleFile, cardFile),
            files = listOf(sampleFile, cardFile),
        )
        f.viewModel.startScan()
        f.viewModel.openRoute(ManagerRoute.FileDetail(cardFile))

        f.viewModel.deleteFile(cardFile)

        val state = f.viewModel.state.value
        assertEquals(listOf(cardFile.path), f.cleaner.deleted)
        assertEquals(listOf(cardRoot), f.cleaner.deletedRoots)
        assertNull(state.route)
        assertTrue(state.message!!.text.startsWith("已删除 card.jpg"))
    }

    @Test
    fun cleanCacheGroupsSuggestionsByOwningRootAndMergesResults() {
        val primaryCache = CacheSuggestion("/storage/emulated/0/Download/cache", "cache", 4096L, 2)
        val cardCache = CacheSuggestion("$cardRoot/Android/cache", "cache", 1024L, 1)
        val f = fixture(initialMode = StorageAccessMode.ALL_FILES)
        f.scanner.result = multiVolumeScan().copy(cacheDirs = listOf(primaryCache, cardCache))
        f.viewModel.startScan()
        val before = f.scanner.calls

        f.viewModel.cleanCache()

        val state = f.viewModel.state.value
        assertEquals(2, f.cleaner.cacheCalls)
        assertEquals(listOf("/storage/emulated/0", cardRoot), f.cleaner.cacheRoots)
        assertEquals(
            listOf(listOf(primaryCache.path), listOf(cardCache.path)),
            f.cleaner.cacheBatches,
        )
        val message = assertNotNull(state.message)
        assertEquals(R.string.msg_cache_cleaned, message.resourceId)
        // FakeCleaner 每批返回 2 项 / 2048 字节，两卷合并为 4 项 / 4096 字节。
        assertEquals(listOf<Any>(4, Formatters.formatBytes(4096L)), message.args)
        assertFalse(state.cleaning)
        assertEquals(before + 1, f.scanner.calls)
    }

    @Test
    fun cleanCacheContinuesOtherRootsWhenOneRootThrows() {
        val primaryCache = CacheSuggestion("/storage/emulated/0/Download/cache", "cache", 4096L, 2)
        val cardCache = CacheSuggestion("$cardRoot/Android/cache", "cache", 1024L, 1)
        val f = fixture(initialMode = StorageAccessMode.ALL_FILES)
        f.scanner.result = multiVolumeScan().copy(cacheDirs = listOf(primaryCache, cardCache))
        f.viewModel.startScan()
        f.cleaner.failRootFor = cardRoot
        f.cleaner.rootFailure = IllegalStateException("外置存储卡已移除")

        f.viewModel.cleanCache()

        val state = f.viewModel.state.value
        assertEquals(listOf("/storage/emulated/0", cardRoot), f.cleaner.cacheRoots)
        val message = assertNotNull(state.message)
        assertEquals(R.string.msg_cache_cleaned_with_failures, message.resourceId)
        assertEquals(listOf<Any>(2, Formatters.formatBytes(2048L), 1), message.args)
        assertFalse(state.cleaning)
        assertEquals(CleanupKind.CACHE, state.cleanupHistory.first().kind)
        assertEquals(2, state.cleanupHistory.first().removedItems)
    }

    @Test
    fun cleanEmptyDirsGroupsByOwningRootAndMergesCounts() {
        val primaryEmpty = EmptyDirSuggestion("/storage/emulated/0/Download/empty", "empty")
        val cardEmpty = EmptyDirSuggestion("$cardRoot/Music/empty", "empty")
        val f = fixture(initialMode = StorageAccessMode.ALL_FILES)
        f.scanner.result = multiVolumeScan().copy(emptyDirs = listOf(primaryEmpty, cardEmpty))
        f.viewModel.startScan()
        val before = f.scanner.calls

        f.viewModel.cleanEmptyDirs()

        val state = f.viewModel.state.value
        assertEquals(2, f.cleaner.emptyCalls)
        assertEquals(listOf("/storage/emulated/0", cardRoot), f.cleaner.emptyRoots)
        assertEquals(
            listOf(listOf(primaryEmpty.path), listOf(cardEmpty.path)),
            f.cleaner.emptyBatches,
        )
        val message = assertNotNull(state.message)
        assertEquals(R.string.msg_empty_dirs_removed, message.resourceId)
        assertEquals(listOf<Any>(2), message.args)
        assertEquals(before + 1, f.scanner.calls)
    }

    @Test
    fun appSortAndFilterUpdateVisibleList() {
        val f = fixture()
        assertEquals(listOf("系统设置", "用户应用"), f.viewModel.state.value.apps.visibleApps.map { it.label })
        f.viewModel.changeAppSort(AppSort.NAME)
        // "用户应用" 与 "系统设置" 按小写名称排序
        assertEquals(AppSort.NAME, f.viewModel.state.value.apps.sort)
        f.viewModel.changeAppFilter(AppFilter.USER)
        val visible = f.viewModel.state.value.apps.visibleApps
        assertEquals(listOf("用户应用"), visible.map { it.label })
        f.viewModel.changeAppFilter(AppFilter.SYSTEM)
        assertEquals(listOf("系统设置"), f.viewModel.state.value.apps.visibleApps.map { it.label })
    }

    @Test
    fun setThemeModePersistsAndFailureShowsError() {
        val f = fixture()
        f.viewModel.setThemeMode(ThemeMode.DARK)
        assertEquals(ThemeMode.DARK, f.viewModel.state.value.settings.themeMode)
        assertEquals(ThemeMode.DARK, f.settings.stored.themeMode)
        assertEquals(1, f.settings.saveCount)
        // 相同主题不重复写入
        f.viewModel.setThemeMode(ThemeMode.DARK)
        assertEquals(1, f.settings.saveCount)

        f.settings.failSave = true
        f.viewModel.setThemeMode(ThemeMode.LIGHT)
        val state = f.viewModel.state.value
        assertEquals(ThemeMode.LIGHT, state.settings.themeMode)
        assertNotNull(state.message)
        assertTrue(state.message!!.isError)
        assertTrue(state.message!!.text.startsWith("设置保存失败"))
    }

    @Test
    fun dismissMessageOnlyClearsMatchingId() {
        val f = fixture(initialMode = StorageAccessMode.ALL_FILES)
        f.viewModel.startScan()
        f.cleaner.cacheResult = CleanResult(0, 0L, listOf("失败"))
        f.viewModel.cleanCache()
        val message = f.viewModel.state.value.message
        assertNotNull(message)
        f.viewModel.dismissMessage(message.id + 99)
        assertNotNull(f.viewModel.state.value.message)
        f.viewModel.dismissMessage(message.id)
        assertNull(f.viewModel.state.value.message)
    }

    @Test
    fun refreshAppsFailureWithEmptyListShowsErrorAndRetryRecovers() {
        val f = fixture(appList = emptyList())
        f.apps.failure = IllegalStateException("读取应用列表失败")
        f.viewModel.refreshApps()
        val failed = f.viewModel.state.value
        assertFalse(failed.apps.loading)
        assertTrue(failed.apps.apps.isEmpty())
        assertEquals("读取应用列表失败", failed.apps.error)
        // 重新读取成功后应清空错误并展示新列表，同时同步概览中的应用数量。
        f.apps.failure = null
        f.apps.result = AppLoadResult(
            apps = listOf(app("com.example.retry", "重试应用", 120L)),
            exactSizes = true,
        )
        f.viewModel.refreshApps()
        val recovered = f.viewModel.state.value
        assertNull(recovered.apps.error)
        assertEquals(1, recovered.apps.apps.size)
        assertEquals("com.example.retry", recovered.apps.apps.first().packageName)
        assertEquals(1, recovered.overview.overview?.installedAppCount)
    }

    @Test
    fun settingsLoadFailureFallsBackToDefaultsWithoutBlockingInit() {
        val settings = FakeSettingsStore(ManagerSettings(ThemeMode.DARK))
        val vm = ManagerViewModel(
            settingsStore = settings.apply { failLoad = true },
            storageAccess = FakeAccess(mode = StorageAccessMode.ALL_FILES),
            storageScanner = FakeScanner(sampleScan),
            storageCleaner = FakeCleaner(),
            appRepository = FakeApps(AppLoadResult(listOf(app("com.example.user", "用户应用", 300L)), true)),
            deviceStatusProvider = FakeDevice(overview),
            cleanupHistoryStore = FakeCleanupHistoryStore(),
            ignoreListStore = FakeIgnoreListStore(),
            scanCacheStore = FakeScanCacheStore(),
            recycleBin = FakeRecycleBin(),
            duplicateHasher = FakeDuplicateHasher(),
            scope = CoroutineScope(Dispatchers.Unconfined),
            ownsScope = false,
        )
        val state = vm.state.value
        assertEquals(ThemeMode.SYSTEM, state.settings.themeMode)
        assertFalse(state.overview.loading)
        assertEquals(1, state.apps.apps.size)
    }

    @Test
    fun cleanupHistoryLoadFailureFallsBackToEmptyWithoutBlockingInit() {
        val history = FakeCleanupHistoryStore(listOf(CleanupRecord(CleanupKind.CACHE, 1L, 2, 64L)))
        val vm = ManagerViewModel(
            settingsStore = FakeSettingsStore(),
            storageAccess = FakeAccess(mode = StorageAccessMode.ALL_FILES),
            storageScanner = FakeScanner(sampleScan),
            storageCleaner = FakeCleaner(),
            appRepository = FakeApps(AppLoadResult(listOf(app("com.example.user", "用户应用", 300L)), true)),
            deviceStatusProvider = FakeDevice(overview),
            cleanupHistoryStore = history.apply { failLoad = true },
            ignoreListStore = FakeIgnoreListStore(),
            scanCacheStore = FakeScanCacheStore(),
            recycleBin = FakeRecycleBin(),
            duplicateHasher = FakeDuplicateHasher(),
            scope = CoroutineScope(Dispatchers.Unconfined),
            ownsScope = false,
        )
        val state = vm.state.value
        assertTrue(state.cleanupHistory.isEmpty())
        assertEquals(0, state.cleanupStats.totalCount)
        assertFalse(state.apps.loading)
    }

    @Test
    fun refreshAppsFailureShowsErrorAndKeepsPreviousListState() {
        val f = fixture()
        f.apps.failure = IllegalStateException("读取失败")
        f.viewModel.refreshApps()
        val state = f.viewModel.state.value
        assertFalse(state.apps.loading)
        assertEquals("读取失败", state.apps.error)
        assertNotNull(state.apps.apps)
    }

    @Test
    fun refreshOverviewFailureKeepsErrorWithoutCrashing() {
        val f = fixture()
        f.device.failure = IllegalStateException("电量读取失败")
        f.viewModel.refreshOverview()
        val state = f.viewModel.state.value
        assertFalse(state.overview.loading)
        assertEquals("电量读取失败", state.overview.error)
    }

    @Test
    fun blankThrowableMessagesFallBackToReadableDefaults() {
        val f = fixture(initialMode = StorageAccessMode.ALL_FILES)
        f.device.failure = IllegalStateException("   ")
        f.viewModel.refreshOverview()
        assertEquals("设备状态读取失败", f.viewModel.state.value.overview.error)
        f.apps.failure = IllegalStateException("")
        f.viewModel.refreshApps()
        assertEquals("应用列表读取失败", f.viewModel.state.value.apps.error)
        f.scanner.failure = IllegalStateException(" ")
        f.viewModel.startScan()
        assertEquals("扫描失败，请稍后重试", f.viewModel.state.value.scan.error)
        assertFalse(f.viewModel.state.value.scan.scanning)
    }

    @Test
    fun blankSaveFailuresFallBackToUnknownError() {
        val f = fixture(initialHistory = listOf(CleanupRecord(CleanupKind.CACHE, 1_000L, 1, 10L)))
        f.settings.saveFailure = IllegalStateException("")
        f.viewModel.setThemeMode(ThemeMode.DARK)
        assertEquals("设置保存失败：未知错误", f.viewModel.state.value.message?.text)
        assertTrue(f.viewModel.state.value.message!!.isError)
        f.history.saveFailure = IllegalStateException("  ")
        f.viewModel.clearCleanupHistory()
        assertEquals("清理记录保存失败：未知错误", f.viewModel.state.value.message?.text)
    }

    @Test
    fun blankCleanerFailuresFallBackToReadableMessages() {
        val f = fixture(initialMode = StorageAccessMode.ALL_FILES)
        f.viewModel.startScan()
        f.cleaner.deleteResult = CleanResult(0, 0L, listOf("  ", "没有写入权限"))
        f.viewModel.deleteFile(sampleFile)
        assertEquals("删除失败：没有写入权限", f.viewModel.state.value.message?.text)
        f.cleaner.deleteResult = CleanResult(0, 0L, listOf(" "))
        f.viewModel.deleteFile(sampleFile)
        assertEquals("删除失败：可能没有写入权限", f.viewModel.state.value.message?.text)
        f.cleaner.failure = IllegalStateException()
        f.viewModel.deleteFile(sampleFile)
        assertEquals("删除失败：未知错误", f.viewModel.state.value.message?.text)
    }

    @Test
    fun blankCleanFailuresFallBackToUnknownError() {
        val f = fixture(initialMode = StorageAccessMode.ALL_FILES)
        f.viewModel.startScan()
        f.cleaner.cacheResult = CleanResult(0, 0L, listOf("  "))
        f.viewModel.cleanCache()
        assertEquals("清理失败：未知错误", f.viewModel.state.value.message?.text)
        f.cleaner.failure = IllegalStateException("")
        f.viewModel.cleanEmptyDirs()
        assertEquals("清理失败：未知错误", f.viewModel.state.value.message?.text)
        assertFalse(f.viewModel.state.value.cleaning)
    }

    @Test
    fun accessActionsDelegateToSystemController() {
        val f = fixture()
        f.viewModel.openAllFilesSettings()
        f.viewModel.openUsageAccessSettings()
        f.viewModel.openAppDetails("com.example.user")
        f.viewModel.openNotificationSettings("com.example.user")
        f.viewModel.uninstallApp("com.example.user")
        assertEquals(
            listOf(
                "all_files",
                "usage",
                "details:com.example.user",
                "notifications:com.example.user",
                "uninstall:com.example.user",
            ),
            f.access.opened,
        )
    }

    @Test
    fun routeOpenAndClose() {
        val f = fixture()
        f.viewModel.openRoute(ManagerRoute.AppDetail("com.example.user"))
        assertEquals(ManagerRoute.AppDetail("com.example.user"), f.viewModel.state.value.route)
        f.viewModel.closeRoute()
        assertNull(f.viewModel.state.value.route)
    }

    @Test
    fun successfulAppsRefreshClosesDetailForUninstalledApp() {
        val f = fixture()
        f.viewModel.openRoute(ManagerRoute.AppDetail("com.example.user"))
        f.apps.result = AppLoadResult(
            apps = listOf(app("com.android.settings", "系统设置", 500L, system = true, installed = 500L)),
            exactSizes = true,
        )
        f.viewModel.refreshApps()
        assertNull(f.viewModel.state.value.route)
        assertEquals(1, f.viewModel.state.value.apps.apps.size)
    }

    @Test
    fun successfulAppsRefreshKeepsDetailWhenAppStillPresent() {
        val f = fixture()
        f.viewModel.openRoute(ManagerRoute.AppDetail("com.example.user"))
        f.viewModel.refreshApps()
        assertEquals(ManagerRoute.AppDetail("com.example.user"), f.viewModel.state.value.route)
    }

    @Test
    fun appsRefreshDoesNotCloseFileDetailRoute() {
        val f = fixture()
        f.viewModel.openRoute(ManagerRoute.FileDetail(sampleFile))
        f.apps.result = AppLoadResult(apps = emptyList(), exactSizes = false)
        f.viewModel.refreshApps()
        assertEquals(ManagerRoute.FileDetail(sampleFile), f.viewModel.state.value.route)
    }

    @Test
    fun cleanupHistoryIsLoadedOnInit() {
        val existing = CleanupRecord(CleanupKind.CACHE, 1_700_000_000_000L, 3, 4096L)
        val f = fixture(initialHistory = listOf(existing))
        val state = f.viewModel.state.value
        assertEquals(listOf(existing), state.cleanupHistory)
        assertEquals(1, state.cleanupStats.totalCount)
        assertEquals(4096L, state.cleanupStats.totalFreedBytes)
    }

    @Test
    fun cleanupActionsAreRecordedNewestFirstAndPersisted() {
        val f = fixture(initialMode = StorageAccessMode.ALL_FILES, now = 1_700_000_500_000L)
        f.viewModel.startScan()
        f.viewModel.deleteFile(sampleFile)
        f.viewModel.cleanCache()
        f.viewModel.cleanEmptyDirs()
        val state = f.viewModel.state.value
        assertEquals(
            listOf(CleanupKind.EMPTY_DIRS, CleanupKind.CACHE, CleanupKind.FILE_DELETE),
            state.cleanupHistory.map { it.kind },
        )
        val delete = state.cleanupHistory.last()
        assertEquals(1_700_000_500_000L, delete.timestampMillis)
        assertEquals(1, delete.removedItems)
        assertEquals(1024L, delete.freedBytes)
        assertEquals(4, state.cleanupStats.totalRemovedItems)
        assertEquals(3072L, state.cleanupStats.totalFreedBytes)
        assertEquals(state.cleanupHistory, f.history.stored)
        assertEquals(3, f.history.saveCount)
    }

    @Test
    fun failedCleanupDoesNotRecordHistory() {
        val f = fixture(initialMode = StorageAccessMode.ALL_FILES)
        f.viewModel.startScan()
        f.cleaner.deleteResult = CleanResult(0, 0L, listOf("没有写入权限"))
        f.viewModel.deleteFile(sampleFile)
        f.cleaner.cacheResult = CleanResult(0, 0L, listOf("不可写"))
        f.viewModel.cleanCache()
        assertTrue(f.viewModel.state.value.cleanupHistory.isEmpty())
        assertTrue(f.history.stored.isEmpty())
        assertEquals(0, f.history.saveCount)
    }

    @Test
    fun initLoadsCachedScanAndSkipsScanWhenOpeningStorageTab() {
        val f = fixture(initialMode = StorageAccessMode.ALL_FILES, initialCached = sampleScan)
        val loaded = f.viewModel.state.value.scan
        assertEquals(sampleScan, loaded.result)
        assertTrue(loaded.hasScanned)
        assertTrue(loaded.fromCache)
        assertFalse(loaded.scanning)
        assertEquals(1, f.cache.loadCount)
        f.viewModel.selectTab(ManagerTab.STORAGE)
        assertEquals(0, f.scanner.calls)
        assertEquals(sampleScan, f.viewModel.state.value.scan.result)
        assertTrue(f.viewModel.state.value.scan.fromCache)
    }

    @Test
    fun successfulScanSavesCacheAndClearsFromCache() {
        val fresh = sampleScan.copy(totalFiles = 9, scannedAtMillis = 1_700_001_000_000L)
        val f = fixture(initialMode = StorageAccessMode.ALL_FILES, initialCached = sampleScan)
        f.scanner.result = fresh
        f.viewModel.startScan()
        val scan = f.viewModel.state.value.scan
        assertEquals(1, f.scanner.calls)
        assertEquals(fresh, scan.result)
        assertFalse(scan.fromCache)
        assertFalse(scan.scanning)
        assertEquals(1, f.cache.saveCount)
        assertEquals(fresh, f.cache.stored)
    }

    @Test
    fun failedRescanKeepsCachedResultAndDoesNotOverwriteCache() {
        val f = fixture(initialMode = StorageAccessMode.ALL_FILES, initialCached = sampleScan)
        f.scanner.failure = IllegalStateException("扫描失败")
        f.viewModel.startScan()
        val scan = f.viewModel.state.value.scan
        assertEquals(sampleScan, scan.result)
        assertTrue(scan.fromCache)
        assertEquals("扫描失败", scan.error)
        assertEquals(0, f.cache.saveCount)
        assertEquals(sampleScan, f.cache.stored)
    }

    @Test
    fun cacheLoadFailureIsIgnoredAndScanStillRuns() {
        val f = fixture(initialMode = StorageAccessMode.ALL_FILES, failCacheLoad = true)
        val state = f.viewModel.state.value
        assertEquals(1, f.cache.loadCount)
        assertNull(state.scan.result)
        assertFalse(state.scan.hasScanned)
        assertNull(state.scan.error)
        f.viewModel.selectTab(ManagerTab.STORAGE)
        assertEquals(1, f.scanner.calls)
        assertNotNull(f.viewModel.state.value.scan.result)
        assertEquals(1, f.cache.saveCount)
    }

    @Test
    fun clearCleanupHistoryClearsStateAndStore() {
        val existing = CleanupRecord(CleanupKind.FILE_DELETE, 1_700_000_000_000L, 1, 2048L)
        val f = fixture(initialHistory = listOf(existing))
        f.viewModel.clearCleanupHistory()
        assertTrue(f.viewModel.state.value.cleanupHistory.isEmpty())
        assertTrue(f.history.stored.isEmpty())
        assertEquals(1, f.history.saveCount)
        // 已为空时不重复写入
        f.viewModel.clearCleanupHistory()
        assertEquals(1, f.history.saveCount)
    }

    @Test
    fun refreshAppsSuccessUpdatesOverviewAndClearsError() {
        val f = fixture()
        f.apps.failure = IllegalStateException("读取失败")
        f.viewModel.refreshApps()
        assertEquals("读取失败", f.viewModel.state.value.apps.error)

        f.apps.failure = null
        f.apps.result = AppLoadResult(
            apps = listOf(app("com.solo.user", "唯一应用", 120L, exact = false)),
            exactSizes = false,
        )
        f.viewModel.refreshApps()
        val state = f.viewModel.state.value
        assertNull(state.apps.error)
        assertFalse(state.apps.loading)
        assertFalse(state.apps.exactSizes)
        assertEquals(listOf("com.solo.user"), state.apps.apps.map { it.packageName })
        val overview = state.overview.overview!!
        assertEquals(1, overview.installedAppCount)
        assertEquals(1, overview.userAppCount)
        assertFalse(overview.exactAppSizes)
    }

    @Test
    fun deleteFileThrownErrorKeepsRouteAndShowsError() {
        val f = fixture(initialMode = StorageAccessMode.ALL_FILES)
        f.viewModel.startScan()
        f.viewModel.openRoute(ManagerRoute.FileDetail(sampleFile))
        f.cleaner.failure = IllegalStateException("磁盘错误")
        f.viewModel.deleteFile(sampleFile)
        val state = f.viewModel.state.value
        assertEquals(ManagerRoute.FileDetail(sampleFile), state.route)
        assertFalse(state.cleaning)
        assertEquals("删除失败：磁盘错误", state.message?.text)
        assertTrue(state.message!!.isError)
        assertTrue(state.cleanupHistory.isEmpty())
    }

    @Test
    fun cleanEmptyDirsOnlyFailuresShowsErrorAndDoesNotRescan() {
        val f = fixture(initialMode = StorageAccessMode.ALL_FILES)
        f.viewModel.startScan()
        f.cleaner.emptyResult = CleanResult(0, 0L, listOf("目录被占用"))
        val before = f.scanner.calls
        f.viewModel.cleanEmptyDirs()
        val state = f.viewModel.state.value
        assertEquals("清理失败：目录被占用", state.message?.text)
        assertTrue(state.message!!.isError)
        assertEquals(before, f.scanner.calls)
        assertTrue(state.cleanupHistory.isEmpty())
    }

    @Test
    fun cleanCacheReportsPartialFailuresAndIgnoresEmptyTargets() {
        val f = fixture(initialMode = StorageAccessMode.ALL_FILES)
        f.viewModel.startScan()
        f.cleaner.cacheResult = CleanResult(2, 2048L, listOf("部分文件被占用"))
        f.viewModel.cleanCache()
        val message = f.viewModel.state.value.message
        assertNotNull(message)
        assertEquals("已清理 2 项缓存，释放 2.0 KB，1 项未处理", message.text)
        assertFalse(message.isError)
        assertEquals(1, f.viewModel.state.value.cleanupHistory.size)

        val emptyTargets = fixture(initialMode = StorageAccessMode.ALL_FILES)
        emptyTargets.scanner.result = sampleScan.copy(cacheDirs = emptyList())
        emptyTargets.viewModel.startScan()
        emptyTargets.viewModel.cleanCache()
        assertEquals(0, emptyTargets.cleaner.cacheCalls)
        assertNull(emptyTargets.viewModel.state.value.message)
    }

    @Test
    fun recordCleanupCapsHistoryAtMaxRecords() {
        val existing = (1..CleanupHistoryCodec.MAX_RECORDS).map { index ->
            CleanupRecord(CleanupKind.CACHE, index.toLong(), 1, 1L)
        }
        val f = fixture(initialMode = StorageAccessMode.ALL_FILES, initialHistory = existing)
        f.viewModel.startScan()
        f.viewModel.deleteFile(sampleFile)
        val history = f.viewModel.state.value.cleanupHistory
        assertEquals(CleanupHistoryCodec.MAX_RECORDS, history.size)
        assertEquals(CleanupKind.FILE_DELETE, history.first().kind)
        assertEquals(history, f.history.stored)
    }

    @Test
    fun clearCleanupHistoryFailureShowsError() {
        val existing = CleanupRecord(CleanupKind.CACHE, 1_000L, 1, 10L)
        val f = fixture(initialHistory = listOf(existing))
        f.history.failSave = true
        f.viewModel.clearCleanupHistory()
        val state = f.viewModel.state.value
        assertTrue(state.cleanupHistory.isEmpty())
        assertEquals("清理记录保存失败：写入失败", state.message?.text)
        assertTrue(state.message!!.isError)
    }

    @Test
    fun selectAppsTabReloadsWhenListEmpty() {
        val f = fixture(appList = emptyList())
        assertTrue(f.viewModel.state.value.apps.apps.isEmpty())
        f.apps.result = AppLoadResult(listOf(app("com.new", "新应用", 10L)), true)
        f.viewModel.selectTab(ManagerTab.APPS)
        assertEquals(listOf("com.new"), f.viewModel.state.value.apps.apps.map { it.packageName })
    }

    @Test
    fun onResumeAfterGrantScansEvenWhenCacheWasLoaded() {
        val f = fixture(initialMode = StorageAccessMode.NONE, initialCached = sampleScan)
        assertTrue(f.viewModel.state.value.scan.fromCache)
        f.viewModel.selectTab(ManagerTab.STORAGE)
        assertEquals(0, f.scanner.calls)
        f.access.mode = StorageAccessMode.ALL_FILES
        f.viewModel.onResume()
        val scan = f.viewModel.state.value.scan
        assertEquals(1, f.scanner.calls)
        assertFalse(scan.fromCache)
        assertFalse(scan.scanning)
        assertEquals(1, f.cache.saveCount)
    }

    @Test
    fun changeAppQueryFiltersVisibleAppsAndCapsLength() {
        val f = fixture(
            appList = listOf(
                app("com.example.user", "用户应用", 300L),
                app("com.android.settings", "系统设置", 500L, system = true),
                app("com.zenkit.camera", "相机", 200L),
            ),
        )
        f.viewModel.changeAppQuery("  USER ")
        var apps = f.viewModel.state.value.apps
        assertTrue(apps.searching)
        assertEquals(listOf("com.example.user"), apps.visibleApps.map { it.packageName })

        f.viewModel.changeAppQuery("设置")
        apps = f.viewModel.state.value.apps
        assertEquals(listOf("com.android.settings"), apps.visibleApps.map { it.packageName })

        f.viewModel.changeAppQuery("   ")
        apps = f.viewModel.state.value.apps
        assertFalse(apps.searching)
        assertEquals(3, apps.visibleApps.size)

        f.viewModel.changeAppQuery("x".repeat(100))
        assertEquals(64, f.viewModel.state.value.apps.query.length)

        f.viewModel.refreshApps()
        assertEquals("x".repeat(64), f.viewModel.state.value.apps.query)

        f.viewModel.changeAppQuery("")
        assertEquals(3, f.viewModel.state.value.apps.visibleApps.size)
    }

    @Test
    fun deleteAndCleanAreIgnoredWhileScanning() {
        val f = fixture(initialMode = StorageAccessMode.ALL_FILES)
        f.viewModel.startScan()
        assertEquals(1, f.scanner.calls)
        val gate = kotlinx.coroutines.CompletableDeferred<Unit>()
        f.scanner.gate = gate
        f.viewModel.startScan()
        assertTrue(f.viewModel.state.value.scan.scanning)

        f.viewModel.deleteFile(sampleFile)
        f.viewModel.cleanCache()
        f.viewModel.cleanEmptyDirs()
        assertTrue(f.cleaner.deleted.isEmpty())
        assertEquals(0, f.cleaner.cacheCalls)
        assertEquals(0, f.cleaner.emptyCalls)
        assertFalse(f.viewModel.state.value.cleaning)
        assertNull(f.viewModel.state.value.message)

        gate.complete(Unit)
        assertFalse(f.viewModel.state.value.scan.scanning)
        f.viewModel.deleteFile(sampleFile)
        assertEquals(listOf(sampleFile.path), f.cleaner.deleted)
        assertNotNull(f.viewModel.state.value.message)
    }

    @Test
    fun startScanIsIgnoredWhileCleaning() {
        val f = fixture(initialMode = StorageAccessMode.ALL_FILES)
        f.viewModel.startScan()
        assertEquals(1, f.scanner.calls)
        assertNotNull(f.viewModel.state.value.scan.result)

        val gate = kotlinx.coroutines.CompletableDeferred<Unit>()
        f.cleaner.cacheGate = gate
        f.viewModel.cleanCache()
        assertTrue(f.viewModel.state.value.cleaning)
        assertEquals(CleanupKind.CACHE, f.viewModel.state.value.cleaningKind)
        assertEquals(1, f.cleaner.cacheCalls)

        f.viewModel.startScan()
        assertEquals(1, f.scanner.calls)
        assertFalse(f.viewModel.state.value.scan.scanning)

        gate.complete(Unit)
        assertFalse(f.viewModel.state.value.cleaning)
        assertNull(f.viewModel.state.value.cleaningKind)
        // 清理成功后自动重扫一次
        assertEquals(2, f.scanner.calls)
        f.viewModel.startScan()
        assertEquals(3, f.scanner.calls)
    }

    @Test
    fun cleaningKindDistinguishesEmptyDirCleanupFromCacheCleanup() {
        val f = fixture(initialMode = StorageAccessMode.ALL_FILES)
        f.viewModel.startScan()
        val gate = kotlinx.coroutines.CompletableDeferred<Unit>()
        f.cleaner.emptyGate = gate
        f.viewModel.cleanEmptyDirs()
        assertTrue(f.viewModel.state.value.cleaning)
        assertEquals(CleanupKind.EMPTY_DIRS, f.viewModel.state.value.cleaningKind)
        assertEquals(1, f.cleaner.emptyCalls)

        // 空文件夹清理进行中也应忽略缓存清理等并发操作
        f.viewModel.cleanCache()
        assertEquals(0, f.cleaner.cacheCalls)

        gate.complete(Unit)
        assertFalse(f.viewModel.state.value.cleaning)
        assertNull(f.viewModel.state.value.cleaningKind)
    }

    @Test
    fun staleAppsRefreshDoesNotOverwriteNewerResult() {
        val f = fixture()
        val oldResult = AppLoadResult(apps = listOf(app("com.old", "Old", 100L)), exactSizes = true)
        val newResult = AppLoadResult(
            apps = listOf(app("com.new", "New", 200L), app("com.new2", "New2", 300L)),
            exactSizes = true,
        )
        val gate = kotlinx.coroutines.CompletableDeferred<Unit>()
        f.apps.gates.addLast(gate)
        f.apps.results.addLast(oldResult)
        f.apps.results.addLast(newResult)

        f.viewModel.refreshApps()
        assertTrue(f.viewModel.state.value.apps.loading)
        f.viewModel.refreshApps()
        assertFalse(f.viewModel.state.value.apps.loading)
        assertEquals(listOf("com.new", "com.new2"), f.viewModel.state.value.apps.apps.map { it.packageName })

        gate.complete(Unit)
        assertEquals(listOf("com.new", "com.new2"), f.viewModel.state.value.apps.apps.map { it.packageName })
        assertFalse(f.viewModel.state.value.apps.loading)
    }

    @Test
    fun staleOverviewRefreshDoesNotOverwriteNewerResult() {
        val f = fixture()
        val oldOverview = overview.copy(memory = MemoryStatus(totalBytes = 1000L, availableBytes = 100L))
        val newOverview = overview.copy(memory = MemoryStatus(totalBytes = 1000L, availableBytes = 800L))
        val gate = kotlinx.coroutines.CompletableDeferred<Unit>()
        f.device.gates.addLast(gate)
        f.device.results.addLast(oldOverview)
        f.device.results.addLast(newOverview)

        f.viewModel.refreshOverview()
        assertTrue(f.viewModel.state.value.overview.loading)
        f.viewModel.refreshOverview()
        assertFalse(f.viewModel.state.value.overview.loading)
        assertEquals(800L, f.viewModel.state.value.overview.overview?.memory?.availableBytes)

        gate.complete(Unit)
        assertEquals(800L, f.viewModel.state.value.overview.overview?.memory?.availableBytes)
        assertFalse(f.viewModel.state.value.overview.loading)
        assertNull(f.viewModel.state.value.overview.error)
    }

    @Test
    fun cachedScanLoadedAfterFreshScanDoesNotOverwriteNewerResult() {
        val gate = kotlinx.coroutines.CompletableDeferred<Unit>()
        val fresh = sampleScan.copy(totalFiles = 9, scannedAtMillis = 1_700_001_000_000L)
        val f = fixture(
            initialMode = StorageAccessMode.ALL_FILES,
            initialCached = sampleScan,
            cacheLoadGate = gate,
        )
        // 缓存仍在异步读取时先完成一次新扫描。
        assertNull(f.viewModel.state.value.scan.result)
        f.scanner.result = fresh
        f.viewModel.startScan()
        assertEquals(fresh, f.viewModel.state.value.scan.result)

        gate.complete(Unit)
        val scan = f.viewModel.state.value.scan
        assertEquals(fresh, scan.result)
        assertFalse(scan.fromCache)
        assertTrue(scan.hasScanned)
    }

    @Test
    fun onResumeDoesNotRescanWhenResultExistsAndPermissionUnchanged() {
        val f = fixture(initialMode = StorageAccessMode.ALL_FILES)
        f.viewModel.startScan()
        assertEquals(1, f.scanner.calls)
        f.viewModel.onResume()
        assertEquals(1, f.scanner.calls)
        assertFalse(f.viewModel.state.value.scan.scanning)
    }

    @Test
    fun selectAppsTabWithExistingListDoesNotReload() {
        val f = fixture()
        assertEquals(1, f.apps.calls)
        f.viewModel.selectTab(ManagerTab.APPS)
        assertEquals(1, f.apps.calls)
    }

    @Test
    fun selectTabClosesOpenDetailRoute() {
        val f = fixture()
        f.viewModel.openRoute(ManagerRoute.CategoryDetail(StorageCategory.IMAGES))
        f.viewModel.selectTab(ManagerTab.HOME)
        assertNull(f.viewModel.state.value.route)
        assertEquals(ManagerTab.HOME, f.viewModel.state.value.tab)
    }

    @Test
    fun startScanWithoutPermissionClearsPreviousErrorAndDoesNotScan() {
        val f = fixture(initialMode = StorageAccessMode.ALL_FILES)
        f.scanner.failure = IllegalStateException("扫描失败")
        f.viewModel.startScan()
        assertEquals("扫描失败", f.viewModel.state.value.scan.error)

        f.access.mode = StorageAccessMode.NONE
        val callsBefore = f.scanner.calls
        f.viewModel.startScan()
        val state = f.viewModel.state.value
        assertEquals(callsBefore, f.scanner.calls)
        assertEquals(StorageAccessMode.NONE, state.accessMode)
        assertFalse(state.scan.scanning)
        assertNull(state.scan.error)
    }

    @Test
    fun deleteFileFromNonFileDetailRouteKeepsRoute() {
        val f = fixture(initialMode = StorageAccessMode.ALL_FILES)
        f.viewModel.startScan()
        val route = ManagerRoute.CategoryDetail(StorageCategory.PACKAGES)
        f.viewModel.openRoute(route)
        f.viewModel.deleteFile(sampleFile)
        assertEquals(route, f.viewModel.state.value.route)
        assertEquals(listOf(sampleFile.path), f.cleaner.deleted)
    }

    @Test
    fun refreshAppsPreservesSearchQueryFilterAndSort() {
        val f = fixture()
        f.viewModel.changeAppQuery("user")
        f.viewModel.changeAppFilter(AppFilter.USER)
        f.viewModel.changeAppSort(AppSort.NAME)
        f.apps.result = AppLoadResult(
            listOf(
                app("com.example.user", "用户应用", 300L),
                app("com.example.other", "其他应用", 50L),
            ),
            true,
        )
        f.viewModel.refreshApps()
        val apps = f.viewModel.state.value.apps
        assertEquals("user", apps.query)
        assertEquals(AppFilter.USER, apps.filter)
        assertEquals(AppSort.NAME, apps.sort)
        assertTrue(apps.searching)
        assertEquals(listOf("com.example.user"), apps.visibleApps.map { it.packageName })
    }

    @Test
    fun scanUsesEnhancedLimitsByDefault() {
        val f = fixture(initialMode = StorageAccessMode.ALL_FILES)
        f.viewModel.startScan()
        assertEquals(1, f.scanner.calls)
        assertEquals(ScanLimits.ENHANCED, f.scanner.requestedLimits.single())
    }

    @Test
    fun scanUsesStandardLimitsAfterSwitchingMode() {
        val f = fixture(initialMode = StorageAccessMode.ALL_FILES)
        f.viewModel.startScan()
        val callsBefore = f.scanner.calls
        f.viewModel.setScanMode(ScanMode.STANDARD)
        val state = f.viewModel.state.value
        assertEquals(ScanMode.STANDARD, state.settings.scanMode)
        assertEquals(ScanMode.STANDARD, f.settings.stored.scanMode)
        assertEquals(callsBefore + 1, f.scanner.calls)
        assertEquals(ScanLimits.STANDARD, f.scanner.requestedLimits.last())
    }

    @Test
    fun switchingScanModeWithoutPermissionResetsResultWithoutScanning() {
        val f = fixture(initialMode = StorageAccessMode.ALL_FILES, initialCached = sampleScan)
        assertNotNull(f.viewModel.state.value.scan.result)
        assertTrue(f.viewModel.state.value.scan.fromCache)

        f.access.mode = StorageAccessMode.NONE
        f.viewModel.setScanMode(ScanMode.STANDARD)
        val state = f.viewModel.state.value
        assertEquals(ScanMode.STANDARD, state.settings.scanMode)
        assertNull(state.scan.result)
        assertFalse(state.scan.hasScanned)
        assertEquals(0, f.scanner.calls)
    }

    @Test
    fun switchingToSameScanModeDoesNothing() {
        val f = fixture(initialMode = StorageAccessMode.ALL_FILES)
        val savesBefore = f.settings.saveCount
        f.viewModel.setScanMode(ScanMode.ENHANCED)
        assertEquals(savesBefore, f.settings.saveCount)
        assertEquals(0, f.scanner.calls)
    }

    @Test
    fun scanModeChangeDuringScanDefersToNextScan() {
        val f = fixture(initialMode = StorageAccessMode.ALL_FILES)
        val gate = kotlinx.coroutines.CompletableDeferred<Unit>()
        f.scanner.gate = gate
        f.viewModel.startScan()
        assertTrue(f.viewModel.state.value.scan.scanning)

        f.viewModel.setScanMode(ScanMode.STANDARD)
        assertEquals(ScanMode.STANDARD, f.viewModel.state.value.settings.scanMode)
        assertTrue(f.viewModel.state.value.scan.scanning)
        assertEquals(1, f.scanner.calls)

        gate.complete(Unit)
        assertNotNull(f.viewModel.state.value.scan.result)
        assertEquals(ScanLimits.ENHANCED, f.scanner.requestedLimits.single())

        f.scanner.gate = null
        f.viewModel.startScan()
        assertEquals(ScanLimits.STANDARD, f.scanner.requestedLimits.last())
    }

    @Test
    fun scanModeSaveFailureShowsErrorButKeepsSelection() {
        val f = fixture(initialMode = StorageAccessMode.ALL_FILES)
        f.settings.saveFailure = IllegalStateException("磁盘已满")
        f.viewModel.setScanMode(ScanMode.STANDARD)
        val state = f.viewModel.state.value
        assertEquals(ScanMode.STANDARD, state.settings.scanMode)
        assertEquals("设置保存失败：磁盘已满", state.message?.text)
        assertTrue(state.message!!.isError)
    }

    @Test
    fun messagesCarryResourceMetadataForLocalizedFallbacks() {
        val f = fixture(initialMode = StorageAccessMode.ALL_FILES)
        f.viewModel.startScan()

        f.viewModel.deleteFile(sampleFile)
        var message = f.viewModel.state.value.message!!
        assertEquals(R.string.msg_deleted_file, message.resourceId)
        assertEquals(listOf("big.zip", Formatters.formatBytes(1024L)), message.args)
        assertFalse(message.isError)

        f.cleaner.deleteResult = CleanResult(0, 0L, listOf("  "))
        f.viewModel.deleteFile(sampleFile)
        message = f.viewModel.state.value.message!!
        assertEquals(R.string.msg_delete_failed_no_permission, message.resourceId)
        assertTrue(message.args.isEmpty())

        f.cleaner.deleteResult = CleanResult(0, 0L, listOf("没有写入权限"))
        f.viewModel.deleteFile(sampleFile)
        message = f.viewModel.state.value.message!!
        assertEquals(R.string.msg_delete_failed_reason, message.resourceId)
        assertEquals(listOf<Any>("没有写入权限"), message.args)

        f.cleaner.failure = IllegalStateException("  ")
        f.viewModel.deleteFile(sampleFile)
        message = f.viewModel.state.value.message!!
        assertEquals(R.string.msg_delete_failed_unknown, message.resourceId)
        assertTrue(message.args.isEmpty())

        f.cleaner.failure = IllegalStateException("io boom")
        f.viewModel.deleteFile(sampleFile)
        message = f.viewModel.state.value.message!!
        assertEquals(R.string.msg_delete_failed_reason, message.resourceId)
        assertEquals(listOf<Any>("io boom"), message.args)
        f.cleaner.failure = null

        f.viewModel.cleanCache()
        message = f.viewModel.state.value.message!!
        assertEquals(R.string.msg_cache_cleaned, message.resourceId)
        assertEquals(listOf<Any>(2, Formatters.formatBytes(2048L)), message.args)

        f.cleaner.cacheResult = CleanResult(2, 2048L, listOf("失败项"))
        f.viewModel.cleanCache()
        message = f.viewModel.state.value.message!!
        assertEquals(R.string.msg_cache_cleaned_with_failures, message.resourceId)
        assertEquals(listOf<Any>(2, Formatters.formatBytes(2048L), 1), message.args)

        f.cleaner.cacheResult = CleanResult(0, 0L, listOf("缓存目录不可写"))
        f.viewModel.cleanCache()
        message = f.viewModel.state.value.message!!
        assertEquals(R.string.msg_cleanup_failed_reason, message.resourceId)
        assertEquals(listOf<Any>("缓存目录不可写"), message.args)

        f.cleaner.cacheResult = CleanResult(0, 0L, emptyList())
        f.viewModel.cleanCache()
        message = f.viewModel.state.value.message!!
        assertEquals(R.string.msg_no_cache, message.resourceId)
        assertTrue(message.args.isEmpty())

        f.viewModel.cleanEmptyDirs()
        message = f.viewModel.state.value.message!!
        assertEquals(R.string.msg_empty_dirs_removed, message.resourceId)
        assertEquals(listOf<Any>(1), message.args)

        f.cleaner.emptyResult = CleanResult(1, 0L, listOf("失败项"))
        f.viewModel.cleanEmptyDirs()
        message = f.viewModel.state.value.message!!
        assertEquals(R.string.msg_empty_dirs_removed_with_failures, message.resourceId)
        assertEquals(listOf<Any>(1, 1), message.args)

        f.cleaner.emptyResult = CleanResult(0, 0L, emptyList())
        f.viewModel.cleanEmptyDirs()
        message = f.viewModel.state.value.message!!
        assertEquals(R.string.msg_no_empty_dirs, message.resourceId)
        assertTrue(message.args.isEmpty())

        f.cleaner.failure = IllegalStateException("")
        f.viewModel.cleanEmptyDirs()
        message = f.viewModel.state.value.message!!
        assertEquals(R.string.msg_cleanup_failed_unknown, message.resourceId)
        assertTrue(message.args.isEmpty())
    }

    @Test
    fun saveFailureMessagesCarryResourceMetadata() {
        val f = fixture(initialHistory = listOf(CleanupRecord(CleanupKind.CACHE, 1_000L, 1, 10L)))
        f.settings.saveFailure = IllegalStateException("磁盘已满")
        f.viewModel.setThemeMode(ThemeMode.DARK)
        var message = f.viewModel.state.value.message!!
        assertEquals(R.string.msg_settings_save_failed_reason, message.resourceId)
        assertEquals(listOf<Any>("磁盘已满"), message.args)

        f.settings.saveFailure = IllegalStateException("  ")
        f.viewModel.setThemeMode(ThemeMode.LIGHT)
        message = f.viewModel.state.value.message!!
        assertEquals(R.string.msg_settings_save_failed_unknown, message.resourceId)
        assertTrue(message.args.isEmpty())

        f.history.saveFailure = IllegalStateException("写入失败")
        f.viewModel.clearCleanupHistory()
        message = f.viewModel.state.value.message!!
        assertEquals(R.string.msg_cleanup_history_save_failed_reason, message.resourceId)
        assertEquals(listOf<Any>("写入失败"), message.args)

        val second = fixture(initialHistory = listOf(CleanupRecord(CleanupKind.CACHE, 1_000L, 1, 10L)))
        second.history.saveFailure = IllegalStateException("")
        second.viewModel.clearCleanupHistory()
        message = second.viewModel.state.value.message!!
        assertEquals(R.string.msg_cleanup_history_save_failed_unknown, message.resourceId)
        assertTrue(message.args.isEmpty())
    }

    @Test
    fun stateErrorFallbackExposesResourceIdOnlyForBlankMessages() {
        val f = fixture(initialMode = StorageAccessMode.ALL_FILES)

        f.device.failure = IllegalStateException("  ")
        f.viewModel.refreshOverview()
        assertEquals(R.string.error_device_status, f.viewModel.state.value.overview.errorResId)
        f.device.failure = IllegalStateException("电量读取失败")
        f.viewModel.refreshOverview()
        assertNull(f.viewModel.state.value.overview.errorResId)
        f.device.failure = null
        f.viewModel.refreshOverview()
        assertNull(f.viewModel.state.value.overview.errorResId)
        assertNull(f.viewModel.state.value.overview.error)

        f.apps.failure = IllegalStateException("")
        f.viewModel.refreshApps()
        assertEquals(R.string.error_load_apps, f.viewModel.state.value.apps.errorResId)
        f.apps.failure = IllegalStateException("解析包信息失败")
        f.viewModel.refreshApps()
        assertNull(f.viewModel.state.value.apps.errorResId)
        f.apps.failure = null
        f.viewModel.refreshApps()
        assertNull(f.viewModel.state.value.apps.errorResId)

        f.scanner.failure = IllegalStateException(" ")
        f.viewModel.startScan()
        assertEquals(R.string.error_scan_failed, f.viewModel.state.value.scan.errorResId)
        f.scanner.failure = IllegalStateException("目录无法读取")
        f.viewModel.startScan()
        assertNull(f.viewModel.state.value.scan.errorResId)
        f.scanner.failure = null
        f.viewModel.startScan()
        assertNull(f.viewModel.state.value.scan.errorResId)
    }

    private fun trashEntry(
        id: String,
        name: String,
        sizeBytes: Long = 2048L,
    ) = TrashEntry(
        id = id,
        kind = TrashEntryKind.FILE,
        originalPath = "/storage/emulated/0/Download/$name",
        rootPath = "/storage/emulated/0",
        name = name,
        sizeBytes = sizeBytes,
        fileCount = 1,
        deletedAtMillis = 1_700_000_000_000L,
    )

    @Test
    fun trashEntriesAreLoadedOnInitWithoutMessages() {
        val entry = trashEntry("t1", "a.bin")
        val f = fixture(initialTrash = listOf(entry))
        val state = f.viewModel.state.value
        assertEquals(listOf(entry), state.trashEntries)
        assertEquals(1, state.trashCount)
        assertEquals(2048L, state.trashBytes)
        assertNull(state.message)
    }

    @Test
    fun trashLoadFailureKeepsEmptyListWithoutMessages() {
        val f = fixture(initialTrash = listOf(trashEntry("t1", "a.bin")))
        f.bin.entriesFailure = IllegalStateException("读取失败")
        f.viewModel.refreshTrash()
        assertTrue(f.viewModel.state.value.trashEntries.isEmpty())
        assertNull(f.viewModel.state.value.message)
    }

    @Test
    fun cleanupSelectionTogglesSelectsByKindAndPrunesAfterRescan() {
        val f = fixture(initialMode = StorageAccessMode.ALL_FILES)
        f.viewModel.startScan()
        val items = f.viewModel.state.value.cleanupItems
        val fileId = items.first { it.kind == CleanupItemKind.FILE }.id
        val emptyId = items.first { it.kind == CleanupItemKind.EMPTY_DIR }.id
        val cacheId = items.first { it.kind == CleanupItemKind.CACHE_DIR }.id

        f.viewModel.toggleCleanupSelection(fileId)
        f.viewModel.toggleCleanupSelection(emptyId)
        assertEquals(setOf(fileId, emptyId), f.viewModel.state.value.selectedCleanupIds)
        assertEquals(2, f.viewModel.state.value.selectedItems.size)

        f.viewModel.toggleCleanupSelection(emptyId)
        assertEquals(setOf(fileId), f.viewModel.state.value.selectedCleanupIds)

        f.viewModel.selectAllCleanupItems(CleanupItemKind.CACHE_DIR)
        assertEquals(setOf(fileId, cacheId), f.viewModel.state.value.selectedCleanupIds)

        f.viewModel.selectAllCleanupItems()
        assertEquals(setOf(fileId, cacheId, emptyId), f.viewModel.state.value.selectedCleanupIds)

        // 重扫后空文件夹已不存在，勾选应自动丢弃。
        f.scanner.result = sampleScan.copy(emptyDirs = emptyList())
        f.viewModel.startScan()
        assertEquals(setOf(fileId, cacheId), f.viewModel.state.value.selectedCleanupIds)

        f.viewModel.clearCleanupSelection()
        assertTrue(f.viewModel.state.value.selectedCleanupIds.isEmpty())
    }

    @Test
    fun selectedCleanupCleansCacheAndMovesReversibleItemsToTrash() {
        val f = fixture(initialMode = StorageAccessMode.ALL_FILES, now = 1_700_000_500_000L)
        f.viewModel.startScan()
        f.viewModel.selectAllCleanupItems()
        val scansBefore = f.scanner.calls

        f.viewModel.runSelectedCleanup()

        val state = f.viewModel.state.value
        val outcome = assertNotNull(state.cleanupOutcome)
        assertEquals(3, outcome.totalCount)
        assertEquals(1, outcome.removedCount)
        assertEquals(2, outcome.trashedCount)
        assertEquals(0, outcome.failedCount)
        assertEquals(2048L, outcome.freedBytes)
        assertEquals(1, f.cleaner.cacheCalls)
        assertEquals(2, f.bin.moved.size)
        assertTrue(f.bin.moved.none { it.kind == CleanupItemKind.CACHE_DIR })
        assertTrue(state.selectedCleanupIds.isEmpty())
        assertEquals(2, state.trashEntries.size)
        assertEquals(CleanupKind.MIXED, state.cleanupHistory.first().kind)
        assertEquals(3, state.cleanupHistory.first().removedItems)
        assertEquals(2048L, state.cleanupHistory.first().freedBytes)
        val message = state.message!!
        assertEquals(R.string.msg_cleanup_selected_done, message.resourceId)
        assertEquals(listOf<Any>(3, Formatters.formatBytes(2048L)), message.args)
        assertFalse(message.isError)
        assertEquals(scansBefore + 1, f.scanner.calls)
    }

    @Test
    fun selectedCleanupGroupsCacheItemsByRootAndTrashesCardFilesWithOwningRoot() {
        val primaryCache = CacheSuggestion("/storage/emulated/0/Download/cache", "cache", 4096L, 2)
        val cardCache = CacheSuggestion("$cardRoot/Android/cache", "cache", 1024L, 1)
        val cardFile = cardFileRecord("DCIM/big.jpg", "big.jpg", sizeBytes = 70L * 1024 * 1024)
        val f = fixture(initialMode = StorageAccessMode.ALL_FILES)
        f.scanner.result = multiVolumeScan().copy(
            cacheDirs = listOf(primaryCache, cardCache),
            largeFiles = listOf(sampleFile, cardFile),
            files = listOf(sampleFile, cardFile),
            emptyDirs = emptyList(),
        )
        f.viewModel.startScan()
        f.viewModel.selectAllCleanupItems()

        f.viewModel.runSelectedCleanup()

        val outcome = assertNotNull(f.viewModel.state.value.cleanupOutcome)
        assertEquals(2, f.cleaner.cacheCalls)
        assertEquals(listOf("/storage/emulated/0", cardRoot), f.cleaner.cacheRoots)
        assertEquals(
            listOf(listOf(primaryCache.path), listOf(cardCache.path)),
            f.cleaner.cacheBatches,
        )
        assertEquals(listOf("/storage/emulated/0", cardRoot), f.bin.movedRoots)
        assertEquals(listOf(sampleFile.path, cardFile.path), f.bin.moved.map { it.path })
        assertEquals(4, outcome.totalCount)
        assertEquals(2, outcome.removedCount)
        assertEquals(2, outcome.trashedCount)
        assertEquals(0, outcome.failedCount)
        assertEquals(4096L, outcome.freedBytes)
    }

    @Test
    fun selectedCleanupMarksFailedCardCacheItemsWhenCardRootThrows() {
        val primaryCache = CacheSuggestion("/storage/emulated/0/Download/cache", "cache", 4096L, 2)
        val cardCache = CacheSuggestion("$cardRoot/Android/cache", "cache", 1024L, 1)
        val f = fixture(initialMode = StorageAccessMode.ALL_FILES)
        f.scanner.result = multiVolumeScan().copy(
            cacheDirs = listOf(primaryCache, cardCache),
            emptyDirs = emptyList(),
            largeFiles = emptyList(),
            files = emptyList(),
        )
        f.viewModel.startScan()
        f.viewModel.selectAllCleanupItems()
        f.cleaner.failRootFor = cardRoot
        f.cleaner.rootFailure = IllegalStateException("外置存储卡已移除")

        f.viewModel.runSelectedCleanup()

        val state = f.viewModel.state.value
        val outcome = assertNotNull(state.cleanupOutcome)
        assertEquals(2, outcome.totalCount)
        assertEquals(1, outcome.removedCount)
        assertEquals(1, outcome.failedCount)
        assertEquals(2048L, outcome.freedBytes)
        val failedId = CleanupPlanner.itemId(CleanupItemKind.CACHE_DIR, cardCache.path)
        val failed = outcome.itemResults.single { it.itemId == failedId }
        assertEquals(CleanItemStatus.FAILED, failed.status)
        assertEquals("外置存储卡已移除", failed.detail)
        val message = assertNotNull(state.message)
        assertEquals(R.string.msg_cleanup_selected_partial, message.resourceId)
        assertEquals(listOf<Any>(1, Formatters.formatBytes(2048L), 1), message.args)
    }

    @Test
    fun selectedCleanupReportsPerItemFailuresAndKeepsOutcome() {
        val f = fixture(initialMode = StorageAccessMode.ALL_FILES)
        f.viewModel.startScan()
        val fileId = f.viewModel.state.value.cleanupItems.first { it.kind == CleanupItemKind.FILE }.id
        f.viewModel.toggleCleanupSelection(fileId)
        f.bin.moveFailure = TrashFailureReason.PROTECTED_PATH

        f.viewModel.runSelectedCleanup()

        val state = f.viewModel.state.value
        val outcome = assertNotNull(state.cleanupOutcome)
        assertEquals(1, outcome.totalCount)
        assertEquals(0, outcome.handledCount)
        assertEquals(1, outcome.failedCount)
        assertTrue(outcome.hasFailures)
        assertEquals(TrashFailureReason.PROTECTED_PATH, outcome.itemResults.single().failureReason)
        assertEquals(TrashFailureReason.PROTECTED_PATH.label, outcome.itemResults.single().detail)
        assertEquals(0L, outcome.freedBytes)
        assertTrue(state.cleanupHistory.isEmpty())
        assertEquals(0, f.cleaner.cacheCalls)
        val message = state.message!!
        assertTrue(message.isError)
        assertEquals(R.string.msg_cleanup_failed_reason, message.resourceId)
        assertEquals(listOf<Any>(TrashFailureReason.PROTECTED_PATH.label), message.args)
    }

    @Test
    fun selectedCleanupReportsPartialResultWhenSomeItemsFail() {
        val f = fixture(initialMode = StorageAccessMode.ALL_FILES)
        f.viewModel.startScan()
        f.viewModel.selectAllCleanupItems()
        f.bin.moveFailure = TrashFailureReason.MOVE_FAILED

        f.viewModel.runSelectedCleanup()

        val outcome = assertNotNull(f.viewModel.state.value.cleanupOutcome)
        assertEquals(1, outcome.removedCount)
        assertEquals(0, outcome.trashedCount)
        assertEquals(2, outcome.failedCount)
        assertEquals(2048L, outcome.freedBytes)
        val message = f.viewModel.state.value.message!!
        assertEquals(R.string.msg_cleanup_selected_partial, message.resourceId)
        assertEquals(listOf<Any>(1, Formatters.formatBytes(2048L), 2), message.args)
    }

    @Test
    fun selectedCleanupUsesPerItemResultsFromCleaner() {
        val f = fixture(initialMode = StorageAccessMode.ALL_FILES)
        f.viewModel.startScan()
        val cacheItem = f.viewModel.state.value.cleanupItems.first { it.kind == CleanupItemKind.CACHE_DIR }
        f.viewModel.toggleCleanupSelection(cacheItem.id)
        f.cleaner.cacheResult = CleanResult(0, 0L)
        f.cleaner.cacheItemResults = listOf(
            CleanItemResult(
                itemId = cacheItem.id,
                name = cacheItem.name,
                kind = CleanupItemKind.CACHE_DIR,
                status = CleanItemStatus.SKIPPED,
            ),
        )

        f.viewModel.runSelectedCleanup()

        val outcome = assertNotNull(f.viewModel.state.value.cleanupOutcome)
        assertEquals(1, outcome.skippedCount)
        assertEquals(0, outcome.handledCount)
        assertEquals(R.string.msg_cleanup_selected_nothing, f.viewModel.state.value.message?.resourceId)
    }

    @Test
    fun selectedCleanupWithoutSelectionShowsHintAndDoesNothing() {
        val f = fixture(initialMode = StorageAccessMode.ALL_FILES)
        f.viewModel.startScan()
        f.viewModel.runSelectedCleanup()
        val message = f.viewModel.state.value.message!!
        assertTrue(message.isError)
        assertEquals(R.string.msg_selection_empty, message.resourceId)
        assertEquals(0, f.cleaner.cacheCalls)
        assertTrue(f.bin.moved.isEmpty())
        assertNull(f.viewModel.state.value.cleanupOutcome)
        assertFalse(f.viewModel.state.value.cleaning)
    }

    @Test
    fun selectedCleanupIsIgnoredWhileScanning() {
        val f = fixture(initialMode = StorageAccessMode.ALL_FILES)
        f.viewModel.startScan()
        f.viewModel.selectAllCleanupItems()
        val gate = kotlinx.coroutines.CompletableDeferred<Unit>()
        f.scanner.gate = gate
        f.viewModel.startScan()
        assertTrue(f.viewModel.state.value.scan.scanning)

        f.viewModel.runSelectedCleanup()

        assertEquals(0, f.cleaner.cacheCalls)
        assertTrue(f.bin.moved.isEmpty())
        assertNull(f.viewModel.state.value.cleanupOutcome)
        gate.complete(Unit)
    }

    @Test
    fun dismissCleanupOutcomeAndScanModeResetClearSelection() {
        val f = fixture(initialMode = StorageAccessMode.ALL_FILES)
        f.viewModel.startScan()
        f.viewModel.selectAllCleanupItems()
        f.viewModel.runSelectedCleanup()
        assertNotNull(f.viewModel.state.value.cleanupOutcome)

        f.viewModel.dismissCleanupOutcome()
        assertNull(f.viewModel.state.value.cleanupOutcome)

        f.viewModel.selectAllCleanupItems()
        f.viewModel.setScanMode(ScanMode.STANDARD)
        val state = f.viewModel.state.value
        assertTrue(state.selectedCleanupIds.isEmpty())
        assertNull(state.cleanupOutcome)
    }

    @Test
    fun moveFileToTrashClosesDetailRecordsHistoryAndRefreshesTrash() {
        val f = fixture(initialMode = StorageAccessMode.ALL_FILES)
        f.viewModel.startScan()
        f.viewModel.openRoute(ManagerRoute.FileDetail(sampleFile))

        f.viewModel.moveFileToTrash(sampleFile)

        val state = f.viewModel.state.value
        assertNull(state.route)
        assertEquals(1, f.bin.moved.size)
        assertEquals(sampleFile.path, f.bin.moved.single().path)
        assertEquals(1, state.trashEntries.size)
        assertEquals(CleanupKind.TRASH_MOVE, state.cleanupHistory.first().kind)
        assertEquals(1, state.cleanupHistory.first().removedItems)
        assertEquals(0L, state.cleanupHistory.first().freedBytes)
        val message = state.message!!
        assertEquals(R.string.msg_trash_moved, message.resourceId)
        assertEquals(listOf<Any>("big.zip"), message.args)
        assertTrue(f.cleaner.deleted.isEmpty())
    }

    @Test
    fun moveFileToTrashOnRemovableVolumeUsesOwningRoot() {
        val cardFile = cardFileRecord("DCIM/big.jpg", "big.jpg", sizeBytes = 70L * 1024 * 1024)
        val f = fixture(initialMode = StorageAccessMode.ALL_FILES)
        f.scanner.result = multiVolumeScan().copy(
            largeFiles = listOf(sampleFile, cardFile),
            files = listOf(sampleFile, cardFile),
        )
        f.viewModel.startScan()
        f.viewModel.openRoute(ManagerRoute.FileDetail(cardFile))

        f.viewModel.moveFileToTrash(cardFile)

        val state = f.viewModel.state.value
        assertNull(state.route)
        assertEquals(listOf(cardRoot), f.bin.movedRoots)
        val entry = state.trashEntries.single()
        assertEquals(cardRoot, entry.rootPath)
        assertEquals(cardFile.path, entry.originalPath)
    }

    @Test
    fun moveFileToTrashFailureCarriesLocalizedReason() {
        val f = fixture(initialMode = StorageAccessMode.ALL_FILES)
        f.viewModel.startScan()
        f.viewModel.openRoute(ManagerRoute.FileDetail(sampleFile))
        f.bin.moveFailure = TrashFailureReason.SYMLINK

        f.viewModel.moveFileToTrash(sampleFile)

        val state = f.viewModel.state.value
        assertEquals(ManagerRoute.FileDetail(sampleFile), state.route)
        assertTrue(state.cleanupHistory.isEmpty())
        val message = state.message!!
        assertTrue(message.isError)
        assertEquals(R.string.msg_trash_move_failed, message.resourceId)
        assertEquals(R.string.trash_fail_symlink, message.reasonResId)
        assertTrue(message.text.contains(TrashFailureReason.SYMLINK.label))
    }

    @Test
    fun restoreTrashEntryRemovesItFromListAndRescans() {
        val entry = trashEntry("t1", "a.bin")
        val f = fixture(initialMode = StorageAccessMode.ALL_FILES, initialTrash = listOf(entry))
        val scansBefore = f.scanner.calls

        f.viewModel.restoreTrashEntry(entry)

        val state = f.viewModel.state.value
        assertTrue(state.trashEntries.isEmpty())
        assertFalse(state.trashBusy)
        assertTrue(state.cleanupHistory.isEmpty())
        val message = state.message!!
        assertEquals(R.string.msg_trash_restore_done, message.resourceId)
        assertEquals(listOf<Any>("a.bin"), message.args)
        assertEquals(scansBefore + 1, f.scanner.calls)
    }

    @Test
    fun restoreTrashEntryFailureCarriesLocalizedReason() {
        val entry = trashEntry("t1", "a.bin")
        val f = fixture(initialMode = StorageAccessMode.ALL_FILES, initialTrash = listOf(entry))
        f.bin.restoreResult = TrashActionResult(
            failures = listOf(TrashFailure(entry.id, entry.name, TrashFailureReason.ORIGINAL_EXISTS)),
        )

        f.viewModel.restoreTrashEntry(entry)

        val message = f.viewModel.state.value.message!!
        assertTrue(message.isError)
        assertEquals(R.string.msg_trash_restore_failed, message.resourceId)
        assertEquals(R.string.trash_fail_original_exists, message.reasonResId)
        assertEquals(listOf(entry), f.viewModel.state.value.trashEntries)
    }

    @Test
    fun purgeTrashEntryDeletesSingleEntryAndRecordsHistory() {
        val entry = trashEntry("t1", "a.bin", 512L)
        val f = fixture(initialMode = StorageAccessMode.ALL_FILES, initialTrash = listOf(entry))

        f.viewModel.purgeTrashEntry(entry)

        val state = f.viewModel.state.value
        assertTrue(state.trashEntries.isEmpty())
        assertEquals(CleanupKind.TRASH_PURGE, state.cleanupHistory.first().kind)
        assertEquals(512L, state.cleanupHistory.first().freedBytes)
        val message = state.message!!
        assertEquals(R.string.msg_trash_purged, message.resourceId)
        assertEquals(listOf<Any>("a.bin", Formatters.formatBytes(512L)), message.args)
    }

    @Test
    fun emptyTrashPurgesEverythingAndRecordsFreedBytes() {
        val first = trashEntry("t1", "a.bin", 1024L)
        val second = trashEntry("t2", "b.bin", 2048L)
        val f = fixture(initialMode = StorageAccessMode.ALL_FILES, initialTrash = listOf(first, second))

        f.viewModel.emptyTrash()

        val state = f.viewModel.state.value
        assertTrue(state.trashEntries.isEmpty())
        assertFalse(state.trashBusy)
        assertEquals(CleanupKind.TRASH_PURGE, state.cleanupHistory.first().kind)
        assertEquals(2, state.cleanupHistory.first().removedItems)
        assertEquals(3072L, state.cleanupHistory.first().freedBytes)
        val message = state.message!!
        assertEquals(R.string.msg_trash_empty_done, message.resourceId)
        assertEquals(listOf<Any>(Formatters.formatBytes(3072L)), message.args)
    }

    @Test
    fun emptyTrashFailureCarriesLocalizedReasonAndKeepsEntries() {
        val entry = trashEntry("t1", "a.bin")
        val f = fixture(initialMode = StorageAccessMode.ALL_FILES, initialTrash = listOf(entry))
        f.bin.purgeResult = TrashActionResult(
            failures = listOf(TrashFailure(entry.id, entry.name, TrashFailureReason.PURGE_FAILED)),
        )

        f.viewModel.emptyTrash()

        val state = f.viewModel.state.value
        assertTrue(state.cleanupHistory.isEmpty())
        val message = state.message!!
        assertTrue(message.isError)
        assertEquals(R.string.msg_trash_empty_failed, message.resourceId)
        assertEquals(R.string.trash_fail_purge, message.reasonResId)
    }

    @Test
    fun emptyTrashReportsPartialResultWhenSomeEntriesCannotBeDeleted() {
        val first = trashEntry("t1", "a.bin", 1024L)
        val second = trashEntry("t2", "b.bin", 2048L)
        val f = fixture(initialMode = StorageAccessMode.ALL_FILES, initialTrash = listOf(first, second))
        f.bin.purgeResult = TrashActionResult(
            succeeded = 1,
            freedBytes = 1024L,
            failures = listOf(TrashFailure(second.id, second.name, TrashFailureReason.PURGE_FAILED)),
        )

        f.viewModel.emptyTrash()

        val message = f.viewModel.state.value.message!!
        assertEquals(R.string.msg_trash_purge_partial, message.resourceId)
        assertEquals(listOf<Any>(1, Formatters.formatBytes(1024L), 1), message.args)
    }

    @Test
    fun emptyTrashDoesNothingWhenTrashIsEmpty() {
        val f = fixture(initialMode = StorageAccessMode.ALL_FILES)
        f.viewModel.emptyTrash()
        assertNull(f.viewModel.state.value.message)
        assertFalse(f.viewModel.state.value.trashBusy)
    }

    private fun dupFile(path: String, size: Long = 4_096L) = FileRecord(
        path = path,
        name = path.substringAfterLast('/'),
        sizeBytes = size,
        lastModified = 1_700_000_000_000L,
        category = StorageCategory.OTHER,
    )

    @Test
    fun findDuplicatesGroupsSameSizeFilesByDigestAndExplainsSavings() {
        val first = dupFile("/storage/emulated/0/Download/a.zip")
        val copy = dupFile("/storage/emulated/0/Download/copy/a.zip")
        val other = dupFile("/storage/emulated/0/Download/b.zip")
        val unique = dupFile("/storage/emulated/0/Documents/only.txt", 100L)
        val f = fixture(initialMode = StorageAccessMode.ALL_FILES)
        f.scanner.result = sampleScan.copy(files = listOf(first, copy, other, unique))
        f.viewModel.startScan()
        f.hasher.digests = mapOf(
            first.path to "aaa",
            copy.path to " aaa ",
            other.path to "bbb",
        )

        f.viewModel.findDuplicates()

        val duplicates = f.viewModel.state.value.duplicates
        assertFalse(duplicates.scanning)
        assertTrue(duplicates.hasSearched)
        assertNull(duplicates.error)
        assertEquals(1, f.hasher.calls)
        // 只把同大小且至少两份的文件交给哈希器，唯一大小文件不读取内容。
        assertEquals(listOf(first.path, other.path, copy.path), f.hasher.requested.single())
        assertEquals(1, duplicates.groups.size)
        val group = duplicates.groups.single()
        assertEquals(4_096L, group.sizeBytes)
        assertEquals(listOf(first.path, copy.path), group.files.map { it.path })
        assertEquals(4_096L, group.wastedBytes)
        assertEquals(2, duplicates.totalFiles)
        assertEquals(4_096L, duplicates.wastedBytes)
    }

    @Test
    fun findDuplicatesSkipsHashingWhenNoSameSizeCandidatesExist() {
        val f = fixture(initialMode = StorageAccessMode.ALL_FILES)
        f.scanner.result = sampleScan.copy(
            files = listOf(dupFile("/storage/emulated/0/Documents/only.txt", 100L)),
        )
        f.viewModel.startScan()
        f.viewModel.findDuplicates()

        assertEquals(0, f.hasher.calls)
        val duplicates = f.viewModel.state.value.duplicates
        assertTrue(duplicates.hasSearched)
        assertTrue(duplicates.groups.isEmpty())
        assertNull(duplicates.error)
    }

    @Test
    fun findDuplicatesFailureFallsBackToLocalizedError() {
        val first = dupFile("/storage/emulated/0/Download/a.zip")
        val copy = dupFile("/storage/emulated/0/Download/copy/a.zip")
        val f = fixture(initialMode = StorageAccessMode.ALL_FILES)
        f.scanner.result = sampleScan.copy(files = listOf(first, copy))
        f.viewModel.startScan()
        f.hasher.failure = IllegalStateException("")

        f.viewModel.findDuplicates()

        val duplicates = f.viewModel.state.value.duplicates
        assertFalse(duplicates.scanning)
        assertTrue(duplicates.groups.isEmpty())
        assertEquals("重复文件查找失败", duplicates.error)
        assertEquals(R.string.error_duplicate_scan_failed, duplicates.errorResId)
    }

    @Test
    fun startingNewScanClearsDuplicateResults() {
        val first = dupFile("/storage/emulated/0/Download/a.zip")
        val copy = dupFile("/storage/emulated/0/Download/copy/a.zip")
        val f = fixture(initialMode = StorageAccessMode.ALL_FILES)
        f.scanner.result = sampleScan.copy(files = listOf(first, copy))
        f.viewModel.startScan()
        f.hasher.digests = mapOf(first.path to "same", copy.path to "same")
        f.viewModel.findDuplicates()
        assertEquals(1, f.viewModel.state.value.duplicates.groups.size)

        f.viewModel.startScan()

        val duplicates = f.viewModel.state.value.duplicates
        assertFalse(duplicates.hasSearched)
        assertTrue(duplicates.groups.isEmpty())
        assertFalse(f.viewModel.state.value.scan.scanning)
    }

    @Test
    fun ignoreCleanupItemHidesSuggestionPersistsAndDropsSelection() {
        val f = fixture()
        f.viewModel.startScan()
        val target = f.viewModel.state.value.cleanupItems.first { it.kind == CleanupItemKind.CACHE_DIR }
        f.viewModel.toggleCleanupSelection(target.id)
        assertEquals(3, f.viewModel.state.value.cleanupItems.size)
        assertEquals(setOf(target.id), f.viewModel.state.value.selectedCleanupIds)

        f.viewModel.ignoreCleanupItem(target.path)

        val state = f.viewModel.state.value
        assertEquals(listOf(target.path), state.ignoredPaths)
        assertEquals(2, state.cleanupItems.size)
        assertTrue(state.cleanupItems.none { it.id == target.id })
        assertTrue(state.selectedCleanupIds.isEmpty())
        assertEquals(listOf(target.path), f.ignore.stored)
        assertEquals(1, f.ignore.saveCount)
        assertEquals(R.string.msg_ignore_added, state.message?.resourceId)
        assertEquals(listOf(target.path), state.message?.args)

        // 重复忽略同一路径不重复保存，也不改变提示序号。
        val messageId = state.message?.id
        f.viewModel.ignoreCleanupItem(target.path)
        assertEquals(messageId, f.viewModel.state.value.message?.id)
        assertEquals(1, f.ignore.saveCount)

        // 重新扫描后忽略项仍然隐藏。
        f.viewModel.startScan()
        assertEquals(2, f.viewModel.state.value.cleanupItems.size)
    }

    @Test
    fun removeIgnoredPathRestoresSuggestionAndPersists() {
        val f = fixture()
        f.viewModel.startScan()
        val target = f.viewModel.state.value.cleanupItems.first { it.kind == CleanupItemKind.EMPTY_DIR }
        f.viewModel.ignoreCleanupItem(target.path)
        assertEquals(2, f.viewModel.state.value.cleanupItems.size)

        f.viewModel.removeIgnoredPath(target.path)

        val state = f.viewModel.state.value
        assertTrue(state.ignoredPaths.isEmpty())
        assertEquals(3, state.cleanupItems.size)
        assertTrue(f.ignore.stored.isEmpty())
        assertEquals(2, f.ignore.saveCount)
        assertEquals(R.string.msg_ignore_removed, state.message?.resourceId)

        // 不在名单里的路径移除时无提示、不再保存。
        val messageId = state.message?.id
        f.viewModel.removeIgnoredPath("/storage/emulated/0/not-there")
        assertEquals(messageId, f.viewModel.state.value.message?.id)
        assertEquals(2, f.ignore.saveCount)
    }

    @Test
    fun ignoredPathsLoadedOnInitHideSuggestionsInCachedScan() {
        val ignored = "/storage/emulated/0/Download"
        val f = fixture(initialIgnored = listOf(ignored), initialCached = sampleScan)

        val state = f.viewModel.state.value
        assertEquals(listOf(ignored), state.ignoredPaths)
        // Download 下的缓存目录与大文件都被隐藏，只剩空文件夹建议。
        assertEquals(listOf(CleanupItemKind.EMPTY_DIR), state.cleanupItems.map { it.kind })
        assertTrue(state.scan.fromCache)
    }

    @Test
    fun ignoreListSaveFailureShowsLocalizedError() {
        val f = fixture()
        f.viewModel.startScan()
        val target = f.viewModel.state.value.cleanupItems.first()
        f.ignore.saveFailure = IllegalStateException("")

        f.viewModel.ignoreCleanupItem(target.path)

        val state = f.viewModel.state.value
        assertEquals(listOf(target.path), state.ignoredPaths)
        assertTrue(state.cleanupItems.none { it.id == target.id })
        val message = state.message
        assertNotNull(message)
        assertTrue(message.isError)
        assertEquals("忽略名单保存失败：未知错误", message.text)
        assertEquals(R.string.msg_ignore_save_failed_unknown, message.resourceId)
    }
}
