package com.steve.mcpodface.playback

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import android.media.audiofx.LoudnessEnhancer
import android.util.Log
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.steve.mcpodface.core.Clock
import com.steve.mcpodface.data.db.EpisodeDao
import com.steve.mcpodface.data.db.EpisodeEntity
import com.steve.mcpodface.data.db.ListeningSessionDao
import com.steve.mcpodface.data.db.PlayState
import com.steve.mcpodface.data.db.PodcastDao
import com.steve.mcpodface.data.db.PodcastSettingsDao
import com.steve.mcpodface.data.db.SortOrder
import com.steve.mcpodface.data.prefs.GlobalSettings
import com.steve.mcpodface.data.playlist.PlaylistRepository
import com.steve.mcpodface.data.prefs.SettingsRepository
import com.steve.mcpodface.data.queue.QueueRepository
import com.steve.mcpodface.domain.policy.PlayedRule
import com.steve.mcpodface.domain.policy.defaultSortOrder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * Lives inside PlaybackService. Applies per-podcast settings when an episode starts, saves the
 * position every 10s and on pause, marks episodes played (PLAN.md §6.0), skips outros, and moves
 * on to the next Up Next item (or the next episode of the podcast if autoplay is on) at the end.
 *
 * The player's playlist is the playing episode followed by what comes next ([UpNextTimeline]), so the
 * car can show and jump through it. That is Up Next, or, when the episode was started from a playlist
 * and Settings › Up-Next Behaviour says so, the rest of that playlist ([PlayContext]). Started from a
 * podcast's page with "play through the feed" on, nothing follows in the player and [complete] loads
 * the next episode of the feed. When a playlist or feed runs out, Up Next carries on.
 * The player moves to the next item by itself at the end of an episode; [listener] then finishes
 * the one that ended and starts the new one at its resume point.
 */
