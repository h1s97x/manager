package com.zenkit.manager.domain

import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals

class FormattersTest {
    @Test
    fun formatsBytesWithBinaryUnits() {
        assertEquals("0 B", Formatters.formatBytes(0))
        assertEquals("0 B", Formatters.formatBytes(-5))
        assertEquals("1023 B", Formatters.formatBytes(1023))
        assertEquals("1.0 KB", Formatters.formatBytes(1024))
        assertEquals("1.5 KB", Formatters.formatBytes(1536))
        assertEquals("1.0 MB", Formatters.formatBytes(1024L * 1024))
        assertEquals("50.0 MB", Formatters.formatBytes(50L * 1024 * 1024))
        assertEquals("1.0 GB", Formatters.formatBytes(1024L * 1024 * 1024))
        assertEquals("1.0 TB", Formatters.formatBytes(1024L * 1024 * 1024 * 1024))
    }

    @Test
    fun bumpsUnitWhenRoundingReaches1024() {
        assertEquals("1.0 MB", Formatters.formatBytes(1024L * 1024 - 1))
    }

    @Test
    fun formatsDateAndTimeInGivenZone() {
        val millis = 1_700_000_000_000L // 2023-11-14T22:13:20Z
        assertEquals("2023-11-15 06:13", Formatters.formatDateTime(millis, ZoneId.of("Asia/Shanghai")))
        assertEquals("2023-11-14 22:13", Formatters.formatDateTime(millis, ZoneId.of("UTC")))
        assertEquals("2023-11-15", Formatters.formatDate(millis, ZoneId.of("Asia/Shanghai")))
        assertEquals("未知", Formatters.formatDateTime(0L))
        assertEquals("未知", Formatters.formatDate(-1L))
    }

    @Test
    fun computesPercentAndRatioClamped() {
        assertEquals(0, Formatters.percent(0, 100))
        assertEquals(0, Formatters.percent(10, 0))
        assertEquals(25, Formatters.percent(25, 100))
        assertEquals(100, Formatters.percent(200, 100))
        assertEquals(0.25f, Formatters.ratio(25, 100))
        assertEquals(1f, Formatters.ratio(200, 100))
        assertEquals(0f, Formatters.ratio(1, 0))
    }

    @Test
    fun formatsLargeCountsInChineseTenThousands() {
        assertEquals("999", Formatters.formatCount(999))
        assertEquals("1.0 万", Formatters.formatCount(10_000))
        assertEquals("2.5 万", Formatters.formatCount(25_000))
    }
}
