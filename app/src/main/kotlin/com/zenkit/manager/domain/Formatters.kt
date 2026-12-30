package com.zenkit.manager.domain

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/**
 * 文件大小与时间的展示格式，界面与单测共用。
 */
object Formatters {
    private val UNITS = arrayOf("B", "KB", "MB", "GB", "TB")

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        if (bytes < 1024L) return "$bytes B"
        var value = bytes.toDouble()
        var unit = 0
        while (value >= 1024.0 && unit < UNITS.lastIndex) {
            value /= 1024.0
            unit++
        }
        if (value >= 1023.95 && unit < UNITS.lastIndex) {
            value /= 1024.0
            unit++
        }
        return String.format(Locale.ROOT, "%.1f %s", value, UNITS[unit])
    }

    fun formatDateTime(
        millis: Long,
        zoneId: ZoneId = ZoneId.systemDefault(),
        unknown: String = "未知",
    ): String {
        if (millis <= 0L) return unknown
        val formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.CHINA)
        return Instant.ofEpochMilli(millis).atZone(zoneId).format(formatter)
    }

    fun formatDate(
        millis: Long,
        zoneId: ZoneId = ZoneId.systemDefault(),
        unknown: String = "未知",
    ): String {
        if (millis <= 0L) return unknown
        val formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.CHINA)
        return Instant.ofEpochMilli(millis).atZone(zoneId).format(formatter)
    }

    fun percent(part: Long, total: Long): Int {
        if (total <= 0L || part <= 0L) return 0
        // 先乘 100 再相除并四舍五入，避免 29/100 这类浮点误差被截断成 28%。
        val ratio = part.toDouble() * 100.0 / total.toDouble()
        return ratio.roundToInt().coerceIn(0, 100)
    }

    fun ratio(part: Long, total: Long): Float {
        if (total <= 0L || part <= 0L) return 0f
        return (part.toDouble() / total.toDouble()).coerceIn(0.0, 1.0).toFloat()
    }

    fun formatCount(count: Int): String = when {
        count >= 10_000 -> String.format(Locale.ROOT, "%.1f 万", count / 10_000.0)
        else -> count.toString()
    }
}
