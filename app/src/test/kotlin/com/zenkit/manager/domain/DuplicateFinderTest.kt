package com.zenkit.manager.domain

import com.zenkit.manager.domain.model.DuplicateFinder
import com.zenkit.manager.domain.model.FileRecord
import com.zenkit.manager.domain.model.StorageCategory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DuplicateFinderTest {
    private fun file(path: String, size: Long = 1_024L, category: StorageCategory = StorageCategory.OTHER) =
        FileRecord(
            path = path,
            name = path.substringAfterLast('/'),
            sizeBytes = size,
            lastModified = 100L,
            category = category,
        )

    @Test
    fun candidatesKeepOnlySameSizePairsOrderedBySizeThenPath() {
        val files = listOf(
            file("/r/a.bin", 100L),
            file("/r/b.bin", 100L),
            file("/r/unique.bin", 300L),
            file("/r/zero.bin", 0L),
            file("/r/zero2.bin", 0L),
            file("/r/big1.bin", 500L),
            file("/r/big2.bin", 500L),
        )
        val candidates = DuplicateFinder.candidates(files)
        assertEquals(
            listOf("/r/big1.bin", "/r/big2.bin", "/r/a.bin", "/r/b.bin"),
            candidates.map { it.path },
        )
        assertTrue(DuplicateFinder.candidates(emptyList()).isEmpty())
        assertTrue(DuplicateFinder.candidates(files, maxCandidates = 0).isEmpty())
        // 候选上限按体积优先截断。
        assertEquals(
            listOf("/r/big1.bin", "/r/big2.bin", "/r/a.bin"),
            DuplicateFinder.candidates(files, maxCandidates = 3).map { it.path },
        )
    }

    @Test
    fun groupsOnlyFilesWithSameSizeAndDigest() {
        val first = file("/r/a/photo.jpg", 2_048L)
        val second = file("/r/b/photo.jpg", 2_048L)
        val differentContent = file("/r/c/photo.jpg", 2_048L)
        val missingDigest = file("/r/d/photo.jpg", 2_048L)
        val otherSize = file("/r/e/a.txt", 512L)
        val otherSizeCopy = file("/r/f/a.txt", 512L)
        val unique = file("/r/g/unique.bin", 999L)
        val files = listOf(first, second, differentContent, missingDigest, otherSize, otherSizeCopy, unique)
        val groups = DuplicateFinder.groups(
            files = files,
            digests = mapOf(
                first.path to "hash-a",
                second.path to " hash-a ",
                differentContent.path to "hash-b",
                missingDigest.path to "   ",
                otherSize.path to "txt",
                otherSizeCopy.path to "txt",
                unique.path to "nobody",
            ),
        )
        assertEquals(2, groups.size)
        val big = groups.first()
        assertEquals("photo.jpg", big.name)
        assertEquals(2_048L, big.sizeBytes)
        assertEquals(listOf(first.path, second.path), big.files.map { it.path })
        assertEquals(2_048L, big.wastedBytes)
        val small = groups.last()
        assertEquals("a.txt", small.name)
        assertEquals(512L, small.sizeBytes)
        assertEquals(512L, small.wastedBytes)
        assertEquals(4, DuplicateFinder.totalFiles(groups))
        assertEquals(2_560L, DuplicateFinder.wastedBytes(groups))
    }

    @Test
    fun groupsSortByWastedBytesThenSizeAndNameAndHandleDegenerateInputs() {
        val smallTriple = (1..3).map { file("/r/small/$it.bin", 100L) }
        val bigPair = listOf(file("/r/big/1.bin", 500L), file("/r/big/2.bin", 500L))
        val tieA = listOf(file("/r/tie/b.bin", 200L), file("/r/tie/c.bin", 200L))
        val tieB = listOf(file("/r/tie2/a.bin", 200L), file("/r/tie2/d.bin", 200L))
        val digests = smallTriple.associate { it.path to "small" } +
            bigPair.associate { it.path to "big" } +
            tieA.associate { it.path to "tie-a" } +
            tieB.associate { it.path to "tie-b" }
        val groups = DuplicateFinder.groups(smallTriple + bigPair + tieA + tieB, digests)
        // smallTriple 浪费 200（单份 100），bigPair 浪费 500；tieA / tieB 同样浪费 200 且单份 200，
        // 因此排在 smallTriple 前面，并按名称升序排列。
        assertEquals(
            listOf(500L, 200L, 200L, 200L),
            groups.map { it.wastedBytes },
        )
        assertEquals("a.bin", groups[1].name)
        assertEquals("b.bin", groups[2].name)
        assertEquals("1.bin", groups[3].name)
        assertTrue(DuplicateFinder.groups(emptyList(), emptyMap()).isEmpty())
        // 没有任何指纹时不会产生空分组。
        assertTrue(DuplicateFinder.groups(listOf(file("/r/a.bin"), file("/r/b.bin")), emptyMap()).isEmpty())
        assertTrue(DuplicateFinder.wastedBytes(emptyList()) == 0L)
        assertTrue(DuplicateFinder.totalFiles(emptyList()) == 0)
    }
}
