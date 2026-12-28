package com.zenkit.manager.data

import com.zenkit.manager.domain.model.ManagerSettings
import com.zenkit.manager.domain.model.ThemeMode
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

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
        assertEquals("v1;theme=DARK", backing.values[PreferencesManagerSettingsStore.KEY_SETTINGS])
        assertEquals(ManagerSettings(ThemeMode.DARK), store.load())

        store.save(ManagerSettings(ThemeMode.LIGHT))
        assertEquals(ManagerSettings(ThemeMode.LIGHT), store.load())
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
