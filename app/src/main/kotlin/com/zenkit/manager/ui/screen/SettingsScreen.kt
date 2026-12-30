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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.zenkit.manager.BuildConfig
import com.zenkit.manager.domain.Formatters
import com.zenkit.manager.domain.StorageAccessMode
import com.zenkit.manager.domain.model.CleanupRecord
import com.zenkit.manager.domain.model.ScanMode
import com.zenkit.manager.domain.model.ThemeMode
import com.zenkit.manager.ui.ManagerTab
import com.zenkit.manager.ui.ManagerUiState
import com.zenkit.manager.ui.ManagerViewModel
import com.zenkit.manager.ui.components.ConfirmDialog
import com.zenkit.manager.ui.components.IconBadge
import com.zenkit.manager.ui.components.ManagerCard
import com.zenkit.manager.ui.components.ManagerChip
import com.zenkit.manager.ui.components.ManagerTopBar
import com.zenkit.manager.ui.components.SectionHeader
import com.zenkit.manager.ui.components.VerticalDivider
import com.zenkit.manager.ui.theme.LocalManagerColors
import com.zenkit.manager.ui.theme.ManagerGlyph
import com.zenkit.manager.ui.theme.ManagerIcon
import com.zenkit.manager.ui.theme.ManagerShapes
import com.zenkit.manager.ui.theme.ManagerTone
import com.zenkit.manager.ui.theme.pressClickable
import com.zenkit.manager.ui.theme.staggeredEntrance
import com.zenkit.manager.ui.theme.successTone
import com.zenkit.manager.ui.theme.warningTone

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
        ManagerTopBar(title = "设置", subtitle = "外观、权限与隐私", large = true)

        Column(
            modifier = Modifier.padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.staggeredEntrance(0)) {
                SectionHeader(title = "外观")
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
                                    text = "主题外观",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = palette.text,
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = "当前：${state.settings.themeMode.label}",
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
                                    text = mode.label,
                                    selected = state.settings.themeMode == mode,
                                    onClick = { viewModel.setThemeMode(mode) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "选择「跟随系统」时，会随系统的深浅色模式自动切换。",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.muted,
                        )
                    }
                }
            }

            Column(Modifier.staggeredEntrance(1)) {
                SectionHeader(title = "扫描")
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
                                    text = "扫描上限",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = palette.text,
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = "当前：${state.settings.scanMode.label}",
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
                                    text = mode.label,
                                    selected = state.settings.scanMode == mode,
                                    onClick = { viewModel.setScanMode(mode) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "标准模式最多扫描 8 万个文件；增强模式最多扫描 20 万个文件，并保留更多文件记录、大文件与清理建议。" +
                                "切换后会按新上限重新扫描，大目录量下耗时更长。",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.muted,
                        )
                    }
                }
            }

            Column(Modifier.staggeredEntrance(2)) {
                SectionHeader(title = "权限")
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
                                    text = "存储访问权限",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = palette.text,
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = if (state.accessMode == StorageAccessMode.NONE) {
                                        "未授权 · 需要${state.requiredMode.label}"
                                    } else {
                                        "已授权 · ${state.accessMode.label}"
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
                                    text = "应用精确大小",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = palette.text,
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = if (state.hasUsageAccess) {
                                        "已授权使用情况访问，可统计应用数据与缓存"
                                    } else {
                                        "未授权 · 当前按安装包体积估算，点击前往授权"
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
                SectionHeader(title = "隐私")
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
                                    text = "隐私说明",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = palette.text,
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = "数据只留在你的设备上",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.muted,
                                )
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        PrivacyLine("• 完全离线：应用未申请 INTERNET 权限，不联网、不上传任何数据。")
                        PrivacyLine("• 最小读取：仅读取文件名称、大小、修改时间与已安装应用信息，用于本地展示与清理。")
                        PrivacyLine("• 确认后清理：所有删除操作都需要你二次确认，并自动跳过系统保护目录与符号链接。")
                    }
                }
            }

            Column(Modifier.staggeredEntrance(4)) {
                SectionHeader(title = "清理记录")
                CleanupHistoryCard(
                    records = state.cleanupHistory,
                    totalFreedBytes = state.cleanupStats.totalFreedBytes,
                    totalRemovedItems = state.cleanupStats.totalRemovedItems,
                    lastCleanupAtMillis = state.cleanupStats.lastCleanupAtMillis,
                    onClear = viewModel::clearCleanupHistory,
                )
            }

            Column(Modifier.staggeredEntrance(5)) {
                SectionHeader(title = "关于")
                ManagerCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconBadge(
                            glyph = ManagerGlyph.DEVICE,
                            tone = accentTone,
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = "手机管家",
                                style = MaterialTheme.typography.titleMedium,
                                color = palette.text,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "版本 ${BuildConfig.VERSION_NAME} · Apache-2.0 许可",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.muted,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "要求 Android 8.0+（API 26+）",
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
                            "暂无清理记录"
                        } else {
                            "累计释放 ${Formatters.formatBytes(totalFreedBytes)}"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.text,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = if (records.isEmpty()) {
                            "删除文件、清理缓存或空文件夹后，会在这里统计最近 ${com.zenkit.manager.domain.model.CleanupHistoryCodec.MAX_RECORDS} 次清理。"
                        } else {
                            "共 ${records.size} 次 · 处理 $totalRemovedItems 项 · 最近 ${
                                Formatters.formatDateTime(lastCleanupAtMillis ?: 0L)
                            }"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.muted,
                    )
                }
                if (records.isNotEmpty()) {
                    Text(
                        text = "清空",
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
                        text = "仅显示最近 5 条，共保存 ${records.size} 条记录。",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.muted,
                    )
                }
            }
        }
    }
    if (showClearConfirm) {
        ConfirmDialog(
            title = "确认清空清理记录？",
            message = "将删除本地保存的 ${records.size} 条清理记录与累计统计，清空后无法恢复。",
            confirmText = "确认清空",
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
                text = record.kind.label,
                style = MaterialTheme.typography.bodyMedium,
                color = palette.text,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = "${Formatters.formatDateTime(record.timestampMillis)} · 处理 ${record.removedItems} 项",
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
