package ru.bezkupyur.app.data

import android.content.Context
import android.content.SharedPreferences

enum class ThemeMode { SYSTEM, LIGHT, DARK }
enum class AudioQuality { AUTO, HIGH, OPTIMAL, ECONOMY }

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val audioQuality: AudioQuality = AudioQuality.AUTO,
    val offlineMode: Boolean = false,
    val autoDownload: Boolean = false,
    val cacheLimitMb: Int = 1024,
    val autoPlayBluetooth: Boolean = false,
    val shakeForWave: Boolean = false,
    val autoReplaceUncensored: Boolean = true,
    val showUncensoredTab: Boolean = false,
    val showMyWaveList: Boolean = true
) {
    fun toStorage(): Map<String, Any> = mapOf(
        "theme_mode" to themeMode.name,
        "audio_quality" to audioQuality.name,
        "offline_mode" to offlineMode,
        "auto_download" to autoDownload,
        "cache_limit_mb" to cacheLimitMb,
        "auto_play_bluetooth" to autoPlayBluetooth,
        "shake_for_wave" to shakeForWave,
        "auto_replace_uncensored" to autoReplaceUncensored,
        "show_uncensored_tab" to showUncensoredTab,
        "show_my_wave_list" to showMyWaveList
    )

    companion object {
        val cacheLimitsMb = listOf(500, 1024, 2048, 5120, 0)

        fun fromStorage(values: Map<String, *>): AppSettings = AppSettings(
            themeMode = enumValue(values["theme_mode"], ThemeMode.values(), ThemeMode.DARK),
            audioQuality = enumValue(values["audio_quality"], AudioQuality.values(), AudioQuality.AUTO),
            offlineMode = values["offline_mode"] as? Boolean ?: false,
            autoDownload = values["auto_download"] as? Boolean ?: false,
            cacheLimitMb = (values["cache_limit_mb"] as? Number)?.toInt()
                ?.takeIf { it in cacheLimitsMb } ?: 1024,
            autoPlayBluetooth = values["auto_play_bluetooth"] as? Boolean ?: false,
            shakeForWave = values["shake_for_wave"] as? Boolean ?: false,
            autoReplaceUncensored = values["auto_replace_uncensored"] as? Boolean ?: true,
            showUncensoredTab = values["show_uncensored_tab"] as? Boolean ?: false,
            showMyWaveList = values["show_my_wave_list"] as? Boolean ?: true
        )

        private fun <T : Enum<T>> enumValue(value: Any?, values: Array<T>, fallback: T): T =
            values.firstOrNull { it.name == value } ?: fallback
    }
}

class SettingsStore(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("bezkupyur_settings", Context.MODE_PRIVATE)

    init {
        if (!prefs.contains("show_my_wave_list")) {
            prefs.edit().putBoolean("show_my_wave_list", prefs.all.isNotEmpty()).apply()
        }
    }

    var settings: AppSettings
        get() = AppSettings.fromStorage(prefs.all)
        set(value) {
            val values = value.toStorage()
            prefs.edit().apply {
                putString("theme_mode", values.getValue("theme_mode") as String)
                putString("audio_quality", values.getValue("audio_quality") as String)
                putBoolean("offline_mode", values.getValue("offline_mode") as Boolean)
                putBoolean("auto_download", values.getValue("auto_download") as Boolean)
                putInt("cache_limit_mb", values.getValue("cache_limit_mb") as Int)
                putBoolean("auto_play_bluetooth", values.getValue("auto_play_bluetooth") as Boolean)
                putBoolean("shake_for_wave", values.getValue("shake_for_wave") as Boolean)
                putBoolean("auto_replace_uncensored", values.getValue("auto_replace_uncensored") as Boolean)
                putBoolean("show_uncensored_tab", values.getValue("show_uncensored_tab") as Boolean)
                putBoolean("show_my_wave_list", values.getValue("show_my_wave_list") as Boolean)
            }.apply()
        }
}

fun chooseBitrate(quality: AudioQuality, bitratesKbps: List<Int>): Int? {
    if (bitratesKbps.isEmpty()) return null
    val maximum = bitratesKbps.maxOrNull() ?: return null
    return when (quality) {
        AudioQuality.HIGH -> maximum
        AudioQuality.OPTIMAL -> bitratesKbps.filter { it <= 192 }.maxOrNull()
        AudioQuality.ECONOMY -> bitratesKbps.filter { it <= 128 }.maxOrNull()
        AudioQuality.AUTO -> bitratesKbps.filter { it <= 192 }.maxOrNull() ?: maximum
    }
}

fun formatCacheLimitMb(limitMb: Int): String =
    if (limitMb == 0) "Без ограничений" else "$limitMb МБ"
