package com.zenkit.manager.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zenkit.manager.domain.Formatters
import com.zenkit.manager.domain.StorageAccessMode
import com.zenkit.manager.domain.model.CacheSuggestion
import com.zenkit.manager.domain.model.CategorySummary
import com.zenkit.manager.domain.model.CleanupKind
import com.zenkit.manager.domain.model.EmptyDirSuggestion
import com.zenkit.manager.domain.model.FileRecord
import com.zenkit.manager.domain.model.StorageCategory
import com.zenkit.manager.domain.model.StorageRules
import com.zenkit.manager.domain.model.StorageScanResult
import com.zenkit.manager.ui.ManagerRoute
import com.zenkit.manager.ui.ManagerUiState
import com.zenkit.manager.ui.ManagerViewModel
import com.zenkit.manager.ui.components.ConfirmDialog
import com.zenkit.manager.ui.components.EmptyState
import com.zenkit.manager.ui.components.IconActionButton
import com.zenkit.manager.ui.components.IconBadge
import com.zenkit.manager.ui.components.InlineNotice
import com.zenkit.manager.ui.components.ManagerCard
import com.zenkit.manager.ui.components.ManagerProgressBar
import com.zenkit.manager.ui.components.ManagerTopBar
import com.zenkit.manager.ui.components.PrimaryButton
import com.zenkit.manager.ui.components.SecondaryButton
import com.zenkit.manager.ui.components.SectionHeader
import com.zenkit.manager.ui.components.SkeletonList
import com.zenkit.manager.ui.components.StatusPill
import com.zenkit.manager.ui.components.VerticalDivider
import com.zenkit.manager.ui.theme.LocalManagerColors
import com.zenkit.manager.ui.theme.ManagerGlyph
import com.zenkit.manager.ui.theme.ManagerIcon
import com.zenkit.manager.ui.theme.ManagerShapes
import com.zenkit.manager.ui.theme.ManagerTone
import com.zenkit.manager.ui.theme.categoryTone
import com.zenkit.manager.ui.theme.pressClickable
import com.zenkit.manager.ui.theme.staggeredEntrance
import com.zenkit.manager.ui.theme.warningTone

