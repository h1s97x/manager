package com.zenkit.manager.data

import android.content.Context
import android.content.SharedPreferences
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
