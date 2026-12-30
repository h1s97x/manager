package com.zenkit.manager.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.zenkit.manager.R
import com.zenkit.manager.ui.theme.LocalManagerColors
import com.zenkit.manager.ui.theme.ManagerGlyph
import com.zenkit.manager.ui.theme.ManagerIcon
import com.zenkit.manager.ui.theme.ManagerMotion
import com.zenkit.manager.ui.theme.ManagerPalette
import com.zenkit.manager.ui.theme.ManagerShapes
import com.zenkit.manager.ui.theme.ManagerTone
import com.zenkit.manager.ui.theme.dangerTone
import com.zenkit.manager.ui.theme.pressClickable
import com.zenkit.manager.ui.theme.staggeredEntrance
import com.zenkit.manager.ui.theme.successTone
import com.zenkit.manager.ui.theme.warningTone

/** 大卡片 / 列表容器：24dp 圆角、1dp 发丝描边，可点击时带轻微按压缩放。 */
@Composable
fun ManagerCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    shape: Shape = ManagerShapes.Card,
    borderColor: Color = LocalManagerColors.current.hairline,
    content: @Composable () -> Unit,
) {
    val base = modifier
        .fillMaxWidth()
        .clip(shape)
        .background(containerColor)
        .border(1.dp, borderColor, shape)
    val interactive = if (onClick != null) {
        base.pressClickable(role = Role.Button, pressedScale = 0.98f, onClick = onClick)
    } else {
        base
    }
    // 用 Column 承载内容，避免调用方直接传入多个子项时在 Box 中彼此重叠。
    Column(modifier = interactive.padding(contentPadding)) {
        content()
    }
}

/** 按前景色自动派生浅色底的表情徽章（兼容旧调用）。 */
@Composable
fun IconBadge(
    glyph: ManagerGlyph,
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    iconSize: Dp = 22.dp,
    container: Color = tint.copy(alpha = 0.13f),
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.33f))
            .background(container),
        contentAlignment = Alignment.Center,
    ) {
        ManagerIcon(glyph = glyph, size = iconSize, tint = tint)
    }
}

/** 成对色调徽章：底色带轻微渐变与描边，用于类别、状态等语义图标。 */
@Composable
fun IconBadge(
    glyph: ManagerGlyph,
    tone: ManagerTone,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    iconSize: Dp = 22.dp,
) {
    val shape = RoundedCornerShape(size * 0.33f)
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(
                Brush.linearGradient(
                    listOf(tone.background, lerp(tone.background, tone.foreground, 0.14f)),
                ),
            )
            .border(1.dp, tone.foreground.copy(alpha = 0.10f), shape),
        contentAlignment = Alignment.Center,
    ) {
        ManagerIcon(glyph = glyph, size = iconSize, tint = tone.foreground)
    }
}

@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    actionText: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val palette = LocalManagerColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = palette.text)
            if (subtitle != null) {
                Spacer(Modifier.height(2.dp))
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = palette.muted)
            }
        }
        if (actionText != null && onAction != null) {
            Text(
                text = actionText,
                style = MaterialTheme.typography.labelLarge,
                color = palette.accentText,
                modifier = Modifier
                    .clip(ManagerShapes.Pill)
                    .pressClickable(role = Role.Button, pressedScale = 0.94f, onClick = onAction)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            )
        }
    }
}

/**
 * 页面顶部标题栏。主 Tab 页传 [large] = true 使用 30sp 大标题，详情页带返回圆钮使用 21sp 标题。
 */
