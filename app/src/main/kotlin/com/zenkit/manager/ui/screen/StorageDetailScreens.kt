package com.zenkit.manager.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zenkit.manager.domain.Formatters
import com.zenkit.manager.domain.model.StorageRules
import com.zenkit.manager.domain.model.FileRecord
import com.zenkit.manager.domain.model.StorageCategory
import com.zenkit.manager.ui.ManagerRoute
import com.zenkit.manager.ui.ManagerUiState
import com.zenkit.manager.ui.ManagerViewModel
import com.zenkit.manager.ui.components.ConfirmDialog
import com.zenkit.manager.ui.components.EmptyState
import com.zenkit.manager.ui.components.IconBadge
import com.zenkit.manager.ui.components.InlineNotice
import com.zenkit.manager.ui.components.ManagerCard
import com.zenkit.manager.ui.theme.ManagerIcon
import com.zenkit.manager.ui.components.ManagerTopBar
import com.zenkit.manager.ui.components.SecondaryButton
import com.zenkit.manager.ui.components.SectionHeader
import com.zenkit.manager.ui.components.VerticalDivider
import com.zenkit.manager.ui.theme.LocalManagerColors
import com.zenkit.manager.ui.theme.ManagerGlyph
import com.zenkit.manager.ui.theme.bounceClick
import com.zenkit.manager.ui.theme.staggeredEntrance

