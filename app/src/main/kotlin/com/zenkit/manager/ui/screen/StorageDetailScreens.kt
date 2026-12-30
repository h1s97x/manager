package com.zenkit.manager.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zenkit.manager.R
import com.zenkit.manager.domain.Formatters
import com.zenkit.manager.domain.model.CleanupKind
import com.zenkit.manager.domain.model.FileRecord
import com.zenkit.manager.domain.model.StorageCategory
import com.zenkit.manager.domain.model.StorageRules
import com.zenkit.manager.ui.ManagerRoute
import com.zenkit.manager.ui.ManagerUiState
import com.zenkit.manager.ui.ManagerViewModel
import com.zenkit.manager.ui.categoryLabel
import com.zenkit.manager.ui.components.ConfirmDialog
import com.zenkit.manager.ui.components.EmptyState
import com.zenkit.manager.ui.components.IconBadge
import com.zenkit.manager.ui.components.InlineNotice
import com.zenkit.manager.ui.components.ManagerCard
import com.zenkit.manager.ui.components.ManagerTopBar
import com.zenkit.manager.ui.components.PrimaryButton
import com.zenkit.manager.ui.components.SecondaryButton
import com.zenkit.manager.ui.components.SectionHeader
import com.zenkit.manager.ui.components.VerticalDivider
import com.zenkit.manager.ui.localizedDate
import com.zenkit.manager.ui.localizedDateTime
import com.zenkit.manager.ui.theme.LocalManagerColors
import com.zenkit.manager.ui.theme.ManagerGlyph
import com.zenkit.manager.ui.theme.ManagerIcon
import com.zenkit.manager.ui.theme.ManagerShapes
import com.zenkit.manager.ui.theme.ManagerTone
import com.zenkit.manager.ui.theme.categoryTone
import com.zenkit.manager.ui.theme.pressClickable
import com.zenkit.manager.ui.theme.staggeredEntrance

