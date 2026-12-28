package com.zenkit.manager.domain.model

enum class ThemeMode(val label: String) {
    SYSTEM("跟随系统"),
    LIGHT("浅色"),
    DARK("深色"),
}

data class ManagerSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
)

interface ManagerSettingsStore {
    suspend fun load(): ManagerSettings
    suspend fun save(settings: ManagerSettings)
}

/**
 * 版本化、容错的本地设置编码。格式：`v1;theme=SYSTEM`。
 * 任何无法解析的字段都回退为默认值，避免坏数据阻塞启动。
 */
object SettingsCodec {
    private const val VERSION = "v1"

    fun encode(settings: ManagerSettings): String =
        "$VERSION;theme=${settings.themeMode.name}"

    fun decode(raw: String?): ManagerSettings {
        if (raw.isNullOrBlank()) return ManagerSettings()
        var theme = ThemeMode.SYSTEM
        raw.split(';').map { it.trim() }.filter { it.isNotEmpty() }.forEach { part ->
            val index = part.indexOf('=')
            if (index <= 0) return@forEach
            val key = part.substring(0, index).trim()
            val value = part.substring(index + 1).trim()
            if (key == "theme") {
                theme = ThemeMode.entries.firstOrNull { it.name.equals(value, ignoreCase = true) }
                    ?: ThemeMode.SYSTEM
            }
        }
        return ManagerSettings(themeMode = theme)
    }
}
