package com.zenkit.manager.data

import com.zenkit.manager.domain.model.CleanupKind
import com.zenkit.manager.domain.model.CleanupRecord
import com.zenkit.manager.domain.model.IgnoreListCodec
import com.zenkit.manager.domain.model.ManagerSettings
import com.zenkit.manager.domain.model.ScanMode
import com.zenkit.manager.domain.model.ThemeMode
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

private class InMemoryKeyValueStore : KeyValueStore {
    val values = HashMap<String, String>()
    override fun getString(key: String): String? = values[key]
    override fun putString(key: String, value: String) {
        values[key] = value
    }
}

class PreferencesManagerSettingsStoreTest {
    @Test
    fun loadsDefaultsWhenNothingStored() = runBlocking {
        val store = PreferencesManagerSettingsStore(InMemoryKeyValueStore())
        assertEquals(ManagerSettings(ThemeMode.SYSTEM), store.load())
    }

    @Test
    fun persistsAndReloadsThemeMode() = runBlocking {
        val backing = InMemoryKeyValueStore()
        val store = PreferencesManagerSettingsStore(backing)
        store.save(ManagerSettings(ThemeMode.DARK))
        assertEquals("v1;theme=DARK;scan=ENHANCED", backing.values[PreferencesManagerSettingsStore.KEY_SETTINGS])
        assertEquals(ManagerSettings(ThemeMode.DARK), store.load())

        store.save(ManagerSettings(ThemeMode.LIGHT, ScanMode.STANDARD))
        assertEquals(ManagerSettings(ThemeMode.LIGHT, ScanMode.STANDARD), store.load())
    }

    @Test
    fun ignoresCorruptedStoredValue() = runBlocking {
        val backing = InMemoryKeyValueStore()
        backing.values[PreferencesManagerSettingsStore.KEY_SETTINGS] = "not-a-valid-settings"
        val store = PreferencesManagerSettingsStore(backing)
        assertEquals(ManagerSettings(), store.load())
        assertNull(backing.values["missing"])
    }
}

class PreferencesCleanupHistoryStoreTest {
    @Test
    fun loadsEmptyWhenNothingStored() = runBlocking {
        val store = PreferencesCleanupHistoryStore(InMemoryKeyValueStore())
        assertTrue(store.load().isEmpty())
    }

    @Test
    fun persistsAndReloadsRecords() = runBlocking {
        val backing = InMemoryKeyValueStore()
        val store = PreferencesCleanupHistoryStore(backing)
        val records = listOf(
            CleanupRecord(CleanupKind.CACHE, 2_000L, 3, 4096L),
            CleanupRecord(CleanupKind.FILE_DELETE, 1_000L, 1, 1024L),
        )
        store.save(records)
        assertTrue(backing.values.containsKey(PreferencesCleanupHistoryStore.KEY_CLEANUP_HISTORY))
        assertEquals(records, store.load())
    }

    @Test
    fun ignoresCorruptedStoredValue() = runBlocking {
        val backing = InMemoryKeyValueStore()
        backing.values[PreferencesCleanupHistoryStore.KEY_CLEANUP_HISTORY] = "broken"
        val store = PreferencesCleanupHistoryStore(backing)
        assertTrue(store.load().isEmpty())
    }
}

class PreferencesIgnoreListStoreTest {
    @Test
    fun loadsEmptyWhenNothingStored() = runBlocking {
        val store = PreferencesIgnoreListStore(InMemoryKeyValueStore())
        assertTrue(store.load().isEmpty())
    }

    @Test
    fun persistsAndReloadsPaths() = runBlocking {
        val backing = InMemoryKeyValueStore()
        val store = PreferencesIgnoreListStore(backing)
        val paths = listOf("/storage/emulated/0/Download/cache", "/storage/emulated/0/DCIM")
        store.save(paths)
        assertEquals(IgnoreListCodec.encode(paths), backing.values[PreferencesIgnoreListStore.KEY_IGNORE_PATHS])
        assertEquals(paths, store.load())

        store.save(emptyList())
        assertTrue(store.load().isEmpty())
    }

    @Test
    fun ignoresCorruptedStoredValue() = runBlocking {
        val backing = InMemoryKeyValueStore()
        backing.values[PreferencesIgnoreListStore.KEY_IGNORE_PATHS] = "broken"
        val store = PreferencesIgnoreListStore(backing)
        assertTrue(store.load().isEmpty())
    }
}
