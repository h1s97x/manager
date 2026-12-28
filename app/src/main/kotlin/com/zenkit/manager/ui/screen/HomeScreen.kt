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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.zenkit.manager.domain.Formatters
import com.zenkit.manager.domain.model.BatteryState
import com.zenkit.manager.domain.model.BatteryStatus
import com.zenkit.manager.domain.model.DeviceOverview
import com.zenkit.manager.domain.model.DeviceStorageStatus
import com.zenkit.manager.domain.model.MemoryStatus
import com.zenkit.manager.ui.ManagerTab
import com.zenkit.manager.ui.ManagerUiState
import com.zenkit.manager.ui.ManagerViewModel
import com.zenkit.manager.ui.components.IconBadge
import com.zenkit.manager.ui.components.IconActionButton
import com.zenkit.manager.ui.components.InlineNotice
import com.zenkit.manager.ui.components.ManagerCard
import com.zenkit.manager.ui.theme.ManagerIcon
import com.zenkit.manager.ui.components.ManagerProgressBar
import com.zenkit.manager.ui.components.ManagerTopBar
import com.zenkit.manager.ui.components.SecondaryButton
import com.zenkit.manager.ui.theme.LocalManagerColors
import com.zenkit.manager.ui.theme.ManagerGlyph
import com.zenkit.manager.ui.theme.staggeredEntrance

@Composable
fun HomeScreen(
    state: ManagerUiState,
    viewModel: ManagerViewModel,
) {
    val extra = LocalManagerColors.current
    val overview = state.overview.overview
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp),
    ) {
        ManagerTopBar(
            title = "手机管家",
            subtitle = "本地存储与应用管理",
            actions = {
                IconActionButton(
                    glyph = ManagerGlyph.REFRESH,
                    onClick = viewModel::refreshOverview,
                    contentDescription = "刷新设备状态",
                )
            },
        )
        Column(
            modifier = Modifier.padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            StorageHeroCard(
                overview = overview,
                overviewLoading = state.overview.loading,
                modifier = Modifier.staggeredEntrance(0),
            )

            if (state.overview.error != null) {
                Column(
                    modifier = Modifier.staggeredEntrance(1),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    InlineNotice(
                        text = "设备状态读取失败：${state.overview.error}",
                        glyph = ManagerGlyph.WARNING,
                        tint = extra.danger,
                    )
                    SecondaryButton(
                        text = "重新读取",
                        onClick = viewModel::refreshOverview,
                        modifier = Modifier.fillMaxWidth(),
                        glyph = ManagerGlyph.REFRESH,
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .staggeredEntrance(1),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                MemoryCard(
                    memory = overview?.memory,
                    loading = state.overview.loading && overview == null,
                    modifier = Modifier.weight(1f),
                )
                BatteryCard(
                    battery = overview?.battery,
                    loading = state.overview.loading && overview == null,
                    modifier = Modifier.weight(1f),
                )
            }

            ManagerCard(
                modifier = Modifier.staggeredEntrance(2),
                onClick = { viewModel.selectTab(ManagerTab.APPS) },
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(glyph = ManagerGlyph.APPS, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "已安装应用",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = if (overview != null) {
                                "共 ${overview.installedAppCount} 个 · 第三方 ${overview.userAppCount} 个"
                            } else {
                                "正在统计应用数量…"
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

            if (state.accessMode == com.zenkit.manager.domain.StorageAccessMode.NONE) {
                ManagerCard(
                    modifier = Modifier.staggeredEntrance(3),
                    onClick = { viewModel.selectTab(ManagerTab.STORAGE) },
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconBadge(glyph = ManagerGlyph.SHIELD, tint = extra.warning)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = "开启存储权限",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "授权后可分析大文件、缓存与空文件夹",
                                style = MaterialTheme.typography.bodySmall,
                                color = extra.secondaryText,
                            )
                        }
                        Text(
                            text = "去授权",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            } else {
                ManagerCard(
                    modifier = Modifier.staggeredEntrance(3),
                    onClick = { viewModel.selectTab(ManagerTab.STORAGE) },
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconBadge(glyph = ManagerGlyph.CLEAN, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = "存储分析",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "按类别统计、查找大文件、清理缓存与空文件夹",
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

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp)
                    .staggeredEntrance(4),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ManagerIcon(
                    glyph = ManagerGlyph.LOCK,
                    size = 14.dp,
                    tint = extra.success,
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "纯本地离线运行 · 不申请网络权限",
                    style = MaterialTheme.typography.bodySmall,
                    color = extra.secondaryText,
                )
            }
        }
    }
}

@Composable
private fun StorageHeroCard(
    overview: DeviceOverview?,
    overviewLoading: Boolean,
    modifier: Modifier = Modifier,
) {
    val extra = LocalManagerColors.current
    val storage: DeviceStorageStatus? = overview?.storage
    val white = Color.White
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(Brush.linearGradient(listOf(extra.heroStart, extra.heroEnd)))
            .padding(20.dp),
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ManagerIcon(glyph = ManagerGlyph.SHIELD, size = 18.dp, tint = white)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "存储空间",
                    style = MaterialTheme.typography.titleMedium,
                    color = white,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = "纯本地分析",
                    style = MaterialTheme.typography.labelMedium,
                    color = white.copy(alpha = 0.78f),
                )
            }
            Spacer(Modifier.height(16.dp))
            if (storage == null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (overviewLoading) {
                        CircularProgressIndicator(
                            color = white,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                    }
                    Text(
                        text = if (overviewLoading) "正在读取存储状态…" else "暂无存储数据",
                        style = MaterialTheme.typography.bodyMedium,
                        color = white.copy(alpha = 0.88f),
                    )
                }
                Spacer(Modifier.height(16.dp))
                ManagerProgressBar(
                    progress = 0f,
                    color = white,
                    trackColor = white.copy(alpha = 0.24f),
                    height = 10.dp,
                )
            } else {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = Formatters.formatBytes(storage.usedBytes),
                        style = MaterialTheme.typography.headlineMedium,
                        color = white,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "已用 / ${Formatters.formatBytes(storage.totalBytes)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = white.copy(alpha = 0.8f),
                        modifier = Modifier.padding(bottom = 2.dp),
                    )
                }
                Spacer(Modifier.height(16.dp))
                ManagerProgressBar(
                    progress = storage.usedRatio,
                    color = white,
                    trackColor = white.copy(alpha = 0.24f),
                    height = 10.dp,
                )
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "已用 ${storage.usedPercent}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = white.copy(alpha = 0.86f),
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        text = "可用 ${Formatters.formatBytes(storage.availableBytes)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = white,
                    )
                }
            }
        }
    }
}

