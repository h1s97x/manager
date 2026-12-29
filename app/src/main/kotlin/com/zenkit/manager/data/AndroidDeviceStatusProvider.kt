package com.zenkit.manager.data

import android.app.ActivityManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import com.zenkit.manager.domain.model.BatteryState
import com.zenkit.manager.domain.model.BatteryStatus
import com.zenkit.manager.domain.model.DeviceOverview
import com.zenkit.manager.domain.model.DeviceStorageStatus
import com.zenkit.manager.domain.model.MemoryStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class AndroidDeviceStatusProvider(private val context: Context) : DeviceStatusProvider {
    override suspend fun loadOverview(
        installedAppCount: Int,
        userAppCount: Int,
        exactAppSizes: Boolean,
    ): DeviceOverview = withContext(Dispatchers.IO) {
        DeviceOverview(
            storage = storageStatus(),
            memory = memoryStatus(),
            battery = batteryStatus(),
            installedAppCount = installedAppCount,
            userAppCount = userAppCount,
            exactAppSizes = exactAppSizes,
        )
    }

    fun storageStatus(): DeviceStorageStatus {
        return try {
            val stat = StatFs(Environment.getExternalStorageDirectory().absolutePath)
            DeviceStorageStatus(totalBytes = stat.totalBytes, availableBytes = stat.availableBytes)
        } catch (_: Exception) {
            DeviceStorageStatus(totalBytes = 0L, availableBytes = 0L)
        }
    }

    fun memoryStatus(): MemoryStatus {
        val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            ?: return MemoryStatus(totalBytes = 0L, availableBytes = 0L)
        val info = ActivityManager.MemoryInfo()
        return try {
            manager.getMemoryInfo(info)
            MemoryStatus(totalBytes = info.totalMem, availableBytes = info.availMem)
        } catch (_: Exception) {
            MemoryStatus(totalBytes = 0L, availableBytes = 0L)
        }
    }

    fun batteryStatus(): BatteryStatus {
        val manager = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        var percent = manager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
        var status = manager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_STATUS) ?: -1
        if (percent !in 0..100 || status < 0) {
            val sticky = readBatteryIntent()
            if (sticky != null) {
                if (percent !in 0..100) {
                    val level = sticky.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                    val scale = sticky.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
                    percent = if (level >= 0 && scale > 0) (level * 100 / scale) else -1
                }
                if (status < 0) {
                    status = sticky.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
                }
            }
        }
        val state = when (status) {
            BatteryManager.BATTERY_STATUS_CHARGING -> BatteryState.CHARGING
            BatteryManager.BATTERY_STATUS_FULL -> BatteryState.FULL
            BatteryManager.BATTERY_STATUS_DISCHARGING -> BatteryState.DISCHARGING
            BatteryManager.BATTERY_STATUS_NOT_CHARGING -> BatteryState.NOT_CHARGING
            else -> BatteryState.UNKNOWN
        }
        return BatteryStatus(percent = percent.takeIf { it in 0..100 } ?: -1, state = state)
    }

    private fun readBatteryIntent(): Intent? {
        val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.registerReceiver(null, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("UnspecifiedRegisterReceiverFlag")
                context.registerReceiver(null as BroadcastReceiver?, filter)
            }
        } catch (_: Exception) {
            null
        }
    }
}
