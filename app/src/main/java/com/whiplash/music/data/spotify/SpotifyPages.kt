// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.data.spotify

import org.json.JSONArray
import org.json.JSONObject

/** One song of a Spotify playlist or album, as Spotify names it. */
data class SpotifyTrack(
    val title: String,
    val artists: List<String>,
    val album: String? = null,
) {
    val artistLine: String get() = artists.joinToString(", ")
}

/** A playlist or album read from Spotify. */
data class SpotifyCollection(
    val name: String,
    val kind: SpotifyLink.Kind,
    val tracks: List<SpotifyTrack>,
    /** How many songs Spotify says it has; more than [tracks] when only part of it could be read. */
    val totalCount: Int,
    /** True when a long playlist's songs past the first page couldn't be read, so its real length is unknown. */
    val truncated: Boolean = false,
) {
    val isPartial: Boolean get() = truncated || tracks.size < totalCount
}

/** The link works but Spotify has nothing public there: private, deleted or mistyped. */
class SpotifyNotFoundException(message: String) : Exception(message)

/** The embed page, as read from its `__NEXT_DATA__` JSON. */
internal data class EmbedPage(
    val name: String,
    val kind: SpotifyLink.Kind,
    val tracks: List<SpotifyTrack>,
    /** Anonymous web-player token the page hands out; lets the rest of a long playlist be read. */
    val token: String?,
    /** Rows on the page before episodes and blank rows were dropped; what paging must count. */
    val rawCount: Int = tracks.size,
)

/** One page of the web player's `fetchPlaylist` query. */
internal data class PlaylistPage(val tracks: List<SpotifyTrack>, val totalCount: Int, val itemsOnPage: Int)

/** The query hash is no longer known to Spotify; another one should be tried. */
internal class UnknownQueryException : Exception("PersistedQueryNotFound")

/**
 * Parsing for Spotify's pages. Plain functions over text, so they're tested
 * on saved copies of real responses.
 */
internal object SpotifyPages {

    /** The embed page lists this many songs at most. */
    const val EMBED_LIMIT = 100

    private val NEXT_DATA = Regex("""<script id="__NEXT_DATA__" type="application/json">(.*?)</script>""", RegexOption.DOT_MATCHES_ALL)

    // The embed separates credited artists with ",\u00a0", which keeps names
    // that contain a comma ("Tyler, The Creator") whole.
    private const val ARTIST_SEPARATOR = ",\u00a0"

    fun parseEmbed(html: String): EmbedPage {
        val data = NEXT_DATA.find(html)?.groupValues?.get(1)
            ?: throw IllegalStateException("Spotify page has no data block")
        val pageProps = JSONObject(data).optJSONObject("props")?.optJSONObject("pageProps")
            ?: throw IllegalStateException("Spotify page data has no pageProps")
        if (pageProps.optInt("status", 200) == 404) throw SpotifyNotFoundException("Spotify has no public playlist or album at this link")
        val state = pageProps.optJSONObject("state")
        val entity = state?.optJSONObject("data")?.optJSONObject("entity")
            ?: throw SpotifyNotFoundException("Spotify page has no playlist or album")
        val kind = if (entity.optString("type") == "album") SpotifyLink.Kind.ALBUM else SpotifyLink.Kind.PLAYLIST
        val rows = entity.optJSONArray("trackList").objects()
        val tracks = rows.mapNotNull { row ->
            if (row.optString("entityType", "track") != "track") return@mapNotNull null
            val title = row.optString("title").trim()
            if (title.isEmpty()) return@mapNotNull null
            SpotifyTrack(title, splitArtists(row.optString("subtitle")))
        }
        val name = entity.optString("name").ifBlank { entity.optString("title") }.trim()
        val token = state.optJSONObject("settings")?.optJSONObject("session")?.optString("accessToken")?.ifBlank { null }
        return EmbedPage(name, kind, tracks, token, rawCount = rows.size)
    }

    fun parsePlaylistPage(json: String): PlaylistPage {
        val root = JSONObject(json)
        val errors = root.optJSONArray("errors")
        if (errors != null && errors.objects().any { it.optString("message") == "PersistedQueryNotFound" }) throw UnknownQueryException()
        val content = root.optJSONObject("data")?.optJSONObject("playlistV2")?.optJSONObject("content")
            ?: throw IllegalStateException("fetchPlaylist answered without content")
        val items = content.optJSONArray("items").objects()
        val tracks = items.mapNotNull { item ->
            val data = item.optJSONObject("itemV2")?.optJSONObject("data") ?: return@mapNotNull null
            // Local files and podcast episodes have no counterpart to look for.
            if (data.optString("__typename") != "Track") return@mapNotNull null
            val title = data.optString("name").trim()
            if (title.isEmpty()) return@mapNotNull null
            val artists = data.optJSONObject("artists")?.optJSONArray("items").objects()
                .mapNotNull { it.optJSONObject("profile")?.optString("name")?.trim()?.ifEmpty { null } }
            SpotifyTrack(title, artists, data.optJSONObject("albumOfTrack")?.optString("name")?.ifBlank { null })
        }
        return PlaylistPage(tracks, content.optInt("totalCount", tracks.size), items.size)
    }

    /** The `fetchPlaylist` query hash declared in the web player's script, if it can be found there. */
    fun queryHashIn(script: String): String? =
        Regex(""""fetchPlaylist","query","([a-f0-9]{64})"""").find(script)?.groupValues?.get(1)

    /** The web player's main script, as linked from open.spotify.com. */
    fun webPlayerScriptIn(html: String): String? =
        Regex("""https://[a-z0-9.-]*spotifycdn\.com/cdn/build/web-player/web-player\.[a-f0-9]+\.js""").find(html)?.value

    internal fun splitArtists(subtitle: String): List<String> {
        val parts = if (ARTIST_SEPARATOR in subtitle) subtitle.split(ARTIST_SEPARATOR) else listOf(subtitle)
        return parts.map { it.trim() }.filter { it.isNotEmpty() }
    }

    private fun JSONArray?.objects(): List<JSONObject> =
        if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }
}