@Composable
fun CategoryDetailScreen(
    state: ManagerUiState,
    viewModel: ManagerViewModel,
    category: StorageCategory,
) {
    val extra = LocalManagerColors.current
    val result = state.scan.result
    val color = extra.categoryColor(category)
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
            title = category.label,
            subtitle = "${fileCount} 个文件 · ${Formatters.formatBytes(totalBytes)}",
            onBack = viewModel::closeRoute,
        )
        Column(
            modifier = Modifier.padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (result == null) {
                EmptyState(
                    glyph = ManagerGlyph.STORAGE,
                    title = "暂无扫描结果",
                    message = "请先在存储页完成一次扫描。",
                    actionText = "返回",
                    onAction = viewModel::closeRoute,
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(color.copy(alpha = 0.12f))
                        .padding(18.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconBadge(
                            glyph = categoryGlyph(category),
                            tint = color,
                            size = 54.dp,
                            iconSize = 28.dp,
                        )
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = "${category.label}文件",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "${Formatters.formatBytes(totalBytes)} · $fileCount 个",
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
                if (result.truncated) {
                    InlineNotice(
                        text = "扫描结果已截断，当前列表可能不完整。",
                        glyph = ManagerGlyph.WARNING,
                        tint = extra.warning,
                    )
                }
                val files = result.filesIn(category)
                if (files.isEmpty()) {
                    EmptyState(
                        glyph = categoryGlyph(category),
                        title = "该类别暂无文件",
                        message = "扫描到的${category.label}文件会显示在这里。",
                    )
                } else {
                    val groups = StorageRules.groupByDirectory(files, result.rootPath)
                    groups.forEachIndexed { index, group ->
                        Column(modifier = Modifier.staggeredEntrance(index)) {
                            val relativeDir = relativeDisplayPath(result.rootPath, group.directory.path)
                            val isRootGroup = relativeDir == "/"
                            SectionHeader(
                                title = if (isRootGroup) "根目录" else group.directory.name,
                                subtitle = "${if (isRootGroup) "共享存储根目录" else relativeDir} · ${group.files.size} 个",
                            )
                            ManagerCard {
                                Column {
                                    group.files.forEachIndexed { fileIndex, record ->
                                        if (fileIndex > 0) VerticalDivider()
                                        CompactFileRow(
                                            record = record,
                                            rootPath = result.rootPath,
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

@Composable
private fun CompactFileRow(
    record: FileRecord,
    rootPath: String,
    onClick: () -> Unit,
) {
    val extra = LocalManagerColors.current
    val color = extra.categoryColor(record.category)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .bounceClick(onClick = onClick)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconBadge(
            glyph = categoryGlyph(record.category),
            tint = color,
            size = 36.dp,
            iconSize = 18.dp,
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = record.name,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = "${Formatters.formatDate(record.lastModified)} · ${relativeDisplayPath(rootPath, record.path).substringBeforeLast('/', "/").ifEmpty { "/" }}",
                style = MaterialTheme.typography.bodySmall,
                color = extra.secondaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = Formatters.formatBytes(record.sizeBytes),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.width(2.dp))
        ManagerIcon(
            glyph = ManagerGlyph.CHEVRON_RIGHT,
            size = 16.dp,
            tint = extra.secondaryText,
        )
    }
}

@Composable
fun FileDetailScreen(
    state: ManagerUiState,
    viewModel: ManagerViewModel,
    record: FileRecord,
) {
    val extra = LocalManagerColors.current
    val result = state.scan.result
    val color = extra.categoryColor(record.category)
    var showConfirm by remember { mutableStateOf(false) }
    val relative = result?.let { relativeDisplayPath(it.rootPath, record.path) } ?: record.path
    val directory = relative.substringBeforeLast('/', missingDelimiterValue = "/").ifEmpty { "/" }
    val extension = record.name.substringAfterLast('.', "").uppercase()
    val typeText = if (extension.isNotEmpty() && extension.length <= 8) {
        "${record.category.label} · $extension"
    } else {
        record.category.label
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 28.dp),
    ) {
        ManagerTopBar(
            title = "文件详情",
            subtitle = record.category.label,
            onBack = viewModel::closeRoute,
        )
        Column(
            modifier = Modifier.padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            ManagerCard(modifier = Modifier.staggeredEntrance(0)) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    IconBadge(
                        glyph = categoryGlyph(record.category),
                        tint = color,
                        size = 64.dp,
                        iconSize = 32.dp,
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = record.name,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = Formatters.formatBytes(record.sizeBytes),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "${record.category.label}文件",
                        style = MaterialTheme.typography.labelMedium,
                        color = extra.secondaryText,
                    )
                }
            }

            ManagerCard(modifier = Modifier.staggeredEntrance(1)) {
                Column {
                    DetailRow(label = "文件大小", value = Formatters.formatBytes(record.sizeBytes))
                    VerticalDivider()
                    DetailRow(label = "文件类型", value = typeText)
                    VerticalDivider()
                    DetailRow(label = "修改时间", value = Formatters.formatDateTime(record.lastModified))
                    VerticalDivider()
                    DetailRow(label = "所在目录", value = directory)
                }
            }

            ManagerCard(modifier = Modifier.staggeredEntrance(2)) {
                Column {
                    Text(
                        text = "完整路径",
                        style = MaterialTheme.typography.labelLarge,
                        color = extra.secondaryText,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = record.path,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Column(modifier = Modifier.staggeredEntrance(3)) {
                SecondaryButton(
                    text = "删除文件",
                    onClick = { showConfirm = true },
                    enabled = !state.cleaning,
                    modifier = Modifier.fillMaxWidth(),
                    glyph = ManagerGlyph.TRASH,
                    tint = extra.danger,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "删除前会再次确认，删除后文件无法恢复。",
                    style = MaterialTheme.typography.bodySmall,
                    color = extra.secondaryText,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    if (showConfirm) {
        ConfirmDialog(
            title = "确认删除文件？",
            message = "将永久删除「${record.name}」（${Formatters.formatBytes(record.sizeBytes)}），删除后无法恢复。",
            confirmText = if (state.cleaning) "正在删除…" else "确认删除",
            onConfirm = {
                if (!state.cleaning) {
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

@Composable
private fun DetailRow(label: String, value: String) {
    val extra = LocalManagerColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 11.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = extra.secondaryText,
            modifier = Modifier.width(76.dp),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
    }
}
