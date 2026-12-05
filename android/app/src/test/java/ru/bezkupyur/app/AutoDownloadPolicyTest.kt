package ru.bezkupyur.app

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.bezkupyur.app.data.AppSettings
import ru.bezkupyur.app.data.Track
import ru.bezkupyur.app.data.canAutomaticallyDownload

class AutoDownloadPolicyTest {
    private val track = Track("local", "Song", "Artist", originalYandexTrackId = "123")
    private val enabled = AppSettings(autoDownload = true, cacheLimitMb = 1)
    private val megabyte = 1024L * 1024L

    @Test fun onlyCurrentLikesAuthorizeDownloadsIncludingReplacementIds() {
        assertTrue(canAutomaticallyDownload(track, enabled, setOf("123"), 0))
        assertTrue(canAutomaticallyDownload(track, enabled, setOf("local"), 0))
        assertTrue(canAutomaticallyDownload(track.copy(originalYandexTrackId = null), enabled, setOf("local"), 0))
        assertFalse(canAutomaticallyDownload(track.copy(isLiked = true), enabled, emptySet(), 0))
        assertFalse(canAutomaticallyDownload(track, enabled, setOf("other"), 0))
    }

    @Test fun disabledAndOfflineSettingsOverrideLikes() {
        assertFalse(canAutomaticallyDownload(track, enabled.copy(autoDownload = false), setOf("123"), 0))
        assertFalse(canAutomaticallyDownload(track, enabled.copy(offlineMode = true), setOf("123"), 0))
    }

    @Test fun cacheBoundaryUsesBytesAndZeroMeansUnlimited() {
        assertTrue(canAutomaticallyDownload(track, enabled, setOf("123"), megabyte - 1))
        assertFalse(canAutomaticallyDownload(track, enabled, setOf("123"), megabyte))
        assertFalse(canAutomaticallyDownload(track, enabled, setOf("123"), megabyte + 1))
        assertTrue(canAutomaticallyDownload(track, enabled.copy(cacheLimitMb = 0), setOf("123"), Long.MAX_VALUE))
        assertTrue(canAutomaticallyDownload(track, enabled.copy(cacheLimitMb = 4096), setOf("123"), 3L * 1024 * megabyte))
    }

    @Test fun queuedTrackLosesPermissionAfterUnlikeOrCacheGrowth() {
        val likes = mutableSetOf("123")
        assertTrue(canAutomaticallyDownload(track, enabled, likes, 0))
        likes.clear()
        assertFalse(canAutomaticallyDownload(track, enabled, likes, 0))
        likes.add("123")
        assertFalse(canAutomaticallyDownload(track, enabled, likes, megabyte))
    }
}
