package com.steve.mcpodface.playback

import com.google.common.truth.Truth.assertThat
import com.steve.mcpodface.data.db.PlayState
import org.junit.Test

class PlaybackDecisionsTest {
    private val now = 1_000_000_000L
    private val hour = 3_600_000L

    private fun start(
        pos: Long = 0,
        state: PlayState = PlayState.UNPLAYED,
        lastPlayedAt: Long? = null,
        rewind: Boolean = true,
        rewindSec: Int = 5,
        longPauseMin: Int = 1,
        intro: Int = 0,
        duration: Long? = hour,
    ) = PlaybackDecisions.startPosition(pos, state, lastPlayedAt, now, rewind, rewindSec, longPauseMin, intro, duration)

    @Test fun freshEpisodeStartsAtZero() = assertThat(start()).isEqualTo(0)

    @Test fun freshEpisodeSkipsIntro() = assertThat(start(intro = 45)).isEqualTo(45_000)

    @Test fun resumesAtSavedPosition() =
        assertThat(start(pos = 600_000, state = PlayState.IN_PROGRESS, lastPlayedAt = now - 30_000)).isEqualTo(600_000)

    @Test fun skipIntroIgnoredWhenResuming() =
        assertThat(start(pos = 600_000, state = PlayState.IN_PROGRESS, lastPlayedAt = now - 30_000, intro = 45)).isEqualTo(600_000)

    @Test fun rewindsFiveSecondsAfterOneMinutePauseByDefault() =
        assertThat(start(pos = 600_000, state = PlayState.IN_PROGRESS, lastPlayedAt = now - 60_000)).isEqualTo(595_000)

    @Test fun noRewindAfterShortPause() =
        assertThat(start(pos = 600_000, state = PlayState.IN_PROGRESS, lastPlayedAt = now - 59_000)).isEqualTo(600_000)

    @Test fun rewindAmountIsConfigurable() =
        assertThat(start(pos = 600_000, state = PlayState.IN_PROGRESS, lastPlayedAt = now - hour, rewindSec = 30)).isEqualTo(570_000)

    @Test fun longPauseLengthIsConfigurable() {
        assertThat(start(pos = 600_000, state = PlayState.IN_PROGRESS, lastPlayedAt = now - 14 * 60_000, longPauseMin = 15))
            .isEqualTo(600_000)
        assertThat(start(pos = 600_000, state = PlayState.IN_PROGRESS, lastPlayedAt = now - 15 * 60_000, longPauseMin = 15))
            .isEqualTo(595_000)
    }

    @Test fun noRewindWhenSettingOff() =
        assertThat(start(pos = 600_000, state = PlayState.IN_PROGRESS, lastPlayedAt = now - hour, rewind = false)).isEqualTo(600_000)

    @Test fun rewindNeverGoesNegative() =
        assertThat(start(pos = 1_000, state = PlayState.IN_PROGRESS, lastPlayedAt = now - hour)).isEqualTo(0)

    @Test fun playedEpisodeReplaysFromStart() =
        assertThat(start(pos = 3_500_000, state = PlayState.PLAYED, intro = 10)).isEqualTo(10_000)

    @Test fun positionAtTheVeryEndRestarts() =
        assertThat(start(pos = hour - 500, state = PlayState.IN_PROGRESS)).isEqualTo(0)

    @Test fun unknownDurationKeepsPosition() =
        assertThat(start(pos = 99_000_000, state = PlayState.IN_PROGRESS, lastPlayedAt = now, duration = null)).isEqualTo(99_000_000)

    @Test fun reachedEndWithinTheLastFewSeconds() {
        assertThat(PlaybackDecisions.reachedEnd(positionMs = hour - 4_000, durationMs = hour)).isTrue()
        assertThat(PlaybackDecisions.reachedEnd(positionMs = hour, durationMs = hour)).isTrue()
    }

    @Test fun notReachedEndEarlierOrWithoutALength() {
        assertThat(PlaybackDecisions.reachedEnd(positionMs = hour - 60_000, durationMs = hour)).isFalse()
        assertThat(PlaybackDecisions.reachedEnd(positionMs = 10_000, durationMs = 0)).isFalse()
    }

    // Up-Next Behaviour

    @Test fun playlistOverridesUpNextOnlyWhenOn() {
        val playlist = PlayContext.Playlist(7)
        assertThat(PlaybackDecisions.effectiveContext(playlist, playlistsPlayThrough = true, feedsPlayThrough = false)).isEqualTo(playlist)
        assertThat(PlaybackDecisions.effectiveContext(playlist, playlistsPlayThrough = false, feedsPlayThrough = true))
            .isEqualTo(PlayContext.UpNext)
    }

    @Test fun feedOverridesUpNextOnlyWhenOn() {
        val podcast = PlayContext.Podcast(3)
        assertThat(PlaybackDecisions.effectiveContext(podcast, playlistsPlayThrough = false, feedsPlayThrough = true)).isEqualTo(podcast)
        assertThat(PlaybackDecisions.effectiveContext(podcast, playlistsPlayThrough = true, feedsPlayThrough = false))
            .isEqualTo(PlayContext.UpNext)
    }

    @Test fun playlistUpcomingIsWhatFollowsThePlayingEpisode() {
        assertThat(PlaybackDecisions.playlistUpcoming(2, listOf(1, 2, 3, 4), emptyList())).containsExactly(3L, 4L).inOrder()
        assertThat(PlaybackDecisions.playlistUpcoming(4, listOf(1, 2, 3, 4), emptyList())).isEmpty()
    }

    @Test fun playlistUpcomingFollowsEdits() =
        assertThat(PlaybackDecisions.playlistUpcoming(2, listOf(1, 2, 4, 3, 5), listOf(3, 4))).containsExactly(4L, 3L, 5L).inOrder()

    @Test fun playlistUpcomingSurvivesThePlayingEpisodeLeavingASmartList() {
        // Episode 2 was marked played and dropped out of an "unplayed" smart list; 1 was played earlier.
        assertThat(PlaybackDecisions.playlistUpcoming(2, listOf(1, 3, 4), listOf(3, 4))).containsExactly(3L, 4L).inOrder()
        // Then 3 starts and drops out too.
        assertThat(PlaybackDecisions.playlistUpcoming(3, listOf(1, 4), listOf(3, 4))).containsExactly(4L)
    }

    @Test fun playContextRoundTrips() {
        listOf(PlayContext.UpNext, PlayContext.Playlist(12), PlayContext.Podcast(99)).forEach {
            assertThat(PlayContext.decode(it.encode())).isEqualTo(it)
        }
        assertThat(PlayContext.decode("nonsense")).isEqualTo(PlayContext.UpNext)
        assertThat(PlayContext.decode("playlist:x")).isEqualTo(PlayContext.UpNext)
    }
}