@Composable
fun StorageScreen(
    state: ManagerUiState,
    viewModel: ManagerViewModel,
) {
    if (state.accessMode == StorageAccessMode.NONE) {
        PermissionScreen(state = state, viewModel = viewModel)
        return
    }
    val palette = LocalManagerColors.current
    val scanState = state.scan
    val result = scanState.result
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 28.dp),
    ) {
        ManagerTopBar(
            title = "存储分析",
            subtitle = result?.let {
                if (scanState.fromCache) {
                    "上次扫描 ${Formatters.formatDateTime(it.scannedAtMillis)} · 缓存"
                } else {
                    "最近扫描 ${Formatters.formatDateTime(it.scannedAtMillis)}"
                }
            } ?: "共享存储",
            large = true,
            actions = {
                IconActionButton(
                    glyph = ManagerGlyph.REFRESH,
                    onClick = viewModel::startScan,
                    contentDescription = "重新扫描",
                    enabled = !scanState.scanning && !state.cleaning,
                )
            },
        )
        Column(
            modifier = Modifier.padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            when {
                result == null && scanState.scanning -> ScanningState()
                result == null && scanState.error != null -> ScanErrorCard(
                    message = scanState.error,
                    onRetry = viewModel::startScan,
                )
                result == null -> EmptyState(
                    glyph = ManagerGlyph.STORAGE,
                    title = "还没有扫描结果",
                    message = "扫描共享存储中的文件，按类别统计占用并给出清理建议。",
                    actionText = "开始扫描",
                    onAction = viewModel::startScan,
                )
                else -> {
                    if (scanState.scanning) {
                        InlineNotice(
                            text = "正在重新扫描，完成后会自动更新结果…",
                            glyph = ManagerGlyph.REFRESH,
                        )
                    }
                    if (scanState.error != null) {
                        InlineNotice(
                            text = "重新扫描失败：${scanState.error}",
                            glyph = ManagerGlyph.WARNING,
                            tint = palette.danger,
                        )
                    }
                    ScanSummaryCard(result = result, scanning = scanState.scanning)
                    CategoryBreakdownSection(
                        result = result,
                        onOpenCategory = { category ->
                            viewModel.openRoute(ManagerRoute.CategoryDetail(category))
                        },
                    )
                    LargeFilesSection(
                        result = result,
                        onOpenFile = { record ->
                            viewModel.openRoute(ManagerRoute.FileDetail(record))
                        },
                    )
                    CacheCleanupSection(
                        result = result,
                        busy = state.cleaning || state.scan.scanning,
                        cleaning = state.cleaningKind == CleanupKind.CACHE,
                        onClean = { viewModel.cleanCache() },
                    )
                    EmptyDirsSection(
                        result = result,
                        busy = state.cleaning || state.scan.scanning,
                        cleaning = state.cleaningKind == CleanupKind.EMPTY_DIRS,
                        onClean = { viewModel.cleanEmptyDirs() },
                    )
                    InlineNotice(
                        text = "受 Android 权限限制，其他应用的私有缓存无法直接清理；以上建议针对共享存储中可访问的缓存目录和本应用缓存。",
                        glyph = ManagerGlyph.INFO,
                    )
                    val cacheSuffix = if (scanState.fromCache) " · 显示的是上次扫描缓存，点右上角可重新扫描" else ""
                    Text(
                        text = if (result.truncated) {
                            "扫描于 ${Formatters.formatDateTime(result.scannedAtMillis)} · 结果已截断$cacheSuffix"
                        } else {
                            "扫描于 ${Formatters.formatDateTime(result.scannedAtMillis)} · 共 ${result.totalFiles} 个文件 · 已跳过受保护目录$cacheSuffix"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.muted,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
            }
        }
    }
}

/** 首次扫描加载态：进行中提示卡 + 列表骨架。 */
@Composable
private fun ScanningState() {
    val palette = LocalManagerColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .staggeredEntrance(0),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        ManagerCard(containerColor = palette.accentSoft, borderColor = palette.accent.copy(alpha = 0.14f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(
                    color = palette.accent,
                    trackColor = palette.accent.copy(alpha = 0.18f),
                    strokeWidth = 2.5.dp,
                    modifier = Modifier.size(24.dp),
                )
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(
                        text = "正在扫描共享存储…",
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.onAccentSoft,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "会跳过 Android 等受保护目录，不会修改任何文件。",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.onAccentSoft.copy(alpha = 0.76f),
                    )
                }
            }
        }
        SkeletonList(rows = 4, modifier = Modifier.staggeredEntrance(1))
    }
}

@Composable
private fun ScanErrorCard(message: String, onRetry: () -> Unit) {
    val palette = LocalManagerColors.current
    Column(
        modifier = Modifier.staggeredEntrance(0),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        InlineNotice(
            text = "扫描失败：$message",
            glyph = ManagerGlyph.WARNING,
            tint = palette.danger,
        )
        PrimaryButton(
            text = "重新扫描",
            onClick = onRetry,
            modifier = Modifier.fillMaxWidth(),
            glyph = ManagerGlyph.REFRESH,
        )
    }
}

