package com.zenkit.manager.data

import com.zenkit.manager.domain.model.CacheSuggestion
import com.zenkit.manager.domain.model.CategorySummary
import com.zenkit.manager.domain.model.EmptyDirSuggestion
import com.zenkit.manager.domain.model.FileRecord
import com.zenkit.manager.domain.model.StorageCategory
import com.zenkit.manager.domain.model.StorageScanResult
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FileScanCacheStoreTest {

    private fun sampleResult(totalFiles: Int = 3) = StorageScanResult(
        rootPath = "/storage/emulated/0",
        totalBytes = 100L * 1024 * 1024,
        totalFiles = totalFiles,
        categories = listOf(CategorySummary(StorageCategory.PACKAGES, 60L * 1024 * 1024, 1)),
        largeFiles = listOf(
            FileRecord(
                path = "/storage/emulated/0/Download/big.zip",
                name = "big.zip",
                sizeBytes = 60L * 1024 * 1024,
                lastModified = 1_700_000_000_000L,
                category = StorageCategory.PACKAGES,
            ),
        ),
        emptyDirs = listOf(EmptyDirSuggestion("/storage/emulated/0/empty", "empty")),
        cacheDirs = listOf(CacheSuggestion("/storage/emulated/0/Download/cache", "cache", 4096L, 2)),
        truncated = false,
        scannedAtMillis = 1_700_000_000_000L,
        files = listOf(
            FileRecord(
                path = "/storage/emulated/0/Download/big.zip",
                name = "big.zip",
                sizeBytes = 60L * 1024 * 1024,
                lastModified = 1_700_000_000_000L,
                category = StorageCategory.PACKAGES,
            ),
        ),
    )

    private fun withTempDir(block: (File) -> Unit) {
        val dir = File(System.getProperty("java.io.tmpdir"), "scan-cache-test-${System.nanoTime()}")
        dir.mkdirs()
        try {
            block(dir)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun missingFileLoadsNull() = withTempDir { dir ->
        runBlocking {
            val store = FileScanCacheStore(File(dir, "missing.txt"))
            assertNull(store.load())
        }
    }

    @Test
    fun saveCreatesParentDirsAndLoadsRoundTrip() = withTempDir { dir ->
        runBlocking {
            val file = File(File(dir, "nested/cache"), "scan.txt")
            val store = FileScanCacheStore(file)
            val result = sampleResult()
            store.save(result)
            assertTrue(file.isFile)
            assertFalse(File(file.parentFile, "scan.txt.tmp").exists())
            assertEquals(result, store.load())
        }
    }

    @Test
    fun saveOverwritesPreviousCache() = withTempDir { dir ->
        runBlocking {
            val file = File(dir, "scan.txt")
            val store = FileScanCacheStore(file)
            store.save(sampleResult(totalFiles = 3))
            store.save(sampleResult(totalFiles = 7))
            assertEquals(7, store.load()?.totalFiles)
        }
    }

    @Test
    fun corruptedFileLoadsNull() = withTempDir { dir ->
        runBlocking {
            val file = File(dir, "scan.txt")
            file.writeText("v1\nbroken-without-meta")
            val store = FileScanCacheStore(file)
            assertNull(store.load())
        }
    }

    @Test
    fun fileLargerThanLimitLoadsNull() = withTempDir { dir ->
        runBlocking {
            val file = File(dir, "scan.txt")
            file.writeText("v1\n" + "x".repeat(512))
            val store = FileScanCacheStore(file, maxBytes = 128L)
            assertNull(store.load())
        }
    }

    @Test
    fun saveSkipsWhenEncodedContentExceedsLimit() = withTempDir { dir ->
        runBlocking {
            val file = File(dir, "scan.txt")
            val store = FileScanCacheStore(file, maxBytes = 16L)
            store.save(sampleResult())
            assertFalse(file.exists())
            assertNull(store.load())
        }
    }

    @Test
    fun defaultCacheBudgetCoversRaisedKeptFiles() {
        assertEquals(16L * 1024 * 1024, FileScanCacheStore.MAX_CACHE_BYTES)
        assertTrue(FileScanCacheStore.MAX_CACHE_BYTES >= 16L * 1024 * 1024)
    }

    @Test
    fun saveLimitCountsUtf8BytesNotCharacters() = withTempDir { dir ->
        runBlocking {
            val result = sampleResult().copy(
                largeFiles = listOf(
                    FileRecord(
                        path = "/storage/emulated/0/下载/大型文件.zip",
                        name = "大型文件.zip",
                        sizeBytes = 1024L,
                        lastModified = 1L,
                        category = StorageCategory.PACKAGES,
                    ),
                ),
                files = emptyList(),
                cacheDirs = emptyList(),
                emptyDirs = emptyList(),
            )
            val encoded = com.zenkit.manager.domain.model.ScanCacheCodec.encode(result)
            val utf8Bytes = encoded.toByteArray(Charsets.UTF_8).size
            assertTrue(utf8Bytes > encoded.length, "中文内容 UTF-8 字节数应大于字符数")

            val tooSmall = File(dir, "too-small.txt")
            // 上限介于字符数与 UTF-8 字节数之间：按字符数判断会误保存，按字节数判断应跳过。
            FileScanCacheStore(tooSmall, maxBytes = encoded.length.toLong()).save(result)
            assertFalse(tooSmall.exists())
            assertNull(FileScanCacheStore(tooSmall, maxBytes = encoded.length.toLong()).load())

            val exact = File(dir, "exact.txt")
            val exactStore = FileScanCacheStore(exact, maxBytes = utf8Bytes.toLong())
            exactStore.save(result)
            assertTrue(exact.isFile)
            assertEquals(result, exactStore.load())
        }
    }
}
