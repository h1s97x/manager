package com.zenkit.manager.data

import com.zenkit.manager.domain.model.CleanupItem
import com.zenkit.manager.domain.model.CleanupItemKind
import com.zenkit.manager.domain.model.CleanupPlanner
import com.zenkit.manager.domain.model.CleanupReason
import com.zenkit.manager.domain.model.StorageRules
import com.zenkit.manager.domain.model.TrashEntryKind
import com.zenkit.manager.domain.model.TrashFailureReason
import kotlinx.coroutines.runBlocking
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FileRecycleBinTest {

    private class Fixture(
        val base: File,
        val root: File,
        val trashDir: File,
        val manifest: File,
        val bin: FileRecycleBin,
    )

    private fun withFixture(block: (Fixture) -> Unit) {
        val base = File(System.getProperty("java.io.tmpdir"), "zenkit-trash-${System.nanoTime()}")
        val root = File(base, "shared")
        root.mkdirs()
        val trashDir = File(root, StorageRules.TRASH_DIR_NAME)
        val manifest = File(base, "private/trash_manifest_v1.txt")
        var counter = 0
        val bin = FileRecycleBin(
            trashDir = trashDir,
            manifestFile = manifest,
            clock = { 1_700_000_000_000L },
            idFactory = { "id${++counter}" },
        )
        try {
            block(Fixture(base, root, trashDir, manifest, bin))
        } finally {
            base.deleteRecursively()
        }
    }

    private fun fileItem(path: String) = CleanupItem(
        id = CleanupPlanner.itemId(CleanupItemKind.FILE, path),
        kind = CleanupItemKind.FILE,
        path = path,
        name = File(path).name,
        sizeBytes = 0L,
        fileCount = 1,
        reason = CleanupReason.USER_SELECTED,
        reversible = true,
    )

    private fun dirItem(path: String) = CleanupItem(
        id = CleanupPlanner.itemId(CleanupItemKind.EMPTY_DIR, path),
        kind = CleanupItemKind.EMPTY_DIR,
        path = path,
        name = File(path).name,
        sizeBytes = 0L,
        fileCount = 0,
        reason = CleanupReason.EMPTY_DIRECTORY,
        reversible = true,
    )

    private fun cacheItem(path: String) = CleanupItem(
        id = CleanupPlanner.itemId(CleanupItemKind.CACHE_DIR, path),
        kind = CleanupItemKind.CACHE_DIR,
        path = path,
        name = File(path).name,
        sizeBytes = 0L,
        fileCount = 0,
        reason = CleanupReason.CACHE_DIR_NAME,
        reversible = false,
    )

    private fun file(root: File, relative: String, content: String): File {
        val target = File(root, relative)
        target.parentFile?.mkdirs()
        target.writeText(content)
        return target
    }

    @Test
    fun movesFileIntoTrashAndListsIt() = withFixture { f ->
        val source = file(f.root, "Download/a.bin", "hello")
        val result = runBlocking { f.bin.moveToTrash(f.root.path, fileItem(source.path)) }
        assertTrue(result.isSuccess)
        val entry = assertNotNull(result.entry)
        assertEquals(TrashEntryKind.FILE, entry.kind)
        assertEquals(source.canonicalPath, entry.originalPath)
        assertEquals(f.root.canonicalPath, entry.rootPath)
        assertEquals("a.bin", entry.name)
        assertEquals(5L, entry.sizeBytes)
        assertEquals(1, entry.fileCount)
        assertEquals(1_700_000_000_000L, entry.deletedAtMillis)
        assertFalse(source.exists())
        assertTrue(File(f.trashDir, "${entry.id}-a.bin").isFile)
        assertTrue(f.manifest.isFile)
        assertEquals(listOf(entry), runBlocking { f.bin.entries() })
    }

    @Test
    fun movesEmptyDirectoryAndRestoresIt() = withFixture { f ->
        val dir = File(f.root, "Download/empty")
        dir.mkdirs()
        val moved = runBlocking { f.bin.moveToTrash(f.root.path, dirItem(dir.path)) }
        val entry = assertNotNull(moved.entry)
        assertEquals(TrashEntryKind.DIRECTORY, entry.kind)
        assertEquals(0L, entry.sizeBytes)
        assertEquals(0, entry.fileCount)
        assertFalse(dir.exists())

        val restored = runBlocking { f.bin.restore(entry) }
        assertEquals(1, restored.succeeded)
        assertTrue(restored.failures.isEmpty())
        assertTrue(dir.isDirectory)
        assertTrue(runBlocking { f.bin.entries() }.isEmpty())
    }

    @Test
    fun rejectsUnsafeMovesAndKeepsEverythingInPlace() = withFixture { f ->
        val protected = file(f.root, "Android/data/a.bin", "x")
        val outside = file(f.base, "outside.bin", "x")
        val dirAsFile = File(f.root, "Download/dir").apply { mkdirs() }
        val nonEmpty = File(f.root, "Download/full").apply { mkdirs() }
        file(nonEmpty, "child.bin", "x")
        val cache = File(f.root, "Download/cache").apply { mkdirs() }
        file(cache, "c.bin", "x")
        val missing = File(f.root, "Download/missing.bin")

        fun move(item: CleanupItem) = runBlocking { f.bin.moveToTrash(f.root.path, item) }

        assertEquals(TrashFailureReason.PROTECTED_PATH, move(fileItem(protected.path)).failureReason)
        assertEquals(TrashFailureReason.INVALID_PATH, move(fileItem(outside.path)).failureReason)
        assertEquals(TrashFailureReason.INVALID_PATH, move(dirItem(f.root.path)).failureReason)
        assertEquals(TrashFailureReason.MISSING, move(fileItem(missing.path)).failureReason)
        assertEquals(TrashFailureReason.WRONG_TYPE, move(fileItem(dirAsFile.path)).failureReason)
        assertEquals(TrashFailureReason.NOT_EMPTY, move(dirItem(nonEmpty.path)).failureReason)
        assertEquals(TrashFailureReason.UNSUPPORTED_KIND, move(cacheItem(cache.path)).failureReason)
        assertEquals(TrashFailureReason.UNSUPPORTED_KIND, move(dirItem(cache.path).copy(reversible = false)).failureReason)

        assertTrue(protected.isFile)
        assertTrue(outside.isFile)
        assertTrue(dirAsFile.isDirectory)
        assertTrue(nonEmpty.isDirectory)
        assertTrue(cache.isDirectory)
        assertFalse(f.trashDir.exists())
        assertTrue(runBlocking { f.bin.entries() }.isEmpty())

        val source = file(f.root, "Download/link-target.bin", "hello")
        val link = File(f.root, "Download/link.bin")
        val linked = runCatching { Files.createSymbolicLink(link.toPath(), source.toPath()) }.isSuccess
        if (linked) {
            assertEquals(TrashFailureReason.SYMLINK, move(fileItem(link.path)).failureReason)
            assertTrue(source.isFile)
        }
    }

    @Test
    fun refusesToMoveContentAlreadyInsideTrash() = withFixture { f ->
        val source = file(f.root, "Download/a.bin", "hello")
        val entry = assertNotNull(runBlocking { f.bin.moveToTrash(f.root.path, fileItem(source.path)) }.entry)
        val stored = File(f.trashDir, "${entry.id}-a.bin")

        val again = runBlocking { f.bin.moveToTrash(f.root.path, fileItem(stored.path)) }
        assertEquals(TrashFailureReason.INSIDE_TRASH, again.failureReason)
        assertTrue(stored.isFile)
        assertEquals(listOf(entry), runBlocking { f.bin.entries() })
    }

    @Test
    fun restoreKeepsExistingFileAndReportsReason() = withFixture { f ->
        val source = file(f.root, "Download/a.bin", "hello")
        val entry = assertNotNull(runBlocking { f.bin.moveToTrash(f.root.path, fileItem(source.path)) }.entry)
        source.writeText("新的内容")

        val restored = runBlocking { f.bin.restore(entry) }
        assertEquals(0, restored.succeeded)
        assertEquals(TrashFailureReason.ORIGINAL_EXISTS, restored.failures.single().reason)
        assertEquals("新的内容", source.readText())
        assertTrue(File(f.trashDir, "${entry.id}-a.bin").isFile)
        assertEquals(listOf(entry), runBlocking { f.bin.entries() })
    }

    @Test
    fun purgeDeletesStoredContentAndReportsFreedBytes() = withFixture { f ->
        val first = file(f.root, "Download/a.bin", "12345")
        val second = file(f.root, "Download/b.bin", "1234567")
        runBlocking {
            f.bin.moveToTrash(f.root.path, fileItem(first.path))
            f.bin.moveToTrash(f.root.path, fileItem(second.path))
        }
        assertEquals(2, runBlocking { f.bin.entries() }.size)

        val purged = runBlocking { f.bin.purge(runBlocking { f.bin.entries() }) }
        assertEquals(2, purged.succeeded)
        assertEquals(12L, purged.freedBytes)
        assertTrue(purged.failures.isEmpty())
        assertTrue(runBlocking { f.bin.entries() }.isEmpty())
        assertEquals(0, f.trashDir.listFiles()?.size ?: 0)
    }

    @Test
    fun purgeReportsMissingContentAndDropsRecord() = withFixture { f ->
        val source = file(f.root, "Download/a.bin", "hello")
        val entry = assertNotNull(runBlocking { f.bin.moveToTrash(f.root.path, fileItem(source.path)) }.entry)
        File(f.trashDir, "${entry.id}-a.bin").delete()

        val purged = runBlocking { f.bin.purge(listOf(entry)) }
        assertEquals(0, purged.succeeded)
        assertEquals(0L, purged.freedBytes)
        assertEquals(TrashFailureReason.MISSING, purged.failures.single().reason)
        assertEquals(entry.id, purged.failures.single().entryId)
    }

    @Test
    fun entriesDropRecordsWhoseContentDisappeared() = withFixture { f ->
        val source = file(f.root, "Download/a.bin", "hello")
        val entry = assertNotNull(runBlocking { f.bin.moveToTrash(f.root.path, fileItem(source.path)) }.entry)
        File(f.trashDir, "${entry.id}-a.bin").delete()

        assertTrue(runBlocking { f.bin.entries() }.isEmpty())
        // 失效记录已从清单里清掉，重新打开不会复活。
        val reopened = FileRecycleBin(f.trashDir, f.manifest, clock = { 1L }, idFactory = { "other" })
        assertTrue(runBlocking { reopened.entries() }.isEmpty())
    }

    @Test
    fun manifestSurvivesNewInstanceAndRestoresOriginalPath() = withFixture { f ->
        val source = file(f.root, "Download/a.bin", "hello")
        val entry = assertNotNull(runBlocking { f.bin.moveToTrash(f.root.path, fileItem(source.path)) }.entry)

        val reopened = FileRecycleBin(f.trashDir, f.manifest, clock = { 1L }, idFactory = { "other" })
        assertEquals(listOf(entry), runBlocking { reopened.entries() })
        val restored = runBlocking { reopened.restore(entry) }
        assertEquals(1, restored.succeeded)
        assertTrue(source.isFile)
        assertEquals("hello", source.readText())
    }

    @Test
    fun rollsBackWhenManifestCannotBeSaved() = withFixture { f ->
        val blocker = file(f.base, "blocker", "x")
        val broken = FileRecycleBin(
            trashDir = f.trashDir,
            manifestFile = File(blocker, "trash_manifest_v1.txt"),
            clock = { 1_700_000_000_000L },
            idFactory = { "id1" },
        )
        val source = file(f.root, "Download/a.bin", "hello")

        val result = runBlocking { broken.moveToTrash(f.root.path, fileItem(source.path)) }
        assertEquals(TrashFailureReason.MANIFEST_FAILED, result.failureReason)
        assertNull(result.entry)
        assertTrue(source.isFile)
        assertEquals("hello", source.readText())
        assertEquals(0, f.trashDir.listFiles()?.size ?: 0)
    }

    @Test
    fun storedNameKeepsOriginalNameAndDropsUnsafeCharacters() = withFixture { f ->
        val source = file(f.root, "Download/奇 怪+名字#1.bin", "hello")
        val entry = assertNotNull(runBlocking { f.bin.moveToTrash(f.root.path, fileItem(source.path)) }.entry)

        val stored = f.trashDir.listFiles()?.single()
        assertNotNull(stored)
        assertEquals("${entry.id}-奇_怪_名字_1.bin", stored.name)
        assertTrue(stored.canonicalPath.startsWith(f.trashDir.canonicalPath + File.separator))
        assertEquals("奇 怪+名字#1.bin", entry.name)
    }
}
