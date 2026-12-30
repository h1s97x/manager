package com.zenkit.manager.ui.screen

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.zenkit.manager.R
import com.zenkit.manager.domain.Formatters
import com.zenkit.manager.domain.StorageAccessMode
import com.zenkit.manager.domain.model.BatteryState
import com.zenkit.manager.domain.model.BatteryStatus
import com.zenkit.manager.domain.model.DeviceOverview
import com.zenkit.manager.domain.model.DeviceStorageStatus
import com.zenkit.manager.domain.model.MemoryStatus
import com.zenkit.manager.ui.ManagerTab
import com.zenkit.manager.ui.ManagerUiState
import com.zenkit.manager.ui.ManagerViewModel
import com.zenkit.manager.ui.batteryStateLabel
import com.zenkit.manager.ui.components.IconActionButton
import com.zenkit.manager.ui.components.IconBadge
import com.zenkit.manager.ui.components.InlineNotice
import com.zenkit.manager.ui.components.ManagerCard
import com.zenkit.manager.ui.components.ManagerProgressBar
import com.zenkit.manager.ui.components.ManagerTopBar
import com.zenkit.manager.ui.components.SecondaryButton
import com.zenkit.manager.ui.localizedError
import com.zenkit.manager.ui.theme.LocalManagerColors
import com.zenkit.manager.ui.theme.ManagerGlyph
import com.zenkit.manager.ui.theme.ManagerIcon
import com.zenkit.manager.ui.theme.ManagerMotion
import com.zenkit.manager.ui.theme.ManagerShapes
import com.zenkit.manager.ui.theme.ManagerTone
import com.zenkit.manager.ui.theme.memoryTone
import com.zenkit.manager.ui.theme.staggeredEntrance
import com.zenkit.manager.ui.theme.successTone
import com.zenkit.manager.ui.theme.warningTone

