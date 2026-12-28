package com.zenkit.manager.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zenkit.manager.domain.Formatters
import com.zenkit.manager.domain.model.AppFilter
import com.zenkit.manager.domain.model.AppSort
import com.zenkit.manager.domain.model.InstalledAppInfo
import com.zenkit.manager.ui.ManagerRoute
import com.zenkit.manager.ui.ManagerUiState
import com.zenkit.manager.ui.ManagerViewModel
import com.zenkit.manager.ui.components.EmptyState
import com.zenkit.manager.ui.components.IconActionButton
import com.zenkit.manager.ui.components.IconBadge
import com.zenkit.manager.ui.components.InlineNotice
import com.zenkit.manager.ui.components.ManagerCard
import com.zenkit.manager.ui.components.ManagerChip
import com.zenkit.manager.ui.theme.ManagerIcon
import com.zenkit.manager.ui.components.ManagerTopBar
import com.zenkit.manager.ui.components.SecondaryButton
import com.zenkit.manager.ui.components.SectionHeader
import com.zenkit.manager.ui.theme.LocalManagerColors
import com.zenkit.manager.ui.theme.ManagerGlyph
import com.zenkit.manager.ui.theme.bounceClick
import com.zenkit.manager.ui.theme.staggeredEntrance

@Composable
fun AppsScreen(
    state: ManagerUiState,
    viewModel: ManagerViewModel,
) {
    val extra = LocalManagerColors.current
    val apps = state.apps
    val visible = apps.visibleApps
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
    ) {
        item {
            ManagerTopBar(
                title = "应用管理",
                subtitle = "共 ${apps.apps.size} 个 · 第三方 ${apps.userCount} 个 · 系统 ${apps.systemCount} 个",
                actions = {
                    IconActionButton(
                        glyph = ManagerGlyph.REFRESH,
                        onClick = viewModel::refreshApps,
                        contentDescription = "刷新应用列表",
                        enabled = !apps.loading,
                    )
                },
            )
        }
        item {
            Column(
                modifier = Modifier.padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ManagerCard(modifier = Modifier.staggeredEntrance(0)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconBadge(
                            glyph = ManagerGlyph.APPS,
                            tint = MaterialTheme.colorScheme.primary,
                            size = 40.dp,
                            iconSize = 21.dp,
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = "应用总占用",
                                style = MaterialTheme.typography.labelLarge,
                                color = extra.secondaryText,
                            )
                            Text(
                                text = if (apps.loading && apps.apps.isEmpty()) "读取中…" else Formatters.formatBytes(apps.totalBytes),
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        if (apps.loading) {
                            CircularProgressIndicator(
                                color = MaterialTheme.colorScheme.primary,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = if (apps.exactSizes) {
                            "大小包含安装包、数据与缓存（来自系统统计）"
                        } else {
                            "当前仅统计安装包体积，未包含应用数据与缓存"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = extra.secondaryText,
                    )
                }

                if (!apps.exactSizes && !apps.loading && apps.apps.isNotEmpty()) {
                    Column(
                        modifier = Modifier.staggeredEntrance(1),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        InlineNotice(
                            text = "授予「使用情况访问」权限后，可通过系统接口读取每个应用的精确大小（安装包 + 数据 + 缓存）。",
                            glyph = ManagerGlyph.USAGE,
                        )
                        SecondaryButton(
                            text = "前往授权使用情况访问",
                            onClick = viewModel::openUsageAccessSettings,
                            modifier = Modifier.fillMaxWidth(),
                            glyph = ManagerGlyph.USAGE,
                        )
                    }
                }

                if (apps.error != null) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        InlineNotice(
                            text = "应用列表读取失败：${apps.error}",
                            glyph = ManagerGlyph.WARNING,
                            tint = extra.danger,
                        )
                        SecondaryButton(
                            text = "重新读取",
                            onClick = viewModel::refreshApps,
                            modifier = Modifier.fillMaxWidth(),
                            glyph = ManagerGlyph.REFRESH,
                        )
                    }
                }

                Column(modifier = Modifier.staggeredEntrance(2)) {
                    SectionHeader(
                        title = "排序与筛选",
                        subtitle = "按大小排序可快速发现占用较大的应用",
                    )
                    ManagerCard {
                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                AppFilter.entries.forEach { filter ->
                                    ManagerChip(
                                        text = filter.label,
                                        selected = apps.filter == filter,
                                        onClick = { viewModel.changeAppFilter(filter) },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                AppSort.entries.forEach { sort ->
                                    ManagerChip(
                                        text = sort.label,
                                        selected = apps.sort == sort,
                                        onClick = { viewModel.changeAppSort(sort) },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                    }
                }

                SectionHeader(
                    title = "应用列表",
                    subtitle = "当前显示 ${visible.size} 个",
                )
            }
        }

        if (apps.loading && apps.apps.isEmpty()) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 36.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.primary,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(26.dp),
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "正在读取已安装应用…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = extra.secondaryText,
                    )
                }
            }
        } else if (visible.isEmpty()) {
            item {
                EmptyState(
                    glyph = ManagerGlyph.APPS,
                    title = "暂无应用",
                    message = if (apps.apps.isEmpty()) "未读取到已安装应用，可尝试刷新。" else "当前筛选条件下没有应用。",
                )
            }
        } else {
            itemsIndexed(
                items = visible,
                key = { _, item -> item.packageName },
            ) { index, app ->
                val rowModifier = if (index < 8) Modifier.staggeredEntrance(index) else Modifier
                BoxedAppRow(
                    app = app,
                    modifier = rowModifier
                        .padding(horizontal = 20.dp)
                        .padding(bottom = 10.dp),
                    onClick = { viewModel.openRoute(ManagerRoute.AppDetail(app.packageName)) },
                )
            }
        }
    }
}

@Composable
private fun BoxedAppRow(
    app: InstalledAppInfo,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    ManagerCard(
        modifier = modifier,
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
    ) {
        AppRowContent(app = app)
    }
}

@Composable
fun AppRowContent(app: InstalledAppInfo) {
    val extra = LocalManagerColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(packageName = app.packageName, label = app.label, size = 44.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = app.label,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (app.isSystem) {
                    Spacer(Modifier.width(6.dp))
                    SystemTag()
                }
            }
            Spacer(Modifier.height(2.dp))
            Text(
                text = "版本 ${app.versionName} · 目标 SDK ${app.targetSdk}",
                style = MaterialTheme.typography.bodySmall,
                color = extra.secondaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = "安装于 ${Formatters.formatDate(app.firstInstallTime)}",
                style = MaterialTheme.typography.bodySmall,
                color = extra.secondaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = Formatters.formatBytes(app.size.totalBytes),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = if (app.size.exact) "精确" else "安装包估算",
                style = MaterialTheme.typography.labelSmall,
                color = extra.secondaryText,
            )
        }
        Spacer(Modifier.width(2.dp))
        ManagerIcon(
            glyph = ManagerGlyph.CHEVRON_RIGHT,
            size = 16.dp,
            tint = extra.secondaryText,
        )
    }
}

@Composable
fun SystemTag() {
    val extra = LocalManagerColors.current
    val shape = RoundedCornerShape(50)
    Text(
        text = "系统",
        style = MaterialTheme.typography.labelSmall,
        color = extra.secondaryText,
        modifier = Modifier
            .clip(shape)
            .background(extra.chipBackground)
            .padding(horizontal = 7.dp, vertical = 2.dp),
    )
}
