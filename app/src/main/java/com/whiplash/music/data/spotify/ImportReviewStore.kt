// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.data.spotify

import com.whiplash.music.domain.model.PlayableItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** What a Spotify import couldn't match exactly, kept until the listener has dealt with it. */
data class SpotifyImportReport(
    val playlistId: Long,
    val playlistName: String,
    /** Up to four covers of the songs that came over, for the header. */
    val covers: List<String>,
    val imported: Int,
    /** Songs read from Spotify. */
    val read: Int,
    /** Each song not found on YouTube Music, with the closest songs that were. */
    val unmatched: List<UnmatchedSong>,
    /** Set when only this many of a longer playlist could be read. */
    val onlyFirst: Int?,
) {
    /** Songs still without anything in the playlist for them. */
    val pending: Int get() = unmatched.count { it.added == null }
}

/** A Spotify song with no exact match, and what could stand in for it. */
data class UnmatchedSong(
    val title: String,
    val artists: String,
    val suggestions: List<SuggestedSong>,
    /** Id of the suggestion the listener added, if any. */
    val added: String? = null,
)

data class SuggestedSong(val track: PlayableItem.YoutubeTrack, val difference: String)

/**
 * The open import reviews, one per imported playlist, saved to a small file
 * so closing the sheet (or the app) never loses the alternatives. A review
 * goes when the listener clears it or deletes its playlist.
 */
class ImportReviewStore(
    private val file: File?,
    private val addToPlaylist: suspend (playlistId: Long, track: PlayableItem.YoutubeTrack) -> Boolean,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Mutex()
    private val _reviews = MutableStateFlow<Map<Long, SpotifyImportReport>>(emptyMap())
    val reviews: StateFlow<Map<Long, SpotifyImportReport>> = _reviews

    /** Completes once the saved file has been read; writes wait for it so they can't overwrite unread reviews. */
    private val loaded = kotlinx.coroutines.CompletableDeferred<Unit>()

    /** Reviews removed before the saved file was read; they mustn't come back from it. */
    private val removedBeforeLoad: MutableSet<Long> = java.util.concurrent.ConcurrentHashMap.newKeySet()

    init {
        scope.launch {
            try {
                lock.withLock {
                    val saved = runCatching { file?.takeIf { it.exists() }?.readText()?.let(::decode) }.getOrNull().orEmpty()
                    // Anything put before the file was read is newer than the file.
                    _reviews.update { current -> saved.filterKeys { it !in removedBeforeLoad } + current }
                }
            } finally {
                loaded.complete(Unit)
            }
        }
    }

    fun put(report: SpotifyImportReport) = update { it + (report.playlistId to report) }

    fun remove(playlistId: Long) {
        if (!loaded.isCompleted) removedBeforeLoad += playlistId
        update { it - playlistId }
    }

    /** Adds [suggestion] to the review's playlist. True when it was added, false when it was already there. */
    suspend fun addSuggestion(playlistId: Long, song: UnmatchedSong, suggestion: SuggestedSong): Boolean {
        val added = addToPlaylist(playlistId, suggestion.track)
        update { all ->
            val r = all[playlistId] ?: return@update all
            all + (playlistId to r.copy(
                imported = r.imported + if (added) 1 else 0,
                unmatched = r.unmatched.map { if (it.title == song.title && it.artists == song.artists) it.copy(added = suggestion.track.id) else it },
            ))
        }
        return added
    }

    /** Adds the best suggestion for every song still missing one; how many were added. */
    suspend fun addAllSuggestions(playlistId: Long): Int {
        val r = _reviews.value[playlistId] ?: return 0
        var n = 0
        r.unmatched.filter { it.added == null && it.suggestions.isNotEmpty() }.forEach { song ->
            if (addSuggestion(playlistId, song, song.suggestions.first())) n++
        }
        return n
    }

    private fun update(change: (Map<Long, SpotifyImportReport>) -> Map<Long, SpotifyImportReport>) {
        _reviews.update(change)
        val f = file ?: return
        scope.launch {
            loaded.await()
            lock.withLock {
                runCatching {
                    // Written aside and swapped in, so a kill mid-write can't
                    // leave a half file that loses every review.
                    val tmp = java.io.File(f.path + ".tmp")
                    tmp.writeText(encode(_reviews.value))
                    if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f) }
                }
            }
        }
    }

    internal companion object {
        fun encode(all: Map<Long, SpotifyImportReport>): String = JSONArray().apply {
            all.values.forEach { r ->
                put(JSONObject()
                    .put("playlistId", r.playlistId).put("name", r.playlistName)
                    .put("covers", JSONArray(r.covers)).put("imported", r.imported).put("read", r.read)
                    .put("onlyFirst", r.onlyFirst ?: -1)
                    .put("unmatched", JSONArray().apply {
                        r.unmatched.forEach { u ->
                            put(JSONObject().put("title", u.title).put("artists", u.artists).put("added", u.added ?: "")
                                .put("suggestions", JSONArray().apply {
                                    u.suggestions.forEach { s ->
                                        val t = s.track
                                        put(JSONObject().put("id", t.id).put("title", t.title).put("artist", t.artist)
                                            .put("album", t.album ?: "").put("art", t.artworkUri ?: "").put("ms", t.durationMs)
                                            .put("difference", s.difference))
                                    }
                                }))
                        }
                    }))
            }
        }.toString()

        fun decode(text: String): Map<Long, SpotifyImportReport> {
            val arr = JSONArray(text)
            // One damaged entry is dropped on its own rather than losing every review.
            return (0 until arr.length()).mapNotNull { i -> runCatching { decodeOne(arr.getJSONObject(i)) }.getOrNull() }.toMap()
        }

        private fun decodeOne(o: JSONObject): Pair<Long, SpotifyImportReport> {
            return o.run {
                val unmatched = o.getJSONArray("unmatched").let { ua ->
                    (0 until ua.length()).map { ua.getJSONObject(it) }.map { u ->
                        val sa = u.getJSONArray("suggestions")
                        UnmatchedSong(
                            u.getString("title"), u.getString("artists"),
                            (0 until sa.length()).map { sa.getJSONObject(it) }.map { s ->
                                SuggestedSong(
                                    PlayableItem.YoutubeTrack(s.getString("id"), s.getString("title"), s.getString("artist"),
                                        s.optString("album").ifEmpty { null }, s.optString("art").ifEmpty { null }, s.optLong("ms")),
                                    s.getString("difference"),
                                )
                            },
                            u.optString("added").ifEmpty { null },
                        )
                    }
                }
                val covers = o.getJSONArray("covers").let { c -> (0 until c.length()).map { c.getString(it) } }
                val id = o.getLong("playlistId")
                id to SpotifyImportReport(id, o.getString("name"), covers, o.getInt("imported"), o.getInt("read"), unmatched,
                    o.optInt("onlyFirst", -1).takeIf { it >= 0 })
            }
        }
    }
}
