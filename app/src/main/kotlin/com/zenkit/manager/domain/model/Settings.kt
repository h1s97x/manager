package com.zenkit.manager.domain.model

enum class ThemeMode(val label: String) {
    SYSTEM("跟随系统"),
    LIGHT("浅色"),
    DARK("深色"),
}

/** 扫描上限档位：标准沿用旧上限，增强使用更高的遍历与保留上限。 */
enum class ScanMode(val label: String) {
    STANDARD("标准"),
    ENHANCED("增强"),
    ;

    val limits: ScanLimits
        get() = when (this) {
            STANDARD -> ScanLimits.STANDARD
            ENHANCED -> ScanLimits.ENHANCED
        }
}

data class ManagerSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val scanMode: ScanMode = ScanMode.ENHANCED,
)

interface ManagerSettingsStore {
    suspend fun load(): ManagerSettings
    suspend fun save(settings: ManagerSettings)
}

/**
 * 版本化、容错的本地设置编码。格式：`v1;theme=SYSTEM;scan=ENHANCED`。
 * 任何无法解析的字段都回退为默认值，旧版本缺少 scan 字段时按默认增强档处理。
 */
object SettingsCodec {
    private const val VERSION = "v1"

    fun encode(settings: ManagerSettings): String =
        "$VERSION;theme=${settings.themeMode.name};scan=${settings.scanMode.name}"

    fun decode(raw: String?): ManagerSettings {
        if (raw.isNullOrBlank()) return ManagerSettings()
        var theme = ThemeMode.SYSTEM
        var scan = ScanMode.ENHANCED
        raw.split(';').map { it.trim() }.filter { it.isNotEmpty() }.forEach { part ->
            val index = part.indexOf('=')
            if (index <= 0) return@forEach
            val key = part.substring(0, index).trim()
            val value = part.substring(index + 1).trim()
            when (key) {
                "theme" -> {
                    theme = ThemeMode.entries.firstOrNull { it.name.equals(value, ignoreCase = true) }
                        ?: ThemeMode.SYSTEM
                }
                "scan" -> {
                    scan = ScanMode.entries.firstOrNull { it.name.equals(value, ignoreCase = true) }
                        ?: ScanMode.ENHANCED
                }
            }
        }
        return ManagerSettings(themeMode = theme, scanMode = scan)
    }
}
