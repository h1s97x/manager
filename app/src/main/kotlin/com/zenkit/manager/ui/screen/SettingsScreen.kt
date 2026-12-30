package com.zenkit.manager.ui.screen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zenkit.manager.BuildConfig
import com.zenkit.manager.R
import com.zenkit.manager.domain.Formatters
import com.zenkit.manager.domain.StorageAccessMode
import com.zenkit.manager.domain.model.CleanupRecord
import com.zenkit.manager.domain.model.ScanMode
import com.zenkit.manager.domain.model.ThemeMode
import com.zenkit.manager.ui.ManagerTab
import com.zenkit.manager.ui.ManagerUiState
import com.zenkit.manager.ui.ManagerViewModel
import com.zenkit.manager.ui.accessModeLabel
import com.zenkit.manager.ui.cleanupKindLabel
import com.zenkit.manager.ui.components.ConfirmDialog
import com.zenkit.manager.ui.components.IconBadge
import com.zenkit.manager.ui.components.ManagerCard
import com.zenkit.manager.ui.components.ManagerChip
import com.zenkit.manager.ui.components.ManagerTopBar
import com.zenkit.manager.ui.components.SectionHeader
import com.zenkit.manager.ui.components.VerticalDivider
import com.zenkit.manager.ui.localizedDateTime
import com.zenkit.manager.ui.scanModeLabel
import com.zenkit.manager.ui.theme.LocalManagerColors
import com.zenkit.manager.ui.theme.ManagerGlyph
import com.zenkit.manager.ui.theme.ManagerIcon
import com.zenkit.manager.ui.theme.ManagerShapes
import com.zenkit.manager.ui.theme.ManagerTone
import com.zenkit.manager.ui.theme.pressClickable
import com.zenkit.manager.ui.theme.staggeredEntrance
import com.zenkit.manager.ui.theme.successTone
import com.zenkit.manager.ui.theme.warningTone
import com.zenkit.manager.ui.themeModeLabel

