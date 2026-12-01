// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.data.spotify

import android.util.Log
import com.whiplash.music.domain.model.PlayableItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/** Where a Spotify import stands, for the progress shown while it runs. */
sealed interface SpotifyImportProgress {
    data object Reading : SpotifyImportProgress
    data class Matching(val name: String, val done: Int, val total: Int) : SpotifyImportProgress
}

/** A finished import: the YouTube Music songs found, in playlist order, and the ones that weren't. */
data class SpotifyImportResult(
    val collection: SpotifyCollection,
    val matched: List<PlayableItem.YoutubeTrack>,
    val unmatched: List<SpotifyTrack>,
    /** The closest songs found for each unmatched one (same order as [unmatched]), to offer instead. */
    val alternatives: List<List<SpotifyMatcher.Alternative>> = unmatched.map { emptyList() },
)

/**
 * Turns a Spotify link into YouTube Music songs: reads the playlist or album
 * ([SpotifyReader]), then looks each song up on YouTube Music several at a
 * time and keeps the result [SpotifyMatcher] accepts.
 *
 * A song first gets one search ("name version artist"). Only if that finds
 * nothing acceptable is a second, name-only search made, so most songs cost
 * a single request. Some songs aren't in YouTube Music's song catalogue at
 * all, only as the artist's official video, so a song still missing after
 * both is looked for among official videos as a last step. A search that fails on the network is retried once; if
 * every search fails, the import fails with a network error instead of
 * reporting every song as missing.
 */