@Composable
fun ManagerTopBar(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    large: Boolean = false,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val backDescription = stringResource(R.string.common_back)
    val palette = LocalManagerColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 54.dp)
            .padding(
                start = if (onBack != null) 12.dp else 20.dp,
                end = 16.dp,
                top = if (large) 14.dp else 10.dp,
                bottom = if (large) 10.dp else 6.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(palette.surfaceHigh)
                    .border(1.dp, palette.hairline, CircleShape)
                    .pressClickable(role = Role.Button, pressedScale = 0.88f, onClick = onBack)
                    .semantics { contentDescription = backDescription },
                contentAlignment = Alignment.Center,
            ) {
                ManagerIcon(glyph = ManagerGlyph.BACK, size = 20.dp, tint = palette.text)
            }
            Spacer(Modifier.width(10.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = if (large) MaterialTheme.typography.headlineLarge else MaterialTheme.typography.titleLarge,
                color = palette.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                Spacer(Modifier.height(if (large) 2.dp else 1.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        actions()
    }
}

/** 顶部圆钮：抬升表面 + 发丝描边，按压回弹略大。 */
@Composable
fun IconActionButton(
    glyph: ManagerGlyph,
    onClick: () -> Unit,
    contentDescription: String,
    modifier: Modifier = Modifier,
    tint: Color = LocalManagerColors.current.text,
    enabled: Boolean = true,
) {
    val palette = LocalManagerColors.current
    Box(
        modifier = modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(palette.surfaceHigh)
            .border(1.dp, palette.hairline, CircleShape)
            .pressClickable(enabled = enabled, role = Role.Button, pressedScale = 0.88f, onClick = onClick)
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        ManagerIcon(
            glyph = glyph,
            size = 20.dp,
            tint = if (enabled) tint else tint.copy(alpha = 0.35f),
        )
    }
}

/** 筛选 / 排序 / 主题选择用的胶囊标签。 */
@Composable
fun ManagerChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    glyph: ManagerGlyph? = null,
) {
    val palette = LocalManagerColors.current
    val shape = ManagerShapes.Pill
    val background = if (selected) palette.accent else palette.surfaceAlt
    val contentColor = if (selected) palette.onAccent else palette.body
    Row(
        modifier = modifier
            .heightIn(min = 38.dp)
            .clip(shape)
            .background(background)
            .border(1.dp, if (selected) Color.Transparent else palette.hairline, shape)
            .pressClickable(role = Role.Tab, pressedScale = 0.92f, onClick = onClick)
            .semantics { this.selected = selected }
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (glyph != null) {
            ManagerIcon(glyph = glyph, size = 15.dp, tint = contentColor)
            Spacer(Modifier.width(5.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 主操作按钮：品牌渐变胶囊 + 柔和投影，禁用时降级为灰底。 */
@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    glyph: ManagerGlyph? = null,
) {
    val palette = LocalManagerColors.current
    val shape = ManagerShapes.Pill
    val brush = if (enabled) {
        Brush.horizontalGradient(listOf(palette.accent, palette.accentDeep))
    } else {
        val disabled = palette.muted.copy(alpha = 0.35f)
        Brush.horizontalGradient(listOf(disabled, disabled))
    }
    val contentColor = if (enabled) palette.onAccent else palette.muted
    Box(
        modifier = modifier
            .heightIn(min = 52.dp)
            .shadow(
                elevation = if (enabled) 10.dp else 0.dp,
                shape = shape,
                ambientColor = palette.accent.copy(alpha = 0.35f),
                spotColor = palette.accent.copy(alpha = 0.45f),
            )
            .clip(shape)
            .background(brush)
            .pressClickable(enabled = enabled, role = Role.Button, pressedScale = 0.96f, onClick = onClick)
            .padding(horizontal = 22.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            if (glyph != null) {
                ManagerIcon(glyph = glyph, size = 18.dp, tint = contentColor)
                Spacer(Modifier.width(7.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                color = contentColor,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** 次操作按钮：抬升表面胶囊 + 发丝描边，可指定危险色。 */
@Composable
fun SecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    glyph: ManagerGlyph? = null,
    tint: Color? = null,
) {
    val palette = LocalManagerColors.current
    val shape = ManagerShapes.Pill
    val contentColor = when {
        !enabled -> palette.muted.copy(alpha = 0.5f)
        tint != null -> tint
        else -> palette.accentText
    }
    val borderColor = when {
        !enabled -> palette.hairline.copy(alpha = 0.5f)
        tint == palette.danger -> palette.danger.copy(alpha = 0.30f)
        else -> palette.hairline
    }
    Row(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(shape)
            .background(palette.surfaceHigh)
            .border(1.dp, borderColor, shape)
            .pressClickable(enabled = enabled, role = Role.Button, pressedScale = 0.96f, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (glyph != null) {
            ManagerIcon(glyph = glyph, size = 17.dp, tint = contentColor)
            Spacer(Modifier.width(7.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = contentColor,
            maxLines = 1,
            textAlign = TextAlign.Center,
        )
    }
}

/** 小号状态标签：如「系统」「精确」「安装包估算」。 */
@Composable
fun StatusPill(
    text: String,
    modifier: Modifier = Modifier,
    tone: ManagerTone? = null,
) {
    val palette = LocalManagerColors.current
    val container = tone?.background ?: palette.surfaceAlt
    val content = tone?.foreground ?: palette.muted
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = content,
        maxLines = 1,
        modifier = modifier
            .clip(ManagerShapes.Pill)
            .background(container)
            .padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

@Composable
fun ManagerProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    trackColor: Color? = null,
    height: Dp = 8.dp,
) {
    val palette = LocalManagerColors.current
    val track = trackColor ?: palette.track
    val animated by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = ManagerMotion.ContentSpring,
        label = "progress",
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(ManagerShapes.Pill)
            .background(track),
    ) {
        if (animated > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(animated)
                    .height(height)
                    .clip(ManagerShapes.Pill)
                    .background(color),
            )
        }
    }
}

@Composable
fun InlineNotice(
    text: String,
    modifier: Modifier = Modifier,
    glyph: ManagerGlyph = ManagerGlyph.INFO,
    tint: Color = MaterialTheme.colorScheme.primary,
) {
    val palette = LocalManagerColors.current
    val (container, content) = noticeColors(palette, tint)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(container)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        ManagerIcon(glyph = glyph, size = 18.dp, tint = tint, modifier = Modifier.padding(top = 1.dp))
        Spacer(Modifier.width(9.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = content,
            modifier = Modifier.weight(1f),
        )
    }
}

private fun noticeColors(palette: ManagerPalette, tint: Color): Pair<Color, Color> = when (tint) {
    palette.danger -> dangerTone(palette).let { it.background to it.foreground }
    palette.warning -> warningTone(palette).let { it.background to it.foreground }
    palette.success -> successTone(palette).let { it.background to it.foreground }
    else -> palette.accentSoft to palette.onAccentSoft
}

@Composable
fun ConfirmDialog(
    title: String,
    message: String,
    confirmText: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    dismissText: String? = null,
    danger: Boolean = false,
    confirmEnabled: Boolean = true,
    glyph: ManagerGlyph = if (danger) ManagerGlyph.WARNING else ManagerGlyph.INFO,
) {
    val palette = LocalManagerColors.current
    val accent = if (danger) palette.danger else palette.accentText
    val resolvedDismissText = dismissText ?: stringResource(R.string.common_cancel)
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = ManagerShapes.Panel,
        containerColor = palette.surface,
        icon = {
            IconBadge(
                glyph = glyph,
                tone = if (danger) dangerTone(palette) else ManagerTone(palette.accentSoft, palette.onAccentSoft),
                size = 46.dp,
                iconSize = 24.dp,
            )
        },
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = palette.text,
            )
        },
        text = {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = palette.body,
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = confirmEnabled) {
                Text(confirmText, color = accent, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(resolvedDismissText, color = palette.muted)
            }
        },
    )
}

/** 空态：同心柔光圆 + 图标 + 说明 + 可选主操作。 */
@Composable
fun EmptyState(
    glyph: ManagerGlyph,
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    actionText: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val palette = LocalManagerColors.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 44.dp)
            .staggeredEntrance(0),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(116.dp)
                .background(palette.accentSoft.copy(alpha = 0.42f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(82.dp)
                    .background(
                        Brush.linearGradient(listOf(palette.accentSoft, palette.accentSoftEnd)),
                        CircleShape,
                    )
                    .border(1.dp, palette.onAccentSoft.copy(alpha = 0.10f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                ManagerIcon(glyph = glyph, size = 34.dp, tint = palette.onAccentSoft)
            }
        }
        Spacer(Modifier.height(20.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = palette.text,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = palette.muted,
            textAlign = TextAlign.Center,
        )
        if (actionText != null && onAction != null) {
            Spacer(Modifier.height(20.dp))
            PrimaryButton(text = actionText, onClick = onAction)
        }
    }
}

/** 居中加载态：品牌色环形进度 + 说明文字。 */
@Composable
fun LoadingState(
    text: String,
    modifier: Modifier = Modifier,
) {
    val palette = LocalManagerColors.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(30.dp),
            color = palette.accent,
            trackColor = palette.track,
            strokeWidth = 3.dp,
        )
        Spacer(Modifier.height(14.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, color = palette.muted)
    }
}

/** 呼吸占位块：加载时替代内容骨架，避免空白闪烁。 */
@Composable
fun SkeletonBox(
    modifier: Modifier = Modifier,
    shape: Shape = ManagerShapes.Inner,
) {
    val palette = LocalManagerColors.current
    val transition = rememberInfiniteTransition(label = "skeleton")
    val alpha by transition.animateFloat(
        initialValue = 0.55f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 850, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "skeletonAlpha",
    )
    Box(
        modifier = modifier
            .clip(shape)
            .background(palette.surfaceAlt.copy(alpha = alpha)),
    )
}

/** 列表骨架加载态：若干行「徽章 + 两行文字 + 右侧数值」占位。 */
@Composable
fun SkeletonList(
    rows: Int = 3,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(16.dp),
) {
    ManagerCard(modifier = modifier, contentPadding = contentPadding) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            repeat(rows) { index ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SkeletonBox(
                        modifier = Modifier.size(44.dp),
                        shape = RoundedCornerShape(14.dp),
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        SkeletonBox(
                            modifier = Modifier
                                .fillMaxWidth(if (index % 2 == 0) 0.62f else 0.48f)
                                .height(14.dp),
                        )
                        Spacer(Modifier.height(8.dp))
                        SkeletonBox(
                            modifier = Modifier
                                .fillMaxWidth(0.38f)
                                .height(11.dp),
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    SkeletonBox(
                        modifier = Modifier
                            .width(56.dp)
                            .height(14.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun VerticalDivider(modifier: Modifier = Modifier, inset: Dp = 0.dp) {
    val palette = LocalManagerColors.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = inset)
            .height(1.dp)
            .background(palette.hairline),
    )
}