/** 扫描结果摘要：柔和品牌底 + 大号统计值，扫描中显示小号进度环。 */
@Composable
private fun ScanSummaryCard(result: StorageScanResult, scanning: Boolean) {
    val palette = LocalManagerColors.current
    ManagerCard(
        modifier = Modifier.staggeredEntrance(0),
        containerColor = palette.accentSoft,
        borderColor = palette.accent.copy(alpha = 0.14f),
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(palette.surface.copy(alpha = 0.62f)),
                    contentAlignment = Alignment.Center,
                ) {
                    ManagerIcon(glyph = ManagerGlyph.STORAGE, size = 20.dp, tint = palette.onAccentSoft)
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "已统计文件",
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.onAccentSoft.copy(alpha = 0.72f),
                    )
                    Text(
                        text = Formatters.formatBytes(result.totalBytes),
                        style = MaterialTheme.typography.headlineSmall,
                        color = palette.onAccentSoft,
                    )
                }
                if (scanning) {
                    CircularProgressIndicator(
                        color = palette.accent,
                        trackColor = palette.accent.copy(alpha = 0.18f),
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = "共 ${result.totalFiles} 个文件 · 不含 Android 等受保护目录",
                style = MaterialTheme.typography.bodySmall,
                color = palette.onAccentSoft.copy(alpha = 0.76f),
            )
            if (result.unreadableDirs > 0) {
                Spacer(Modifier.height(10.dp))
                InlineNotice(
                    text = "另有 ${result.unreadableDirs} 个目录无法读取，可能受系统权限限制。",
                    glyph = ManagerGlyph.WARNING,
                    tint = palette.warning,
                )
            }
            if (result.truncated) {
                Spacer(Modifier.height(10.dp))
                InlineNotice(
                    text = "文件数量超过上限或目录层级过深，本次结果已截断，仅展示已扫描到的部分。",
                    glyph = ManagerGlyph.WARNING,
                    tint = palette.warning,
                )
            }
        }
    }
}

@Composable
private fun CategoryBreakdownSection(
    result: StorageScanResult,
    onOpenCategory: (StorageCategory) -> Unit,
) {
    Column(modifier = Modifier.staggeredEntrance(1)) {
        SectionHeader(title = "分类占用", subtitle = "点击类别查看该类文件列表")
        ManagerCard {
            Column {
                CategoryCompositionBar(categories = result.categories, totalBytes = result.totalBytes)
                Spacer(Modifier.height(12.dp))
                result.categories.forEachIndexed { index, summary ->
                    if (index > 0) VerticalDivider(inset = 2.dp)
                    CategoryRow(
                        summary = summary,
                        totalBytes = result.totalBytes,
                        onClick = { onOpenCategory(summary.category) },
                    )
                }
            }
        }
    }
}

/** 分类占比条：按各类大小切分一条胶囊，快速看出谁最占空间。 */
@Composable
private fun CategoryCompositionBar(
    categories: List<CategorySummary>,
    totalBytes: Long,
) {
    val palette = LocalManagerColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(10.dp)
            .clip(ManagerShapes.Pill)
            .background(palette.track)
            .padding(0.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        if (totalBytes > 0L) {
            categories.forEach { summary ->
                if (summary.sizeBytes > 0L) {
                    val weight = summary.sizeBytes.toFloat() / totalBytes.toFloat()
                    Box(
                        modifier = Modifier
                            .weight(weight.coerceAtLeast(0.01f))
                            .height(10.dp)
                            .background(categoryTone(summary.category, palette).foreground),
                    )
                }
            }
        }
    }
}

@Composable
private fun CategoryRow(
    summary: CategorySummary,
    totalBytes: Long,
    onClick: () -> Unit,
) {
    val palette = LocalManagerColors.current
    val tone = categoryTone(summary.category, palette)
    val ratio = if (totalBytes > 0L) summary.sizeBytes.toFloat() / totalBytes.toFloat() else 0f
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .pressClickable(role = androidx.compose.ui.semantics.Role.Button, pressedScale = 0.97f, onClick = onClick)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconBadge(
            glyph = categoryGlyph(summary.category),
            tone = tone,
            size = 40.dp,
            iconSize = 20.dp,
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = summary.category.label,
                    style = MaterialTheme.typography.titleSmall,
                    color = palette.text,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = Formatters.formatBytes(summary.sizeBytes),
                    style = MaterialTheme.typography.labelLarge,
                    color = palette.text,
                )
            }
            Spacer(Modifier.height(6.dp))
            ManagerProgressBar(
                progress = ratio,
                color = tone.foreground,
                height = 5.dp,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "${summary.fileCount} 个文件 · ${Formatters.percent(summary.sizeBytes, totalBytes)}%",
                style = MaterialTheme.typography.bodySmall,
                color = palette.muted,
            )
        }
        Spacer(Modifier.width(6.dp))
        ManagerIcon(
            glyph = ManagerGlyph.CHEVRON_RIGHT,
            size = 18.dp,
            tint = palette.muted,
        )
    }
}

