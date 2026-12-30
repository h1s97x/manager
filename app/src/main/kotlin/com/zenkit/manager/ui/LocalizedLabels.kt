package com.zenkit.manager.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.zenkit.manager.R
import com.zenkit.manager.domain.Formatters
import com.zenkit.manager.domain.StorageAccessMode
import com.zenkit.manager.domain.model.AppFilter
import com.zenkit.manager.domain.model.AppSort
import com.zenkit.manager.domain.model.BatteryState
import com.zenkit.manager.domain.model.CleanupKind
import com.zenkit.manager.domain.model.ScanMode
import com.zenkit.manager.domain.model.StorageCategory
import com.zenkit.manager.domain.model.ThemeMode

@Composable
fun tabLabel(tab: ManagerTab): String = stringResource(
    when (tab) {
        ManagerTab.HOME -> R.string.tab_home
        ManagerTab.STORAGE -> R.string.tab_storage
        ManagerTab.APPS -> R.string.tab_apps
        ManagerTab.SETTINGS -> R.string.tab_settings
    },
)

@Composable
fun categoryLabel(category: StorageCategory): String = stringResource(
    when (category) {
        StorageCategory.IMAGES -> R.string.category_images
        StorageCategory.VIDEOS -> R.string.category_videos
        StorageCategory.AUDIOS -> R.string.category_audios
        StorageCategory.DOCUMENTS -> R.string.category_documents
        StorageCategory.PACKAGES -> R.string.category_packages
        StorageCategory.OTHER -> R.string.category_other
    },
)

@Composable
fun appSortLabel(sort: AppSort): String = stringResource(
    when (sort) {
        AppSort.SIZE_DESC -> R.string.sort_size_desc
        AppSort.NAME -> R.string.sort_name
        AppSort.INSTALL_TIME_DESC -> R.string.sort_install_time_desc
    },
)

@Composable
fun appFilterLabel(filter: AppFilter): String = stringResource(
    when (filter) {
        AppFilter.ALL -> R.string.filter_all
        AppFilter.USER -> R.string.filter_user
        AppFilter.SYSTEM -> R.string.filter_system
    },
)

@Composable
fun batteryStateLabel(state: BatteryState): String = stringResource(
    when (state) {
        BatteryState.CHARGING -> R.string.battery_charging
        BatteryState.DISCHARGING -> R.string.battery_discharging
        BatteryState.FULL -> R.string.battery_full
        BatteryState.NOT_CHARGING -> R.string.battery_not_charging
        BatteryState.UNKNOWN -> R.string.battery_unknown
    },
)

@Composable
fun cleanupKindLabel(kind: CleanupKind): String = stringResource(
    when (kind) {
        CleanupKind.FILE_DELETE -> R.string.cleanup_kind_file_delete
        CleanupKind.CACHE -> R.string.cleanup_kind_cache
        CleanupKind.EMPTY_DIRS -> R.string.cleanup_kind_empty_dirs
        CleanupKind.TRASH_MOVE -> R.string.cleanup_kind_trash_move
        CleanupKind.TRASH_PURGE -> R.string.cleanup_kind_trash_purge
        CleanupKind.MIXED -> R.string.cleanup_kind_mixed
    },
)

@Composable
fun themeModeLabel(mode: ThemeMode): String = stringResource(
    when (mode) {
        ThemeMode.SYSTEM -> R.string.theme_system
        ThemeMode.LIGHT -> R.string.theme_light
        ThemeMode.DARK -> R.string.theme_dark
    },
)

@Composable
fun scanModeLabel(mode: ScanMode): String = stringResource(
    when (mode) {
        ScanMode.STANDARD -> R.string.scan_mode_standard
        ScanMode.ENHANCED -> R.string.scan_mode_enhanced
    },
)

@Composable
fun accessModeLabel(mode: StorageAccessMode): String = stringResource(
    when (mode) {
        StorageAccessMode.NONE -> R.string.access_mode_none
        StorageAccessMode.LEGACY -> R.string.access_mode_legacy
        StorageAccessMode.ALL_FILES -> R.string.access_mode_all_files
    },
)

/** 错误态优先使用本地化默认文案，其次展示底层异常正文。 */
@Composable
fun localizedError(error: String?, errorResId: Int?): String =
    if (errorResId != null) stringResource(errorResId) else error.orEmpty()

/** 时间戳为 0 或非法时使用本地化的「未知」占位文案。 */
@Composable
fun localizedDateTime(millis: Long): String =
    Formatters.formatDateTime(millis, unknown = stringResource(R.string.common_unknown))

@Composable
fun localizedDate(millis: Long): String =
    Formatters.formatDate(millis, unknown = stringResource(R.string.common_unknown))
