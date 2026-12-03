package com.steve.mcpodface.playback

/**
 * Where an episode was started from. It decides what plays after it (Settings › Up-Next Behaviour):
 * the rest of a playlist, the next episode of the podcast's feed, or Up Next.
 *
 * It travels with the play request as a string in the MediaItem's request extras ([KEY]), so the
 * service learns it however the request arrives. Requests without one (car, notification, voice,
 * resumption) are [UpNext].
 */
sealed interface PlayContext {
    /** Up Next, or anywhere that has no list of its own (Latest, search, the episode page). */
    data object UpNext : PlayContext

    data class Playlist(val playlistId: Long) : PlayContext

    data class Podcast(val podcastId: Long) : PlayContext

    fun encode(): String? = when (this) {
        UpNext -> null
        is Playlist -> "$PLAYLIST$playlistId"
        is Podcast -> "$PODCAST$podcastId"
    }

    companion object {
        /** The request-metadata extras key that carries [encode]. */
        const val KEY = "com.steve.mcpodface.playContext"
        private const val PLAYLIST = "playlist:"
        private const val PODCAST = "podcast:"

        fun decode(value: String?): PlayContext = when {
            value == null -> UpNext
            value.startsWith(PLAYLIST) -> value.removePrefix(PLAYLIST).toLongOrNull()?.let(::Playlist) ?: UpNext
            value.startsWith(PODCAST) -> value.removePrefix(PODCAST).toLongOrNull()?.let(::Podcast) ?: UpNext
            else -> UpNext
        }
    }
}
