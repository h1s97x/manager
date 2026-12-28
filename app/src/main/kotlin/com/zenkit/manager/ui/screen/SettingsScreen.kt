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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.zenkit.manager.BuildConfig
import com.zenkit.manager.domain.PermissionPolicy
import com.zenkit.manager.domain.StorageAccessMode
import com.zenkit.manager.domain.model.ThemeMode
import com.zenkit.manager.ui.ManagerTab
import com.zenkit.manager.ui.ManagerUiState
import com.zenkit.manager.ui.ManagerViewModel
import com.zenkit.manager.ui.components.IconBadge
import com.zenkit.manager.ui.components.ManagerCard
import com.zenkit.manager.ui.components.ManagerChip
import com.zenkit.manager.ui.theme.ManagerIcon
import com.zenkit.manager.ui.components.ManagerTopBar
import com.zenkit.manager.ui.components.SectionHeader
import com.zenkit.manager.ui.theme.LocalManagerColors
import com.zenkit.manager.ui.theme.ManagerGlyph
import com.zenkit.manager.ui.theme.staggeredEntrance

@Composable
fun SettingsScreen(
    state: ManagerUiState,
    viewModel: ManagerViewModel,
) {
    val extra = LocalManagerColors.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp),
    ) {
        ManagerTopBar(title = "设置", subtitle = "外观、权限与隐私")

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
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = "主题外观",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = "当前：${state.settings.themeMode.label}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = extra.secondaryText,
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
                            color = extra.secondaryText,
                        )
                    }
                }
            }

            Column(Modifier.staggeredEntrance(1)) {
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
                                tint = if (state.accessMode == StorageAccessMode.NONE) extra.warning else extra.success,
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = "存储访问权限",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = if (state.accessMode == StorageAccessMode.NONE) {
                                        "未授权 · 需要${state.requiredMode.label}"
                                    } else {
                                        "已授权 · ${state.accessMode.label}"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = extra.secondaryText,
                                )
                            }
                            ManagerIcon(
                                glyph = ManagerGlyph.CHEVRON_RIGHT,
                                size = 20.dp,
                                tint = extra.secondaryText,
                            )
                        }
                    }

                    ManagerCard(onClick = viewModel::openUsageAccessSettings) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconBadge(
                                glyph = ManagerGlyph.USAGE,
                                tint = if (state.hasUsageAccess) extra.success else MaterialTheme.colorScheme.primary,
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = "应用精确大小",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = if (state.hasUsageAccess) {
                                        "已授权使用情况访问，可统计应用数据与缓存"
                                    } else {
                                        "未授权 · 当前按安装包体积估算，点击前往授权"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = extra.secondaryText,
                                )
                            }
                            ManagerIcon(
                                glyph = ManagerGlyph.CHEVRON_RIGHT,
                                size = 20.dp,
                                tint = extra.secondaryText,
                            )
                        }
                    }
                }
            }

            Column(Modifier.staggeredEntrance(2)) {
                SectionHeader(title = "隐私")
                ManagerCard {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconBadge(
                                glyph = ManagerGlyph.LOCK,
                                tint = extra.success,
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = "隐私说明",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = "数据只留在你的设备上",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = extra.secondaryText,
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

            Column(Modifier.staggeredEntrance(3)) {
                SectionHeader(title = "关于")
                ManagerCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconBadge(
                            glyph = ManagerGlyph.DEVICE,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = "手机管家",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "版本 ${BuildConfig.VERSION_NAME} · Apache-2.0 许可",
                                style = MaterialTheme.typography.bodySmall,
                                color = extra.secondaryText,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "要求 Android 8.0+（API 26+）",
                                style = MaterialTheme.typography.bodySmall,
                                color = extra.secondaryText,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PrivacyLine(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(vertical = 4.dp),
    )
}
