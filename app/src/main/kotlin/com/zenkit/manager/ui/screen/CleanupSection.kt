package com.zenkit.manager.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.zenkit.manager.R
import com.zenkit.manager.domain.Formatters
import com.zenkit.manager.domain.model.CleanItemResult
import com.zenkit.manager.domain.model.CleanItemStatus
import com.zenkit.manager.domain.model.CleanupItem
import com.zenkit.manager.domain.model.CleanupItemKind
import com.zenkit.manager.domain.model.CleanupKind
import com.zenkit.manager.domain.model.StorageScanResult
import com.zenkit.manager.domain.model.TrashEntry
import com.zenkit.manager.domain.model.TrashEntryKind
import com.zenkit.manager.ui.CleanupOutcome
import com.zenkit.manager.ui.ManagerUiState
import com.zenkit.manager.ui.ManagerViewModel
import com.zenkit.manager.ui.cleanItemStatusLabel
import com.zenkit.manager.ui.cleanupItemKindLabel
import com.zenkit.manager.ui.cleanupReasonLabel
import com.zenkit.manager.ui.components.ConfirmDialog
import com.zenkit.manager.ui.components.IconBadge
import com.zenkit.manager.ui.components.ManagerCard
import com.zenkit.manager.ui.components.ManagerChip
import com.zenkit.manager.ui.components.PrimaryButton
import com.zenkit.manager.ui.components.SecondaryButton
import com.zenkit.manager.ui.components.SectionHeader
import com.zenkit.manager.ui.components.StatusPill
import com.zenkit.manager.ui.components.VerticalDivider
import com.zenkit.manager.ui.localizedDateTime
import com.zenkit.manager.ui.theme.LocalManagerColors
import com.zenkit.manager.ui.theme.ManagerGlyph
import com.zenkit.manager.ui.theme.ManagerIcon
import com.zenkit.manager.ui.theme.ManagerShapes
import com.zenkit.manager.ui.theme.ManagerTone
import com.zenkit.manager.ui.theme.dangerTone
import com.zenkit.manager.ui.theme.pressClickable
import com.zenkit.manager.ui.theme.successTone
import com.zenkit.manager.ui.theme.warningTone
import com.zenkit.manager.ui.trashFailureLabel

/**
 * 清理建议：分类查看 + 勾选预览 + 二次确认。
 * 每一条都写清楚扫到了什么、在哪、占用多少、为什么判定可清、能否回退。
 */
