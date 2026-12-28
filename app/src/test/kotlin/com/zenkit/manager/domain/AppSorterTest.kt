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
    }
}
