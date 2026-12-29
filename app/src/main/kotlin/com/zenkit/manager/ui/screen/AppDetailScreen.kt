package com.zenkit.manager.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zenkit.manager.domain.Formatters
import com.zenkit.manager.domain.model.InstalledAppInfo
import com.zenkit.manager.ui.ManagerUiState
import com.zenkit.manager.ui.ManagerViewModel
import com.zenkit.manager.ui.components.ConfirmDialog
import com.zenkit.manager.ui.components.EmptyState
import com.zenkit.manager.ui.components.IconBadge
import com.zenkit.manager.ui.components.InlineNotice
import com.zenkit.manager.ui.components.ManagerCard
import com.zenkit.manager.ui.components.ManagerTopBar
import com.zenkit.manager.ui.components.PrimaryButton
import com.zenkit.manager.ui.components.SecondaryButton
import com.zenkit.manager.ui.components.SkeletonList
import com.zenkit.manager.ui.components.StatusPill
import com.zenkit.manager.ui.components.VerticalDivider
import com.zenkit.manager.ui.theme.LocalManagerColors
import com.zenkit.manager.ui.theme.ManagerGlyph
import com.zenkit.manager.ui.theme.ManagerIcon
import com.zenkit.manager.ui.theme.ManagerShapes
import com.zenkit.manager.ui.theme.ManagerTone
import com.zenkit.manager.ui.theme.staggeredEntrance
import com.zenkit.manager.ui.theme.successTone
import com.zenkit.manager.ui.theme.warningTone

