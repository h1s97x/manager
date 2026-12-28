package com.zenkit.manager.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.foundation.isSystemInDarkTheme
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

@Immutable
data class ManagerExtraColors(
    val success: Color,
    val warning: Color,
    val danger: Color,
    val cardBorder: Color,
    val secondaryText: Color,
    val navSurface: Color,
    val heroStart: Color,
    val heroEnd: Color,
    val chipBackground: Color,
    val divider: Color,
    val categories: List<Color>,
) {
    fun categoryColor(category: StorageCategory): Color = categories[category.ordinal]
}

private val LightExtraColors = ManagerExtraColors(
    success = Color(0xFF16A34A),
    warning = Color(0xFFD97706),
    danger = Color(0xFFDC2626),
    cardBorder = Color(0xFFE3E8F2),
    secondaryText = Color(0xFF5B6478),
    navSurface = Color(0xFFFFFFFF),
    heroStart = Color(0xFF2E6BE6),
    heroEnd = Color(0xFF5B8CFF),
    chipBackground = Color(0xFFE9EEF7),
    divider = Color(0xFFEDF1F7),
    categories = listOf(
        Color(0xFFF59E0B), // 图片
        Color(0xFF8B5CF6), // 视频
        Color(0xFFEC4899), // 音频
        Color(0xFF3B82F6), // 文档
        Color(0xFF14B8A6), // 安装包
        Color(0xFF64748B), // 其他
    ),
)

private val DarkExtraColors = ManagerExtraColors(
    success = Color(0xFF4ADE80),
    warning = Color(0xFFFBBF24),
    danger = Color(0xFFF87171),
    cardBorder = Color(0xFF2A3244),
    secondaryText = Color(0xFF9AA6BC),
    navSurface = Color(0xFF141923),
    heroStart = Color(0xFF2E5BD8),
    heroEnd = Color(0xFF4B79F0),
    chipBackground = Color(0xFF202838),
    divider = Color(0xFF222A3A),
    categories = listOf(
        Color(0xFFFBBF24),
        Color(0xFFA78BFA),
        Color(0xFFF472B6),
        Color(0xFF60A5FA),
        Color(0xFF2DD4BF),
        Color(0xFF94A3B8),
    ),
)

val LocalManagerColors = staticCompositionLocalOf { LightExtraColors }

private val ManagerLightColorScheme = lightColorScheme(
    primary = Color(0xFF2E6BE6),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDCE7FF),
    onPrimaryContainer = Color(0xFF123A8F),
    secondary = Color(0xFF4F6FB8),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE7EEFC),
    onSecondaryContainer = Color(0xFF1B3263),
    tertiary = Color(0xFF0E9F8F),
    onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFFF4F6FB),
    onBackground = Color(0xFF121826),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF121826),
    surfaceVariant = Color(0xFFE9EEF7),
    onSurfaceVariant = Color(0xFF4A556C),
    outline = Color(0xFFC9D3E3),
    outlineVariant = Color(0xFFE3E8F2),
    error = Color(0xFFDC2626),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFDE4E4),
    onErrorContainer = Color(0xFF7F1D1D),
    surfaceContainer = Color(0xFFFFFFFF),
    surfaceContainerHigh = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF8FAFD),
    scrim = Color(0xFF0B1220),
)

private val ManagerDarkColorScheme = darkColorScheme(
    primary = Color(0xFF7FA8FF),
    onPrimary = Color(0xFF0B2358),
    primaryContainer = Color(0xFF1E3A7A),
    onPrimaryContainer = Color(0xFFDCE7FF),
    secondary = Color(0xFFA9C0F5),
    onSecondary = Color(0xFF12234A),
    secondaryContainer = Color(0xFF22304D),
    onSecondaryContainer = Color(0xFFDCE7FF),
    tertiary = Color(0xFF5EEAD4),
    onTertiary = Color(0xFF00332D),
    background = Color(0xFF0E1118),
    onBackground = Color(0xFFEDF1F8),
    surface = Color(0xFF161B25),
    onSurface = Color(0xFFEDF1F8),
    surfaceVariant = Color(0xFF202838),
    onSurfaceVariant = Color(0xFFB6C0D4),
    outline = Color(0xFF3D485E),
    outlineVariant = Color(0xFF2A3244),
    error = Color(0xFFF87171),
    onError = Color(0xFF450A0A),
    errorContainer = Color(0xFF5B1F1F),
    onErrorContainer = Color(0xFFFFDAD6),
    surfaceContainer = Color(0xFF161B25),
    surfaceContainerHigh = Color(0xFF1B2130),
    surfaceContainerLow = Color(0xFF121721),
    scrim = Color(0xFF000000),
)

private val ManagerTypography = Typography(
    headlineLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Bold,
        fontSize = 21.sp,
        lineHeight = 27.sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 19.sp,
        lineHeight = 25.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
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
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
    ),
)

private val ManagerShapes = Shapes(
    extraSmall = androidx.compose.foundation.shape.RoundedCornerShape(8.dp),
    small = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
    medium = androidx.compose.foundation.shape.RoundedCornerShape(18.dp),
    large = androidx.compose.foundation.shape.RoundedCornerShape(24.dp),
    extraLarge = androidx.compose.foundation.shape.RoundedCornerShape(28.dp),
)

/**
 * 外观主题：在共享 ZenKitTheme 的基础上叠加手机管家自己的蓝灰配色与中文字号。
 */
@Composable
fun ManagerTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val extra = if (darkTheme) DarkExtraColors else LightExtraColors
    ZenKitTheme(darkTheme = darkTheme) {
        CompositionLocalProvider(LocalManagerColors provides extra) {
            MaterialTheme(
                colorScheme = if (darkTheme) ManagerDarkColorScheme else ManagerLightColorScheme,
                typography = ManagerTypography,
                shapes = ManagerShapes,
                content = content,
            )
        }
    }
}
