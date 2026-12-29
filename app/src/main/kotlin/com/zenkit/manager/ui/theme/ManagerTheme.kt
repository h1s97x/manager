package com.zenkit.manager.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zenkit.common.designsystem.ZenKitTheme
import com.zenkit.manager.domain.model.StorageCategory

/**
 * 手机管家专属色板：在 ZenKit 品牌色基础上以「橄榄绿 + 暖灰」为主色，
 * 扩展出 tonal 背景、层次表面与状态色。深 / 浅色使用同一组语义字段，
 * 界面只引用语义名，不直接写色值。
 */
@Immutable
data class ManagerPalette(
    val isDark: Boolean,
    /** 页面基础底色 */
    val background: Color,
    /** 页面顶部 tonal 渐变起始色 */
    val backgroundTop: Color,
    /** 卡片 / 列表行表面 */
    val surface: Color,
    /** 内凹表面：标签、次级按钮、未选中胶囊 */
    val surfaceAlt: Color,
    /** 抬升表面：底部导航、弹层、顶部圆钮 */
    val surfaceHigh: Color,
    val text: Color,
    val muted: Color,
    val accent: Color,
    /** 用作文字 / 图标前景时的强调色，浅色下比 accent 更深以满足对比度 */
    val accentText: Color,
    /** 品牌渐变终止色 */
    val accentDeep: Color,
    val onAccent: Color,
    val accentSoft: Color,
    /** 柔和强调渐变终止色 */
    val accentSoftEnd: Color,
    val onAccentSoft: Color,
    val success: Color,
    val warning: Color,
    val danger: Color,
    val dangerSoft: Color,
    val onDangerSoft: Color,
    val hairline: Color,
    val scrim: Color,
    /** 进度条 / 存储条轨道 */
    val track: Color,
    /** 轻提示底色与文字 */
    val snackbar: Color,
    val onSnackbar: Color,
    /** 轻提示操作按钮文字色 */
    val snackbarAction: Color,
) {
    val body: Color get() = if (isDark) text.copy(alpha = 0.78f) else text.copy(alpha = 0.72f)

    fun categoryColor(category: StorageCategory): Color = categoryTone(category, this).foreground
}

val LightManagerPalette = ManagerPalette(
    isDark = false,
    background = Color(0xFFF3F4EF),
    backgroundTop = Color(0xFFE8EFD6),
    surface = Color(0xFFFFFFFF),
    surfaceAlt = Color(0xFFEDEFE7),
    surfaceHigh = Color(0xFFFFFFFF),
    text = Color(0xFF171A12),
    muted = Color(0xFF666C5C),
    accent = Color(0xFF687D29),
    accentText = Color(0xFF566B1F),
    accentDeep = Color(0xFF4F6219),
    onAccent = Color(0xFFFFFFFF),
    accentSoft = Color(0xFFEEF3DD),
    accentSoftEnd = Color(0xFFE0EAC4),
    onAccentSoft = Color(0xFF4C5F1B),
    success = Color(0xFF2F8F4E),
    warning = Color(0xFFB26A00),
    danger = Color(0xFFC4363B),
    dangerSoft = Color(0xFFFDEBE9),
    onDangerSoft = Color(0xFFB3261E),
    hairline = Color(0x14000000),
    scrim = Color(0x66000000),
    track = Color(0xFFE8EBE0),
    snackbar = Color(0xFF23271B),
    onSnackbar = Color(0xFFFFFFFF),
    snackbarAction = Color(0xFFA8BE62),
)