class SpotifyImporter(
    private val reader: SpotifyReader,
    /** YouTube Music's Songs search; the main source. */
    private val searchSongs: suspend (String) -> List<MatchCandidate>,
    /** A second search (NewPipe) used when the first one throws. */
    private val fallbackSearch: (suspend (String) -> List<MatchCandidate>)? = null,
    /** YouTube Music's Videos search, for songs only uploaded as an official video. */
    private val searchVideos: (suspend (String) -> List<MatchCandidate>)? = null,
    private val parallelism: Int = PARALLEL_SEARCHES,
) {

    // Parsing and matching hundreds of songs is CPU work; keep it off the main thread.
    suspend fun import(link: String, onProgress: (SpotifyImportProgress) -> Unit = {}): SpotifyImportResult =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { importOnWorker(link, onProgress) }

    private suspend fun importOnWorker(link: String, onProgress: (SpotifyImportProgress) -> Unit): SpotifyImportResult {
        onProgress(SpotifyImportProgress.Reading)
        val collection = reader.read(link)
        if (collection.tracks.isEmpty()) return SpotifyImportResult(collection, emptyList(), emptyList())
        val alternatives = ConcurrentHashMap<SpotifyTrack, List<SpotifyMatcher.Alternative>>()
        val (matched, unmatched) = match(collection.name, collection.tracks, onProgress, onAlternatives = { t, a -> alternatives[t] = a })
        return SpotifyImportResult(collection, matched, unmatched, unmatched.map { alternatives[it].orEmpty() })
    }

    /** Matches [tracks] to YouTube Music; results keep the playlist's order, without repeats. */
    suspend fun match(
        name: String,
        tracks: List<SpotifyTrack>,
        onProgress: (SpotifyImportProgress) -> Unit = {},
        /** Each song's outcome as it's decided; for checking matches by hand. */
        onDecided: (SpotifyTrack, PlayableItem.YoutubeTrack?) -> Unit = { _, _ -> },
        /** For a song with no exact match: the closest songs the searches turned up. */
        onAlternatives: (SpotifyTrack, List<SpotifyMatcher.Alternative>) -> Unit = { _, _ -> },
    ): Pair<List<PlayableItem.YoutubeTrack>, List<SpotifyTrack>> = coroutineScope {
        val gate = Semaphore(parallelism)
        val done = AtomicInteger(0)
        val failures = AtomicInteger(0)
        // The same query twice in one playlist (a song listed twice) is asked once.
        val searches = ConcurrentHashMap<String, kotlinx.coroutines.Deferred<List<MatchCandidate>?>>()
        onProgress(SpotifyImportProgress.Matching(name, 0, tracks.size))

        suspend fun search(query: String): List<MatchCandidate>? =
            searches.computeIfAbsent(query) { q -> async { gate.withPermit { searchWithRetry(q) } } }.await()

        suspend fun videoSearch(query: String): List<MatchCandidate>? = gate.withPermit {
            try { searchVideos?.invoke(query) } catch (e: CancellationException) { throw e } catch (e: Exception) { null }
        }

        class Outcome(val hit: SpotifyMatcher.Match?, val answered: Boolean, val seen: List<MatchCandidate>)

        suspend fun matchOne(track: SpotifyTrack): Outcome {
            var hit: SpotifyMatcher.Match? = null
            var anyAnswer = false
            val seen = mutableListOf<MatchCandidate>()
            for (query in listOf(SpotifyMatcher.query(track), SpotifyMatcher.titleQuery(track)).distinct()) {
                val candidates = search(query) ?: continue
                anyAnswer = true
                seen += candidates
                hit = SpotifyMatcher.best(track, candidates)
                if (hit != null) break
            }
            if (hit == null && searchVideos != null) {
                val videos = videoSearch(SpotifyMatcher.query(track))
                if (videos != null) {
                    anyAnswer = true
                    seen += videos.filter { it.kind != com.whiplash.music.recommend.UploadKind.USER_VIDEO }
                    hit = SpotifyMatcher.best(track, videos.filter { it.kind == com.whiplash.music.recommend.UploadKind.OFFICIAL_VIDEO })
                }
            }
            return Outcome(hit, anyAnswer, seen)
        }

        val first = tracks.map { track ->
            async {
                matchOne(track).also { o ->
                    // Songs whose searches all failed are counted once they're retried below.
                    if (o.answered) onProgress(SpotifyImportProgress.Matching(name, done.incrementAndGet(), tracks.size))
                }
            }
        }.awaitAll()

        // A connection that dropped part way leaves songs with no answer at
        // all. They're searched once more, so they aren't listed as "not on
        // YouTube Music" when the search itself failed.
        val unanswered = tracks.indices.filter { !first[it].answered }
        if (unanswered.isNotEmpty() && unanswered.size < tracks.size) {
            delay(RETRY_DELAY_MS)
            unanswered.forEach { i -> listOf(SpotifyMatcher.query(tracks[i]), SpotifyMatcher.titleQuery(tracks[i])).forEach { searches.remove(it) } }
        }
        val outcomes = first.toMutableList()
        if (unanswered.size < tracks.size) {
            unanswered.map { i -> async { i to matchOne(tracks[i]) } }.awaitAll().forEach { (i, o) -> outcomes[i] = o }
        }
        val results = tracks.mapIndexed { i, track ->
            val o = outcomes[i]
            if (!o.answered) failures.incrementAndGet()
            if (!first[i].answered) onProgress(SpotifyImportProgress.Matching(name, done.incrementAndGet(), tracks.size))
            onDecided(track, o.hit?.candidate?.track)
            if (o.hit == null) onAlternatives(track, SpotifyMatcher.alternatives(track, o.seen))
            track to o.hit?.candidate?.track
        }

        // Still many songs with no answer: the connection is the problem, not
        // the songs. Failing lets the listener try again instead of saving a
        // playlist with most songs wrongly listed as missing.
        if (failures.get() * 2 > tracks.size && failures.get() < tracks.size) {
            throw IOException("YouTube Music search failed for ${failures.get()} of ${tracks.size} songs")
        }
        if (failures.get() == tracks.size) throw IOException("YouTube Music search failed for every song")
        val seen = HashSet<String>()
        val matched = results.mapNotNull { it.second }.filter { seen.add(it.id) }
        val unmatched = results.filter { it.second == null }.map { it.first }
        matched to unmatched
    }

    /** Candidates for [query], or null when the search couldn't be made at all. */
    private suspend fun searchWithRetry(query: String): List<MatchCandidate>? {
        repeat(2) { attempt ->
            try {
                return searchSongs(query)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Search failed (attempt ${attempt + 1}): ${e.javaClass.simpleName}")
                if (attempt == 0) delay(RETRY_DELAY_MS)
            }
        }
        val fallback = fallbackSearch ?: return null
        return try {
            fallback(query)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }

    companion object {
        private const val TAG = "SpotifyImporter"
        /** Searches in flight at once: fast for a long playlist without hammering YouTube Music. */
        const val PARALLEL_SEARCHES = 8
        private const val RETRY_DELAY_MS = 600L
    }
}
