package com.zenkit.manager.domain.model

import kotlin.math.roundToInt

data class DeviceStorageStatus(
    val totalBytes: Long,
    val availableBytes: Long,
) {
    val usedBytes: Long get() = (totalBytes - availableBytes).coerceAtLeast(0L)
    val usedRatio: Float
        get() = if (totalBytes <= 0L) 0f else (usedBytes.toDouble() / totalBytes.toDouble()).coerceIn(0.0, 1.0).toFloat()
    val usedPercent: Int
        get() = if (totalBytes <= 0L) {
            0
        } else {
            (usedBytes.toDouble() * 100.0 / totalBytes.toDouble()).roundToInt().coerceIn(0, 100)
        }
}

data class MemoryStatus(
    val totalBytes: Long,
    val availableBytes: Long,
) {
    val usedBytes: Long get() = (totalBytes - availableBytes).coerceAtLeast(0L)
    val usedRatio: Float
        get() = if (totalBytes <= 0L) 0f else (usedBytes.toDouble() / totalBytes.toDouble()).coerceIn(0.0, 1.0).toFloat()
    val usedPercent: Int
        get() = if (totalBytes <= 0L) {
            0
        } else {
            (usedBytes.toDouble() * 100.0 / totalBytes.toDouble()).roundToInt().coerceIn(0, 100)
        }
}

enum class BatteryState(val label: String) {
    CHARGING("充电中"),
    DISCHARGING("使用电池"),
    FULL("已充满"),
    NOT_CHARGING("未充电"),
    UNKNOWN("未知"),
}

/** 电量百分比未知时 [percent] 为负值，界面应显示占位符而不是 0%。 */
data class BatteryStatus(
    val percent: Int,
    val state: BatteryState,
) {
    val hasPercent: Boolean get() = percent in 0..100
    val percentText: String get() = if (hasPercent) "$percent%" else "--"
    val progress: Float get() = if (hasPercent) percent / 100f else 0f
}

data class DeviceOverview(
    val storage: DeviceStorageStatus,
    val memory: MemoryStatus,
    val battery: BatteryStatus,
    val installedAppCount: Int,
    val userAppCount: Int,
    val exactAppSizes: Boolean,
)
