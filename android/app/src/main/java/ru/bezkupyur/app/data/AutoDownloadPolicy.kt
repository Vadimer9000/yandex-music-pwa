package ru.bezkupyur.app.data

/** Evaluate again before saving: likes, settings and cache size can change while resolving audio. */
internal fun canAutomaticallyDownload(
    track: Track,
    settings: AppSettings,
    likedIds: Set<String>,
    offlineBytes: Long
): Boolean = settings.autoDownload && !settings.offlineMode &&
    ((track.originalYandexTrackId ?: track.id) in likedIds || track.id in likedIds) &&
    (settings.cacheLimitMb == 0 || offlineBytes < settings.cacheLimitMb * 1024L * 1024L)