@Composable
fun SettingsScreen(
    state: ManagerUiState,
    viewModel: ManagerViewModel,
) {
    val palette = LocalManagerColors.current
    val accentTone = ManagerTone(palette.accentSoft, palette.onAccentSoft)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp),
    ) {
        ManagerTopBar(title = stringResource(R.string.set_title), subtitle = stringResource(R.string.set_subtitle), large = true)

        Column(
            modifier = Modifier.padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.staggeredEntrance(0)) {
                SectionHeader(title = stringResource(R.string.set_appearance))
                ManagerCard {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconBadge(
                                glyph = when (state.settings.themeMode) {
                                    ThemeMode.SYSTEM -> ManagerGlyph.DEVICE
                                    ThemeMode.LIGHT -> ManagerGlyph.SUN
                                    ThemeMode.DARK -> ManagerGlyph.MOON
                                },
                                tone = accentTone,
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.set_theme_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = palette.text,
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = stringResource(R.string.set_theme_current, themeModeLabel(state.settings.themeMode)),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.muted,
                                )
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ThemeMode.entries.forEach { mode ->
                                ManagerChip(
                                    text = themeModeLabel(mode),
                                    selected = state.settings.themeMode == mode,
                                    onClick = { viewModel.setThemeMode(mode) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.set_theme_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.muted,
                        )
                    }
                }
            }

            Column(Modifier.staggeredEntrance(1)) {
                SectionHeader(title = stringResource(R.string.set_scan))
                ManagerCard {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconBadge(
                                glyph = ManagerGlyph.STORAGE,
                                tone = accentTone,
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.set_scan_limit_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = palette.text,
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = stringResource(R.string.set_scan_current, scanModeLabel(state.settings.scanMode)),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.muted,
                                )
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ScanMode.entries.forEach { mode ->
                                ManagerChip(
                                    text = scanModeLabel(mode),
                                    selected = state.settings.scanMode == mode,
                                    onClick = { viewModel.setScanMode(mode) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.set_scan_limit_hint_1) +
                                stringResource(R.string.set_scan_limit_hint_2),
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.muted,
                        )
                    }
                }
            }

            Column(Modifier.staggeredEntrance(2)) {
                SectionHeader(title = stringResource(R.string.set_permissions))
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    ManagerCard(
                        onClick = {
                            if (state.requiredMode == StorageAccessMode.ALL_FILES) {
                                viewModel.openAllFilesSettings()
                            } else {
                                viewModel.selectTab(ManagerTab.STORAGE)
                            }
                        },
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconBadge(
                                glyph = ManagerGlyph.SHIELD,
                                tone = if (state.accessMode == StorageAccessMode.NONE) warningTone(palette) else successTone(palette),
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.set_storage_access),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = palette.text,
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = if (state.accessMode == StorageAccessMode.NONE) {
                                        stringResource(R.string.set_storage_access_denied, accessModeLabel(state.requiredMode))
                                    } else {
                                        stringResource(R.string.set_storage_access_granted, accessModeLabel(state.accessMode))
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.muted,
                                )
                            }
                            ManagerIcon(
                                glyph = ManagerGlyph.CHEVRON_RIGHT,
                                size = 18.dp,
                                tint = palette.muted,
                            )
                        }
                    }

                    ManagerCard(onClick = viewModel::openUsageAccessSettings) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconBadge(
                                glyph = ManagerGlyph.USAGE,
                                tone = if (state.hasUsageAccess) successTone(palette) else accentTone,
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.set_exact_sizes_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = palette.text,
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = if (state.hasUsageAccess) {
                                        stringResource(R.string.set_usage_granted)
                                    } else {
                                        stringResource(R.string.set_usage_denied)
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.muted,
                                )
                            }
                            ManagerIcon(
                                glyph = ManagerGlyph.CHEVRON_RIGHT,
                                size = 18.dp,
                                tint = palette.muted,
                            )
                        }
                    }
                }
            }

            Column(Modifier.staggeredEntrance(3)) {
                SectionHeader(title = stringResource(R.string.set_privacy))
                ManagerCard {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconBadge(
                                glyph = ManagerGlyph.LOCK,
                                tone = successTone(palette),
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.set_privacy_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = palette.text,
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = stringResource(R.string.set_privacy_headline),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.muted,
                                )
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        PrivacyLine(stringResource(R.string.set_privacy_bullet_offline))
                        PrivacyLine(stringResource(R.string.set_privacy_bullet_minimal))
                        PrivacyLine(stringResource(R.string.set_privacy_bullet_confirm))
                    }
                }
            }

            Column(Modifier.staggeredEntrance(4)) {
                SectionHeader(title = stringResource(R.string.set_cleanup_history))
                CleanupHistoryCard(
                    records = state.cleanupHistory,
                    totalFreedBytes = state.cleanupStats.totalFreedBytes,
                    totalRemovedItems = state.cleanupStats.totalRemovedItems,
                    lastCleanupAtMillis = state.cleanupStats.lastCleanupAtMillis,
                    onClear = viewModel::clearCleanupHistory,
                )
            }

            Column(Modifier.staggeredEntrance(5)) {
                SectionHeader(
                    title = stringResource(R.string.set_ignore_title),
                    subtitle = if (state.ignoredPaths.isEmpty()) {
                        null
                    } else {
                        stringResource(R.string.set_ignore_summary, state.ignoredPaths.size)
                    },
                )
                ManagerCard {
                    Column {
                        if (state.ignoredPaths.isEmpty()) {
                            Text(
                                text = stringResource(R.string.set_ignore_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.muted,
                            )
                        } else {
                            state.ignoredPaths.forEachIndexed { index, path ->
                                if (index > 0) VerticalDivider(inset = 2.dp)
                                IgnoredPathRow(
                                    path = path,
                                    onRemove = { viewModel.removeIgnoredPath(path) },
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = stringResource(R.string.set_ignore_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.muted,
                        )
                    }
                }
            }

            Column(Modifier.staggeredEntrance(6)) {
                SectionHeader(title = stringResource(R.string.set_about))
                ManagerCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconBadge(
                            glyph = ManagerGlyph.DEVICE,
                            tone = accentTone,
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.home_app_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = palette.text,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = stringResource(R.string.set_version, BuildConfig.VERSION_NAME),
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.muted,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = stringResource(R.string.set_requires_android),
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.muted,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CleanupHistoryCard(
    records: List<CleanupRecord>,
    totalFreedBytes: Long,
    totalRemovedItems: Int,
    lastCleanupAtMillis: Long?,
    onClear: () -> Unit,
) {
    val palette = LocalManagerColors.current
    val accentTone = ManagerTone(palette.accentSoft, palette.onAccentSoft)
    var showClearConfirm by remember { mutableStateOf(false) }
    ManagerCard {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBadge(
                    glyph = ManagerGlyph.CLEAN,
                    tone = accentTone,
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = if (records.isEmpty()) {
                            stringResource(R.string.set_no_history)
                        } else {
                            stringResource(R.string.set_total_freed, Formatters.formatBytes(totalFreedBytes))
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.text,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = if (records.isEmpty()) {
                            stringResource(R.string.set_history_hint, com.zenkit.manager.domain.model.CleanupHistoryCodec.MAX_RECORDS)
                        } else {
                            stringResource(R.string.set_history_summary, records.size, totalRemovedItems, localizedDateTime(lastCleanupAtMillis ?: 0L))
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.muted,
                    )
                }
                if (records.isNotEmpty()) {
                    Text(
                        text = stringResource(R.string.set_clear),
                        style = MaterialTheme.typography.labelLarge,
                        color = palette.accent,
                        modifier = Modifier
                            .clip(ManagerShapes.Pill)
                            .pressClickable(role = Role.Button, pressedScale = 0.94f, onClick = { showClearConfirm = true })
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            }
            if (records.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                records.take(5).forEachIndexed { index, record ->
                    if (index > 0) VerticalDivider(inset = 2.dp)
                    CleanupHistoryRow(record)
                }
                if (records.size > 5) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.set_history_recent_only, records.size),
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.muted,
                    )
                }
            }
        }
    }
    if (showClearConfirm) {
        ConfirmDialog(
            title = stringResource(R.string.set_clear_confirm_title),
            message = stringResource(R.string.set_clear_confirm_message, records.size),
            confirmText = stringResource(R.string.set_clear_confirm_action),
            onConfirm = {
                showClearConfirm = false
                onClear()
            },
            onDismiss = { showClearConfirm = false },
            danger = true,
            glyph = ManagerGlyph.TRASH,
        )
    }
}

@Composable
private fun CleanupHistoryRow(record: CleanupRecord) {
    val palette = LocalManagerColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = cleanupKindLabel(record.kind),
                style = MaterialTheme.typography.bodyMedium,
                color = palette.text,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = stringResource(R.string.set_history_row, localizedDateTime(record.timestampMillis), record.removedItems),
                style = MaterialTheme.typography.bodySmall,
                color = palette.muted,
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = if (record.freedBytes > 0L) Formatters.formatBytes(record.freedBytes) else "—",
            style = MaterialTheme.typography.labelLarge,
            color = palette.text,
        )
    }
}

@Composable
private fun PrivacyLine(text: String) {
    val palette = LocalManagerColors.current
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = palette.body,
        modifier = Modifier.padding(vertical = 4.dp),
    )
}

@Composable
private fun IgnoredPathRow(
    path: String,
    onRemove: () -> Unit,
) {
    val palette = LocalManagerColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconBadge(
            glyph = ManagerGlyph.SHIELD,
            tone = warningTone(palette),
            size = 34.dp,
            iconSize = 17.dp,
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = path,
            style = MaterialTheme.typography.bodySmall,
            color = palette.body,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = stringResource(R.string.set_ignore_remove),
            style = MaterialTheme.typography.labelLarge,
            color = palette.accent,
            modifier = Modifier
                .clip(ManagerShapes.Pill)
                .pressClickable(role = Role.Button, pressedScale = 0.94f, onClick = onRemove)
                .padding(horizontal = 10.dp, vertical = 6.dp),
        )
    }
}
