package com.zenkit.manager.ui.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

object ManagerMotion {
    const val FAST_MS = 140
    const val MEDIUM_MS = 280
    const val SLOW_MS = 460
    const val STAGGER_STEP_MS = 55L

    val PressSpring = spring<Float>(dampingRatio = 0.68f, stiffness = 650f)
    val ContentSpring = spring<Float>(dampingRatio = 0.86f, stiffness = 300f)
    val EntranceSpring = spring<Float>(dampingRatio = 0.82f, stiffness = 240f)

    fun <T> contentTween(): androidx.compose.animation.core.TweenSpec<T> = tween(durationMillis = MEDIUM_MS)

    fun <T> fastTween(): androidx.compose.animation.core.TweenSpec<T> = tween(durationMillis = FAST_MS)
}

/** 按压回弹：按下去轻微缩小，松开弹回。 */
@Composable
fun Modifier.bounceClick(
    enabled: Boolean = true,
    onClick: () -> Unit,
): Modifier {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (pressed && enabled) 0.965f else 1f,
        animationSpec = ManagerMotion.PressSpring,
        label = "pressScale",
    )
    return this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clickable(
            interactionSource = interaction,
            indication = LocalIndication.current,
            enabled = enabled,
            onClick = onClick,
        )
}

/** 列表入场错峰动画：淡入并上移，随索引延迟。 */
fun Modifier.staggeredEntrance(index: Int, visible: Boolean = true): Modifier = composed {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(visible, index) {
        if (!visible) {
            progress.snapTo(1f)
        } else {
            progress.snapTo(0f)
            if (index > 0) delay(index.coerceAtMost(12) * ManagerMotion.STAGGER_STEP_MS)
            progress.animateTo(1f, ManagerMotion.EntranceSpring)
        }
    }
    graphicsLayer {
        alpha = progress.value
        translationY = (1f - progress.value) * 26.dp.toPx()
    }
}

/** 数字/进度变化时的平滑过渡规格。 */
val ContentSpringSpec get() = spring<Float>(dampingRatio = 0.86f, stiffness = 300f)