@Composable
private fun MemoryCard(
    memory: MemoryStatus?,
    loading: Boolean,
    modifier: Modifier = Modifier,
) {
    val extra = LocalManagerColors.current
    val tint = Color(0xFF14B8A6)
    ManagerCard(modifier = modifier) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBadge(glyph = ManagerGlyph.MEMORY, tint = tint, size = 34.dp, iconSize = 18.dp)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "运行内存",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = when {
                    loading && memory == null -> "读取中…"
                    memory == null -> "--"
                    else -> Formatters.formatBytes(memory.usedBytes)
                },
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = if (memory != null) "共 ${Formatters.formatBytes(memory.totalBytes)}" else "内存状态",
                style = MaterialTheme.typography.bodySmall,
                color = extra.secondaryText,
            )
            Spacer(Modifier.height(10.dp))
            ManagerProgressBar(
                progress = memory?.usedRatio ?: 0f,
                color = tint,
                height = 6.dp,
            )
        }
    }
}

@Composable
private fun BatteryCard(
    battery: BatteryStatus?,
    loading: Boolean,
    modifier: Modifier = Modifier,
) {
    val extra = LocalManagerColors.current
    val charging = battery?.state == BatteryState.CHARGING || battery?.state == BatteryState.FULL
    val tint = if (charging) extra.success else extra.warning
    ManagerCard(modifier = modifier) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBadge(glyph = ManagerGlyph.BATTERY, tint = tint, size = 34.dp, iconSize = 18.dp)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "电池",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = when {
                    loading && battery == null -> "读取中…"
                    battery == null -> "--"
                    else -> "${battery.percent}%"
                },
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = battery?.state?.label ?: "电量状态",
                style = MaterialTheme.typography.bodySmall,
                color = extra.secondaryText,
            )
            Spacer(Modifier.height(10.dp))
            ManagerProgressBar(
                progress = (battery?.percent ?: 0) / 100f,
                color = tint,
                height = 6.dp,
            )
        }
    }
}
