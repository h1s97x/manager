package com.zenkit.manager.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zenkit.manager.R
import com.zenkit.manager.domain.Formatters
import com.zenkit.manager.domain.model.AppFilter
import com.zenkit.manager.domain.model.AppSort
import com.zenkit.manager.domain.model.InstalledAppInfo
import com.zenkit.manager.ui.ManagerRoute
import com.zenkit.manager.ui.ManagerUiState
import com.zenkit.manager.ui.ManagerViewModel
import com.zenkit.manager.ui.appFilterLabel
import com.zenkit.manager.ui.appSortLabel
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
import com.zenkit.manager.ui.localizedDate
import com.zenkit.manager.ui.localizedError
import com.zenkit.manager.ui.theme.LocalManagerColors
import com.zenkit.manager.ui.theme.ManagerGlyph
import com.zenkit.manager.ui.theme.ManagerIcon
import com.zenkit.manager.ui.theme.ManagerShapes
import com.zenkit.manager.ui.theme.pressClickable
import com.zenkit.manager.ui.theme.staggeredEntrance
import com.zenkit.manager.ui.theme.successTone

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppsScreen(
    state: ManagerUiState,
    viewModel: ManagerViewModel,
) {
    val palette = LocalManagerColors.current
    val apps = state.apps
    val appsError = localizedError(apps.error, apps.errorResId)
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
                title = stringResource(R.string.apps_title),
                subtitle = if (firstLoad) {
                    stringResource(R.string.apps_loading)
                } else {
                    stringResource(R.string.apps_summary, apps.apps.size, apps.userCount, apps.systemCount)
                },
                large = true,
                actions = {
                    IconActionButton(
                        glyph = ManagerGlyph.REFRESH,
                        onClick = viewModel::refreshApps,
                        contentDescription = stringResource(R.string.apps_refresh),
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
                                    text = stringResource(R.string.apps_total_storage),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = palette.onAccentSoft.copy(alpha = 0.72f),
                                )
                                Text(
                                    text = if (firstLoad) stringResource(R.string.apps_loading_short) else Formatters.formatBytes(apps.totalBytes),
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
                                stringResource(R.string.apps_reading_sizes)
                            } else if (apps.exactSizes) {
                                stringResource(R.string.apps_exact_size_hint)
                            } else {
                                stringResource(R.string.apps_estimate_size_hint)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.onAccentSoft.copy(alpha = 0.76f),
                        )
                        if (!firstLoad && apps.exactSizes) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = stringResource(
                                    R.string.app_detail_size_breakdown,
                                    Formatters.formatBytes(apps.totalApkBytes),
                                    Formatters.formatBytes(apps.totalDataBytes),
                                    Formatters.formatBytes(apps.totalCacheBytes),
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.onAccentSoft.copy(alpha = 0.76f),
                            )
                        }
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
                            text = stringResource(R.string.apps_usage_hint),
                            glyph = ManagerGlyph.USAGE,
                        )
                        SecondaryButton(
                            text = stringResource(R.string.app_detail_grant_usage),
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
                            text = stringResource(R.string.apps_load_failed_prefix, appsError),
                            glyph = ManagerGlyph.WARNING,
                            tint = palette.danger,
                        )
                        SecondaryButton(
                            text = stringResource(R.string.apps_retry),
                            onClick = viewModel::refreshApps,
                            modifier = Modifier.fillMaxWidth(),
                            glyph = ManagerGlyph.REFRESH,
                        )
                    }
                }

                Column(modifier = Modifier.staggeredEntrance(2)) {
                    SectionHeader(
                        title = stringResource(R.string.apps_sort_filter),
                        subtitle = stringResource(R.string.apps_sort_filter_hint),
                    )
                    ManagerCard {
                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                AppFilter.entries.forEach { filter ->
                                    ManagerChip(
                                        text = appFilterLabel(filter),
                                        selected = apps.filter == filter,
                                        onClick = { viewModel.changeAppFilter(filter) },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                AppSort.entries.forEach { sort ->
                                    ManagerChip(
                                        text = appSortLabel(sort),
                                        selected = apps.sort == sort,
                                        onClick = { viewModel.changeAppSort(sort) },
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
                    title = stringResource(R.string.apps_list_title),
                    subtitle = when {
                        firstLoad -> stringResource(R.string.apps_loading)
                        apps.searching -> stringResource(R.string.apps_search_result, apps.query.trim(), visible.size)
                        else -> stringResource(R.string.apps_showing_count, visible.size)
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
                            apps.apps.isEmpty() && apps.error != null -> stringResource(R.string.apps_load_failed_title)
                            apps.apps.isEmpty() -> stringResource(R.string.apps_empty_no_apps)
                            apps.searching -> stringResource(R.string.apps_empty_no_match)
                            else -> stringResource(R.string.apps_empty_no_filter_match)
                        },
                        message = when {
                            apps.apps.isEmpty() && apps.error != null -> stringResource(R.string.apps_empty_failed_message, appsError)
                            apps.apps.isEmpty() -> stringResource(R.string.apps_empty_unloaded_message)
                            apps.searching -> stringResource(R.string.apps_empty_search_message)
                            else -> stringResource(R.string.apps_empty_filter_message)
                        },
                        actionText = when {
                            apps.apps.isEmpty() -> stringResource(R.string.apps_retry)
                            apps.searching -> stringResource(R.string.apps_clear_search)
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
    val clearSearchDescription = stringResource(R.string.apps_clear_search)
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
                            text = stringResource(R.string.apps_search_placeholder),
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
                            .semantics { contentDescription = clearSearchDescription },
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
                text = stringResource(R.string.apps_row_version, app.versionName, app.targetSdk),
                style = MaterialTheme.typography.bodySmall,
                color = palette.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = stringResource(R.string.apps_row_installed, localizedDate(app.firstInstallTime)),
                style = MaterialTheme.typography.bodySmall,
                color = palette.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (app.size.exact) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = stringResource(
                        R.string.app_detail_size_breakdown,
                        Formatters.formatBytes(app.size.apkBytes),
                        Formatters.formatBytes(app.size.dataBytes),
                        Formatters.formatBytes(app.size.cacheBytes),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.muted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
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
                StatusPill(text = stringResource(R.string.apps_badge_exact), tone = successTone(palette))
            } else {
                StatusPill(text = stringResource(R.string.apps_badge_estimate))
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
    StatusPill(text = stringResource(R.string.apps_badge_system))
}
