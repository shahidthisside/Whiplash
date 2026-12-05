// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music

import com.whiplash.music.data.spotify.SpotifyLink

/**
 * A link opened in Whiplash or shared to it from another app, and what the
 * app does with it.
 */
sealed interface SharedLink {
    /** A YouTube or YouTube Music song: played. */
    data class Song(val videoId: String) : SharedLink

    /** A YouTube or YouTube Music playlist or album: its page opens. */
    data class Collection(val url: String) : SharedLink

    /** A YouTube channel: the artist page opens. */
    data class Artist(val channelUrl: String) : SharedLink

    /** A Spotify playlist or album: the import sheet opens with it filled in. */
    data class Import(val url: String) : SharedLink

    /** A link Whiplash can't open; [message] says why. */
    data class Unsupported(val message: String) : SharedLink

    companion object {
        private val URL = Regex("""https?://[^\s<>"']+""", RegexOption.IGNORE_CASE)
        private val VIDEO_ID = Regex("[A-Za-z0-9_-]{11}")
        private val LIST_ID = Regex("[A-Za-z0-9_-]{10,}")
        private val CHANNEL_ID = Regex("UC[A-Za-z0-9_-]{22}")
        private val HANDLE = Regex("@[A-Za-z0-9._-]{3,}")
        private val STRAY_PERCENT = Regex("%(?![0-9A-Fa-f]{2})")

        private const val SPOTIFY_ONLY_COLLECTIONS = "Whiplash can import Spotify playlists and albums. Share one of those instead."
        private const val NOT_SUPPORTED = "Whiplash can't open this link"

        /**
         * Reads the first link in [text] (shared text is often "Listen to …
         * https://…"). Null when there's no link at all.
         */
        fun parse(text: String?): SharedLink? {
            if (text.isNullOrBlank()) return null
            val raw = URL.find(text)?.value?.trimEnd('.', ',', ')', '!', '?') ?: return null
            // A stray "%" (not followed by two hex digits) makes the link unreadable; read it as a literal %.
            val uri = runCatching { java.net.URI(raw.replace(STRAY_PERCENT, "%25")) }.getOrNull() ?: return Unsupported(NOT_SUPPORTED)
            val host = uri.host?.lowercase()?.removePrefix("www.")?.removePrefix("m.") ?: return Unsupported(NOT_SUPPORTED)
            val path = uri.rawPath.orEmpty()
            val query = queryParams(uri.rawQuery)

            when (host) {
                "youtu.be" -> return path.trim('/').substringBefore('/').takeIf(VIDEO_ID::matches)?.let(::Song)
                    ?: Unsupported(NOT_SUPPORTED)
                "youtube.com", "music.youtube.com" -> return youtube(host, path, query)
            }
            when (SpotifyLink.parse(raw)) {
                is SpotifyLink.Collection, is SpotifyLink.Short -> return Import(raw)
                null -> Unit
            }
            if (SpotifyLink.looksLikeSpotify(raw)) return Unsupported(SPOTIFY_ONLY_COLLECTIONS)
            return Unsupported(NOT_SUPPORTED)
        }

        private fun youtube(host: String, path: String, query: Map<String, String>): SharedLink {
            val segments = path.split('/').filter { it.isNotEmpty() }
            val first = segments.firstOrNull().orEmpty()
            // A song shared from inside a playlist also carries list=; the song is what was shared.
            query["v"]?.takeIf { first == "watch" && VIDEO_ID.matches(it) }?.let { return Song(it) }
            if (first in setOf("shorts", "live", "embed")) {
                segments.getOrNull(1)?.takeIf(VIDEO_ID::matches)?.let { return Song(it) }
            }
            // "watch?list=…" without a song is the playlist itself.
            if (first == "playlist" || (first == "watch" && query["v"] == null)) {
                query["list"]?.takeIf(LIST_ID::matches)?.let { list ->
                    val base = if (host == "music.youtube.com") "https://music.youtube.com" else "https://www.youtube.com"
                    return Collection("$base/playlist?list=$list")
                }
            }
            if (first == "channel") {
                segments.getOrNull(1)?.takeIf(CHANNEL_ID::matches)?.let { return Artist("https://www.youtube.com/channel/$it") }
            }
            if (HANDLE.matches(first)) return Artist("https://www.youtube.com/$first")
            return Unsupported(NOT_SUPPORTED)
        }

        private fun queryParams(raw: String?): Map<String, String> =
            raw.orEmpty().split('&').mapNotNull { part ->
                val key = part.substringBefore('=', "")
                if (key.isEmpty()) null else key to part.substringAfter('=').let { v -> runCatching { java.net.URLDecoder.decode(v, "UTF-8") }.getOrDefault(v) }
            }.toMap()
    }
}

/** Links waiting for the app's screen to handle them (set by MainActivity, read by the app UI). */
object IncomingLinks {
    val pending = kotlinx.coroutines.flow.MutableStateFlow<SharedLink?>(null)
}

/** The app icon's long-press shortcuts (res/xml/shortcuts.xml). */
enum class AppShortcut(val action: String) {
    SEARCH("com.whiplash.music.action.SEARCH"),
    SHUFFLE_DOWNLOADS("com.whiplash.music.action.SHUFFLE_DOWNLOADS"),
    RESUME("com.whiplash.music.action.RESUME"),
    ;

    companion object {
        fun from(action: String?): AppShortcut? = entries.firstOrNull { it.action == action }

        /** A shortcut the app was opened with, waiting for the screen to be ready. */
        val pending = kotlinx.coroutines.flow.MutableStateFlow<AppShortcut?>(null)
    }
}

/**
 * Finds a shared song's details: the saved copy if the song was seen before,
 * else YouTube Music (the song leads its own radio, with clean artist names),
 * else the video page.
 */
class SharedSongResolver(
    private val saved: suspend (String) -> com.whiplash.music.domain.model.PlayableItem.YoutubeTrack?,
    private val fromRadio: suspend (String) -> List<com.whiplash.music.domain.model.PlayableItem.YoutubeTrack>,
    private val fromVideoPage: suspend (String) -> com.whiplash.music.domain.model.PlayableItem.YoutubeTrack?,
) {
    suspend fun resolve(videoId: String): com.whiplash.music.domain.model.PlayableItem.YoutubeTrack? {
        attempt { saved(videoId) }?.let { return it }
        attempt { fromRadio(videoId).firstOrNull { it.id == videoId } }?.let { return it }
        return attempt { fromVideoPage(videoId) }
    }

    private suspend fun <T> attempt(block: suspend () -> T?): T? = try {
        kotlinx.coroutines.withTimeoutOrNull(STEP_TIMEOUT_MS) { block() }
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    private companion object {
        const val STEP_TIMEOUT_MS = 12_000L
    }
}
