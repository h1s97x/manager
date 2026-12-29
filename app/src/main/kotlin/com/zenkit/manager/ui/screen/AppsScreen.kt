package com.zenkit.manager.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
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
import com.zenkit.manager.ui.components.InlineNotice
import com.zenkit.manager.ui.components.ManagerCard
import com.zenkit.manager.ui.components.ManagerChip
import com.zenkit.manager.ui.components.ManagerTopBar
import com.zenkit.manager.ui.components.SecondaryButton
import com.zenkit.manager.ui.components.SectionHeader
import com.zenkit.manager.ui.components.SkeletonList
import com.zenkit.manager.ui.components.StatusPill
import com.zenkit.manager.ui.theme.LocalManagerColors
import com.zenkit.manager.ui.theme.ManagerGlyph
import com.zenkit.manager.ui.theme.ManagerIcon
import com.zenkit.manager.ui.theme.ManagerShapes
import com.zenkit.manager.ui.theme.pressClickable
import com.zenkit.manager.ui.theme.staggeredEntrance
import com.zenkit.manager.ui.theme.successTone

@Composable
fun AppsScreen(
    state: ManagerUiState,
    viewModel: ManagerViewModel,
) {
    val palette = LocalManagerColors.current
    val apps = state.apps
    val visible = remember(apps.apps, apps.sort, apps.filter, apps.query) { apps.visibleApps }
    val firstLoad = apps.loading && apps.apps.isEmpty()
    val emptyAction: (() -> Unit)? = when {
        apps.apps.isEmpty() -> viewModel::refreshApps
        apps.searching -> ({ viewModel.changeAppQuery("") })
        else -> null
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
    ) {
        item {
            ManagerTopBar(
                title = "应用管理",
                subtitle = if (firstLoad) {
                    "正在读取已安装应用…"
                } else {
                    "共 ${apps.apps.size} 个 · 第三方 ${apps.userCount} 个 · 系统 ${apps.systemCount} 个"
                },
                large = true,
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
                                ManagerIcon(
                                    glyph = ManagerGlyph.APPS,
                                    size = 20.dp,
                                    tint = palette.onAccentSoft,
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = "应用总占用",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = palette.onAccentSoft.copy(alpha = 0.72f),
                                )
                                Text(
                                    text = if (firstLoad) "读取中…" else Formatters.formatBytes(apps.totalBytes),
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = palette.onAccentSoft,
                                )
                            }
                            if (apps.loading) {
                                CircularProgressIndicator(
                                    color = palette.accent,
                                    trackColor = palette.accent.copy(alpha = 0.18f),
                                    strokeWidth = 2.5.dp,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = if (firstLoad) {
                                "正在读取应用大小…"
                            } else if (apps.exactSizes) {
                                "大小包含安装包、数据与缓存（来自系统统计）"
                            } else {
                                "当前仅统计安装包体积，未包含应用数据与缓存"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.onAccentSoft.copy(alpha = 0.76f),
                        )
                    }
                }

                if (firstLoad) {
                    SkeletonList(rows = 5, modifier = Modifier.staggeredEntrance(1))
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

                if (apps.error != null && apps.apps.isNotEmpty()) {
                    Column(
                        modifier = Modifier.staggeredEntrance(1),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        InlineNotice(
                            text = "应用列表读取失败：${apps.error}",
                            glyph = ManagerGlyph.WARNING,
                            tint = palette.danger,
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

                AppSearchField(
                    query = apps.query,
                    onQueryChange = viewModel::changeAppQuery,
                    modifier = Modifier.staggeredEntrance(3),
                )

                SectionHeader(
                    title = "应用列表",
                    subtitle = when {
                        firstLoad -> "正在读取已安装应用…"
                        apps.searching -> "搜索「${apps.query.trim()}」· 显示 ${visible.size} 个"
                        else -> "当前显示 ${visible.size} 个"
                    },
                )
            }
        }

        if (!firstLoad) {
            if (visible.isEmpty()) {
                item {
                    EmptyState(
                        glyph = ManagerGlyph.APPS,
                        title = when {
                            apps.apps.isEmpty() && apps.error != null -> "应用列表读取失败"
                            apps.apps.isEmpty() -> "未读取到应用"
                            apps.searching -> "没有找到匹配的应用"
                            else -> "没有符合条件的应用"
                        },
                        message = when {
                            apps.apps.isEmpty() && apps.error != null -> "${apps.error}，可尝试重新读取。"
                            apps.apps.isEmpty() -> "未读取到已安装应用，可尝试重新读取。"
                            apps.searching -> "没有名称或包名匹配的应用，换个关键词或清空搜索试试。"
                            else -> "当前筛选条件下没有应用，换个条件试试。"
                        },
                        actionText = when {
                            apps.apps.isEmpty() -> "重新读取"
                            apps.searching -> "清空搜索"
                            else -> null
                        },
                        onAction = emptyAction,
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
}

/** 应用搜索框：按名称或包名实时过滤，带清除按钮，键盘搜索键收起输入焦点。 */
@Composable
private fun AppSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalManagerColors.current
    val focusManager = LocalFocusManager.current
    val shape = ManagerShapes.Pill
    BasicTextField(
        value = query,
        onValueChange = onQueryChange,
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyMedium.copy(color = palette.text),
        cursorBrush = SolidColor(palette.accent),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
        modifier = modifier.fillMaxWidth(),
        decorationBox = { innerTextField ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(shape)
                    .background(palette.surfaceHigh)
                    .border(1.dp, palette.hairline, shape)
                    .padding(start = 14.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ManagerIcon(glyph = ManagerGlyph.SEARCH, size = 18.dp, tint = palette.muted)
                Spacer(Modifier.width(8.dp))
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) {
                        Text(
                            text = "搜索应用名称或包名",
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.muted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    innerTextField()
                }
                if (query.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .pressClickable(role = Role.Button, pressedScale = 0.88f) {
                                onQueryChange("")
                                focusManager.clearFocus()
                            }
                            .semantics { contentDescription = "清除搜索" },
                        contentAlignment = Alignment.Center,
                    ) {
                        ManagerIcon(glyph = ManagerGlyph.CLOSE, size = 16.dp, tint = palette.muted)
                    }
                }
            }
        },
    )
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
    val palette = LocalManagerColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(
            packageName = app.packageName,
            label = app.label,
            size = 44.dp,
            updateStamp = app.lastUpdateTime,
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = app.label,
                    style = MaterialTheme.typography.titleSmall,
                    color = palette.text,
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
                color = palette.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = "安装于 ${Formatters.formatDate(app.firstInstallTime)}",
                style = MaterialTheme.typography.bodySmall,
                color = palette.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = Formatters.formatBytes(app.size.totalBytes),
                style = MaterialTheme.typography.labelLarge,
                color = palette.text,
            )
            Spacer(Modifier.height(3.dp))
            if (app.size.exact) {
                StatusPill(text = "精确", tone = successTone(palette))
            } else {
                StatusPill(text = "安装包估算")
            }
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
fun SystemTag() {
    StatusPill(text = "系统")
}
