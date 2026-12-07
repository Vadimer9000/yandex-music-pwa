package ru.bezkupyur.app

import org.junit.Assert.assertEquals
import org.junit.Test
import ru.bezkupyur.app.data.AppSettings
import ru.bezkupyur.app.data.AudioQuality
import ru.bezkupyur.app.data.ThemeMode
import ru.bezkupyur.app.data.chooseBitrate
import ru.bezkupyur.app.data.formatCacheLimitMb

class SettingsLogicTest {
    @Test
    fun defaultsAndStorageRoundTrip() {
        val defaults = AppSettings()
        assertEquals(ThemeMode.DARK, defaults.themeMode)
        assertEquals(AudioQuality.AUTO, defaults.audioQuality)
        assertEquals(false, defaults.offlineMode)
        assertEquals(false, defaults.autoDownload)
        assertEquals(1024, defaults.cacheLimitMb)
        assertEquals(false, defaults.autoPlayBluetooth)
        assertEquals(false, defaults.shakeForWave)
        assertEquals(true, defaults.autoReplaceUncensored)
        assertEquals(false, defaults.showUncensoredTab)
        assertEquals(defaults, AppSettings.fromStorage(emptyMap<String, Any>()))

        val custom = AppSettings(ThemeMode.LIGHT, AudioQuality.ECONOMY, true, true, 2048, true, true, false, false)
        assertEquals(custom, AppSettings.fromStorage(custom.toStorage()))
    }

    @Test
    fun storedCatalogVisibilityPreservesBothExplicitChoices() {
        for (visible in listOf(true, false)) {
            val restored = AppSettings.fromStorage(mapOf("show_uncensored_tab" to visible))
            assertEquals(visible, restored.showUncensoredTab)
            assertEquals(restored, AppSettings.fromStorage(restored.toStorage()))
        }
    }

    @Test
    fun bitrateFollowsSelectedQuality() {
        val available = listOf(64, 128, 192, 320)
        assertEquals(320, chooseBitrate(AudioQuality.HIGH, available))
        assertEquals(192, chooseBitrate(AudioQuality.OPTIMAL, available))
        assertEquals(128, chooseBitrate(AudioQuality.ECONOMY, available))
        assertEquals(192, chooseBitrate(AudioQuality.AUTO, available))
        assertEquals(null, chooseBitrate(AudioQuality.OPTIMAL, listOf(320)))
        assertEquals(320, chooseBitrate(AudioQuality.AUTO, listOf(320)))
        assertEquals(null, chooseBitrate(AudioQuality.AUTO, emptyList()))
    }

    @Test
    fun cacheLimitHasReadableLabel() {
        assertEquals("500 МБ", formatCacheLimitMb(500))
        assertEquals("Без ограничений", formatCacheLimitMb(0))
    }
}