@Composable
private fun LargeFilesSection(
    result: StorageScanResult,
    onOpenFile: (FileRecord) -> Unit,
) {
    val palette = LocalManagerColors.current
    val groups = remember(result.largeFiles, result.rootPath) {
        StorageRules.groupByDirectory(result.largeFiles, result.rootPath)
    }
    Column(modifier = Modifier.staggeredEntrance(2)) {
        SectionHeader(
            title = "大文件",
            subtitle = buildString {
                append("≥ ${Formatters.formatBytes(StorageRules.LARGE_FILE_THRESHOLD_BYTES)} · 共 ${result.largeFiles.size} 个")
                if (groups.size > 1) append(" · 分布在 ${groups.size} 个目录")
            },
        )
        if (result.largeFiles.isEmpty()) {
            ManagerCard {
                Text(
                    text = "未发现 ${Formatters.formatBytes(StorageRules.LARGE_FILE_THRESHOLD_BYTES)} 以上的大文件。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.muted,
                )
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                groups.forEach { group ->
                    val relativeDir = relativeDisplayPath(result.rootPath, group.directory.path)
                    val isRoot = relativeDir == "/"
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 6.dp, end = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ManagerIcon(
                                glyph = ManagerGlyph.FOLDER,
                                size = 14.dp,
                                tint = palette.muted,
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (isRoot) "根目录" else relativeDir,
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.muted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "${group.files.size} 个 · ${Formatters.formatBytes(group.totalBytes)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.muted,
                            )
                        }
                        ManagerCard {
                            Column {
                                group.files.forEachIndexed { index, record ->
                                    if (index > 0) VerticalDivider(inset = 2.dp)
                                    FileListRow(
                                        record = record,
                                        onClick = { onOpenFile(record) },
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

@Composable
private fun FileListRow(
    record: FileRecord,
    onClick: () -> Unit,
) {
    val palette = LocalManagerColors.current
    val tone = categoryTone(record.category, palette)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .pressClickable(role = androidx.compose.ui.semantics.Role.Button, pressedScale = 0.97f, onClick = onClick)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FileThumbnail(
            record = record,
            tone = tone,
            size = 40.dp,
            fallback = {
                IconBadge(
                    glyph = categoryGlyph(record.category),
                    tone = tone,
                    size = 40.dp,
                    iconSize = 20.dp,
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
                text = "${record.category.label}文件",
                style = MaterialTheme.typography.bodySmall,
                color = palette.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = Formatters.formatBytes(record.sizeBytes),
                style = MaterialTheme.typography.labelLarge,
                color = palette.text,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = Formatters.formatDate(record.lastModified),
                style = MaterialTheme.typography.labelSmall,
                color = palette.muted,
            )
        }
        Spacer(Modifier.width(2.dp))
        ManagerIcon(
            glyph = ManagerGlyph.CHEVRON_RIGHT,
            size = 16.dp,
            tint = palette.muted,
        )
    }
}

@Composable
private fun CacheCleanupSection(
    result: StorageScanResult,
    busy: Boolean,
    cleaning: Boolean,
    onClean: () -> Unit,
) {
    val palette = LocalManagerColors.current
    var showConfirm by remember { mutableStateOf(false) }
    val totalSize = result.cacheDirs.sumOf { it.sizeBytes }
    Column(modifier = Modifier.staggeredEntrance(3)) {
        SectionHeader(
            title = "缓存清理建议",
            subtitle = "共 ${result.cacheDirs.size} 个目录，清理内容并保留目录本身",
        )
        ManagerCard {
            Column {
                if (result.cacheDirs.isEmpty()) {
                    Text(
                        text = "未发现可清理的缓存目录。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.muted,
                    )
                } else {
                    result.cacheDirs.forEachIndexed { index, suggestion ->
                        if (index > 0) VerticalDivider(inset = 2.dp)
                        CacheRow(rootPath = result.rootPath, suggestion = suggestion)
                    }
                    Spacer(Modifier.height(12.dp))
                    PrimaryButton(
                        text = if (cleaning) {
                            "正在清理缓存…"
                        } else {
                            "清理全部缓存（释放 ${Formatters.formatBytes(totalSize)}）"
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
        ConfirmDialog(
            title = "确认清理缓存？",
            message = "将清理 ${result.cacheDirs.size} 个缓存目录内的文件，预计释放 ${Formatters.formatBytes(totalSize)}。缓存目录本身会保留，其他文件不受影响。",
            confirmText = "确认清理",
            onConfirm = {
                showConfirm = false
                onClean()
            },
            onDismiss = { showConfirm = false },
            danger = false,
            glyph = ManagerGlyph.CLEAN,
        )
    }
}

@Composable
private fun CacheRow(rootPath: String, suggestion: CacheSuggestion) {
    val palette = LocalManagerColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconBadge(
            glyph = if (suggestion.isOwnAppCache) ManagerGlyph.CLEAN else ManagerGlyph.FOLDER,
            tone = warningTone(palette),
            size = 40.dp,
            iconSize = 20.dp,
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = suggestion.name,
                style = MaterialTheme.typography.titleSmall,
                color = palette.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = if (suggestion.isOwnAppCache) {
                    "本应用缓存 · ${suggestion.fileCount} 个文件"
                } else {
                    "${relativeDisplayPath(rootPath, suggestion.path)} · ${suggestion.fileCount} 个文件"
                },
                style = MaterialTheme.typography.bodySmall,
                color = palette.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = Formatters.formatBytes(suggestion.sizeBytes),
            style = MaterialTheme.typography.labelLarge,
            color = palette.text,
        )
    }
}

@Composable
private fun EmptyDirsSection(
    result: StorageScanResult,
    busy: Boolean,
    cleaning: Boolean,
    onClean: () -> Unit,
) {
    val palette = LocalManagerColors.current
    var showConfirm by remember { mutableStateOf(false) }
    Column(modifier = Modifier.staggeredEntrance(4)) {
        SectionHeader(
            title = "空文件夹建议",
            subtitle = "共 ${result.emptyDirs.size} 个，仅删除完全为空的目录",
        )
        ManagerCard {
            Column {
                if (result.emptyDirs.isEmpty()) {
                    Text(
                        text = "未发现空文件夹。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.muted,
                    )
                } else {
                    result.emptyDirs.forEachIndexed { index, suggestion ->
                        if (index > 0) VerticalDivider(inset = 2.dp)
                        EmptyDirRow(rootPath = result.rootPath, suggestion = suggestion)
                    }
                    Spacer(Modifier.height(12.dp))
                    SecondaryButton(
                        text = if (cleaning) {
                            "正在移除空文件夹…"
                        } else {
                            "移除全部空文件夹（${result.emptyDirs.size} 个）"
                        },
                        onClick = { showConfirm = true },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth(),
                        glyph = ManagerGlyph.TRASH,
                        tint = palette.danger,
                    )
                }
            }
        }
    }
    if (showConfirm) {
        ConfirmDialog(
            title = "确认移除空文件夹？",
            message = "将删除 ${result.emptyDirs.size} 个完全为空的文件夹（不包含 Android 等受保护目录）。非空目录不会被删除，此操作不可恢复。",
            confirmText = "确认移除",
            onConfirm = {
                showConfirm = false
                onClean()
            },
            onDismiss = { showConfirm = false },
            danger = true,
            glyph = ManagerGlyph.FOLDER,
        )
    }
}

@Composable
private fun EmptyDirRow(rootPath: String, suggestion: EmptyDirSuggestion) {
    val palette = LocalManagerColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconBadge(
            glyph = ManagerGlyph.FOLDER,
            tone = ManagerTone(palette.accentSoft, palette.onAccentSoft),
            size = 40.dp,
            iconSize = 20.dp,
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = suggestion.name,
                style = MaterialTheme.typography.titleSmall,
                color = palette.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = relativeDisplayPath(rootPath, suggestion.path),
                style = MaterialTheme.typography.bodySmall,
                color = palette.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        StatusPill(text = "空")
    }
}
