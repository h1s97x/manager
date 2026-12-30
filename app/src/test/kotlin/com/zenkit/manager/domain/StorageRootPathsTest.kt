package com.zenkit.manager.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class StorageRootPathsTest {
    @Test
    fun derivesVolumeRootFromAppSpecificDirectory() {
        assertEquals(
            "/storage/9C33-6BBD",
            StorageRootPaths.rootFromAppDir("/storage/9C33-6BBD/Android/data/com.zenkit.manager/files"),
        )
        assertEquals(
            "/storage/emulated/0",
            StorageRootPaths.rootFromAppDir("/storage/emulated/0/Android/data/com.zenkit.manager/cache"),
        )
        assertEquals(
            "/storage/9C33-6BBD",
            StorageRootPaths.rootFromAppDir("/storage/9C33-6BBD/android/data/com.example/files/"),
        )
        assertEquals(
            "/storage/9C33-6BBD",
            StorageRootPaths.rootFromAppDir("\\storage\\9C33-6BBD\\Android\\data\\com.example\\files"),
        )
    }

    @Test
    fun rejectsPathsWithoutAndroidDataStructure() {
        assertNull(StorageRootPaths.rootFromAppDir(null))
        assertNull(StorageRootPaths.rootFromAppDir(""))
        assertNull(StorageRootPaths.rootFromAppDir("   "))
        assertNull(StorageRootPaths.rootFromAppDir("/storage/9C33-6BBD"))
        assertNull(StorageRootPaths.rootFromAppDir("/storage/9C33-6BBD/files"))
        assertNull(StorageRootPaths.rootFromAppDir("/data/user/0/com.example/files"))
        assertNull(StorageRootPaths.rootFromAppDir("/Android/data/com.example/files"))
    }

    @Test
    fun mergesPrimaryFirstAndDropsInvalidDuplicatesAndNestedRoots() {
        assertEquals(
            listOf("/storage/emulated/0", "/storage/9C33-6BBD"),
            StorageRootPaths.merge(
                "/storage/emulated/0/",
                listOf("/storage/9C33-6BBD", "/storage/emulated/0", "/storage/9C33-6BBD/"),
            ),
        )
        // 规范化后去重：重复候选只保留第一个。
        assertEquals(
            listOf("/storage/emulated/0", "/storage/9C33-6BBD", "/mnt/ext"),
            StorageRootPaths.merge(
                "/storage/emulated/0",
                listOf("/storage/9C33-6BBD", "/storage/9C33-6BBD/", "", " ", "relative/path", "/a/../b", "/mnt/ext"),
            ),
        )
        // 与主卷互为父子目录的候选被丢弃，避免重复扫描或越界。
        assertEquals(
            listOf("/storage/emulated/0"),
            StorageRootPaths.merge(
                "/storage/emulated/0",
                listOf("/storage", "/storage/emulated/0/DCIM", "/storage/emulated/0/Android/data/x/files"),
            ),
        )
        // 候选自身嵌套时只保留先出现的。
        assertEquals(
            listOf("/storage/emulated/0", "/storage/A"),
            StorageRootPaths.merge("/storage/emulated/0", listOf("/storage/A", "/storage/A/DCIM")),
        )
    }

    @Test
    fun mergeWithoutPrimaryKeepsFirstValidCandidate() {
        assertEquals(emptyList(), StorageRootPaths.merge(null, listOf("", "/a/../b")))
        assertEquals(
            listOf("/storage/9C33-6BBD"),
            StorageRootPaths.merge(null, listOf("/storage/9C33-6BBD", "/storage/9C33-6BBD/")),
        )
        assertTrue(StorageRootPaths.merge("  ", emptyList()).isEmpty())
    }

    @Test
    fun mergeAcceptsDriveLetterAbsolutePathsButNotRelativeOnes() {
        assertEquals(
            listOf("E:/tmp/primary", "E:/tmp/card"),
            StorageRootPaths.merge("E:/tmp/primary/", listOf("E:\\tmp\\card", "E:relative", "tmp/other")),
        )
    }
}