val DarkManagerPalette = ManagerPalette(
    isDark = true,
    background = Color(0xFF0F120C),
    backgroundTop = Color(0xFF1C2412),
    surface = Color(0xFF191D15),
    surfaceAlt = Color(0xFF242A1E),
    surfaceHigh = Color(0xFF22271B),
    text = Color(0xFFF1F3EA),
    muted = Color(0xFF9FA692),
    accent = Color(0xFFA8BE62),
    accentText = Color(0xFFBBD07C),
    accentDeep = Color(0xFF8EA34B),
    onAccent = Color(0xFF1B2308),
    accentSoft = Color(0xFF29331A),
    accentSoftEnd = Color(0xFF202814),
    onAccentSoft = Color(0xFFCADD90),
    success = Color(0xFF6FD69B),
    warning = Color(0xFFF2C14E),
    danger = Color(0xFFFF6B61),
    dangerSoft = Color(0xFF3A2220),
    onDangerSoft = Color(0xFFFFA199),
    hairline = Color(0x1FFFFFFF),
    scrim = Color(0x99000000),
    track = Color(0xFF2B3124),
    snackbar = Color(0xFFE9EBDD),
    onSnackbar = Color(0xFF171A12),
    snackbarAction = Color(0xFF566B1F),
)

/** 图标徽章 / 状态块使用的「底色 + 前景色」组合。 */
@Immutable
data class ManagerTone(
    val background: Color,
    val foreground: Color,
)

/** 每种存储类别对应的图标底色与前景色。 */
fun categoryTone(category: StorageCategory, palette: ManagerPalette): ManagerTone {
    return if (palette.isDark) {
        when (category) {
            StorageCategory.IMAGES -> ManagerTone(Color(0xFF3E2F14), Color(0xFFF2C068))
            StorageCategory.VIDEOS -> ManagerTone(Color(0xFF2B2547), Color(0xFFB4A4FF))
            StorageCategory.AUDIOS -> ManagerTone(Color(0xFF3F2430), Color(0xFFFF8FB4))
            StorageCategory.DOCUMENTS -> ManagerTone(Color(0xFF1D3049), Color(0xFF7DB9FF))
            StorageCategory.PACKAGES -> ManagerTone(Color(0xFF163C38), Color(0xFF5ED5C9))
            StorageCategory.OTHER -> ManagerTone(Color(0xFF2D3129), Color(0xFFA9AE9F))
        }
    } else {
        when (category) {
            StorageCategory.IMAGES -> ManagerTone(Color(0xFFFDEBCB), Color(0xFF965B00))
            StorageCategory.VIDEOS -> ManagerTone(Color(0xFFE7E1FB), Color(0xFF5B3FC4))
            StorageCategory.AUDIOS -> ManagerTone(Color(0xFFFCE0EC), Color(0xFFAD3A6B))
            StorageCategory.DOCUMENTS -> ManagerTone(Color(0xFFDCEAFB), Color(0xFF1E5FA8))
            StorageCategory.PACKAGES -> ManagerTone(Color(0xFFD5F1EC), Color(0xFF0F766E))
            StorageCategory.OTHER -> ManagerTone(Color(0xFFE9EBE3), Color(0xFF5A6053))
        }
    }
}

fun successTone(palette: ManagerPalette): ManagerTone =
    if (palette.isDark) ManagerTone(Color(0xFF163B26), Color(0xFF6FD69B))
    else ManagerTone(Color(0xFFDCF3E4), Color(0xFF1F7A45))

fun warningTone(palette: ManagerPalette): ManagerTone =
    if (palette.isDark) ManagerTone(Color(0xFF3E3315), Color(0xFFF2C14E))
    else ManagerTone(Color(0xFFFBEFD2), Color(0xFF8A5600))

fun dangerTone(palette: ManagerPalette): ManagerTone =
    if (palette.isDark) ManagerTone(Color(0xFF3A2220), Color(0xFFFF8A80))
    else ManagerTone(Color(0xFFFDEBE9), Color(0xFFC4363B))

fun memoryTone(palette: ManagerPalette): ManagerTone =
    if (palette.isDark) ManagerTone(Color(0xFF163C38), Color(0xFF5ED5C9))
    else ManagerTone(Color(0xFFD5F1EC), Color(0xFF0F766E))

val LocalManagerColors = staticCompositionLocalOf { LightManagerPalette }

