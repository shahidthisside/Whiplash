// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.data.repository

import android.util.Log
import com.whiplash.music.data.local.dao.SearchCacheDao
import com.whiplash.music.data.local.dao.SearchHistoryDao
import com.whiplash.music.data.local.entity.SearchCacheEntity
import com.whiplash.music.data.local.entity.SearchHistoryEntity
import com.whiplash.music.domain.model.PlayableItem
import com.whiplash.music.domain.model.YoutubeArtistResult
import com.whiplash.music.domain.model.YoutubePlaylistResult
import com.whiplash.music.playback.provider.newpipe.YoutubeSearchProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

// Authored by S. Ansari for Whiplash; all rights reserved.
/**
 * Bridges [YoutubeSearchProvider], [SearchCacheDao], and [SearchHistoryDao]:
 * caches the most recent result set per query so a repeated search shows
 * results immediately while a fresh network search runs in the background
 * (section 53: "cache -> display immediately -> background refresh"), and
 * separately remembers submitted query strings as YouTube Music-style
 * "recent searches" for recall on the idle search screen.
 */
class YoutubeSearchRepository(
    private val searchProvider: YoutubeSearchProvider,
    private val searchCacheDao: SearchCacheDao,
    private val searchHistoryDao: SearchHistoryDao,
    /** YouTube Music's own suggestions, with songs and artists (null in tests). */
    private val musicSuggestions: (suspend (String) -> com.whiplash.music.domain.model.SearchSuggestions)? = null,
) {

    /** Most recently submitted search queries, newest first. */
    val recentSearches: Flow<List<String>> =
        searchHistoryDao.observeRecent().map { entries -> entries.map { it.query } }

    /**
     * Records [query] as a submitted search (YouTube Music-style recent
     * search history). Called when the user actually commits to a search
     * — pressing the keyboard's search action or getting a first result
     * back — not on every keystroke, so the list stays a meaningful
     * history rather than filling with partial typing.
     */
    suspend fun recordSearch(query: String) {
        val normalized = normalize(query)
        if (normalized.isEmpty()) return
        runCatching {
            searchHistoryDao.upsert(SearchHistoryEntity(query = normalized, searchedAtEpochMs = System.currentTimeMillis()))
        }.onFailure { Log.w(TAG, "Failed to record search history for '$normalized'", it) }
    }

    /** Removes a single entry from recent searches (the per-row "x" button). */
    suspend fun removeSearchHistoryEntry(query: String) {
        runCatching { searchHistoryDao.remove(normalize(query)) }
            .onFailure { Log.w(TAG, "Failed to remove search history entry '$query'", it) }
    }

    /** Clears all recent searches. */
    suspend fun clearSearchHistory() {
        runCatching { searchHistoryDao.clear() }
            .onFailure { Log.w(TAG, "Failed to clear search history", it) }
    }

    /**
     * Cached results for [query] if present and not older than [maxAgeMs], or null.
     * The default shows results up to a day old: callers show them at once
     * and still run a fresh [search], so an old list is only ever a stand-in.
     */
    suspend fun cachedResults(query: String, maxAgeMs: Long = DISPLAY_MAX_AGE_MS): List<PlayableItem.YoutubeTrack>? {
        val entry = runCatching { searchCacheDao.get(normalize(query)) }.getOrNull() ?: return null
        if (!SearchCacheAge.usable(entry.cachedAtEpochMs, System.currentTimeMillis(), maxAgeMs)) return null
        return runCatching { deserialize(entry.resultJson) }.getOrNull()
    }

    /** Runs a real search and caches the result set for next time. */
    suspend fun search(query: String): List<PlayableItem.YoutubeTrack> {
        val normalized = normalize(query)
        val results = searchProvider.search(normalized)
        runCatching {
            searchCacheDao.upsert(
                SearchCacheEntity(
                    query = normalized,
                    resultJson = serialize(results),
                    cachedAtEpochMs = System.currentTimeMillis(),
                ),
            )
        }.onFailure { Log.w(TAG, "Failed to cache search results for '$normalized'", it) }

        // Real storage leak this closes: the cache TTL was only ever applied
        // on the *read* side (cachedResults returns null past maxAge) — the
        // stale row itself was never deleted, and SearchCacheDao.pruneOlderThan
        // had no callers anywhere in the app. Every distinct query a user ever
        // typed therefore left a permanent row holding a full serialized JSON
        // result payload, and Settings > "Clear cache" only clears the audio
        // cache, so nothing ever reclaimed it. Pruning on write keeps the
        // table bounded to genuinely live entries without changing what any
        // read returns.
        runCatching {
            searchCacheDao.pruneOlderThan(System.currentTimeMillis() - DISPLAY_MAX_AGE_MS)
        }.onFailure { Log.w(TAG, "Failed to prune expired search cache entries", it) }
        return results
    }

    /** Real album search (section 32/37), not cached — album/artist/playlist results are lighter-weight and less frequently repeated than song searches. */
    suspend fun searchAlbums(query: String): List<YoutubePlaylistResult> = searchProvider.searchAlbums(normalize(query))

    /** Real playlist search (section 32/37). */
    suspend fun searchPlaylists(query: String): List<YoutubePlaylistResult> = searchProvider.searchPlaylists(normalize(query))

    /** Real artist search (section 32/37/40). */
    suspend fun searchArtists(query: String): List<YoutubeArtistResult> = searchProvider.searchArtists(normalize(query))

    /**
     * Starts a new paginated songs search session for [query] — powers
     * the Songs tab's real infinite scroll. Deliberately not cached:
     * unlike [search] (whose single first-page result set is cheap and
     * worth showing instantly on a repeated identical search), a
     * [com.whiplash.music.playback.provider.newpipe.PaginatedSearchSession]
     * holds a live, stateful NewPipeExtractor session tied to one search
     * — there is no meaningful "cached session" to reuse later, and the
     * first page it returns is exactly the same first page [search]
     * would return for the same query, so callers that want cache-first
     * behavior for the first page should still call [cachedResults]/
     * [search] for that, then start a session only once the user
     * actually scrolls for more.
     */
    fun startSongsSearch(query: String) = searchProvider.startSongsSearch(normalize(query))

    /** Starts a new paginated album search session — powers the Albums tab's infinite scroll (see [startSongsSearch]). */
    fun startAlbumsSearch(query: String) = searchProvider.startAlbumsSearch(normalize(query))

    /** Starts a new paginated playlist search session — powers the Playlists tab's infinite scroll (see [startSongsSearch]). */
    fun startPlaylistsSearch(query: String) = searchProvider.startPlaylistsSearch(normalize(query))

    /** Starts a new paginated artist search session — powers the Artists tab's infinite scroll (see [startSongsSearch]). */
    fun startArtistsSearch(query: String) = searchProvider.startArtistsSearch(normalize(query))

    /**
     * Real YouTube autocomplete suggestions for the raw, as-typed [query]
     * (deliberately not [normalize]d — a suggestions dropdown should
     * reflect exactly what the user is typing, not a lowercased version
     * of it).
     */
    suspend fun getSuggestions(query: String): List<String> = searchProvider.getSuggestions(query)

    /**
     * YouTube Music's suggestions for [query]: phrases plus songs, artists
     * and playlists with covers. Falls back to YouTube's plain phrases when
     * YouTube Music can't be read; a failure of both gives none.
     */
    suspend fun getRichSuggestions(query: String): com.whiplash.music.domain.model.SearchSuggestions {
        val rich = musicSuggestions?.let { fetch ->
            try {
                fetch(query)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("Search", "YouTube Music suggestions failed", e)
                null
            }
        }
        if (rich != null && (rich.queries.isNotEmpty() || rich.items.isNotEmpty())) return rich
        val plain = try {
            getSuggestions(query)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            emptyList()
        }
        return com.whiplash.music.domain.model.SearchSuggestions(queries = plain)
    }

    /** Imports a YouTube/YouTube Music playlist by URL (see [YoutubeSearchProvider.importPlaylist]) — not cached, a one-shot action rather than a repeatable search. */
    suspend fun importPlaylist(url: String): com.whiplash.music.playback.provider.newpipe.ImportedPlaylist =
        searchProvider.importPlaylist(url)

    private fun normalize(query: String): String = query.trim().lowercase()

    private fun serialize(results: List<PlayableItem.YoutubeTrack>): String = YoutubeTrackJson.encode(results)

    private fun deserialize(json: String): List<PlayableItem.YoutubeTrack> = YoutubeTrackJson.decode(json)

    companion object {
        private const val TAG = "YoutubeSearchRepository"

        /** Results younger than this are recent enough that searching again gains nothing. */
        const val FRESH_MAX_AGE_MS = 10 * 60_000L

        /** Results up to this old are shown while a fresh search runs; older rows are deleted. */
        const val DISPLAY_MAX_AGE_MS = 24 * 3_600_000L
    }
}

/** Age check for cached search results, kept apart so it can be tested. */
internal object SearchCacheAge {
    /** A row saved in the future (clock moved back) is treated as too old. */
    fun usable(cachedAtMs: Long, nowMs: Long, maxAgeMs: Long): Boolean {
        val age = nowMs - cachedAtMs
        return age in 0..maxAgeMs
    }
}
