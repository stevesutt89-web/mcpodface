package com.steve.mcpodface.playback

import com.steve.mcpodface.data.db.PlayState

/** Pure playback rules, kept out of the service so they can be unit-tested. */
object PlaybackDecisions {
    /**
     * Where to start an episode. Finished episodes replay from the start; a fresh start honours the
     * podcast's skip-intro; resuming after a pause of at least [longPauseMinutes] rewinds
     * [rewindSec] seconds when [resumeRewind] is on (PLAN.md §8.10).
     */
    fun startPosition(
        savedPositionMs: Long,
        playState: PlayState,
        lastPlayedAt: Long?,
        now: Long,
        resumeRewind: Boolean,
        rewindSec: Int,
        longPauseMinutes: Int,
        skipIntroSec: Int,
        durationMs: Long?,
    ): Long {
        var pos = if (playState == PlayState.PLAYED) 0L else savedPositionMs.coerceAtLeast(0)
        if (durationMs != null && durationMs > 0 && pos >= durationMs - 1_000) pos = 0
        if (pos == 0L) return skipIntroSec * 1_000L
        if (resumeRewind && lastPlayedAt != null && now - lastPlayedAt >= longPauseMinutes * 60_000L) {
            pos = (pos - rewindSec * 1_000L).coerceAtLeast(0)
        }
        return pos
    }

    /**
     * True when [positionMs] is within the last few seconds of [durationMs], i.e. the episode played
     * to its end. The position is sampled once a second (more media time at higher speeds), so this
     * allows [END_TOLERANCE_MS]. False when the length is unknown.
     */
    fun reachedEnd(positionMs: Long, durationMs: Long): Boolean =
        durationMs > 0 && positionMs >= durationMs - END_TOLERANCE_MS

    const val END_TOLERANCE_MS = 5_000L

    /**
     * The context that decides what follows (Settings › Up-Next Behaviour): a playlist or a podcast
     * feed only overrides Up Next when its switch is on.
     */
    fun effectiveContext(context: PlayContext, playlistsPlayThrough: Boolean, feedsPlayThrough: Boolean): PlayContext =
        when (context) {
            is PlayContext.Playlist -> if (playlistsPlayThrough) context else PlayContext.UpNext
            is PlayContext.Podcast -> if (feedsPlayThrough) context else PlayContext.UpNext
            PlayContext.UpNext -> context
        }

    /**
     * The playlist episodes still to play after [currentId], given the playlist's [ids] now. When the
     * playing episode has left the list (a smart playlist drops it once played), the ones that were
     * still to come, [previousUpcoming], carry on, minus any that have since left too.
     */
    fun playlistUpcoming(currentId: Long, ids: List<Long>, previousUpcoming: List<Long>): List<Long> {
        val index = ids.indexOf(currentId)
        return if (index >= 0) {
            ids.drop(index + 1).filter { it != currentId }
        } else {
            ids.filter { it in previousUpcoming && it != currentId }
        }
    }
}