private fun lightManagerColorScheme(p: ManagerPalette) = lightColorScheme(
    primary = p.accent,
    onPrimary = p.onAccent,
    primaryContainer = p.accentSoft,
    onPrimaryContainer = p.onAccentSoft,
    secondary = p.accent,
    onSecondary = p.onAccent,
    secondaryContainer = p.accentSoft,
    onSecondaryContainer = p.onAccentSoft,
    tertiary = p.accentDeep,
    onTertiary = p.onAccent,
    background = p.background,
    onBackground = p.text,
    surface = p.surface,
    onSurface = p.text,
    surfaceVariant = p.surfaceAlt,
    onSurfaceVariant = p.body,
    surfaceTint = Color.Transparent,
    outline = p.muted,
    outlineVariant = p.hairline,
    error = p.danger,
    onError = Color.White,
    errorContainer = p.dangerSoft,
    onErrorContainer = p.onDangerSoft,
    scrim = p.scrim,
    inverseSurface = p.snackbar,
    inverseOnSurface = p.onSnackbar,
    inversePrimary = p.accent,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = p.surface,
    surfaceContainer = p.surface,
    surfaceContainerHigh = p.surfaceHigh,
    surfaceContainerHighest = p.surfaceHigh,
)

private fun darkManagerColorScheme(p: ManagerPalette) = darkColorScheme(
    primary = p.accent,
    onPrimary = p.onAccent,
    primaryContainer = p.accentSoft,
    onPrimaryContainer = p.onAccentSoft,
    secondary = p.accent,
    onSecondary = p.onAccent,
    secondaryContainer = p.accentSoft,
    onSecondaryContainer = p.onAccentSoft,
    tertiary = p.accentDeep,
    onTertiary = p.onAccent,
    background = p.background,
    onBackground = p.text,
    surface = p.surface,
    onSurface = p.text,
    surfaceVariant = p.surfaceAlt,
    onSurfaceVariant = p.body,
    surfaceTint = Color.Transparent,
    outline = p.muted,
    outlineVariant = p.hairline,
    error = p.danger,
    onError = Color(0xFF3A0B09),
    errorContainer = p.dangerSoft,
    onErrorContainer = p.onDangerSoft,
    scrim = p.scrim,
    inverseSurface = p.snackbar,
    inverseOnSurface = p.onSnackbar,
    inversePrimary = p.accent,
    surfaceContainerLowest = p.background,
    surfaceContainerLow = p.surface,
    surfaceContainer = p.surface,
    surfaceContainerHigh = p.surfaceHigh,
    surfaceContainerHighest = p.surfaceHigh,
)

object ManagerShapes {
    val Pill = RoundedCornerShape(50)
    val Panel = RoundedCornerShape(28.dp)
    val Card = RoundedCornerShape(24.dp)
    val Control = RoundedCornerShape(18.dp)
    val Menu = RoundedCornerShape(22.dp)
    val Badge = RoundedCornerShape(15.dp)
    val Sheet = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    val Row = RoundedCornerShape(20.dp)
    val Inner = RoundedCornerShape(14.dp)
}

private val MaterialShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = ManagerShapes.Inner,
    medium = ManagerShapes.Control,
    large = ManagerShapes.Card,
    extraLarge = ManagerShapes.Panel,
)

private val ManagerTypography = Typography(
    headlineLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Bold,
        fontSize = 30.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.5).sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.4).sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.3).sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Bold,
        fontSize = 21.sp,
        lineHeight = 27.sp,
        letterSpacing = (-0.2).sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 17.sp,
        lineHeight = 24.sp,
        letterSpacing = (-0.1).sp,
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 21.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 17.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 15.sp,
        letterSpacing = 0.2.sp,
    ),
)

/**
 * 外观主题：在共享 ZenKitTheme 的基础上叠加手机管家自己的橄榄绿暖灰配色与中文字号。
 */
@Composable
fun ManagerTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val palette = if (darkTheme) DarkManagerPalette else LightManagerPalette
    ZenKitTheme(darkTheme = darkTheme) {
        CompositionLocalProvider(LocalManagerColors provides palette) {
            MaterialTheme(
                colorScheme = if (darkTheme) darkManagerColorScheme(palette) else lightManagerColorScheme(palette),
                typography = ManagerTypography,
                shapes = MaterialShapes,
                content = content,
            )
        }
    }
}
