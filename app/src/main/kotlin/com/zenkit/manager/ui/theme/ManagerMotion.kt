package com.zenkit.manager.ui.theme

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/** 全 App 统一的动效节奏：页面切换轻快、按压回弹紧致、列表入场错峰。 */
object ManagerMotion {
    const val FAST_MS = 150
    const val PAGE_MS = 300
    const val SCREEN_MS = 320
    const val STAGGER_STEP_MS = 26
    const val STAGGER_MAX_STEPS = 10

    val EnterEasing: Easing = FastOutSlowInEasing
    val ExitEasing: Easing = FastOutLinearInEasing

    val fadeInSpec: FiniteAnimationSpec<Float> = tween(durationMillis = 210, easing = LinearOutSlowInEasing)
    val fadeOutSpec: FiniteAnimationSpec<Float> = tween(durationMillis = 150, easing = FastOutLinearInEasing)

    val PressSpring = spring<Float>(dampingRatio = 0.62f, stiffness = 1100f, visibilityThreshold = 0.001f)
    val SettleSpring = spring<Float>(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = 420f)
    val ContentSpring = spring<Float>(dampingRatio = 0.86f, stiffness = 300f)

    fun <T> contentTween(): TweenSpec<T> = tween(durationMillis = PAGE_MS, easing = EnterEasing)

    fun <T> fastTween(): TweenSpec<T> = tween(durationMillis = FAST_MS, easing = ExitEasing)
}

/** 页面 tonal 背景：顶部带一层品牌色晕染，向下过渡到页面底色。 */
@Composable
fun ManagerBackdrop(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val palette = LocalManagerColors.current
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    0.0f to palette.backgroundTop,
                    0.30f to palette.background,
                    1.0f to palette.background,
                ),
            ),
    ) {
        content()
    }
}

/**
 * 带按压回弹与触感反馈的点击修饰符：按下时轻微缩小，松开回弹。
 * [role] 默认按普通按钮朗读；标签 / 页签类控件可传 [Role.Tab] 或 [Role.RadioButton]。
 */
@Composable
fun Modifier.pressClickable(
    enabled: Boolean = true,
    role: Role? = Role.Button,
    haptic: Boolean = true,
    pressedScale: Float = 0.95f,
    onClickLabel: String? = null,
    onClick: () -> Unit,
): Modifier {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) pressedScale else 1f,
        animationSpec = ManagerMotion.PressSpring,
        label = "pressScale",
    )
    val haptics = LocalHapticFeedback.current
    return this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clickable(
            interactionSource = interaction,
            indication = LocalIndication.current,
            enabled = enabled,
            onClickLabel = onClickLabel,
            role = role,
            onClick = {
                if (haptic) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            },
        )
}

/** 列表 / 卡片入场：淡入并自下而上轻移，按 index 递增延迟形成错落感。 */
fun Modifier.staggeredEntrance(
    index: Int = 0,
    visible: Boolean = true,
    stepMillis: Int = ManagerMotion.STAGGER_STEP_MS,
    maxSteps: Int = ManagerMotion.STAGGER_MAX_STEPS,
): Modifier = composed {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(visible, index) {
        if (!visible) {
            progress.snapTo(1f)
        } else {
            progress.snapTo(0f)
            val delayMillis = index.coerceIn(0, maxSteps) * stepMillis
            if (delayMillis > 0) delay(delayMillis.toLong())
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = ManagerMotion.PAGE_MS, easing = ManagerMotion.EnterEasing),
            )
        }
    }
    graphicsLayer {
        alpha = progress.value
        translationY = (1f - progress.value) * 26.dp.toPx()
    }
}

/** 页签切换转场：淡入 + 轻微放大，避免硬切。 */
fun tabSwitchTransition(): ContentTransform =
    (fadeIn(ManagerMotion.fadeInSpec) + scaleIn(initialScale = 0.985f, animationSpec = tween(ManagerMotion.PAGE_MS, easing = ManagerMotion.EnterEasing))) togetherWith
        fadeOut(ManagerMotion.fadeOutSpec)

/** 详情页推入：从右侧四分之一屏滑入并淡入，退出时向左轻移并淡出。 */
fun detailPushTransition(): ContentTransform =
    (
        slideInHorizontally(animationSpec = tween(ManagerMotion.SCREEN_MS, easing = ManagerMotion.EnterEasing)) { it / 4 } +
            fadeIn(ManagerMotion.fadeInSpec)
        ) togetherWith
        (
            androidx.compose.animation.slideOutHorizontally(
                animationSpec = tween(ManagerMotion.PAGE_MS - 40, easing = ManagerMotion.ExitEasing),
            ) { -it / 5 } + fadeOut(tween(140, easing = ManagerMotion.ExitEasing))
            )

/** 数字 / 进度变化时的平滑过渡规格。 */
val ContentSpringSpec get() = ManagerMotion.ContentSpring
