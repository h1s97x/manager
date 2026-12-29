package com.zenkit.manager.domain

import com.zenkit.manager.domain.model.CleanupHistoryCodec
import com.zenkit.manager.domain.model.CleanupKind
import com.zenkit.manager.domain.model.CleanupRecord
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CleanupHistoryTest {

    private fun record(
        kind: CleanupKind = CleanupKind.FILE_DELETE,
        at: Long = 1_700_000_000_000L,
        removed: Int = 1,
        freed: Long = 1024L,
    ) = CleanupRecord(kind, at, removed, freed)

    @Test
    fun encodeAndDecodeRoundTrip() {
        val records = listOf(
            record(CleanupKind.CACHE, 2_000L, 5, 4096L),
            record(CleanupKind.EMPTY_DIRS, 1_000L, 2, 0L),
        )
        val encoded = CleanupHistoryCodec.encode(records)
        assertTrue(encoded.startsWith("v1\n"))
        assertEquals(records, CleanupHistoryCodec.decode(encoded))
    }

    @Test
    fun decodeEmptyOrCorruptedReturnsEmpty() {
        assertTrue(CleanupHistoryCodec.decode(null).isEmpty())
        assertTrue(CleanupHistoryCodec.decode("").isEmpty())
        assertTrue(CleanupHistoryCodec.decode("v2\nCACHE|1|1|1").isEmpty())
        assertTrue(CleanupHistoryCodec.decode("garbage").isEmpty())
    }

    @Test
    fun decodeSkipsMalformedLinesAndKeepsValidOnes() {
        val raw = listOf(
            "v1",
            "CACHE|1000|2|2048",
            "UNKNOWN|1000|1|1",
            "CACHE|abc|1|1",
            "CACHE|1000|-1|1",
            "CACHE|1000|1",
            "FILE_DELETE|2000|1|512",
        ).joinToString("\n")
        assertEquals(
            listOf(
                record(CleanupKind.CACHE, 1000L, 2, 2048L),
                record(CleanupKind.FILE_DELETE, 2000L, 1, 512L),
            ),
            CleanupHistoryCodec.decode(raw),
        )
    }

    @Test
    fun appendKeepsNewestFirstAndCapsAtLimit() {
        val existing = (1..CleanupHistoryCodec.MAX_RECORDS).map {
            record(at = it.toLong(), removed = 1, freed = 1L)
        }
        val newest = record(at = 9_999L, removed = 3, freed = 99L)
        val updated = CleanupHistoryCodec.append(existing, newest)
        assertEquals(CleanupHistoryCodec.MAX_RECORDS, updated.size)
        assertEquals(newest, updated.first())
        assertEquals(existing.take(CleanupHistoryCodec.MAX_RECORDS - 1), updated.drop(1))
        assertTrue(CleanupHistoryCodec.append(existing, newest, maxRecords = 0).isEmpty())
    }

    @Test
    fun statsAggregateTotalsAndLatestTimestamp() {
        val stats = CleanupHistoryCodec.stats(
            listOf(
                record(CleanupKind.CACHE, 3_000L, 4, 2048L),
                record(CleanupKind.FILE_DELETE, 1_000L, 1, 1024L),
            ),
        )
        assertEquals(2, stats.totalCount)
        assertEquals(5, stats.totalRemovedItems)
        assertEquals(3072L, stats.totalFreedBytes)
        assertEquals(3_000L, stats.lastCleanupAtMillis)
    }

    @Test
    fun statsOfEmptyListHasNoLastTimestamp() {
        val stats = CleanupHistoryCodec.stats(emptyList())
        assertEquals(0, stats.totalCount)
        assertEquals(0, stats.totalRemovedItems)
        assertEquals(0L, stats.totalFreedBytes)
        assertNull(stats.lastCleanupAtMillis)
    }

    @Test
    fun encodeEmptyReturnsVersionOnlyAndCapsAtLimit() {
        assertEquals("v1", CleanupHistoryCodec.encode(emptyList()))
        val records = (1..25).map { record(at = it.toLong()) }
        val lines = CleanupHistoryCodec.encode(records).split('\n')
        assertEquals(CleanupHistoryCodec.MAX_RECORDS + 1, lines.size)
        assertEquals("v1", lines.first())
    }

    @Test
    fun decodeCapsOverLimitAndHandlesCrlfAndWhitespace() {
        val raw = buildString {
            append("v1\r\n")
            append("  \r\n")
            repeat(25) { append("CACHE|${it + 1}|1|1\r\n") }
            append(" FILE_DELETE|999|1|2 \n")
        }
        val decoded = CleanupHistoryCodec.decode(raw)
        assertEquals(CleanupHistoryCodec.MAX_RECORDS, decoded.size)
        assertEquals(1L, decoded.first().timestampMillis)
        assertEquals(CleanupKind.CACHE, decoded.first().kind)
    }

    @Test
    fun appendHonorsCustomLimitAndNonPositiveLimit() {
        val existing = listOf(record(at = 1L), record(at = 2L))
        val newest = record(at = 9L, removed = 3, freed = 99L)
        assertEquals(listOf(newest, existing[0]), CleanupHistoryCodec.append(existing, newest, maxRecords = 2))
        assertTrue(CleanupHistoryCodec.append(existing, newest, maxRecords = -1).isEmpty())
        assertEquals(listOf(newest), CleanupHistoryCodec.append(emptyList(), newest, maxRecords = 1))
    }

    @Test
    fun decodeRejectsNegativeValuesAndExtraFields() {
        val raw = listOf(
            "v1",
            "CACHE|1|1|-1",
            "CACHE|1|-1|1",
            "CACHE|1|1|1|extra",
            "CACHE|1|1",
            "CACHE||1|1",
        ).joinToString("\n")
        assertTrue(CleanupHistoryCodec.decode(raw).isEmpty())
    }

    @Test
    fun roundTripsAllKindsIncludingZeroValues() {
        val records = CleanupKind.entries.mapIndexed { index, kind ->
            record(kind, at = (index + 1) * 100L, removed = index, freed = 0L)
        }
        assertEquals(records, CleanupHistoryCodec.decode(CleanupHistoryCodec.encode(records)))
    }
}
