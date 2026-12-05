package ru.bezkupyur.app.player

import android.os.Bundle
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ShuffleOrder.DefaultShuffleOrder
import java.util.UUID

private const val PLAY_NEXT_REQUEST = "play_next_request"

internal fun MediaItem.withPlayNextRequest(): MediaItem = buildUpon()
    .setMediaMetadata(mediaMetadata.buildUpon().setExtras(Bundle(mediaMetadata.extras ?: Bundle()).apply {
        putString(PLAY_NEXT_REQUEST, UUID.randomUUID().toString())
    }).build()).build()

/** Preserve shuffle and the current position while giving explicit insertions priority. */
@OptIn(UnstableApi::class)
internal class PlayNextOrder(private val player: ExoPlayer) : Player.Listener {
    private val handled = mutableSetOf<String>()

    override fun onTimelineChanged(timeline: Timeline, reason: Int) {
        val requests = (0 until player.mediaItemCount).mapNotNull { index ->
            player.getMediaItemAt(index).mediaMetadata.extras?.getString(PLAY_NEXT_REQUEST)?.let { index to it }
        }
        val added = requests.filter { it.second !in handled }
        handled.retainAll(requests.map { it.second }.toSet())
        handled.addAll(added.map { it.second }) // Mark before setShuffleOrder triggers another timeline event.
        if (added.isEmpty() || timeline.isEmpty) return
        val order = mutableListOf<Int>()
        var index = timeline.getFirstWindowIndex(true)
        while (index != C.INDEX_UNSET) {
            order += index
            index = timeline.getNextWindowIndex(index, Player.REPEAT_MODE_OFF, true)
        }
        for ((next, _) in added) {
            if (next == player.currentMediaItemIndex) continue
            order.remove(next)
            order.add((order.indexOf(player.currentMediaItemIndex) + 1).coerceAtLeast(0), next)
        }
        player.setShuffleOrder(DefaultShuffleOrder(order.toIntArray(), System.nanoTime()))
    }
}