@Composable
fun AppDetailScreen(
    state: ManagerUiState,
    viewModel: ManagerViewModel,
    packageName: String,
) {
    val palette = LocalManagerColors.current
    val app = state.apps.apps.firstOrNull { it.packageName == packageName }
    var showUninstallConfirm by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 28.dp),
    ) {
        ManagerTopBar(
            title = "应用详情",
            subtitle = app?.label ?: packageName,
            onBack = viewModel::closeRoute,
        )
        if (app == null) {
            if (state.apps.loading) {
                Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                    SkeletonList(rows = 4, modifier = Modifier.staggeredEntrance(0))
                }
            } else {
                EmptyState(
                    glyph = ManagerGlyph.APPS,
                    title = "应用不存在或已卸载",
                    message = "该应用可能已被卸载，或应用列表尚未刷新。",
                    actionText = "返回应用列表",
                    onAction = viewModel::closeRoute,
                )
            }
        } else {
            Column(
                modifier = Modifier.padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                AppHeroCard(app = app, modifier = Modifier.staggeredEntrance(0))

                if (!app.size.exact) {
                    Column(
                        modifier = Modifier.staggeredEntrance(1),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        InlineNotice(
                            text = "精确大小需要授予「使用情况访问」权限；当前仅显示安装包体积估算，通常小于实际占用。",
                            glyph = ManagerGlyph.INFO,
                        )
                        SecondaryButton(
                            text = "前往授权使用情况访问",
                            onClick = viewModel::openUsageAccessSettings,
                            modifier = Modifier.fillMaxWidth(),
                            glyph = ManagerGlyph.USAGE,
                        )
                    }
                }

                ManagerCard(modifier = Modifier.staggeredEntrance(2)) {
                    Column {
                        CardHeading(glyph = ManagerGlyph.INFO, title = "基本信息")
                        Spacer(Modifier.height(6.dp))
                        AppInfoRow(label = "应用包名", value = app.packageName)
                        VerticalDivider(inset = 2.dp)
                        AppInfoRow(label = "版本名称", value = app.versionName)
                        VerticalDivider(inset = 2.dp)
                        AppInfoRow(label = "目标版本", value = "Android ${apiToAndroidVersion(app.targetSdk)}（API ${app.targetSdk}）")
                        VerticalDivider(inset = 2.dp)
                        AppInfoRow(label = "最低版本", value = "Android ${apiToAndroidVersion(app.minSdk)}（API ${app.minSdk}）")
                        VerticalDivider(inset = 2.dp)
                        AppInfoRow(label = "安装时间", value = Formatters.formatDateTime(app.firstInstallTime))
                        VerticalDivider(inset = 2.dp)
                        AppInfoRow(label = "更新时间", value = Formatters.formatDateTime(app.lastUpdateTime))
                        VerticalDivider(inset = 2.dp)
                        AppInfoRow(
                            label = "应用来源",
                            value = if (app.isSystem) "系统应用" else "用户安装",
                        )
                    }
                }

                if (app.size.exact) {
                    ManagerCard(modifier = Modifier.staggeredEntrance(3)) {
                        Column {
                            CardHeading(
                                glyph = ManagerGlyph.STORAGE,
                                title = "存储占用明细",
                                tone = successTone(palette),
                            )
                            Spacer(Modifier.height(6.dp))
                            AppInfoRow(label = "安装包", value = Formatters.formatBytes(app.size.apkBytes))
                            VerticalDivider(inset = 2.dp)
                            AppInfoRow(label = "应用数据", value = Formatters.formatBytes(app.size.dataBytes))
                            VerticalDivider(inset = 2.dp)
                            AppInfoRow(label = "其中缓存", value = Formatters.formatBytes(app.size.cacheBytes))
                            VerticalDivider(inset = 2.dp)
                            AppInfoRow(
                                label = "合计",
                                value = Formatters.formatBytes(app.size.totalBytes),
                                emphasize = true,
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier.staggeredEntrance(4),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    PrimaryButton(
                        text = "打开系统应用详情",
                        onClick = { viewModel.openAppDetails(app.packageName) },
                        modifier = Modifier.fillMaxWidth(),
                        glyph = ManagerGlyph.EXTERNAL,
                    )
                    SecondaryButton(
                        text = "通知设置",
                        onClick = { viewModel.openNotificationSettings(app.packageName) },
                        modifier = Modifier.fillMaxWidth(),
                        glyph = ManagerGlyph.NOTIFICATION,
                    )
                    if (!app.isSystem) {
                        SecondaryButton(
                            text = "卸载应用",
                            onClick = { showUninstallConfirm = true },
                            modifier = Modifier.fillMaxWidth(),
                            glyph = ManagerGlyph.TRASH,
                            tint = palette.danger,
                        )
                        Text(
                            text = "卸载前会再次确认，并由系统卸载确认框完成操作。",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.muted,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else {
                        InlineNotice(
                            text = "系统应用无法直接卸载，可在系统应用详情中停用或管理。",
                            glyph = ManagerGlyph.LOCK,
                            tint = palette.warning,
                        )
                    }
                }
            }
        }
    }

    if (showUninstallConfirm && app != null) {
        ConfirmDialog(
            title = "确认卸载应用？",
            message = "将卸载「${app.label}」及其数据，操作由系统卸载确认框完成，卸载后可能无法恢复。",
            confirmText = "去卸载",
            onConfirm = {
                showUninstallConfirm = false
                viewModel.uninstallApp(app.packageName)
            },
            onDismiss = { showUninstallConfirm = false },
            danger = true,
            glyph = ManagerGlyph.TRASH,
        )
    }
}

@Composable
private fun CardHeading(
    glyph: ManagerGlyph,
    title: String,
    tone: ManagerTone? = null,
) {
    val palette = LocalManagerColors.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (tone != null) {
            IconBadge(glyph = glyph, tone = tone, size = 30.dp, iconSize = 16.dp)
        } else {
            IconBadge(glyph = glyph, tint = palette.accent, size = 30.dp, iconSize = 16.dp)
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = palette.text,
        )
    }
}

/** 应用详情头部：柔和品牌色渐变底 + 应用图标、名称、标签与总占用。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AppHeroCard(
    app: InstalledAppInfo,
    modifier: Modifier = Modifier,
) {
    val palette = LocalManagerColors.current
    val shape = ManagerShapes.Panel
    val tone = ManagerTone(palette.accentSoft, palette.onAccentSoft)
    val tagTone = ManagerTone(palette.surface.copy(alpha = 0.62f), palette.onAccentSoft)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                Brush.linearGradient(
                    0f to palette.accentSoft,
                    1f to lerp(palette.accentSoft, palette.onAccentSoft, 0.16f),
                ),
            )
            .border(1.dp, tone.foreground.copy(alpha = 0.10f), shape)
            .padding(20.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(84.dp)
                    .clip(RoundedCornerShape(26.dp))
                    .background(palette.surface.copy(alpha = 0.64f))
                    .border(1.dp, tone.foreground.copy(alpha = 0.10f), RoundedCornerShape(26.dp)),
                contentAlignment = Alignment.Center,
            ) {
                AppIcon(
                    packageName = app.packageName,
                    label = app.label,
                    size = 68.dp,
                    updateStamp = app.lastUpdateTime,
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = app.label,
                style = MaterialTheme.typography.titleLarge,
                color = palette.text,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = app.packageName,
                style = MaterialTheme.typography.bodySmall,
                color = palette.text.copy(alpha = 0.64f),
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(10.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                StatusPill(text = if (app.isSystem) "系统应用" else "用户应用", tone = tagTone)
                StatusPill(text = "版本 ${app.versionName}", tone = tagTone)
                StatusPill(text = "目标 SDK ${app.targetSdk}", tone = tagTone)
            }
            Spacer(Modifier.height(14.dp))
            Text(
                text = Formatters.formatBytes(app.size.totalBytes),
                style = MaterialTheme.typography.headlineMedium,
                color = palette.text,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = if (app.size.exact) {
                    "安装包 ${Formatters.formatBytes(app.size.apkBytes)} · 数据 ${Formatters.formatBytes(app.size.dataBytes)} · 缓存 ${Formatters.formatBytes(app.size.cacheBytes)}"
                } else {
                    "仅安装包体积估算（未包含数据与缓存）"
                },
                style = MaterialTheme.typography.bodySmall,
                color = palette.text.copy(alpha = 0.64f),
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun AppInfoRow(
    label: String,
    value: String,
    emphasize: Boolean = false,
) {
    val palette = LocalManagerColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = palette.muted,
            modifier = Modifier.width(84.dp),
        )
        Text(
            text = value,
            style = if (emphasize) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium,
            color = palette.text,
            modifier = Modifier.weight(1f),
        )
    }
}

private fun apiToAndroidVersion(api: Int): String = when {
    api >= 36 -> "16"
    api == 35 -> "15"
    api == 34 -> "14"
    api == 33 -> "13"
    api == 32 -> "12L"
    api == 31 -> "12"
    api == 30 -> "11"
    api == 29 -> "10"
    api == 28 -> "9"
    api == 27 -> "8.1"
    api == 26 -> "8.0"
    else -> api.toString()
}
