package com.zenkit.manager.domain

import com.zenkit.manager.domain.model.BatteryState
import com.zenkit.manager.domain.model.BatteryStatus
import com.zenkit.manager.domain.model.DeviceStorageStatus
import com.zenkit.manager.domain.model.MemoryStatus
import com.zenkit.manager.domain.model.ThemeMode
import com.zenkit.manager.domain.model.ManagerSettings
import com.zenkit.manager.domain.model.SettingsCodec
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PermissionPolicyTest {
    @Test
    fun requiresAllFilesOnAndroid11AndAbove() {
        assertEquals(StorageAccessMode.ALL_FILES, PermissionPolicy.requiredModeForApi(30))
        assertEquals(StorageAccessMode.ALL_FILES, PermissionPolicy.requiredModeForApi(36))
        assertFalse(PermissionPolicy.usesLegacyRuntimePermission(30))
    }

    @Test
    fun requiresLegacyPermissionBeforeAndroid11() {
        assertEquals(StorageAccessMode.LEGACY, PermissionPolicy.requiredModeForApi(29))
        assertEquals(StorageAccessMode.LEGACY, PermissionPolicy.requiredModeForApi(26))
        assertTrue(PermissionPolicy.usesLegacyRuntimePermission(29))
    }

    @Test
    fun evaluatesGrantStateByApiLevel() {
        assertEquals(StorageAccessMode.ALL_FILES, PermissionPolicy.currentMode(36, allFilesGranted = true, legacyGranted = false))
        assertEquals(StorageAccessMode.NONE, PermissionPolicy.currentMode(36, allFilesGranted = false, legacyGranted = true))
        assertEquals(StorageAccessMode.LEGACY, PermissionPolicy.currentMode(29, allFilesGranted = false, legacyGranted = true))
        assertEquals(StorageAccessMode.NONE, PermissionPolicy.currentMode(29, allFilesGranted = true, legacyGranted = false))
        assertFalse(PermissionPolicy.isGranted(30, false, true))
        assertTrue(PermissionPolicy.isGranted(29, false, true))
    }
}

class SettingsCodecTest {
    @Test
    fun roundTripsAllThemeModes() {
        ThemeMode.entries.forEach { mode ->
            val settings = ManagerSettings(themeMode = mode)
            assertEquals(settings, SettingsCodec.decode(SettingsCodec.encode(settings)))
        }
        assertEquals("v1;theme=DARK", SettingsCodec.encode(ManagerSettings(ThemeMode.DARK)))
    }

    @Test
    fun fallsBackToDefaultsForBlankOrMalformedInput() {
        assertEquals(ManagerSettings(), SettingsCodec.decode(null))
        assertEquals(ManagerSettings(), SettingsCodec.decode(""))
        assertEquals(ManagerSettings(), SettingsCodec.decode("   "))
        assertEquals(ManagerSettings(), SettingsCodec.decode("garbage"))
        assertEquals(ManagerSettings(), SettingsCodec.decode("v1;theme=NEON"))
        assertEquals(ManagerSettings(), SettingsCodec.decode("v1;theme"))
        assertEquals(ManagerSettings(), SettingsCodec.decode("v1;theme="))
    }

    @Test
    fun toleratesUnknownFieldsAndCase() {
        assertEquals(ManagerSettings(ThemeMode.LIGHT), SettingsCodec.decode("v1;theme=light;future=1"))
        assertEquals(ManagerSettings(ThemeMode.DARK), SettingsCodec.decode("v2;other=x;theme=Dark"))
    }
}

class DeviceModelsTest {
    @Test
    fun storageStatusDerivesUsedBytesAndRatio() {
        val status = DeviceStorageStatus(totalBytes = 1000, availableBytes = 250)
        assertEquals(750, status.usedBytes)
        assertEquals(0.75f, status.usedRatio)
        assertEquals(75, status.usedPercent)

        val clamped = DeviceStorageStatus(totalBytes = 1000, availableBytes = 2000)
        assertEquals(0, clamped.usedBytes)
        assertEquals(0f, clamped.usedRatio)
    }

    @Test
    fun memoryStatusClampsAndHandlesZeroTotal() {
        val memory = MemoryStatus(totalBytes = 800, availableBytes = 200)
        assertEquals(600, memory.usedBytes)
        assertEquals(75, memory.usedPercent)
        val zero = MemoryStatus(totalBytes = 0, availableBytes = 0)
        assertEquals(0f, zero.usedRatio)
        assertEquals(0, zero.usedPercent)
    }

    @Test
    fun batteryAndDeviceOverviewCarryStatus() {
        val battery = BatteryStatus(percent = 82, state = BatteryState.CHARGING)
        assertEquals("充电中", battery.state.label)
        assertEquals(82, battery.percent)
        assertTrue(battery.hasPercent)
        assertEquals("82%", battery.percentText)
        assertEquals(0.82f, battery.progress)
    }

    @Test
    fun batteryUnknownPercentShowsPlaceholder() {
        val unknown = BatteryStatus(percent = -1, state = BatteryState.UNKNOWN)
        assertFalse(unknown.hasPercent)
        assertEquals("--", unknown.percentText)
        assertEquals(0f, unknown.progress)
        // 越界数值同样按未知处理
        assertFalse(BatteryStatus(percent = 120, state = BatteryState.CHARGING).hasPercent)
        assertEquals("--", BatteryStatus(percent = 120, state = BatteryState.CHARGING).percentText)
        // 0% 是有效电量，不应被当作未知
        val empty = BatteryStatus(percent = 0, state = BatteryState.DISCHARGING)
        assertTrue(empty.hasPercent)
        assertEquals("0%", empty.percentText)
        assertEquals(0f, empty.progress)
    }
}