@OptIn(UnstableApi::class) // Media3 APIs marked unstable (ForwardingPlayer, skip silence, session tweaks)
class PlaybackEngine @Inject constructor(
    private val episodeDao: EpisodeDao,
    private val podcastDao: PodcastDao,
    private val podcastSettingsDao: PodcastSettingsDao,
    private val settingsRepository: SettingsRepository,
    private val queue: QueueRepository,
    private val resolver: EpisodeMediaResolver,
    private val clock: Clock,
    private val listeningSessionDao: ListeningSessionDao,
    private val sleepTimer: SleepTimer,
    private val playlists: PlaylistRepository,
) {
    private val sessions = ListeningSessionRecorder(clock)

    /** The local ExoPlayer, for what only it has: trim silence, the audio session, volume fades. */
    private lateinit var exo: ExoPlayer

    /** The session's player: local or Chromecast (Media3's CastPlayer switches between them). */
    private lateinit var player: Player
    private lateinit var skipPlayer: SkipForwardingPlayer
    private lateinit var scope: CoroutineScope

    private var settings = GlobalSettings()
    private var currentId: Long? = null
    private var skipOutroSec = 0
    private var markedPlayed = false
    private var completing = false
    private var ticker: Job? = null
    private var lastSavedAt = 0L
    /** The playing episode's position as last seen, so it can be saved after the player has moved on. */
    private var lastPositionMs = 0L
    /** The playing episode's length as last seen (0 when unknown), to tell a finish from a jump. */
    private var lastDurationMs = 0L
    private var loudness: LoudnessEnhancer? = null
    private lateinit var timeline: UpNextTimeline
    private var queueIds: List<Long> = emptyList()

    /** Where the playing episode was started from (set per request by LibraryCallback). */
    private var playContext: PlayContext = PlayContext.UpNext
    private var playlistJob: Job? = null
    /** The context playlist's episodes, as last emitted. */
    private var playlistIds: List<Long> = emptyList()
    /** The context playlist's episodes still to play after the playing one. */
    private var playlistUpcoming: List<Long> = emptyList()

    fun attach(exo: ExoPlayer, player: Player, skipPlayer: SkipForwardingPlayer, scope: CoroutineScope) {
        this.exo = exo
        this.player = player
        this.skipPlayer = skipPlayer
        this.scope = scope
        scope.launch {
            settingsRepository.settings.collect { s ->
                val behaviourChanged = s.playlistsPlayThrough != settings.playlistsPlayThrough ||
                    s.feedsPlayThrough != settings.feedsPlayThrough
                settings = s
                if (behaviourChanged && ::timeline.isInitialized) launch { syncTimeline() }
                skipPlayer.skipBackMs = s.skipBackSec * 1_000L
                skipPlayer.skipForwardMs = s.skipForwardSec * 1_000L
                exo.skipSilenceEnabled = s.trimSilence
                applyVoiceBoost()
            }
        }
        // Sleep timer: fade the volume over its last seconds, then pause. The fade is local only, so
        // it never changes a Chromecast's (or TV's) own volume.
        sleepTimer.onExpire = { player.pause() }
        scope.launch { sleepTimer.volume.collect { exo.volume = it } }
        // "End of episode": stop at the end of this one rather than running on into Up Next. Local
        // playback only; on a Chromecast the transition handler pauses just after the next one starts.
        scope.launch {
            sleepTimer.state.collect { exo.pauseAtEndOfMediaItems = it == SleepTimerState.EndOfEpisode }
        }
        timeline = UpNextTimeline(player, resolver::resolve)
        // The car shows this as the queue's title.
        if (player.isCommandAvailable(Player.COMMAND_SET_PLAYLIST_METADATA)) {
            player.playlistMetadata = MediaMetadata.Builder().setTitle("Up Next").build()
        }
        scope.launch {
            queue.observeIds().collect { ids ->
                queueIds = ids
                syncTimeline()
            }
        }
        player.addListener(listener)
        exo.addListener(audioSessionListener)
    }

    /**
     * Where the episode about to be played was picked (LibraryCallback.onSetMediaItems): a playlist,
     * a podcast's page, or anywhere else. Decides what follows it; see [upcoming].
     */
    fun setPlayContext(context: PlayContext) {
        if (context == playContext) return
        playContext = context
        playlistJob?.cancel()
        playlistIds = emptyList()
        playlistUpcoming = emptyList()
        if (context is PlayContext.Playlist) {
            // Follow the playlist live, so edits (and a smart list dropping played episodes) apply.
            playlistJob = scope.launch {
                playlists.observeEpisodes(context.playlistId)
                    .map { items -> items.map { it.episode.id } }
                    .distinctUntilChanged()
                    .collect { ids ->
                        playlistIds = ids
                        syncTimeline()
                    }
            }
        }
    }

    private fun effectiveContext(): PlayContext =
        PlaybackDecisions.effectiveContext(playContext, settings.playlistsPlayThrough, settings.feedsPlayThrough)

    /** What the player should hold after [currentId]: Up Next, the rest of the playlist, or nothing. */
    private fun upcoming(currentId: Long): List<Long> = when (effectiveContext()) {
        PlayContext.UpNext -> UpNextTimeline.upNextAfter(currentId, queueIds)
        is PlayContext.Playlist -> PlaybackDecisions.playlistUpcoming(currentId, playlistIds, playlistUpcoming)
            .also { playlistUpcoming = it }
        // The feed's next episode is found at the end (complete), as it depends on what's played by then.
        is PlayContext.Podcast -> emptyList()
    }

    private suspend fun syncTimeline() = timeline.sync(::upcoming)

    /** Releases audio effects. Called when the service is destroyed. */
    fun detach() {
        sleepTimer.onExpire = {}
        loudness?.release()
        loudness = null
    }

    /** Voice boost (PLAN.md §8.6): a gentle loudness lift on the player's audio session. */
    private fun applyVoiceBoost() {
        val session = exo.audioSessionId
        if (!settings.voiceBoost || session == C.AUDIO_SESSION_ID_UNSET) {
            loudness?.enabled = false
            return
        }
        try {
            val effect = loudness ?: LoudnessEnhancer(session).also { loudness = it }
            effect.setTargetGain(VOICE_BOOST_MB)
            effect.enabled = true
        } catch (e: RuntimeException) {
            Log.w("PlaybackEngine", "Voice boost unavailable", e) // some devices lack the effect
        }
    }

    private val audioSessionListener = object : Player.Listener {
        override fun onAudioSessionIdChanged(audioSessionId: Int) {
            loudness?.release()
            loudness = null
            applyVoiceBoost()
        }
    }

    private val listener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val previous = currentId
            val previousPositionMs = lastPositionMs
            val previousDurationMs = lastDurationMs
            val previousMarked = markedPlayed
            val previousCompleting = completing
            val next = mediaItem?.episodeId()
            scope.launch { endSession() }
            onEpisodeStarted(next, reason)
            scope.launch {
                if (previous != null && previous != next && !previousCompleting) {
                    // Normally the player says AUTO at the end of an episode; the position check also
                    // catches a wrapper (Cast, session) that reports the move as a seek.
                    val ended = reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO ||
                        PlaybackDecisions.reachedEnd(previousPositionMs, previousDurationMs)
                    if (ended) {
                        // Played to the end and the player went on to the next Up Next item by itself.
                        finish(previous, previousMarked)
                        // On a Chromecast "end of episode" can't stop at the end, so stop just after.
                        if (sleepTimer.consumeEndOfEpisode()) player.pause()
                    } else {
                        // Jumped to another episode (a car queue tap): keep where the last one got to.
                        savePositionOf(previous, previousPositionMs, previousMarked)
                    }
                }
                syncTimeline()
            }
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            // The "end of episode" sleep timer stopped playback at the end of the episode.
            if (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) scope.launch { complete() }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) {
                startTicker()
                currentId?.let { sessions.start(it, player.playbackParameters.speed) }
            } else {
                ticker?.cancel()
                scope.launch {
                    savePosition()
                    endSession()
                }
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_ENDED) scope.launch { complete() }
        }
    }

    private fun onEpisodeStarted(episodeId: Long?, reason: Int) {
        currentId = episodeId
        markedPlayed = false
        completing = false
        skipOutroSec = 0
        lastPositionMs = 0
        lastDurationMs = 0
        if (episodeId == null) return
        scope.launch {
            val episode = episodeDao.getById(episodeId) ?: return@launch
            val podcastSettings = podcastSettingsDao.get(episode.podcastId)
            skipOutroSec = podcastSettings?.skipOutroSec ?: 0
            markedPlayed = episode.playState == PlayState.PLAYED && episode.positionMs > 0
            val speed = podcastSettings?.playbackSpeed ?: settings.defaultSpeed
            player.playbackParameters = PlaybackParameters(speed)
            // Items reached through the playlist (the end of the last one, a car queue tap) start at 0;
            // move to the saved position, as when an episode is picked on the phone. Picked episodes
            // (a new playlist) already start there.
            val movedWithin = reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO ||
                reason == Player.MEDIA_ITEM_TRANSITION_REASON_SEEK
            if (movedWithin && player.currentMediaItem?.episodeId() == episodeId) {
                val start = startPosition(episode, podcastSettings?.skipIntroSec ?: 0, clock.now())
                if (start > 0) player.seekTo(start)
            }
        }
    }

    private fun startTicker() {
        ticker?.cancel()
        ticker = scope.launch {
            while (isActive) {
                delay(1_000)
                tick()
            }
        }
    }

    private suspend fun tick() {
        val id = currentId ?: return
        val pos = player.currentPosition
        lastPositionMs = pos
        val duration = player.duration.coerceAtLeast(0)
        lastDurationMs = duration
        if (duration > 0) {
            val reachedOutro = skipOutroSec > 0 && pos >= duration - skipOutroSec * 1_000L
            if (reachedOutro) {
                complete()
                return
            }
            if (!markedPlayed && PlayedRule.isPlayed(pos, duration, settings.markPlayedPercent)) {
                markedPlayed = true
                episodeDao.setPlayState(id, PlayState.PLAYED, playedAt = clock.now(), positionMs = pos)
            }
        }
        if (clock.now() - lastSavedAt >= SAVE_INTERVAL_MS) savePosition()
    }

    /** Saves the current position. Safe to call on pause, on a timer and on service destroy. */
    suspend fun savePosition() = withContext(NonCancellable) {
        val id = currentId ?: return@withContext
        if (completing) return@withContext
        val pos = player.currentPosition
        lastPositionMs = pos
        savePositionOf(id, pos, markedPlayed)
    }

    private suspend fun savePositionOf(id: Long, pos: Long, played: Boolean) = withContext(NonCancellable) {
        if (pos <= 0) return@withContext
        lastSavedAt = clock.now()
        val state = if (played) PlayState.PLAYED else PlayState.IN_PROGRESS
        episodeDao.updatePosition(id, pos, state, lastSavedAt)
    }

    /** Records the listening session in progress, if any. Also called when the service stops. */
    suspend fun endSession() = withContext(NonCancellable) {
        sessions.stop()?.let { listeningSessionDao.insert(it) }
    }

    /**
     * End of episode (or outro reached, or "Mark played & next"): mark played, drop it from Up Next,
     * play what's next. Up Next (or the rest of a playlist) is already in the player, so that is a
     * move to the next item. Otherwise it loads the next episode of the feed (when the episode came
     * from a podcast's page and the feed plays through), else Up Next, else the next episode of the
     * podcast if autoplay is on.
     */
    private suspend fun complete() {
        val id = currentId ?: return
        if (completing) return
        completing = true
        val now = clock.now()
        finish(id, markedPlayed)
        markedPlayed = true

        val stopHere = sleepTimer.consumeEndOfEpisode()
        val nextIndex = player.nextMediaItemIndex
        if (nextIndex != C.INDEX_UNSET) {
            // The transition starts it at its resume point and applies its podcast's speed.
            player.seekToDefaultPosition(nextIndex)
            if (stopHere) player.pause() else player.play()
            return
        }
        val next = if (stopHere) null else nextEpisode(id)
        if (next == null) {
            // Nothing follows: unload the finished episode. Left loaded at 0 it stayed in the mini
            // player and on top of Up Next, and the next press of play started it again.
            player.stop()
            player.clearMediaItems()
            return
        }
        playNext(next, now)
    }

    /** Marks [id] played at the end and takes it out of Up Next. */
    private suspend fun finish(id: Long, alreadyMarked: Boolean) {
        val now = clock.now()
        if (!alreadyMarked) episodeDao.setPlayState(id, PlayState.PLAYED, playedAt = now, positionMs = 0)
        episodeDao.updatePosition(id, 0, PlayState.PLAYED, now)
        queue.remove(id)
        // The queue flow catches up a moment later; until then don't let a sync put it back in line.
        queueIds = queueIds - id
    }

    /** Mark the current episode played and move on, as at the end of the episode (car "Mark played & next"). */
    suspend fun completeNow() = complete()

    private suspend fun nextEpisode(id: Long): Long? {
        if (effectiveContext() is PlayContext.Podcast) nextInPodcast(id, always = true)?.let { return it }
        // The playlist or feed has run out (or there was none): Up Next takes over from here.
        setPlayContext(PlayContext.UpNext)
        return queue.observeIds().first().firstOrNull { it != id } ?: nextInPodcast(id, always = settings.autoplayNext)
    }

    private suspend fun playNext(next: Long, now: Long) {
        val item = resolver.resolve(next) ?: return
        val episode = episodeDao.getById(next) ?: return
        val start = startPosition(episode, podcastSettingsDao.get(episode.podcastId)?.skipIntroSec ?: 0, now)
        player.setMediaItem(item, start)
        player.prepare()
        player.play()
    }

    private fun startPosition(episode: EpisodeEntity, skipIntroSec: Int, now: Long): Long =
        PlaybackDecisions.startPosition(
            episode.positionMs, episode.playState, episode.lastPlayedAt, now, settings.resumeRewind,
            settings.resumeRewindSec, settings.longPauseMinutes, skipIntroSec, episode.durationSec?.times(1_000L),
        )

    /** The next unplayed episode of [episodeId]'s podcast in its list order, when [always] is true. */
    private suspend fun nextInPodcast(episodeId: Long, always: Boolean): Long? {
        if (!always) return null
        val episode = episodeDao.getById(episodeId) ?: return null
        val podcast = podcastDao.getById(episode.podcastId) ?: return null
        val order = podcastSettingsDao.get(podcast.id)?.sortOrder ?: defaultSortOrder(podcast.feedType)
        return episodeDao.getNextUnplayedInPodcast(podcast.id, episode.pubDate, episode.id, order == SortOrder.NEWEST_FIRST)?.id
    }

    companion object {
        const val SAVE_INTERVAL_MS = 10_000L
        /** Voice boost gain in millibels (+6 dB). */
        const val VOICE_BOOST_MB = 600
    }
}
