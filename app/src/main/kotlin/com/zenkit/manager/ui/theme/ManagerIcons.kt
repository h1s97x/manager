package com.zenkit.manager.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin

/** 手绘线性图标集合，避免引入额外图标库。 */
enum class ManagerGlyph {
    HOME,
    STORAGE,
    APPS,
    SETTINGS,
    CHEVRON_RIGHT,
    BACK,
    TRASH,
    REFRESH,
    SHIELD,
    CHECK,
    WARNING,
    INFO,
    CLOCK,
    BATTERY,
    MEMORY,
    FOLDER,
    IMAGE,
    VIDEO,
    AUDIO,
    DOCUMENT,
    PACKAGE,
    OTHER,
    CLEAN,
    MOON,
    SUN,
    EXTERNAL,
    LOCK,
    CLOSE,
    SORT,
    USAGE,
    DEVICE,
    NOTIFICATION,
    SEARCH,
}

@Composable
fun ManagerIcon(
    glyph: ManagerGlyph,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
    tint: Color = Color.Unspecified,
) {
    val color = if (tint == Color.Unspecified) androidx.compose.material3.LocalContentColor.current else tint
    Canvas(modifier = modifier.then(Modifier.size(size))) {
        val unit = this.size.minDimension / 24f
        val left = (this.size.width - 24f * unit) / 2f
        val top = (this.size.height - 24f * unit) / 2f
        translate(left, top) {
            scale(unit, unit, pivot = Offset.Zero) {
                drawGlyph(glyph, color)
            }
        }
    }
}

