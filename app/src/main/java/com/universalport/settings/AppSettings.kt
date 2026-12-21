package com.universalport.settings

import android.content.Context

enum class ThemeMode { SYSTEM, LIGHT, DARK }
enum class LowEndPreset { LOW, BALANCED, HIGH, CUSTOM }

/** FPS limits offered in the UI; 0 means unlimited. */
val FPS_LIMITS = listOf(15, 20, 30, 45, 60, 0)

data class AppSettings(
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val wifiOnlyDownloads: Boolean = true,
    val autoUpdateComponents: Boolean = false,
    val concurrentDownloads: Int = 2,
    val downloadRetries: Int = 3,
    val notifyDownloads: Boolean = true,
    val notifyFailures: Boolean = true,
    /** Off by default: low-end settings are never forced on anyone. */
    val lowEndEnabled: Boolean = false,
    val lowEndPreset: LowEndPreset = LowEndPreset.BALANCED,
    val fpsLimit: Int = 30,
    val shaderCache: Boolean = true,
) {
    fun sanitized() = copy(
        concurrentDownloads = concurrentDownloads.coerceIn(1, 4),
        downloadRetries = downloadRetries.coerceIn(0, 10),
        fpsLimit = if (fpsLimit in FPS_LIMITS) fpsLimit else 30,
    )
}

/** Persists settings in SharedPreferences so they survive restarts. */
class SettingsStore(ctx: Context) {
    private val p = ctx.getSharedPreferences("universal_port_settings", Context.MODE_PRIVATE)

    fun load(): AppSettings {
        val d = AppSettings()
        return AppSettings(
            theme = enumOr(p.getString("theme", null), d.theme),
            wifiOnlyDownloads = p.getBoolean("wifiOnly", d.wifiOnlyDownloads),
            autoUpdateComponents = p.getBoolean("autoUpdate", d.autoUpdateComponents),
            concurrentDownloads = p.getInt("concurrent", d.concurrentDownloads),
            downloadRetries = p.getInt("retries", d.downloadRetries),
            notifyDownloads = p.getBoolean("notifyDl", d.notifyDownloads),
            notifyFailures = p.getBoolean("notifyFail", d.notifyFailures),
            lowEndEnabled = p.getBoolean("lowEnd", d.lowEndEnabled),
            lowEndPreset = enumOr(p.getString("preset", null), d.lowEndPreset),
            fpsLimit = p.getInt("fps", d.fpsLimit),
            shaderCache = p.getBoolean("shaderCache", d.shaderCache),
        ).sanitized()
    }

    fun save(s: AppSettings) {
        val v = s.sanitized()
        p.edit().putString("theme", v.theme.name).putBoolean("wifiOnly", v.wifiOnlyDownloads)
            .putBoolean("autoUpdate", v.autoUpdateComponents).putInt("concurrent", v.concurrentDownloads)
            .putInt("retries", v.downloadRetries).putBoolean("notifyDl", v.notifyDownloads)
            .putBoolean("notifyFail", v.notifyFailures).putBoolean("lowEnd", v.lowEndEnabled)
            .putString("preset", v.lowEndPreset.name).putInt("fps", v.fpsLimit)
            .putBoolean("shaderCache", v.shaderCache).apply()
    }

    private inline fun <reified T : Enum<T>> enumOr(name: String?, def: T): T =
        name?.let { runCatching { enumValueOf<T>(it) }.getOrNull() } ?: def
}