@Composable
fun HomeScreen(
    state: ManagerUiState,
    viewModel: ManagerViewModel,
) {
    val palette = LocalManagerColors.current
    val overview = state.overview.overview
    val apps = state.apps
    val appsSubtitle = when {
        apps.loading && apps.apps.isEmpty() -> stringResource(R.string.home_apps_counting)
        apps.error != null && apps.apps.isEmpty() -> stringResource(R.string.home_apps_unavailable)
        else -> stringResource(R.string.home_apps_summary, apps.apps.size, apps.userCount)
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp),
    ) {
        ManagerTopBar(
            title = stringResource(R.string.home_app_title),
            subtitle = stringResource(R.string.home_app_subtitle),
            large = true,
            actions = {
                IconActionButton(
                    glyph = ManagerGlyph.REFRESH,
                    onClick = viewModel::refreshHome,
                    contentDescription = stringResource(R.string.home_refresh),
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
                val overviewError = localizedError(state.overview.error, state.overview.errorResId)
                Column(
                    modifier = Modifier.staggeredEntrance(1),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    InlineNotice(
                        text = stringResource(R.string.home_overview_error, overviewError),
                        glyph = ManagerGlyph.WARNING,
                        tint = palette.danger,
                    )
                    SecondaryButton(
                        text = stringResource(R.string.apps_retry),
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

            ShortcutCard(
                glyph = ManagerGlyph.APPS,
                tone = ManagerTone(palette.accentSoft, palette.onAccentSoft),
                title = stringResource(R.string.home_installed_apps),
                subtitle = appsSubtitle,
                modifier = Modifier.staggeredEntrance(2),
                onClick = { viewModel.selectTab(ManagerTab.APPS) },
            )

            if (state.accessMode == StorageAccessMode.NONE) {
                ShortcutCard(
                    glyph = ManagerGlyph.SHIELD,
                    tone = warningTone(palette),
                    title = stringResource(R.string.home_grant_storage),
                    subtitle = stringResource(R.string.home_grant_storage_hint),
                    trailingText = stringResource(R.string.home_go_grant),
                    modifier = Modifier.staggeredEntrance(3),
                    onClick = { viewModel.selectTab(ManagerTab.STORAGE) },
                )
            } else {
                ShortcutCard(
                    glyph = ManagerGlyph.CLEAN,
                    tone = successTone(palette),
                    title = stringResource(R.string.home_storage_analysis),
                    subtitle = stringResource(R.string.home_storage_analysis_hint),
                    modifier = Modifier.staggeredEntrance(3),
                    onClick = { viewModel.selectTab(ManagerTab.STORAGE) },
                )
            }

            PrivacyFooter(modifier = Modifier.staggeredEntrance(4))
        }
    }
}

/** 首页主卡：柔和品牌渐变底 + 环形用量进度，深浅色各自成对取色。 */
@Composable
private fun StorageHeroCard(
    overview: DeviceOverview?,
    overviewLoading: Boolean,
    modifier: Modifier = Modifier,
) {
    val palette = LocalManagerColors.current
    val storage: DeviceStorageStatus? = overview?.storage
    val shape = ManagerShapes.Panel
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Brush.linearGradient(0f to palette.accentSoft, 1f to palette.accentSoftEnd))
            .border(1.dp, palette.accent.copy(alpha = 0.16f), shape)
            .padding(20.dp),
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(palette.surface.copy(alpha = 0.62f)),
                    contentAlignment = Alignment.Center,
                ) {
                    ManagerIcon(glyph = ManagerGlyph.SHIELD, size = 18.dp, tint = palette.onAccentSoft)
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.home_storage_space),
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.onAccentSoft,
                    )
                    Text(
                        text = stringResource(R.string.home_shared_storage),
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.onAccentSoft.copy(alpha = 0.70f),
                    )
                }
                Text(
                    text = stringResource(R.string.home_local_analysis),
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.onAccentSoft,
                    modifier = Modifier
                        .clip(ManagerShapes.Pill)
                        .background(palette.surface.copy(alpha = 0.62f))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
            Spacer(Modifier.height(18.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    if (storage != null) {
                        Text(
                            text = stringResource(R.string.home_used_space),
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.onAccentSoft.copy(alpha = 0.70f),
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = Formatters.formatBytes(storage.usedBytes),
                            style = MaterialTheme.typography.headlineLarge,
                            color = palette.onAccentSoft,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.home_storage_summary, Formatters.formatBytes(storage.totalBytes), Formatters.formatBytes(storage.availableBytes)),
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.onAccentSoft.copy(alpha = 0.76f),
                        )
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (overviewLoading) {
                                CircularProgressIndicator(
                                    color = palette.accent,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(10.dp))
                            }
                            Text(
                                text = if (overviewLoading) stringResource(R.string.home_reading_storage) else stringResource(R.string.home_no_storage_data),
                                style = MaterialTheme.typography.bodyLarge,
                                color = palette.onAccentSoft,
                            )
                        }
                    }
                }
                Spacer(Modifier.width(16.dp))
                StorageRing(
                    ratio = storage?.usedRatio ?: 0f,
                    percentText = storage?.let { "${it.usedPercent}%" } ?: "--",
                    caption = stringResource(R.string.home_used_label),
                )
            }
        }
    }
}

@Composable
private fun StorageRing(
    ratio: Float,
    percentText: String,
    caption: String,
    modifier: Modifier = Modifier,
) {
    val palette = LocalManagerColors.current
    val animated by animateFloatAsState(
        targetValue = ratio.coerceIn(0f, 1f),
        animationSpec = ManagerMotion.ContentSpring,
        label = "storageRing",
    )
    Box(modifier = modifier.size(104.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 10.dp.toPx()
            val inset = stroke / 2f
            val arcSize = Size(size.width - stroke, size.height - stroke)
            drawArc(
                color = palette.accent.copy(alpha = 0.18f),
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
            if (animated > 0.001f) {
                drawArc(
                    color = palette.accent,
                    startAngle = -90f,
                    sweepAngle = 360f * animated,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = percentText,
                style = MaterialTheme.typography.titleLarge,
                color = palette.onAccentSoft,
            )
            Text(
                text = caption,
                style = MaterialTheme.typography.labelSmall,
                color = palette.onAccentSoft.copy(alpha = 0.70f),
            )
        }
    }
}

/** 首页快捷入口卡：色调徽章 + 标题副标题 + 箭头（或右侧文字）。 */
@Composable
private fun ShortcutCard(
    glyph: ManagerGlyph,
    tone: ManagerTone,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    trailingText: String? = null,
    onClick: () -> Unit,
) {
    val palette = LocalManagerColors.current
    ManagerCard(modifier = modifier, onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(glyph = glyph, tone = tone, size = 44.dp, iconSize = 22.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.text,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.muted,
                )
            }
            if (trailingText != null) {
                Spacer(Modifier.width(8.dp))
                Text(
                    text = trailingText,
                    style = MaterialTheme.typography.labelLarge,
                    color = palette.accentText,
                )
            } else {
                ManagerIcon(
                    glyph = ManagerGlyph.CHEVRON_RIGHT,
                    size = 20.dp,
                    tint = palette.muted,
                )
            }
        }
    }
}