private fun DrawScope.drawGlyph(glyph: ManagerGlyph, color: Color) {
    val stroke = Stroke(width = 1.9f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    fun line(x1: Float, y1: Float, x2: Float, y2: Float) {
        drawLine(color, Offset(x1, y1), Offset(x2, y2), strokeWidth = 1.9f, cap = StrokeCap.Round)
    }
    fun path(block: Path.() -> Unit) {
        drawPath(Path().apply(block), color, style = stroke)
    }
    fun rect(x: Float, y: Float, w: Float, h: Float, r: Float = 2.5f) {
        drawRoundRect(
            color = color,
            topLeft = Offset(x, y),
            size = Size(w, h),
            cornerRadius = CornerRadius(r, r),
            style = stroke,
        )
    }
    fun circle(cx: Float, cy: Float, radius: Float, fill: Boolean = false) {
        drawCircle(color, radius, Offset(cx, cy), style = if (fill) androidx.compose.ui.graphics.drawscope.Fill else stroke)
    }

    when (glyph) {
        ManagerGlyph.HOME -> {
            path {
                moveTo(3f, 11.5f)
                lineTo(12f, 4f)
                lineTo(21f, 11.5f)
            }
            path {
                moveTo(5.5f, 10f)
                lineTo(5.5f, 20f)
                lineTo(18.5f, 20f)
                lineTo(18.5f, 10f)
            }
            path {
                moveTo(10f, 20f)
                lineTo(10f, 14.5f)
                lineTo(14f, 14.5f)
                lineTo(14f, 20f)
            }
        }
        ManagerGlyph.STORAGE -> {
            rect(3f, 5.5f, 18f, 13f, 3f)
            line(3.5f, 12f, 20.5f, 12f)
            line(7f, 15.2f, 10f, 15.2f)
            line(16f, 15.2f, 17.5f, 15.2f)
        }
        ManagerGlyph.APPS -> {
            rect(4f, 4f, 6.5f, 6.5f, 1.8f)
            rect(13.5f, 4f, 6.5f, 6.5f, 1.8f)
            rect(4f, 13.5f, 6.5f, 6.5f, 1.8f)
            rect(13.5f, 13.5f, 6.5f, 6.5f, 1.8f)
        }
        ManagerGlyph.SETTINGS -> {
            circle(12f, 12f, 3.2f)
            for (i in 0 until 8) {
                val angle = Math.toRadians((i * 45).toDouble())
                val c = cos(angle).toFloat()
                val s = sin(angle).toFloat()
                line(12f + c * 6.2f, 12f + s * 6.2f, 12f + c * 8.6f, 12f + s * 8.6f)
            }
        }
        ManagerGlyph.CHEVRON_RIGHT -> path {
            moveTo(9f, 5.5f)
            lineTo(15.5f, 12f)
            lineTo(9f, 18.5f)
        }
        ManagerGlyph.BACK -> path {
            moveTo(15f, 5.5f)
            lineTo(8.5f, 12f)
            lineTo(15f, 18.5f)
        }
        ManagerGlyph.TRASH -> {
            line(4f, 7f, 20f, 7f)
            path {
                moveTo(9f, 7f)
                lineTo(9.5f, 4f)
                lineTo(14.5f, 4f)
                lineTo(15f, 7f)
            }
            path {
                moveTo(6f, 7f)
                lineTo(7f, 20f)
                lineTo(17f, 20f)
                lineTo(18f, 7f)
            }
            line(10f, 11f, 10.2f, 16.5f)
            line(14f, 11f, 13.8f, 16.5f)
        }
        ManagerGlyph.REFRESH -> {
            drawArc(
                color = color,
                startAngle = -55f,
                sweepAngle = 290f,
                useCenter = false,
                topLeft = Offset(4f, 4f),
                size = Size(16f, 16f),
                style = stroke,
            )
            line(7.6f, 5.2f, 8.6f, 8.4f)
            line(7.6f, 5.2f, 10.8f, 5.5f)
        }
        ManagerGlyph.SHIELD -> {
            path {
                moveTo(12f, 3f)
                lineTo(19f, 5.8f)
                lineTo(19f, 12f)
                cubicTo(19f, 16.4f, 16f, 19.8f, 12f, 21.3f)
                cubicTo(8f, 19.8f, 5f, 16.4f, 5f, 12f)
                lineTo(5f, 5.8f)
                close()
            }
            path {
                moveTo(8.6f, 12f)
                lineTo(11f, 14.5f)
                lineTo(15.5f, 9.5f)
            }
        }
        ManagerGlyph.CHECK -> path {
            moveTo(5f, 12.5f)
            lineTo(10f, 17.5f)
            lineTo(19f, 7.5f)
        }
        ManagerGlyph.WARNING -> {
            path {
                moveTo(12f, 4f)
                lineTo(21f, 20f)
                lineTo(3f, 20f)
                close()
            }
            line(12f, 9.5f, 12f, 14f)
            circle(12f, 17f, 0.9f, fill = true)
        }
        ManagerGlyph.INFO -> {
            circle(12f, 12f, 8.8f)
            line(12f, 11f, 12f, 16.5f)
            circle(12f, 7.9f, 0.95f, fill = true)
        }
        ManagerGlyph.CLOCK -> {
            circle(12f, 12f, 8.6f)
            path {
                moveTo(12f, 7f)
                lineTo(12f, 12.2f)
                lineTo(15.8f, 14.4f)
            }
        }
        ManagerGlyph.BATTERY -> {
            rect(3f, 7.5f, 16f, 9f, 2.6f)
            line(21f, 10.5f, 21f, 13.5f)
            path {
                moveTo(12.5f, 8.8f)
                lineTo(9.6f, 12.4f)
                lineTo(12f, 12.4f)
                lineTo(10.6f, 15.4f)
                lineTo(14f, 11.7f)
                lineTo(11.7f, 11.7f)
                close()
            }
        }
        ManagerGlyph.MEMORY -> {
            rect(7f, 7f, 10f, 10f, 2f)
            rect(10f, 10f, 4f, 4f, 1f)
            line(10f, 3.5f, 10f, 7f)
            line(14f, 3.5f, 14f, 7f)
            line(10f, 17f, 10f, 20.5f)
            line(14f, 17f, 14f, 20.5f)
            line(3.5f, 10f, 7f, 10f)
            line(3.5f, 14f, 7f, 14f)
            line(17f, 10f, 20.5f, 10f)
            line(17f, 14f, 20.5f, 14f)
        }
        ManagerGlyph.FOLDER -> path {
            moveTo(3f, 7f)
            lineTo(9.5f, 7f)
            lineTo(11.5f, 9.3f)
            lineTo(21f, 9.3f)
            lineTo(21f, 19.5f)
            lineTo(3f, 19.5f)
            close()
        }
        ManagerGlyph.IMAGE -> {
            rect(3f, 4.5f, 18f, 15f, 3f)
            circle(8.5f, 9.5f, 1.6f)
            path {
                moveTo(4.5f, 17.5f)
                lineTo(10f, 12f)
                lineTo(13.2f, 15.2f)
                lineTo(16.2f, 12f)
                lineTo(20.5f, 16.5f)
            }
        }
        ManagerGlyph.VIDEO -> {
            rect(3f, 6f, 12.5f, 12f, 3f)
            path {
                moveTo(15.5f, 10.2f)
                lineTo(21f, 7f)
                lineTo(21f, 17f)
                lineTo(15.5f, 13.8f)
                close()
            }
        }
        ManagerGlyph.AUDIO -> {
            path {
                moveTo(9f, 17.5f)
                lineTo(9f, 6f)
                lineTo(18f, 4f)
                lineTo(18f, 15.5f)
            }
            circle(7f, 17.5f, 2.2f)
            circle(16f, 15.5f, 2.2f)
        }
        ManagerGlyph.DOCUMENT -> {
            path {
                moveTo(6f, 3.5f)
                lineTo(14f, 3.5f)
                lineTo(19f, 8.5f)
                lineTo(19f, 20.5f)
                lineTo(6f, 20.5f)
                close()
            }
            path {
                moveTo(14f, 3.5f)
                lineTo(14f, 8.5f)
                lineTo(19f, 8.5f)
            }
            line(9f, 12.5f, 16f, 12.5f)
            line(9f, 16f, 14.5f, 16f)
        }
        ManagerGlyph.PACKAGE -> {
            path {
                moveTo(4f, 8f)
                lineTo(12f, 4f)
                lineTo(20f, 8f)
                lineTo(20f, 16f)
                lineTo(12f, 20f)
                lineTo(4f, 16f)
                close()
            }
            path {
                moveTo(4f, 8f)
                lineTo(12f, 12f)
                lineTo(20f, 8f)
            }
            line(12f, 12f, 12f, 20f)
        }
        ManagerGlyph.OTHER -> {
            circle(6f, 12f, 1.4f, fill = true)
            circle(12f, 12f, 1.4f, fill = true)
            circle(18f, 12f, 1.4f, fill = true)
        }
        ManagerGlyph.CLEAN -> {
            path {
                moveTo(11f, 3.5f)
                lineTo(13f, 9.2f)
                lineTo(18.7f, 11.2f)
                lineTo(13f, 13.2f)
                lineTo(11f, 18.9f)
                lineTo(9f, 13.2f)
                lineTo(3.3f, 11.2f)
                lineTo(9f, 9.2f)
                close()
            }
            line(18f, 4f, 18f, 8f)
            line(16f, 6f, 20f, 6f)
            line(18.5f, 16f, 18.5f, 20f)
            line(16.5f, 18f, 20.5f, 18f)
        }
        ManagerGlyph.MOON -> path {
            moveTo(20f, 15.2f)
            cubicTo(18.8f, 15.7f, 17.5f, 16f, 16.1f, 16f)
            cubicTo(11.1f, 16f, 7.1f, 12f, 7.1f, 7f)
            cubicTo(7.1f, 5.8f, 7.3f, 4.7f, 7.7f, 3.6f)
            cubicTo(5f, 4.9f, 3.2f, 7.7f, 3.2f, 10.9f)
            cubicTo(3.2f, 15.3f, 6.8f, 18.9f, 11.2f, 18.9f)
            cubicTo(14.1f, 18.9f, 16.7f, 17.4f, 18.1f, 15.2f)
            close()
        }
        ManagerGlyph.SUN -> {
            circle(12f, 12f, 3.8f)
            for (i in 0 until 8) {
                val angle = Math.toRadians((i * 45).toDouble())
                val c = cos(angle).toFloat()
                val s = sin(angle).toFloat()
                line(12f + c * 6.4f, 12f + s * 6.4f, 12f + c * 8.6f, 12f + s * 8.6f)
            }
        }
        ManagerGlyph.EXTERNAL -> {
            path {
                moveTo(13.5f, 4f)
                lineTo(20f, 4f)
                lineTo(20f, 10.5f)
            }
            line(20f, 4f, 11f, 13f)
            path {
                moveTo(18f, 13.5f)
                lineTo(18f, 20f)
                lineTo(4f, 20f)
                lineTo(4f, 6f)
                lineTo(10.5f, 6f)
            }
        }
        ManagerGlyph.LOCK -> {
            rect(5f, 10.5f, 14f, 9.5f, 2.6f)
            path {
                moveTo(8f, 10.5f)
                lineTo(8f, 8f)
                cubicTo(8f, 3.8f, 16f, 3.8f, 16f, 8f)
                lineTo(16f, 10.5f)
            }
            circle(12f, 15.2f, 1.2f, fill = true)
        }
        ManagerGlyph.CLOSE -> {
            line(6f, 6f, 18f, 18f)
            line(18f, 6f, 6f, 18f)
        }
        ManagerGlyph.SORT -> {
            line(4f, 7f, 15f, 7f)
            line(4f, 12f, 12f, 12f)
            line(4f, 17f, 9f, 17f)
            line(18f, 6f, 18f, 18f)
            path {
                moveTo(15f, 15f)
                lineTo(18f, 18f)
                lineTo(21f, 15f)
            }
        }
        ManagerGlyph.USAGE -> {
            drawRoundRect(color, Offset(4.5f, 12f), Size(3f, 6.5f), CornerRadius(1.2f), style = stroke)
            drawRoundRect(color, Offset(10.5f, 5f), Size(3f, 13.5f), CornerRadius(1.2f), style = stroke)
            drawRoundRect(color, Offset(16.5f, 9f), Size(3f, 9.5f), CornerRadius(1.2f), style = stroke)
        }
        ManagerGlyph.DEVICE -> {
            rect(6f, 2.8f, 12f, 18.4f, 2.8f)
            line(10.2f, 18f, 13.8f, 18f)
        }
        ManagerGlyph.NOTIFICATION -> {
            path {
                moveTo(6f, 16.5f)
                lineTo(6.5f, 10.5f)
                cubicTo(6.5f, 6.5f, 9f, 4.2f, 12f, 4.2f)
                cubicTo(15f, 4.2f, 17.5f, 6.5f, 17.5f, 10.5f)
                lineTo(18f, 16.5f)
            }
            line(4.5f, 16.5f, 19.5f, 16.5f)
            line(12f, 2.6f, 12f, 4.2f)
            path {
                moveTo(10f, 19.2f)
                cubicTo(10.6f, 20.3f, 13.4f, 20.3f, 14f, 19.2f)
            }
        }
        ManagerGlyph.SEARCH -> {
            circle(10.5f, 10.5f, 6.4f)
            line(15.3f, 15.3f, 20.5f, 20.5f)
        }
    }
}
