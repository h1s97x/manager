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
        assertEquals("1.0 GB", Formatters.formatBytes(1024L * 1024 * 1024 - 1))
        assertEquals("1023.9 KB", Formatters.formatBytes(1024L * 1024 - 100))
    }

    @Test
    fun formatBytesCapsAtTerabytesAndHandlesLongMax() {
        assertEquals("1023.0 KB", Formatters.formatBytes(1023L * 1024))
        assertEquals("8388608.0 TB", Formatters.formatBytes(Long.MAX_VALUE))
    }

    @Test
    fun formatsEpochBoundaryAndNegativeMillis() {
        assertEquals("1970-01-01", Formatters.formatDate(1_000L, ZoneId.of("UTC")))
        assertEquals("1970-01-01 00:00", Formatters.formatDateTime(1_000L, ZoneId.of("UTC")))
        assertEquals("未知", Formatters.formatDateTime(0L))
        assertEquals("未知", Formatters.formatDate(0L))
    }

    @Test
    fun percentAndRatioHandleNegativeAndExtremeInputs() {
        assertEquals(0, Formatters.percent(-5, 100))
        assertEquals(0, Formatters.percent(5, -1))
        assertEquals(0, Formatters.percent(0, 0))
        assertEquals(100, Formatters.percent(Long.MAX_VALUE, Long.MAX_VALUE))
        assertEquals(0f, Formatters.ratio(-1, 10))
        assertEquals(0f, Formatters.ratio(10, -1))
        assertEquals(1f, Formatters.ratio(Long.MAX_VALUE, Long.MAX_VALUE))
    }

    @Test
    fun formatCountHandlesBoundariesAndNegatives() {
        assertEquals("-1", Formatters.formatCount(-1))
        assertEquals("0", Formatters.formatCount(0))
        assertEquals("9999", Formatters.formatCount(9_999))
        assertEquals("1.0 万", Formatters.formatCount(10_000))
        assertEquals("12.3 万", Formatters.formatCount(123_456))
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
    fun percentRoundsInsteadOfTruncatingFloatingPointErrors() {
        // 29.0 / 100.0 * 100.0 在二进制浮点下为 28.999999999999996，直接截断会少 1。
        assertEquals(29, Formatters.percent(29, 100))
        assertEquals(57, Formatters.percent(57, 100))
        assertEquals(58, Formatters.percent(58, 100))
        assertEquals(33, Formatters.percent(1, 3))
        assertEquals(67, Formatters.percent(2, 3))
        assertEquals(0, Formatters.percent(1, 1000))
        assertEquals(100, Formatters.percent(999, 1000))
        assertEquals(50, Formatters.percent(50, 100))
    }

    @Test
    fun formatsLargeCountsInChineseTenThousands() {
        assertEquals("999", Formatters.formatCount(999))
        assertEquals("1.0 万", Formatters.formatCount(10_000))
        assertEquals("2.5 万", Formatters.formatCount(25_000))
    }

    @Test
    fun unknownDateTextCanBeLocalizedByCaller() {
        assertEquals("Unknown", Formatters.formatDateTime(0L, unknown = "Unknown"))
        assertEquals("不明", Formatters.formatDate(-1L, unknown = "不明"))
        assertEquals("2023-11-14 22:13", Formatters.formatDateTime(1_700_000_000_000L, ZoneId.of("UTC"), "Unknown"))
        assertEquals("2023-11-14", Formatters.formatDate(1_700_000_000_000L, ZoneId.of("UTC"), "不明"))
    }
}
