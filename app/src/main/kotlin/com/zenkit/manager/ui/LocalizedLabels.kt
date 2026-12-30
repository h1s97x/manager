package com.zenkit.manager.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.zenkit.manager.R
import com.zenkit.manager.domain.Formatters
import com.zenkit.manager.domain.StorageAccessMode
import com.zenkit.manager.domain.model.AppFilter
import com.zenkit.manager.domain.model.AppSort
import com.zenkit.manager.domain.model.BatteryState
import com.zenkit.manager.domain.model.CleanItemStatus
import com.zenkit.manager.domain.model.CleanupItemKind
import com.zenkit.manager.domain.model.CleanupKind
import com.zenkit.manager.domain.model.CleanupReason
import com.zenkit.manager.domain.model.ScanMode
import com.zenkit.manager.domain.model.StorageCategory
import com.zenkit.manager.domain.model.ThemeMode
import com.zenkit.manager.domain.model.TrashFailureReason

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
        AppSort.CACHE_DESC -> R.string.sort_cache_desc
        AppSort.DATA_DESC -> R.string.sort_data_desc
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

/** 清理建议类别（分类查看用）。 */
@Composable
fun cleanupItemKindLabel(kind: CleanupItemKind): String = stringResource(
    when (kind) {
        CleanupItemKind.CACHE_DIR -> R.string.cleanup_item_kind_cache_dir
        CleanupItemKind.EMPTY_DIR -> R.string.cleanup_item_kind_empty_dir
        CleanupItemKind.FILE -> R.string.cleanup_item_kind_file
    },
)

/** 「为什么判定可清」的本地化解释。 */
@Composable
fun cleanupReasonLabel(reason: CleanupReason): String = stringResource(
    when (reason) {
        CleanupReason.OWN_APP_CACHE -> R.string.cleanup_reason_own_app_cache
        CleanupReason.CACHE_DIR_NAME -> R.string.cleanup_reason_cache_dir_name
        CleanupReason.EMPTY_DIRECTORY -> R.string.cleanup_reason_empty_directory
        CleanupReason.LARGE_FILE -> R.string.cleanup_reason_large_file
        CleanupReason.INSTALL_PACKAGE -> R.string.cleanup_reason_install_package
        CleanupReason.USER_SELECTED -> R.string.cleanup_reason_user_selected
    },
)

/** 单条建议的执行结果标签。 */
@Composable
fun cleanItemStatusLabel(status: CleanItemStatus): String = stringResource(
    when (status) {
        CleanItemStatus.REMOVED -> R.string.cleanup_status_removed
        CleanItemStatus.MOVED_TO_TRASH -> R.string.cleanup_status_trashed
        CleanItemStatus.SKIPPED -> R.string.cleanup_status_skipped
        CleanItemStatus.FAILED -> R.string.cleanup_status_failed
    },
)

/** 回收站失败原因对应的资源 id；非 Composable，供 ViewModel 写入消息后由界面本地化。 */
fun trashFailureResId(reason: TrashFailureReason): Int = when (reason) {
    TrashFailureReason.TRASH_UNAVAILABLE -> R.string.trash_fail_unavailable
    TrashFailureReason.INVALID_PATH -> R.string.trash_fail_invalid_path
    TrashFailureReason.PROTECTED_PATH -> R.string.trash_fail_protected
    TrashFailureReason.INSIDE_TRASH -> R.string.trash_fail_inside_trash
    TrashFailureReason.SYMLINK -> R.string.trash_fail_symlink
    TrashFailureReason.MISSING -> R.string.trash_fail_missing
    TrashFailureReason.WRONG_TYPE -> R.string.trash_fail_wrong_type
    TrashFailureReason.NOT_EMPTY -> R.string.trash_fail_not_empty
    TrashFailureReason.UNSUPPORTED_KIND -> R.string.trash_fail_unsupported
    TrashFailureReason.MOVE_FAILED -> R.string.trash_fail_move
    TrashFailureReason.ORIGINAL_EXISTS -> R.string.trash_fail_original_exists
    TrashFailureReason.RESTORE_FAILED -> R.string.trash_fail_restore
    TrashFailureReason.PURGE_FAILED -> R.string.trash_fail_purge
    TrashFailureReason.MANIFEST_FAILED -> R.string.trash_fail_manifest
    TrashFailureReason.UNREADABLE -> R.string.trash_fail_unreadable
}

@Composable
fun trashFailureLabel(reason: TrashFailureReason): String = stringResource(trashFailureResId(reason))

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
