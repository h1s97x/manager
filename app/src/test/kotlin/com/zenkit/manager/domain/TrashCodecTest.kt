package com.zenkit.manager.domain

import com.zenkit.manager.domain.model.TrashActionResult
import com.zenkit.manager.domain.model.TrashCodec
import com.zenkit.manager.domain.model.TrashEntry
import com.zenkit.manager.domain.model.TrashEntryKind
import com.zenkit.manager.domain.model.TrashFailure
import com.zenkit.manager.domain.model.TrashFailureReason
import com.zenkit.manager.domain.model.TrashMoveResult
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TrashCodecTest {
    private val root = "/storage/emulated/0"

    private fun entry(
        id: String,
        kind: TrashEntryKind = TrashEntryKind.FILE,
        originalPath: String = "$root/Download/a.bin",
        name: String = "a.bin",
        sizeBytes: Long = 1_024L,
        fileCount: Int = 1,
        deletedAtMillis: Long = 1_700_000_000_000L,
    ) = TrashEntry(
        id = id,
        kind = kind,
        originalPath = originalPath,
        rootPath = root,
        name = name,
        sizeBytes = sizeBytes,
        fileCount = fileCount,
        deletedAtMillis = deletedAtMillis,
    )

    @Test
    fun roundTripsEntriesIncludingSpecialCharacters() {
        val entries = listOf(
            entry(id = "1700000000000-1", originalPath = "$root/a\tb.txt", name = "a\tb.txt"),
            entry(
                id = "1700000000001-2",
                kind = TrashEntryKind.DIRECTORY,
                originalPath = "$root/dir\nwith|pipe",
                name = "dir\nwith|pipe",
                sizeBytes = 2_048L,
                fileCount = 7,
                deletedAtMillis = 1_700_000_001_000L,
            ),
            entry(
                id = "1700000000002-3",
                originalPath = "$root/back\\slash.bin",
                name = "back\\slash.bin",
                sizeBytes = 0L,
                fileCount = 0,
                deletedAtMillis = 0L,
            ),
        )
        val encoded = TrashCodec.encode(entries)
        assertTrue(encoded.startsWith("v1\n"))
        // 字段里的换行与制表符都已转义，不会撑出额外的行。
        assertEquals(4, encoded.split('\n').size)
        assertEquals(entries, TrashCodec.decode(encoded))
        assertEquals(root, TrashCodec.decode(encoded).first().rootPath)
    }

    @Test
    fun encodeEmptyReturnsVersionOnly() {
        assertEquals("v1", TrashCodec.encode(emptyList()))
        assertTrue(TrashCodec.decode(TrashCodec.encode(emptyList())).isEmpty())
    }

    @Test
    fun decodeRejectsMissingOrForeignVersion() {
        assertTrue(TrashCodec.decode(null).isEmpty())
        assertTrue(TrashCodec.decode("").isEmpty())
        assertTrue(TrashCodec.decode("   ").isEmpty())
        assertTrue(TrashCodec.decode("garbage").isEmpty())
        assertTrue(TrashCodec.decode("v2\nid\tFILE\t/a\t/b\tc\t1\t1\t1").isEmpty())
    }

    @Test
    fun decodeSkipsMalformedLinesAndKeepsValidOnes() {
        val raw = listOf(
            "v1",
            "good\tFILE\t$root/a.bin\t$root\ta.bin\t1024\t1\t1700000000000",
            "missing-fields\tFILE\t$root/b.bin\t$root\tb.bin\t1024\t1",
            "unknown-kind\tTUBE\t$root/c.bin\t$root\tc.bin\t1024\t1\t1700000000000",
            "negative-size\tFILE\t$root/d.bin\t$root\td.bin\t-1\t1\t1700000000000",
            "negative-count\tFILE\t$root/e.bin\t$root\te.bin\t1\t-1\t1700000000000",
            "bad-time\tFILE\t$root/f.bin\t$root\tf.bin\t1\t1\tabc",
            "empty-path\tFILE\t\t$root\tg.bin\t1\t1\t1700000000000",
            "empty-root\tFILE\t$root/h.bin\t\th.bin\t1\t1\t1700000000000",
            "extra-field\tFILE\t$root/i.bin\t$root\ti.bin\t1\t1\t1700000000000\textra",
            "second\tDIRECTORY\t$root/dir\t$root\tdir\t2048\t3\t1700000001000",
        ).joinToString("\n")
        val decoded = TrashCodec.decode(raw)
        assertEquals(listOf("good", "second"), decoded.map { it.id })
        assertEquals(TrashEntryKind.DIRECTORY, decoded.last().kind)
        assertEquals(2_048L, decoded.last().sizeBytes)
        assertEquals(3, decoded.last().fileCount)
    }

    @Test
    fun decodeRejectsIdsWithPathComponents() {
        val raw = listOf(
            "v1",
            "../escape\tFILE\t$root/a.bin\t$root\ta.bin\t1\t1\t1700000000000",
            "sub/dir\tFILE\t$root/b.bin\t$root\tb.bin\t1\t1\t1700000000000",
            "..\tFILE\t$root/c.bin\t$root\tc.bin\t1\t1\t1700000000000",
            "sub\\\\dir\tFILE\t$root/d.bin\t$root\td.bin\t1\t1\t1700000000000",
            "\tFILE\t$root/e.bin\t$root\te.bin\t1\t1\t1700000000000",
            "ok\tFILE\t$root/f.bin\t$root\tf.bin\t1\t1\t1700000000000",
        ).joinToString("\n")
        assertEquals(listOf("ok"), TrashCodec.decode(raw).map { it.id })
    }

    @Test
    fun decodeHandlesCrlfAndBlankLines() {
        val raw = buildString {
            append("v1\r\n")
            append("\r\n")
            append("a\tFILE\t$root/a.bin\t$root\ta.bin\t10\t1\t1700000000000\r\n")
            append("  \r\n")
            append("b\tFILE\t$root/b.bin\t$root\tb.bin\t20\t1\t1700000001000")
        }
        val decoded = TrashCodec.decode(raw)
        assertEquals(listOf("a", "b"), decoded.map { it.id })
        assertEquals(10L, decoded.first().sizeBytes)
        assertEquals(1_700_000_001_000L, decoded.last().deletedAtMillis)
    }

    @Test
    fun moveAndActionResultsCarrySuccessAndFailures() {
        assertFalse(TrashMoveResult().isSuccess)
        assertFalse(TrashMoveResult(failureReason = TrashFailureReason.MISSING).isSuccess)
        assertFalse(TrashMoveResult(entry = entry("id"), failureReason = TrashFailureReason.MOVE_FAILED).isSuccess)

        val ok = TrashMoveResult(entry = entry("id"))
        assertTrue(ok.isSuccess)
        assertNull(ok.failureReason)

        val failure = TrashFailure(entryId = "id", name = "a.bin", reason = TrashFailureReason.PURGE_FAILED)
        val action = TrashActionResult(succeeded = 1, freedBytes = 512L, failures = listOf(failure))
        assertEquals(1, action.succeeded)
        assertEquals(512L, action.freedBytes)
        assertEquals(TrashFailureReason.PURGE_FAILED, action.failures.single().reason)
    }
}