/** 首页底部隐私说明卡：与首批 v2 页面一致的圆角面板 + 版本号。 */
@Composable
private fun PrivacyFooter(modifier: Modifier = Modifier) {
    val palette = LocalManagerColors.current
    ManagerCard(
        modifier = modifier,
        contentPadding = PaddingValues(16.dp),
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(palette.accentSoft),
                contentAlignment = Alignment.Center,
            ) {
                ManagerIcon(glyph = ManagerGlyph.LOCK, size = 18.dp, tint = palette.onAccentSoft)
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.home_offline_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = palette.text,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.home_offline_message),
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.muted,
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.home_version, com.zenkit.manager.BuildConfig.VERSION_NAME),
            style = MaterialTheme.typography.labelSmall,
            color = palette.muted,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun MemoryCard(
    memory: MemoryStatus?,
    loading: Boolean,
    modifier: Modifier = Modifier,
) {
    val palette = LocalManagerColors.current
    val tone = memoryTone(palette)
    MetricCard(
        glyph = ManagerGlyph.MEMORY,
        tone = tone,
        title = stringResource(R.string.home_memory),
        value = when {
            loading && memory == null -> stringResource(R.string.apps_loading_short)
            memory == null -> "--"
            else -> Formatters.formatBytes(memory.usedBytes)
        },
        caption = if (memory != null) stringResource(R.string.home_memory_total, Formatters.formatBytes(memory.totalBytes)) else stringResource(R.string.home_memory_status),
        progress = memory?.usedRatio ?: 0f,
        modifier = modifier,
    )
}

@Composable
private fun BatteryCard(
    battery: BatteryStatus?,
    loading: Boolean,
    modifier: Modifier = Modifier,
) {
    val palette = LocalManagerColors.current
    val charging = battery?.state == BatteryState.CHARGING || battery?.state == BatteryState.FULL
    MetricCard(
        glyph = ManagerGlyph.BATTERY,
        tone = if (charging) successTone(palette) else warningTone(palette),
        title = stringResource(R.string.home_battery),
        value = when {
            loading && battery == null -> stringResource(R.string.apps_loading_short)
            battery == null -> "--"
            else -> battery.percentText
        },
        caption = battery?.state?.let { batteryStateLabel(it) } ?: stringResource(R.string.home_battery_status),
        progress = battery?.progress ?: 0f,
        modifier = modifier,
    )
}

/** 内存 / 电池共用的色调指标卡：柔色底 + 同色系前景，一眼区分状态。 */
@Composable
private fun MetricCard(
    glyph: ManagerGlyph,
    tone: ManagerTone,
    title: String,
    value: String,
    caption: String,
    progress: Float,
    modifier: Modifier = Modifier,
) {
    val palette = LocalManagerColors.current
    ManagerCard(
        modifier = modifier,
        containerColor = tone.background,
        borderColor = tone.foreground.copy(alpha = 0.12f),
        contentPadding = PaddingValues(14.dp),
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(palette.surface.copy(alpha = 0.55f)),
                    contentAlignment = Alignment.Center,
                ) {
                    ManagerIcon(glyph = glyph, size = 17.dp, tint = tone.foreground)
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    color = tone.foreground,
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                color = tone.foreground,
                maxLines = 1,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = caption,
                style = MaterialTheme.typography.bodySmall,
                color = tone.foreground.copy(alpha = 0.74f),
                maxLines = 1,
            )
            Spacer(Modifier.height(10.dp))
            ManagerProgressBar(
                progress = progress,
                color = tone.foreground,
                trackColor = tone.foreground.copy(alpha = 0.16f),
                height = 6.dp,
            )
        }
    }
}
