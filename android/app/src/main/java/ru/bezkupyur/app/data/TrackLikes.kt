package ru.bezkupyur.app.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Shared by the service and UI. All access is on the main dispatcher. */
internal class TrackLikes private constructor(context: Context) {
    private val app = context.applicationContext
    private val auth = AuthStore(app)
    private val cache = app.getSharedPreferences("bezkupyur_track_likes", Context.MODE_PRIVATE)
    private val authPrefs = app.getSharedPreferences("bezkupyur_auth", Context.MODE_PRIVATE)
    private var account = credentials()
    private val refreshMutex = Mutex()
    private var revision = 0L
    private var accountGeneration = 0L
    private val changes = mutableMapOf<String, Pair<Long, Track>>()
    private val mutableState = MutableStateFlow(readCache())
    val state = mutableState.asStateFlow()
    private val authListener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        val next = credentials()
        if (next != account) {
            account = next
            accountGeneration++
            revision++
            changes.clear()
            mutableState.value = readCache()
        }
    }

    init { authPrefs.registerOnSharedPreferenceChangeListener(authListener) }

    data class State(
        val ids: Set<String> = emptySet(),
        val ready: Boolean = false,
        val pending: Set<String> = emptySet(),
        val changedTracks: Map<String, Track> = emptyMap()
    )

    private fun credentials() = auth.uid to auth.token
    private fun cacheKey() = "ids:${account.first.orEmpty()}"
    private fun readCache(): State = if (account.first == null || account.second == null) State() else
        State(cache.getStringSet(cacheKey(), emptySet()).orEmpty().toSet(), cache.contains(cacheKey()))

    fun isLiked(track: Track) = (track.originalYandexTrackId ?: track.id) in state.value.ids

    fun canChange(track: Track): Boolean {
        val id = track.originalYandexTrackId ?: track.id
        return account.first != null && account.second != null && state.value.ready &&
            !SettingsStore(app).settings.offlineMode && id.isNotEmpty() && id.all { it in '0'..'9' } &&
            id !in state.value.pending
    }

    suspend fun refresh(api: YandexMusicApi) = refreshMutex.withLock {
        val requestGeneration = accountGeneration
        val requestAccount = account
        val uid = requestAccount.first ?: return@withLock emptyList<String>()
        val token = requestAccount.second ?: return@withLock emptyList<String>()
        val started = revision
        val remote = api.getLikedTrackIds(token, uid).toMutableSet()
        if (requestAccount != account || requestGeneration != accountGeneration) return@withLock emptyList<String>()
        // A late library response must not undo a successful button press.
        changes.filterValues { it.first > started }.forEach { (id, change) ->
            if (change.second.isLiked) remote.add(id) else remote.remove(id)
        }
        publish(state.value.copy(ids = remote, ready = true))
        remote.toList()
    }

    /** Returns null when unavailable or already in flight; never toggles optimistically. */
    suspend fun toggle(track: Track, api: YandexMusicApi): Boolean? {
        if (!canChange(track)) return null
        val requestGeneration = accountGeneration
        val requestAccount = account
        val id = track.originalYandexTrackId ?: track.id
        val liked = !isLiked(track)
        mutableState.value = state.value.copy(pending = state.value.pending + id)
        try {
            api.setLike(requireNotNull(requestAccount.second), requireNotNull(requestAccount.first), id, liked)
            if (requestAccount != account || requestGeneration != accountGeneration) return null
            revision++
            changes[id] = revision to track.copy(isLiked = liked)
            publish(state.value.copy(
                ids = if (liked) state.value.ids + id else state.value.ids - id,
                changedTracks = changes.mapValues { it.value.second }
            ))
            return liked
        } finally {
            if (requestAccount == account && requestGeneration == accountGeneration) mutableState.value = state.value.copy(pending = state.value.pending - id)
        }
    }

    private fun publish(next: State) {
        cache.edit().putStringSet(cacheKey(), next.ids).apply()
        mutableState.value = next
    }

    companion object {
        private var instance: TrackLikes? = null
        fun get(context: Context): TrackLikes = instance?.takeIf { it.app === context.applicationContext }
            ?: TrackLikes(context).also { instance = it }
    }
}