@Composable
fun CategoryDetailScreen(
    state: ManagerUiState,
    viewModel: ManagerViewModel,
    category: StorageCategory,
) {
    val palette = LocalManagerColors.current
    val result = state.scan.result
    val tone = categoryTone(category, palette)
    val summary = result?.categories?.firstOrNull { it.category == category }
    val totalBytes = summary?.sizeBytes ?: 0L
    val fileCount = summary?.fileCount ?: 0
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 28.dp),
    ) {
        ManagerTopBar(
            title = categoryLabel(category),
            subtitle = stringResource(R.string.detail_files_summary, fileCount, Formatters.formatBytes(totalBytes)),
            onBack = viewModel::closeRoute,
        )
        Column(
            modifier = Modifier.padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (result == null) {
                EmptyState(
                    glyph = ManagerGlyph.STORAGE,
                    title = stringResource(R.string.detail_no_result_title),
                    message = stringResource(R.string.detail_no_result_message),
                    actionText = stringResource(R.string.detail_back),
                    onAction = viewModel::closeRoute,
                )
            } else {
                CategoryHero(
                    category = category,
                    tone = tone,
                    totalBytes = totalBytes,
                    fileCount = fileCount,
                    totalScannedBytes = result.totalBytes,
                    modifier = Modifier.staggeredEntrance(0),
                )
                if (result.truncated) {
                    InlineNotice(
                        text = stringResource(R.string.detail_truncated),
                        glyph = ManagerGlyph.WARNING,
                        tint = palette.warning,
                    )
                }
                val files = remember(result, category) { result.filesIn(category) }
                if (files.isEmpty()) {
                    EmptyState(
                        glyph = categoryGlyph(category),
                        title = stringResource(R.string.detail_empty_category_title),
                        message = stringResource(R.string.detail_empty_category_message, categoryLabel(category)),
                    )
                } else {
                    val roots = result.effectiveRoots
                    val labels = rememberVolumeLabels(result)
                    val groups = remember(files, result.rootPaths) {
                        StorageRules.groupByDirectory(files, result.effectiveRoots)
                    }
                    groups.forEachIndexed { index, group ->
                        Column(modifier = Modifier.staggeredEntrance(index + 1)) {
                            val ownerRoot = result.rootFor(group.directory.path)
                            val relativeDir = relativeDisplayPath(ownerRoot, group.directory.path)
                            val isRootGroup = relativeDir == "/"
                            val volumeTitle = volumePathPrefix(roots, labels, result.rootPath, group.directory.path)
                            SectionHeader(
                                title = when {
                                    volumeTitle != null -> volumeTitle
                                    isRootGroup -> stringResource(R.string.common_root_dir)
                                    else -> group.directory.name
                                },
                                subtitle = when {
                                    isRootGroup && volumeTitle != null -> {
                                        stringResource(R.string.detail_group_subtitle, volumeTitle, group.files.size)
                                    }
                                    isRootGroup -> stringResource(R.string.detail_root_group_subtitle, group.files.size)
                                    else -> stringResource(R.string.detail_group_subtitle, relativeDir, group.files.size)
                                },
                            )
                            ManagerCard {
                                Column {
                                    group.files.forEachIndexed { fileIndex, record ->
                                        if (fileIndex > 0) VerticalDivider(inset = 2.dp)
                                        CompactFileRow(
                                            record = record,
                                            directoryText = volumeTitle ?: relativeDir,
                                            tone = tone,
                                            onClick = { viewModel.openRoute(ManagerRoute.FileDetail(record)) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 类别详情头部：类别色调渐变底 + 徽章 + 总量与占比。 */
@Composable
private fun CategoryHero(
    category: StorageCategory,
    tone: ManagerTone,
    totalBytes: Long,
    fileCount: Int,
    totalScannedBytes: Long,
    modifier: Modifier = Modifier,
) {
    val palette = LocalManagerColors.current
    val shape = ManagerShapes.Panel
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                Brush.linearGradient(
                    0f to tone.background,
                    1f to lerp(tone.background, tone.foreground, 0.16f),
                ),
            )
            .border(1.dp, tone.foreground.copy(alpha = 0.10f), shape)
            .padding(18.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(palette.surface.copy(alpha = 0.64f)),
                contentAlignment = Alignment.Center,
            ) {
                ManagerIcon(glyph = categoryGlyph(category), size = 28.dp, tint = tone.foreground)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.detail_category_files, categoryLabel(category)),
                    style = MaterialTheme.typography.labelLarge,
                    color = palette.text.copy(alpha = 0.72f),
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.detail_group_meta, Formatters.formatBytes(totalBytes), fileCount),
                    style = MaterialTheme.typography.headlineSmall,
                    color = palette.text,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.detail_percent_of_scanned, Formatters.percent(totalBytes, totalScannedBytes)),
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.text.copy(alpha = 0.64f),
                )
            }
        }
    }
}

@Composable
private fun CompactFileRow(
    record: FileRecord,
    directoryText: String,
    tone: ManagerTone,
    onClick: () -> Unit,
) {
    val palette = LocalManagerColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .pressClickable(role = Role.Button, pressedScale = 0.97f, onClick = onClick)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FileThumbnail(
            record = record,
            tone = tone,
            size = 38.dp,
            fallback = {
                IconBadge(
                    glyph = categoryGlyph(record.category),
                    tone = tone,
                    size = 38.dp,
                    iconSize = 19.dp,
                )
            },
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = record.name,
                style = MaterialTheme.typography.titleSmall,
                color = palette.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = "${localizedDate(record.lastModified)} · $directoryText",
                style = MaterialTheme.typography.bodySmall,
                color = palette.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = Formatters.formatBytes(record.sizeBytes),
            style = MaterialTheme.typography.labelLarge,
            color = palette.text,
        )
        Spacer(Modifier.width(2.dp))
        ManagerIcon(
            glyph = ManagerGlyph.CHEVRON_RIGHT,
            size = 16.dp,
            tint = palette.muted,
        )
    }
}

@Composable
fun FileDetailScreen(
    state: ManagerUiState,
    viewModel: ManagerViewModel,
    record: FileRecord,
) {
    val palette = LocalManagerColors.current
    val result = state.scan.result
    val tone = categoryTone(record.category, palette)
    var showConfirm by remember { mutableStateOf(false) }
    var showMoveConfirm by remember { mutableStateOf(false) }
    val volumeLabels = rememberVolumeLabels(result)
    val displayPath = result?.let { scan ->
        volumePathPrefix(scan.effectiveRoots, volumeLabels, scan.rootPath, record.path)
            ?: relativeDisplayPath(scan.rootPath, record.path)
    } ?: record.path
    val directory = displayPath.substringBeforeLast('/', missingDelimiterValue = "/").ifEmpty { "/" }
    val extension = record.name.substringAfterLast('.', "").uppercase()
    val typeText = if (extension.isNotEmpty() && extension.length <= 8) {
        "${categoryLabel(record.category)} · $extension"
    } else {
        categoryLabel(record.category)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 28.dp),
    ) {
        ManagerTopBar(
            title = stringResource(R.string.detail_file_title),
            subtitle = categoryLabel(record.category),
            onBack = viewModel::closeRoute,
        )
        Column(
            modifier = Modifier.padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            FileHero(record = record, tone = tone, modifier = Modifier.staggeredEntrance(0))

            ManagerCard(modifier = Modifier.staggeredEntrance(1)) {
                Column {
                    DetailRow(label = stringResource(R.string.detail_file_size), value = Formatters.formatBytes(record.sizeBytes))
                    VerticalDivider(inset = 2.dp)
                    DetailRow(label = stringResource(R.string.detail_file_type), value = typeText)
                    VerticalDivider(inset = 2.dp)
                    DetailRow(label = stringResource(R.string.detail_file_modified), value = localizedDateTime(record.lastModified))
                    VerticalDivider(inset = 2.dp)
                    DetailRow(label = stringResource(R.string.detail_file_directory), value = directory)
                }
            }

            ManagerCard(modifier = Modifier.staggeredEntrance(2)) {
                Column {
                    Text(
                        text = stringResource(R.string.detail_file_path),
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.muted,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = record.path,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.body,
                    )
                }
            }

            Column(modifier = Modifier.staggeredEntrance(3)) {
                PrimaryButton(
                    text = if (state.cleaningKind == CleanupKind.TRASH_MOVE) {
                        stringResource(R.string.detail_moving)
                    } else {
                        stringResource(R.string.detail_move_to_trash)
                    },
                    onClick = { showMoveConfirm = true },
                    enabled = result != null && !state.cleaning && !state.scan.scanning && !state.trashBusy,
                    modifier = Modifier.fillMaxWidth(),
                    glyph = ManagerGlyph.FOLDER,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.detail_move_to_trash_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.muted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(14.dp))
                SecondaryButton(
                    text = stringResource(R.string.detail_delete_file),
                    onClick = { showConfirm = true },
                    enabled = !state.cleaning && !state.scan.scanning,
                    modifier = Modifier.fillMaxWidth(),
                    glyph = ManagerGlyph.TRASH,
                    tint = palette.danger,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.detail_delete_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.muted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    if (showMoveConfirm) {
        ConfirmDialog(
            title = stringResource(R.string.detail_move_confirm_title),
            message = stringResource(
                R.string.detail_move_confirm_message,
                record.name,
                Formatters.formatBytes(record.sizeBytes),
            ),
            confirmText = stringResource(R.string.detail_move_confirm_action),
            onConfirm = {
                if (!state.cleaning && !state.scan.scanning && !state.trashBusy) {
                    showMoveConfirm = false
                    viewModel.moveFileToTrash(record)
                }
            },
            onDismiss = { showMoveConfirm = false },
            danger = false,
            glyph = ManagerGlyph.FOLDER,
        )
    }

    if (showConfirm) {
        ConfirmDialog(
            title = stringResource(R.string.detail_delete_confirm_title),
            message = stringResource(R.string.detail_delete_confirm_message, record.name, Formatters.formatBytes(record.sizeBytes)),
            confirmText = if (state.cleaningKind == CleanupKind.FILE_DELETE) stringResource(R.string.detail_deleting) else stringResource(R.string.detail_delete_confirm_action),
            confirmEnabled = state.cleaningKind != CleanupKind.FILE_DELETE,
            onConfirm = {
                if (!state.cleaning && !state.scan.scanning) {
                    showConfirm = false
                    viewModel.deleteFile(record)
                }
            },
            onDismiss = { showConfirm = false },
            danger = true,
            glyph = ManagerGlyph.TRASH,
        )
    }
}

/** 文件详情头部：类别色调渐变底 + 居中大徽章、文件名与体积。 */
@Composable
private fun FileHero(
    record: FileRecord,
    tone: ManagerTone,
    modifier: Modifier = Modifier,
) {
    val palette = LocalManagerColors.current
    val shape = ManagerShapes.Panel
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                Brush.linearGradient(
                    0f to tone.background,
                    1f to lerp(tone.background, tone.foreground, 0.16f),
                ),
            )
            .border(1.dp, tone.foreground.copy(alpha = 0.10f), shape)
            .padding(20.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            FileThumbnail(
                record = record,
                tone = tone,
                size = 68.dp,
                shape = RoundedCornerShape(22.dp),
                fallback = {
                    Box(
                        modifier = Modifier
                            .size(68.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .background(palette.surface.copy(alpha = 0.64f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        ManagerIcon(glyph = categoryGlyph(record.category), size = 34.dp, tint = tone.foreground)
                    }
                },
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = record.name,
                style = MaterialTheme.typography.titleLarge,
                color = palette.text,
                textAlign = TextAlign.Center,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = Formatters.formatBytes(record.sizeBytes),
                style = MaterialTheme.typography.headlineMedium,
                color = palette.text,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.detail_record_category_files, categoryLabel(record.category)),
                style = MaterialTheme.typography.labelMedium,
                color = palette.text.copy(alpha = 0.64f),
            )
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    val palette = LocalManagerColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 11.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = palette.muted,
            modifier = Modifier.width(76.dp),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = palette.text,
            modifier = Modifier.weight(1f),
        )
    }
}
