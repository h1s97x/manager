package com.zenkit.manager.ui.screen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zenkit.manager.R
import com.zenkit.manager.domain.Formatters
import com.zenkit.manager.domain.model.DuplicateGroup
import com.zenkit.manager.domain.model.FileRecord
import com.zenkit.manager.domain.model.StorageScanResult
import com.zenkit.manager.ui.ManagerUiState
import com.zenkit.manager.ui.ManagerViewModel
import com.zenkit.manager.ui.components.IconBadge
import com.zenkit.manager.ui.components.InlineNotice
import com.zenkit.manager.ui.components.ManagerCard
import com.zenkit.manager.ui.components.PrimaryButton
import com.zenkit.manager.ui.components.SectionHeader
import com.zenkit.manager.ui.components.VerticalDivider
import com.zenkit.manager.ui.localizedError
import com.zenkit.manager.ui.theme.LocalManagerColors
import com.zenkit.manager.ui.theme.ManagerGlyph
import com.zenkit.manager.ui.theme.ManagerIcon
import com.zenkit.manager.ui.theme.categoryTone
import com.zenkit.manager.ui.theme.pressClickable

/**
 * 重复文件查找：由用户手动触发，按大小 + SHA-256 内容指纹分组展示。
 * 每组只保留一份的前提下显示可节省空间；点击文件进入详情后可移入回收站。
 */
@Composable
fun DuplicateFilesSection(
    state: ManagerUiState,
    viewModel: ManagerViewModel,
    result: StorageScanResult,
    onOpenFile: (FileRecord) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalManagerColors.current
    val duplicates = state.duplicates
    val labels = rememberVolumeLabels(result)
    val busy = duplicates.scanning || state.cleaning || state.scan.scanning
    Column(modifier = modifier) {
        SectionHeader(
            title = stringResource(R.string.dup_title),
            subtitle = if (duplicates.groups.isNotEmpty()) {
                stringResource(
                    R.string.dup_summary,
                    duplicates.groups.size,
                    Formatters.formatBytes(duplicates.wastedBytes),
                )
            } else {
                stringResource(R.string.dup_subtitle)
            },
        )
        when {
            duplicates.scanning -> ManagerCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(
                        color = palette.accent,
                        trackColor = palette.accent.copy(alpha = 0.18f),
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = stringResource(R.string.dup_scanning),
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.body,
                    )
                }
            }
            duplicates.error != null -> ManagerCard {
                Column {
                    InlineNotice(
                        text = stringResource(
                            R.string.dup_failed,
                            localizedError(duplicates.error, duplicates.errorResId),
                        ),
                        glyph = ManagerGlyph.WARNING,
                        tint = palette.danger,
                    )
                    Spacer(Modifier.height(10.dp))
                    PrimaryButton(
                        text = stringResource(R.string.dup_action),
                        onClick = viewModel::findDuplicates,
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth(),
                        glyph = ManagerGlyph.SEARCH,
                    )
                }
            }
            !duplicates.hasSearched -> ManagerCard {
                Column {
                    Text(
                        text = stringResource(R.string.dup_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.muted,
                    )
                    Spacer(Modifier.height(10.dp))
                    PrimaryButton(
                        text = stringResource(R.string.dup_action),
                        onClick = viewModel::findDuplicates,
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth(),
                        glyph = ManagerGlyph.SEARCH,
                    )
                }
            }
            duplicates.groups.isEmpty() -> ManagerCard {
                Text(
                    text = stringResource(R.string.dup_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.muted,
                )
            }
            else -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.dup_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.muted,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
                duplicates.groups.forEach { group ->
                    DuplicateGroupCard(
                        group = group,
                        result = result,
                        labels = labels,
                        onOpenFile = onOpenFile,
                    )
                }
            }
        }
    }
}

@Composable
private fun DuplicateGroupCard(
    group: DuplicateGroup,
    result: StorageScanResult,
    labels: Map<String, String>,
    onOpenFile: (FileRecord) -> Unit,
) {
    val palette = LocalManagerColors.current
    val meta = listOf(
        stringResource(R.string.dup_group_meta, group.count, Formatters.formatBytes(group.sizeBytes)),
        stringResource(R.string.dup_group_savings, Formatters.formatBytes(group.wastedBytes)),
    ).joinToString(" · ")
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 6.dp, end = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ManagerIcon(
                glyph = ManagerGlyph.DOCUMENT,
                size = 14.dp,
                tint = palette.muted,
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = group.name,
                style = MaterialTheme.typography.labelMedium,
                color = palette.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = meta,
                style = MaterialTheme.typography.labelSmall,
                color = palette.muted,
            )
        }
        ManagerCard {
            Column {
                group.files.forEachIndexed { index, record ->
                    if (index > 0) VerticalDivider(inset = 2.dp)
                    DuplicateFileRow(
                        record = record,
                        displayPath = volumePathPrefix(
                            result.effectiveRoots,
                            labels,
                            result.rootPath,
                            record.path,
                        ) ?: relativeDisplayPath(result.rootPath, record.path),
                        onClick = { onOpenFile(record) },
                    )
                }
            }
        }
    }
}

@Composable
private fun DuplicateFileRow(
    record: FileRecord,
    displayPath: String,
    onClick: () -> Unit,
) {
    val palette = LocalManagerColors.current
    val tone = categoryTone(record.category, palette)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .pressClickable(role = Role.Button, pressedScale = 0.97f, onClick = onClick)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconBadge(
            glyph = categoryGlyph(record.category),
            tone = tone,
            size = 38.dp,
            iconSize = 19.dp,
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
                text = displayPath,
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
