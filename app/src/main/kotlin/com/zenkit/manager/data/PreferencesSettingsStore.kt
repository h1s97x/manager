package com.zenkit.manager.data

import android.content.Context
import android.content.SharedPreferences
import com.zenkit.manager.domain.model.CleanupHistoryCodec
import com.zenkit.manager.domain.model.CleanupHistoryStore
import com.zenkit.manager.domain.model.CleanupRecord
import com.zenkit.manager.domain.model.IgnoreListCodec
import com.zenkit.manager.domain.model.IgnoreListStore
import com.zenkit.manager.domain.model.ManagerSettings
import com.zenkit.manager.domain.model.ManagerSettingsStore
import com.zenkit.manager.domain.model.SettingsCodec

interface KeyValueStore {
    fun getString(key: String): String?
    fun putString(key: String, value: String)
}

class SharedPreferencesStore(
    private val preferences: SharedPreferences,
) : KeyValueStore {
    override fun getString(key: String): String? = preferences.getString(key, null)

    override fun putString(key: String, value: String) {
        preferences.edit().putString(key, value).apply()
    }

    companion object {
        fun create(context: Context): SharedPreferencesStore {
            val prefs = context.applicationContext.getSharedPreferences("manager_settings", Context.MODE_PRIVATE)
            return SharedPreferencesStore(prefs)
        }
    }
}

class PreferencesManagerSettingsStore(
    private val store: KeyValueStore,
) : ManagerSettingsStore {
    override suspend fun load(): ManagerSettings = SettingsCodec.decode(store.getString(KEY_SETTINGS))

    override suspend fun save(settings: ManagerSettings) {
        store.putString(KEY_SETTINGS, SettingsCodec.encode(settings))
    }

    companion object {
        const val KEY_SETTINGS = "settings_v1"
    }
}

class PreferencesCleanupHistoryStore(
    private val store: KeyValueStore,
) : CleanupHistoryStore {
    override suspend fun load(): List<CleanupRecord> =
        CleanupHistoryCodec.decode(store.getString(KEY_CLEANUP_HISTORY))

    override suspend fun save(records: List<CleanupRecord>) {
        store.putString(KEY_CLEANUP_HISTORY, CleanupHistoryCodec.encode(records))
    }

    companion object {
        const val KEY_CLEANUP_HISTORY = "cleanup_history_v1"
    }
}

class PreferencesIgnoreListStore(
    private val store: KeyValueStore,
) : IgnoreListStore {
    override suspend fun load(): List<String> =
        IgnoreListCodec.decode(store.getString(KEY_IGNORE_PATHS))

    override suspend fun save(paths: List<String>) {
        store.putString(KEY_IGNORE_PATHS, IgnoreListCodec.encode(paths))
    }

    companion object {
        const val KEY_IGNORE_PATHS = "ignore_paths_v1"
    }
}