@Composable
fun CleanupSuggestionsSection(
    state: ManagerUiState,
    viewModel: ManagerViewModel,
    result: StorageScanResult,
    modifier: Modifier = Modifier,
) {
    val palette = LocalManagerColors.current
    val items = state.cleanupItems
    val volumeLabels = rememberVolumeLabels(result)
    var kindTab by remember { mutableStateOf<CleanupItemKind?>(null) }
    var showConfirm by remember { mutableStateOf(false) }
    val visible = remember(items, kindTab) {
        if (kindTab == null) items else items.filter { it.kind == kindTab }
    }
    val selectedIds = state.selectedCleanupIds
    val selected = state.selectedItems
    val reversible = selected.filter { it.reversible }
    val irreversible = selected.filter { !it.reversible }
    val reversibleBytes = reversible.sumOf { it.sizeBytes.coerceAtLeast(0L) }
    val irreversibleBytes = irreversible.sumOf { it.sizeBytes.coerceAtLeast(0L) }
    val busy = state.cleaning || state.scan.scanning || state.trashBusy
    val allVisibleSelected = visible.isNotEmpty() && visible.all { it.id in selectedIds }

    Column(modifier = modifier) {
        SectionHeader(
            title = stringResource(R.string.cleanup_suggest_title),
            subtitle = stringResource(
                R.string.cleanup_suggest_subtitle,
                items.size,
                Formatters.formatBytes(items.sumOf { it.sizeBytes.coerceAtLeast(0L) }),
            ),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ManagerChip(
                text = stringResource(R.string.cleanup_kind_tab, stringResource(R.string.cleanup_kind_tab_all), items.size),
                selected = kindTab == null,
                onClick = { kindTab = null },
            )
            CleanupItemKind.entries.forEach { kind ->
                val count = items.count { it.kind == kind }
                ManagerChip(
                    text = stringResource(R.string.cleanup_kind_tab, cleanupItemKindLabel(kind), count),
                    selected = kindTab == kind,
                    onClick = { kindTab = kind },
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ManagerChip(
                text = stringResource(R.string.cleanup_select_all),
                selected = allVisibleSelected,
                onClick = { viewModel.selectAllCleanupItems(kindTab) },
            )
            if (selectedIds.isNotEmpty()) {
                ManagerChip(
                    text = stringResource(R.string.cleanup_clear_selection),
                    selected = false,
                    onClick = viewModel::clearCleanupSelection,
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        ManagerCard {
            Column {
                when {
                    items.isEmpty() -> Text(
                        text = stringResource(R.string.cleanup_suggest_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.muted,
                    )
                    visible.isEmpty() -> Text(
                        text = stringResource(R.string.cleanup_kind_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.muted,
                    )
                    else -> visible.forEachIndexed { index, item ->
                        if (index > 0) VerticalDivider(inset = 2.dp)
                        CleanupItemRow(
                            item = item,
                            displayPath = volumePathPrefix(
                                result.effectiveRoots,
                                volumeLabels,
                                result.rootPath,
                                item.path,
                            ) ?: relativeDisplayPath(result.rootPath, item.path),
                            checked = item.id in selectedIds,
                            onToggle = { viewModel.toggleCleanupSelection(item.id) },
                            onIgnore = { viewModel.ignoreCleanupItem(item.path) },
                        )
                    }
                }
            }
        }
        if (selected.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            ManagerCard(
                containerColor = palette.accentSoft,
                borderColor = palette.accent.copy(alpha = 0.14f),
            ) {
                Column {
                    Text(
                        text = stringResource(R.string.cleanup_selected_summary, selected.size),
                        style = MaterialTheme.typography.titleSmall,
                        color = palette.onAccentSoft,
                    )
                    if (reversible.isNotEmpty()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = stringResource(
                                R.string.cleanup_selected_reversible,
                                reversible.size,
                                Formatters.formatBytes(reversibleBytes),
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.onAccentSoft.copy(alpha = 0.76f),
                        )
                    }
                    if (irreversible.isNotEmpty()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = stringResource(
                                R.string.cleanup_selected_irreversible,
                                irreversible.size,
                                Formatters.formatBytes(irreversibleBytes),
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.onAccentSoft.copy(alpha = 0.76f),
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    PrimaryButton(
                        text = if (state.cleaningKind == CleanupKind.MIXED) {
                            stringResource(R.string.cleanup_running)
                        } else {
                            stringResource(R.string.cleanup_run_selected)
                        },
                        onClick = { showConfirm = true },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth(),
                        glyph = ManagerGlyph.CLEAN,
                    )
                }
            }
        }
    }

    if (showConfirm) {
        val base = stringResource(R.string.cleanup_confirm_message, selected.size)
        val reversibleLine = if (reversible.isNotEmpty()) {
            stringResource(R.string.cleanup_confirm_reversible, reversible.size, Formatters.formatBytes(reversibleBytes))
        } else {
            null
        }
        val irreversibleLine = if (irreversible.isNotEmpty()) {
            stringResource(R.string.cleanup_confirm_irreversible, irreversible.size, Formatters.formatBytes(irreversibleBytes))
        } else {
            null
        }
        ConfirmDialog(
            title = stringResource(R.string.cleanup_confirm_title),
            message = listOfNotNull(base, reversibleLine, irreversibleLine).joinToString("\n"),
            confirmText = stringResource(R.string.cleanup_confirm_action),
            onConfirm = {
                showConfirm = false
                viewModel.runSelectedCleanup()
            },
            onDismiss = { showConfirm = false },
            danger = irreversible.isNotEmpty(),
            glyph = ManagerGlyph.CLEAN,
        )
    }
}

/** 一条可解释的清理建议：名称、位置、体积、判定原因、能否回退。 */
@Composable
private fun CleanupItemRow(
    item: CleanupItem,
    displayPath: String,
    checked: Boolean,
    onToggle: () -> Unit,
    onIgnore: () -> Unit,
) {
    val palette = LocalManagerColors.current
    val kindText = cleanupItemKindLabel(item.kind)
    val reasonText = cleanupReasonLabel(item.reason)
    val filesText = if (item.fileCount > 0) stringResource(R.string.cleanup_item_files, item.fileCount) else null
    val outsideText = if (item.outsideSharedRoot) stringResource(R.string.cleanup_item_outside_root) else null
    val meta = listOfNotNull(kindText, filesText, reasonText, outsideText).joinToString(" · ")
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .toggleable(value = checked, role = Role.Checkbox, onValueChange = { onToggle() })
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SelectionCheck(checked = checked)
        Spacer(Modifier.width(10.dp))
        IconBadge(
            glyph = cleanupItemGlyph(item.kind),
            tone = if (item.reversible) successTone(palette) else warningTone(palette),
            size = 38.dp,
            iconSize = 19.dp,
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = item.name,
                style = MaterialTheme.typography.titleSmall,
                color = palette.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = stringResource(R.string.cleanup_item_location, displayPath),
                style = MaterialTheme.typography.bodySmall,
                color = palette.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = meta,
                style = MaterialTheme.typography.bodySmall,
                color = palette.muted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = Formatters.formatBytes(item.sizeBytes),
                style = MaterialTheme.typography.labelLarge,
                color = palette.text,
            )
            Spacer(Modifier.height(4.dp))
            StatusPill(
                text = if (item.reversible) {
                    stringResource(R.string.cleanup_item_reversible)
                } else {
                    stringResource(R.string.cleanup_item_irreversible)
                },
                tone = if (item.reversible) successTone(palette) else dangerTone(palette),
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.cleanup_item_ignore),
                style = MaterialTheme.typography.labelMedium,
                color = palette.accent,
                modifier = Modifier
                    .clip(ManagerShapes.Pill)
                    .pressClickable(role = Role.Button, pressedScale = 0.94f, onClick = onIgnore)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
    }
}

private fun cleanupItemGlyph(kind: CleanupItemKind): ManagerGlyph = when (kind) {
    CleanupItemKind.CACHE_DIR -> ManagerGlyph.CLEAN
    CleanupItemKind.EMPTY_DIR -> ManagerGlyph.FOLDER
    CleanupItemKind.FILE -> ManagerGlyph.DOCUMENT
}

/** 勾选框：选中时品牌色实心 + 对勾。 */
@Composable
private fun SelectionCheck(checked: Boolean) {
    val palette = LocalManagerColors.current
    val shape = RoundedCornerShape(7.dp)
    Box(
        modifier = Modifier
            .size(22.dp)
            .clip(shape)
            .background(if (checked) palette.accent else palette.surfaceAlt)
            .border(1.dp, if (checked) palette.accent else palette.hairline, shape),
        contentAlignment = Alignment.Center,
    ) {
        if (checked) {
            ManagerIcon(glyph = ManagerGlyph.CHECK, size = 14.dp, tint = palette.onAccent)
        }
    }
}

/** 清理结果：实际释放量 + 逐项结果（删了什么、移入回收站、跳过、失败原因）。 */
@Composable
fun CleanupOutcomeCard(
    outcome: CleanupOutcome,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalManagerColors.current
    Column(modifier = modifier) {
        SectionHeader(
            title = stringResource(R.string.cleanup_outcome_title),
            subtitle = stringResource(R.string.cleanup_outcome_finished_at, localizedDateTime(outcome.finishedAtMillis)),
        )
        ManagerCard {
            Column {
                Text(
                    text = stringResource(R.string.cleanup_outcome_freed, Formatters.formatBytes(outcome.freedBytes)),
                    style = MaterialTheme.typography.headlineSmall,
                    color = palette.text,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(
                        R.string.cleanup_outcome_counts,
                        outcome.removedCount,
                        outcome.trashedCount,
                        outcome.skippedCount,
                        outcome.failedCount,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.muted,
                )
                Spacer(Modifier.height(10.dp))
                outcome.itemResults.forEachIndexed { index, itemResult ->
                    if (index > 0) VerticalDivider(inset = 2.dp)
                    CleanupResultRow(itemResult = itemResult)
                }
                Spacer(Modifier.height(12.dp))
                SecondaryButton(
                    text = stringResource(R.string.cleanup_outcome_dismiss),
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun CleanupResultRow(itemResult: CleanItemResult) {
    val palette = LocalManagerColors.current
    val tone = when (itemResult.status) {
        CleanItemStatus.REMOVED -> successTone(palette)
        CleanItemStatus.MOVED_TO_TRASH -> ManagerTone(palette.accentSoft, palette.onAccentSoft)
        CleanItemStatus.SKIPPED -> warningTone(palette)
        CleanItemStatus.FAILED -> dangerTone(palette)
    }
    val reason = itemResult.failureReason
    val detail = itemResult.detail?.takeIf { it.isNotBlank() }
    val summary = when {
        reason != null -> trashFailureLabel(reason)
        detail != null -> detail
        itemResult.status == CleanItemStatus.MOVED_TO_TRASH -> stringResource(R.string.cleanup_outcome_item_trashed)
        itemResult.freedBytes > 0L -> stringResource(
            R.string.cleanup_outcome_item_freed,
            Formatters.formatBytes(itemResult.freedBytes),
        )
        else -> null
    }
    val meta = listOfNotNull(cleanupItemKindLabel(itemResult.kind), summary).joinToString(" · ")
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = itemResult.name,
                style = MaterialTheme.typography.titleSmall,
                color = palette.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = meta,
                style = MaterialTheme.typography.bodySmall,
                color = palette.muted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        StatusPill(text = cleanItemStatusLabel(itemResult.status), tone = tone)
    }
}

/** 回收站：查看已移入的内容，随时恢复或永久删除（永久删除前二次确认并强提示）。 */
@Composable
fun RecycleBinSection(
    state: ManagerUiState,
    viewModel: ManagerViewModel,
    modifier: Modifier = Modifier,
) {
    val palette = LocalManagerColors.current
    val entries = state.trashEntries
    val scanResult = state.scan.result
    val volumeLabels = rememberVolumeLabels(scanResult)
    var purgeTarget by remember { mutableStateOf<TrashEntry?>(null) }
    var showEmptyConfirm by remember { mutableStateOf(false) }
    val busy = state.trashBusy || state.cleaning
    Column(modifier = modifier) {
        SectionHeader(
            title = stringResource(R.string.trash_section_title),
            subtitle = if (entries.isEmpty()) {
                null
            } else {
                stringResource(R.string.trash_section_subtitle, entries.size, Formatters.formatBytes(state.trashBytes))
            },
        )
        if (entries.isEmpty()) {
            ManagerCard {
                Text(
                    text = stringResource(R.string.trash_empty_message),
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.muted,
                )
            }
        } else {
            ManagerCard {
                Column {
                    entries.forEachIndexed { index, entry ->
                        if (index > 0) VerticalDivider(inset = 2.dp)
                        val originalPathText = scanResult?.let { scan ->
                            volumePathPrefix(scan.effectiveRoots, volumeLabels, entry.rootPath, entry.originalPath)
                        } ?: relativeDisplayPath(entry.rootPath, entry.originalPath)
                        TrashEntryRow(
                            entry = entry,
                            originalPathText = originalPathText,
                            busy = busy,
                            onRestore = { viewModel.restoreTrashEntry(entry) },
                            onPurge = { purgeTarget = entry },
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            SecondaryButton(
                text = if (state.trashBusy) stringResource(R.string.trash_busy) else stringResource(R.string.trash_empty_action),
                onClick = { showEmptyConfirm = true },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth(),
                glyph = ManagerGlyph.TRASH,
                tint = palette.danger,
            )
        }
    }

    val target = purgeTarget
    if (target != null) {
        ConfirmDialog(
            title = stringResource(R.string.trash_purge_confirm_title),
            message = stringResource(
                R.string.trash_purge_confirm_message,
                target.name,
                Formatters.formatBytes(target.sizeBytes),
            ),
            confirmText = stringResource(R.string.trash_purge),
            onConfirm = {
                purgeTarget = null
                viewModel.purgeTrashEntry(target)
            },
            onDismiss = { purgeTarget = null },
            danger = true,
            glyph = ManagerGlyph.TRASH,
        )
    }
    if (showEmptyConfirm) {
        ConfirmDialog(
            title = stringResource(R.string.trash_empty_confirm_title),
            message = stringResource(
                R.string.trash_empty_confirm_message,
                entries.size,
                Formatters.formatBytes(state.trashBytes),
            ),
            confirmText = stringResource(R.string.trash_empty_confirm_action),
            onConfirm = {
                showEmptyConfirm = false
                viewModel.emptyTrash()
            },
            onDismiss = { showEmptyConfirm = false },
            danger = true,
            glyph = ManagerGlyph.TRASH,
        )
    }
}

@Composable
private fun TrashEntryRow(
    entry: TrashEntry,
    originalPathText: String,
    busy: Boolean,
    onRestore: () -> Unit,
    onPurge: () -> Unit,
) {
    val palette = LocalManagerColors.current
    val kindText = if (entry.kind == TrashEntryKind.DIRECTORY) {
        stringResource(R.string.trash_kind_directory)
    } else {
        stringResource(R.string.trash_kind_file)
    }
    val sizeText = Formatters.formatBytes(entry.sizeBytes)
    val filesText = if (entry.fileCount > 0) stringResource(R.string.trash_entry_files, entry.fileCount) else null
    val movedText = stringResource(R.string.trash_entry_moved_at, localizedDateTime(entry.deletedAtMillis))
    val meta = listOfNotNull(kindText, sizeText, filesText, movedText).joinToString(" · ")
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(
                glyph = if (entry.kind == TrashEntryKind.DIRECTORY) ManagerGlyph.FOLDER else ManagerGlyph.DOCUMENT,
                tone = ManagerTone(palette.accentSoft, palette.onAccentSoft),
                size = 38.dp,
                iconSize = 19.dp,
            )
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = entry.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = palette.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = stringResource(
                        R.string.trash_entry_location,
                        originalPathText,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = meta,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.muted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SecondaryButton(
                text = stringResource(R.string.trash_restore),
                onClick = onRestore,
                enabled = !busy,
                modifier = Modifier.weight(1f),
            )
            SecondaryButton(
                text = stringResource(R.string.trash_purge),
                onClick = onPurge,
                enabled = !busy,
                modifier = Modifier.weight(1f),
                glyph = ManagerGlyph.TRASH,
                tint = palette.danger,
            )
        }
    }
}
