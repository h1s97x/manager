package com.zenkit.manager.domain

import com.zenkit.manager.domain.model.AppFilter
import com.zenkit.manager.domain.model.AppSize
import com.zenkit.manager.domain.model.AppSort
import com.zenkit.manager.domain.model.AppSorter
import com.zenkit.manager.domain.model.InstalledAppInfo
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class AppSorterTest {
    private fun app(
        pkg: String,
        label: String,
        size: Long,
        installTime: Long,
        system: Boolean = false,
    ) = InstalledAppInfo(
        packageName = pkg,
        label = label,
        versionName = "1.0",
        targetSdk = 36,
        minSdk = 26,
        firstInstallTime = installTime,
        lastUpdateTime = installTime,
        isSystem = system,
        size = AppSize.apkOnly(size),
    )

    private val sample = listOf(
        app("com.b", "Beta", 300, 100, system = true),
        app("com.a", "Alpha", 500, 300),
        app("com.c", "gamma", 100, 200),
        app("com.d", "Delta", 500, 50),
    )

    @Test
    fun sortsBySizeDescendingThenNameThenPackage() {
        val sorted = AppSorter.apply(sample, AppSort.SIZE_DESC, AppFilter.ALL)
        assertEquals(listOf("Alpha", "Delta", "Beta", "gamma"), sorted.map { it.label })
    }

    @Test
    fun sortsByNameIgnoringCase() {
        val sorted = AppSorter.apply(sample, AppSort.NAME, AppFilter.ALL)
        assertEquals(listOf("Alpha", "Beta", "Delta", "gamma"), sorted.map { it.label })
    }

    @Test
    fun sortsByInstallTimeDescending() {
        val sorted = AppSorter.apply(sample, AppSort.INSTALL_TIME_DESC, AppFilter.ALL)
        assertEquals(listOf("Alpha", "gamma", "Beta", "Delta"), sorted.map { it.label })
    }

    @Test
    fun filtersUserAndSystemApps() {
        assertEquals(listOf("com.a", "com.d", "com.c"), AppSorter.apply(sample, filter = AppFilter.USER).map { it.packageName })
        assertEquals(listOf("com.b"), AppSorter.apply(sample, filter = AppFilter.SYSTEM).map { it.packageName })
        assertEquals(4, AppSorter.apply(sample, filter = AppFilter.ALL).size)
    }

    @Test
    fun apkOnlySizeIsMarkedNonExactAndClampsNegative() {
        val size = AppSize.apkOnly(-10)
        assertEquals(0, size.totalBytes)
        assertTrue(!size.exact)
        assertEquals(size, AppSize.apkOnly(0))
    }

    @Test
    fun appSizeRejectsNegativeFields() {
        assertFailsWith<IllegalArgumentException> {
            AppSize(totalBytes = -1, apkBytes = 0, dataBytes = 0, cacheBytes = 0, exact = true)
        }
        assertFailsWith<IllegalArgumentException> {
            AppSize(totalBytes = 0, apkBytes = -1, dataBytes = 0, cacheBytes = 0, exact = true)
        }
        assertFailsWith<IllegalArgumentException> {
            AppSize(totalBytes = 0, apkBytes = 0, dataBytes = -1, cacheBytes = 0, exact = true)
        }
        assertFailsWith<IllegalArgumentException> {
            AppSize(totalBytes = 0, apkBytes = 0, dataBytes = 0, cacheBytes = -1, exact = true)
        }
    }

    @Test
    fun apkOnlyPopulatesFieldsAndMarksNotExact() {
        val size = AppSize.apkOnly(2048)
        assertEquals(2048, size.totalBytes)
        assertEquals(2048, size.apkBytes)
        assertEquals(0, size.dataBytes)
        assertEquals(0, size.cacheBytes)
        assertTrue(!size.exact)
    }

    @Test
    fun emptyInputReturnsEmptyForAllSortsAndFilters() {
        AppSort.entries.forEach { sort ->
            AppFilter.entries.forEach { filter ->
                assertTrue(AppSorter.apply(emptyList(), sort, filter).isEmpty())
            }
        }
    }

    @Test
    fun tieBreaksByPackageNameWhenLabelsAndSizesMatch() {
        val apps = listOf(
            app("com.z", "Same", 100, 10),
            app("com.a", "Same", 100, 10),
            app("com.m", "same", 100, 10),
        )
        assertEquals(
            listOf("com.a", "com.m", "com.z"),
            AppSorter.apply(apps, AppSort.SIZE_DESC, AppFilter.ALL).map { it.packageName },
        )
        assertEquals(
            listOf("com.a", "com.m", "com.z"),
            AppSorter.apply(apps, AppSort.NAME, AppFilter.ALL).map { it.packageName },
        )
        assertEquals(
            listOf("com.a", "com.m", "com.z"),
            AppSorter.apply(apps, AppSort.INSTALL_TIME_DESC, AppFilter.ALL).map { it.packageName },
        )
    }

    @Test
    fun filtersCombineWithEverySort() {
        AppSort.entries.forEach { sort ->
            val user = AppSorter.apply(sample, sort, AppFilter.USER)
            assertEquals(3, user.size)
            assertTrue(user.none { it.isSystem })
            val system = AppSorter.apply(sample, sort, AppFilter.SYSTEM)
            assertEquals(listOf("com.b"), system.map { it.packageName })
        }
    }

    @Test
    fun searchMatchesLabelOrPackageIgnoringCaseAndTrimsSpaces() {
        assertEquals(
            listOf("com.c"),
            AppSorter.apply(sample, filter = AppFilter.ALL, query = "  GAM ").map { it.packageName },
        )
        assertEquals(
            listOf("com.a", "com.d", "com.b", "com.c"),
            AppSorter.apply(sample, query = "com.").map { it.packageName },
        )
        assertEquals(
            listOf("com.b"),
            AppSorter.apply(sample, filter = AppFilter.SYSTEM, query = "beta").map { it.packageName },
        )
        assertEquals(
            listOf("com.b", "com.d"),
            AppSorter.apply(sample, sort = AppSort.NAME, query = "T").map { it.packageName },
        )
    }

    @Test
    fun blankOrUnmatchedSearchBehavesAsExpected() {
        assertEquals(4, AppSorter.apply(sample, query = "").size)
        assertEquals(4, AppSorter.apply(sample, query = "   ").size)
        assertTrue(AppSorter.apply(sample, query = "no-such-app").isEmpty())
        assertTrue(AppSorter.apply(sample, filter = AppFilter.USER, query = "Beta").isEmpty())
    }

    private fun exactApp(
        pkg: String,
        label: String,
        apk: Long,
        data: Long,
        cache: Long,
        installTime: Long = 0L,
    ) = InstalledAppInfo(
        packageName = pkg,
        label = label,
        versionName = "1.0",
        targetSdk = 36,
        minSdk = 26,
        firstInstallTime = installTime,
        lastUpdateTime = installTime,
        isSystem = false,
        size = AppSize(
            totalBytes = apk + data + cache,
            apkBytes = apk,
            dataBytes = data,
            cacheBytes = cache,
            exact = true,
        ),
    )

    private val exactSample = listOf(
        exactApp("com.a", "Alpha", apk = 100, data = 300, cache = 50),
        exactApp("com.b", "Beta", apk = 400, data = 100, cache = 500),
        exactApp("com.c", "Gamma", apk = 200, data = 200, cache = 200),
    )

    @Test
    fun sortsByCacheDescending() {
        val sorted = AppSorter.apply(exactSample, AppSort.CACHE_DESC, AppFilter.ALL)
        assertEquals(listOf("Beta", "Gamma", "Alpha"), sorted.map { it.label })
    }

    @Test
    fun sortsByDataDescending() {
        val sorted = AppSorter.apply(exactSample, AppSort.DATA_DESC, AppFilter.ALL)
        assertEquals(listOf("Alpha", "Gamma", "Beta"), sorted.map { it.label })
    }

    @Test
    fun cacheAndDataSortsFallBackToTotalThenLabelThenPackage() {
        val apps = listOf(
            exactApp("com.z", "Same", apk = 10, data = 0, cache = 0),
            exactApp("com.a", "Same", apk = 20, data = 0, cache = 0),
            exactApp("com.m", "same", apk = 20, data = 0, cache = 0),
        )
        assertEquals(
            listOf("com.a", "com.m", "com.z"),
            AppSorter.apply(apps, AppSort.CACHE_DESC, AppFilter.ALL).map { it.packageName },
        )
        assertEquals(
            listOf("com.a", "com.m", "com.z"),
            AppSorter.apply(apps, AppSort.DATA_DESC, AppFilter.ALL).map { it.packageName },
        )
    }
}
