package com.zenkit.manager.domain

import com.zenkit.manager.domain.model.IgnoreListCodec
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class IgnoreListTest {
    @Test
    fun sanitizeNormalizesFiltersInvalidEntriesAndDeduplicates() {
        val raw = listOf(
            "/storage/emulated/0/Download/",
            "  /storage/emulated/0/Download  ",
            "relative/path",
            "",
            "   ",
            "/",
            "/storage/emulated/0/../secret",
            "/storage/emulated/0/DCIM",
            "/storage/emulated/0/DCIM",
            "\\storage\\emulated\\0\\Movies",
            "/" + "a".repeat(IgnoreListCodec.MAX_PATH_LENGTH + 1),
        )
        val clean = IgnoreListCodec.sanitize(raw)
        assertEquals(
            listOf(
                "/storage/emulated/0/Download",
                "/storage/emulated/0/DCIM",
                "/storage/emulated/0/Movies",
            ),
            clean,
        )
        assertTrue(IgnoreListCodec.sanitize(emptyList()).isEmpty())
    }

    @Test
    fun sanitizeCapsEntryCountAtLimit() {
        val many = (1..IgnoreListCodec.MAX_PATHS + 30).map { "/storage/emulated/0/dir/$it" }
        val clean = IgnoreListCodec.sanitize(many)
        assertEquals(IgnoreListCodec.MAX_PATHS, clean.size)
        assertEquals("/storage/emulated/0/dir/1", clean.first())
        assertEquals("/storage/emulated/0/dir/${IgnoreListCodec.MAX_PATHS}", clean.last())
    }

    @Test
    fun encodeAndDecodeRoundTripEscapesSpecialCharacters() {
        val paths = listOf(
            "/storage/emulated/0/My Docs/a\nb",
            "/storage/emulated/0/tab\tand space",
            "\\storage\\emulated\\0\\DCIM",
        )
        val encoded = IgnoreListCodec.encode(paths)
        assertTrue(encoded.startsWith(IgnoreListCodec.VERSION + "\n"))
        assertEquals(
            listOf(
                "/storage/emulated/0/My Docs/a\nb",
                "/storage/emulated/0/tab\tand space",
                "/storage/emulated/0/DCIM",
            ),
            IgnoreListCodec.decode(encoded),
        )
        assertEquals("", IgnoreListCodec.encode(emptyList()))
        assertTrue(IgnoreListCodec.decode("").isEmpty())
        assertTrue(IgnoreListCodec.decode(null).isEmpty())
    }

    @Test
    fun decodeRejectsUnknownVersionAndDropsInvalidLines() {
        assertTrue(IgnoreListCodec.decode("v2\n/storage/emulated/0/DCIM\n").isEmpty())
        assertTrue(IgnoreListCodec.decode("broken").isEmpty())
        assertEquals(
            listOf("/storage/emulated/0/DCIM"),
            IgnoreListCodec.decode("v1\n/storage/emulated/0/DCIM\r\n\n../bad\n\n"),
        )
    }

    @Test
    fun isIgnoredMatchesExactPathAndDescendantsButNotSiblingPrefixes() {
        val ignored = listOf("/storage/emulated/0/Download/cache")
        assertTrue(IgnoreListCodec.isIgnored(ignored, "/storage/emulated/0/Download/cache"))
        assertTrue(IgnoreListCodec.isIgnored(ignored, "/storage/emulated/0/Download/cache/sub/file.tmp"))
        assertFalse(IgnoreListCodec.isIgnored(ignored, "/storage/emulated/0/Download/cache2"))
        assertFalse(IgnoreListCodec.isIgnored(ignored, "/storage/emulated/0/Download"))
        assertFalse(IgnoreListCodec.isIgnored(emptyList(), "/storage/emulated/0/Download/cache"))
    }

    @Test
    fun addAppendsNewPathsSkipsCoveredOnesAndCollapsesChildren() {
        var paths = IgnoreListCodec.add(emptyList(), "/storage/emulated/0/Download/cache/")
        assertEquals(listOf("/storage/emulated/0/Download/cache"), paths)
        // 重复或已被父路径覆盖时不新增。
        paths = IgnoreListCodec.add(paths, "/storage/emulated/0/Download/cache")
        assertEquals(listOf("/storage/emulated/0/Download/cache"), paths)
        paths = IgnoreListCodec.add(paths, "/storage/emulated/0/Download/cache/sub/a.tmp")
        assertEquals(listOf("/storage/emulated/0/Download/cache"), paths)
        // 无效路径保持原样。
        assertEquals(paths, IgnoreListCodec.add(paths, "/"))
        assertEquals(paths, IgnoreListCodec.add(paths, "relative"))
        // 加入更靠前的目录时收拢其下已有条目。
        paths = IgnoreListCodec.add(paths, "/storage/emulated/0/Download")
        assertEquals(listOf("/storage/emulated/0/Download"), paths)
        paths = IgnoreListCodec.add(paths, "/storage/emulated/0/DCIM")
        assertEquals(
            listOf("/storage/emulated/0/Download", "/storage/emulated/0/DCIM"),
            paths,
        )
    }

    @Test
    fun removeDropsOnlyExactPath() {
        val paths = listOf(
            "/storage/emulated/0/Download",
            "/storage/emulated/0/Download/cache",
            "/storage/emulated/0/DCIM",
        )
        assertEquals(
            listOf("/storage/emulated/0/Download", "/storage/emulated/0/Download/cache"),
            IgnoreListCodec.remove(paths, "/storage/emulated/0/DCIM/"),
        )
        assertEquals(paths, IgnoreListCodec.remove(paths, "/storage/emulated/0/DCIM/sub"))
        assertEquals(paths, IgnoreListCodec.remove(paths, "/storage/emulated/0/not-there"))
    }
}
