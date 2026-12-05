// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.playback.provider.lrclib

import android.util.Log
import com.whiplash.music.data.lyrics.LyricsCandidate
import com.whiplash.music.data.lyrics.LyricsProvider
import com.whiplash.music.data.lyrics.LyricsQuery
import com.whiplash.music.data.lyrics.LyricsSourcePreference
import com.whiplash.music.domain.model.LrcParser
import com.whiplash.music.domain.model.LyricLine
import com.whiplash.music.domain.model.LyricsResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import com.whiplash.music.data.net.executeCancellable
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder

/**
 * Fetches real, live lyrics (plain or LRC-timestamp-synced) from
 * lrclib.net (CLAUDE.md section 20). LRCLIB is a free, open-source, public
 * lyrics database with no API key or registration required — it is not
 * scraped or reverse-engineered, and returns genuine user-contributed
 * lyrics rather than anything fabricated by this app. Only the track title
 * and artist name (already public search metadata, not local library or
 * account data) are sent, matching section 74's data-privacy rules.
 *
 * A track with no matching entry returns [LyricsResult.Unavailable] — a
 * real negative result, not a fake placeholder (section 20: "never
 * fabricate lyrics").
 */
class LrcLibProvider(
    client: OkHttpClient,
) : LyricsProvider {

    private val http = client.newBuilder().callTimeout(CALL_TIMEOUT_S, java.util.concurrent.TimeUnit.SECONDS).build()

    override val id = LyricsSourcePreference.LRCLIB.name
    override val displayName = "LRCLIB"
    override val supportsSync = true

    override suspend fun getLyrics(title: String, artist: String, durationMs: Long): LyricsResult =
        withContext(Dispatchers.IO) {
            // YouTube titles carry "(Official Video)", "(feat. X)" and similar,
            // which LRCLIB's exact lookup won't match, so the cleaned title and
            // first artist are tried next. Without a duration to pin the
            // version, a cleaned exact lookup could return the original of a
            // remix, so it's skipped and left to the checked search.
            val cleanTitle = LyricsQuery.cleanTitle(title)
            val cleanArtist = LyricsQuery.primaryArtist(artist).ifEmpty { artist }
            val cleaned = cleanTitle != title || cleanArtist != artist
            try {
                fetchByExactMatch(title, artist, durationMs)
                    ?: (if (cleaned && durationMs > 0) fetchByExactMatch(cleanTitle, cleanArtist, durationMs) else null)
                    ?: fetchBySearch(cleanTitle, cleanArtist, artist, durationMs)
                    ?: LyricsResult.Unavailable
            } catch (e: IOException) {
                Log.w(TAG, "Lyrics lookup failed for '$title' by '$artist': ${e.message}")
                LyricsResult.Error(e.message ?: "Network error")
            } catch (e: org.json.JSONException) {
                Log.w(TAG, "Lyrics response parsing failed for '$title' by '$artist': ${e.message}")
                LyricsResult.Error("Couldn't read lyrics response")
            }
        }

    /**
     * Rate-limited or a server fault says nothing about whether the song has
     * lyrics; reported as an error so it isn't remembered as "no lyrics".
     */
    private fun throwIfServerTrouble(code: Int) {
        if (code == 429 || code >= 500) throw IOException("LRCLIB: HTTP $code")
    }

    /** `/api/get` — an exact title+artist(+duration) lookup, LRCLIB's most accurate match mode. */
    private suspend fun fetchByExactMatch(title: String, artist: String, durationMs: Long): LyricsResult? {
        val urlBuilder = StringBuilder(BASE_URL)
            .append("/api/get?track_name=").append(encode(title))
            .append("&artist_name=").append(encode(artist))
        if (durationMs > 0) {
            urlBuilder.append("&duration=").append(durationMs / 1000)
        }
        val reply = fetch(urlBuilder.toString())
        if (reply.code == 404) return null
        throwIfServerTrouble(reply.code)
        val body = reply.body ?: return null
        if (reply.code !in 200..299) return null
        return parseTrackJson(JSONObject(body))
    }

    /**
     * `/api/search` — a looser fallback when the exact lookup finds nothing
     * (e.g. duration mismatch, or a YouTube title carrying a `(From "…")`
     * suffix the exact endpoint won't match).
     *
     * Real correctness bug this fixes: this used to return
     * `parseTrackJson(array.getJSONObject(0))` — the first result of a
     * *fuzzy* search, with no check that it actually corresponds to the
     * track being played. LRCLIB's search endpoint happily returns loosely
     * related songs, so whenever the exact lookup 404'd (which is common for
     * this app, because YouTube titles routinely carry extra suffixes) the
     * player could confidently display **a completely different song's
     * lyrics**, scrolling in sync, with nothing to indicate they were wrong.
     * That is worse than showing nothing and directly contradicts the
     * "lyrics are never fabricated / honest unavailable state" guarantee.
     *
     * Now every candidate must genuinely correspond on title, on artist
     * (when both sides declare one), and on duration within
     * [DURATION_TOLERANCE_SECONDS]; the closest surviving candidate wins and
     * if none survives this returns null, which surfaces the honest
     * [LyricsResult.Unavailable] instead.
     */
    private suspend fun fetchBySearch(title: String, searchArtist: String, artist: String, durationMs: Long): LyricsResult? {
        val array = searchArray(title, searchArtist) ?: return null
        if (array.length() == 0) return null
        // Matched against the full credit, so any one of several artists counts.
        val best = bestMatchingCandidate(array, title, artist, durationMs)
        if (best == null) {
            Log.w(TAG, "Discarded ${array.length()} lyrics search result(s) for '$title' by '$artist' — none matched")
            return null
        }
        return parseTrackJson(best)
    }

    /** `/api/search` by title and (when given) artist; null on a non-success reply. */
    private suspend fun searchArray(title: String, artist: String): JSONArray? {
        val url = buildString {
            append(BASE_URL).append("/api/search?track_name=").append(encode(title))
            if (artist.isNotBlank()) append("&artist_name=").append(encode(artist))
        }
        val reply = fetch(url)
        throwIfServerTrouble(reply.code)
        val body = reply.body ?: return null
        if (reply.code !in 200..299) return null
        return JSONArray(body)
    }

    /**
     * Search lyrics: every LRCLIB entry for [title] and [artist] that has
     * lyrics, synced ones first, for the listener to choose from. Unlike the
     * automatic lookup nothing is filtered by match, since the listener sees
     * each entry and decides. Throws [IOException] when LRCLIB can't be reached.
     */
    suspend fun search(title: String, artist: String): List<LyricsCandidate> = withContext(Dispatchers.IO) {
        if (title.isBlank()) return@withContext emptyList()
        val array = try {
            searchArray(title.trim(), artist.trim())
        } catch (e: org.json.JSONException) {
            throw IOException("Couldn't read lyrics response", e)
        } ?: throw IOException("LRCLIB search failed")
        parseCandidates(array)
    }

    /** Visible for testing. */
    internal fun parseCandidates(array: JSONArray): List<LyricsCandidate> {
        val out = ArrayList<LyricsCandidate>()
        for (index in 0 until array.length()) {
            val json = array.optJSONObject(index) ?: continue
            val result = parseTrackJson(json)
            if (result !is LyricsResult.Synced && result !is LyricsResult.Plain) continue
            out += LyricsCandidate(
                id = json.optLong("id"),
                title = json.optString("trackName"),
                artist = json.optString("artistName"),
                album = json.optString("albumName").takeIf { it.isNotBlank() && it != "null" },
                durationSec = json.optDouble("duration", -1.0).takeIf { it > 0.0 }?.let { kotlin.math.round(it).toLong() },
                result = result,
            )
        }
        // Stable sort: LRCLIB's own relevance order is kept within each group.
        return out.sortedByDescending { it.isSynced }
    }

    /**
     * Picks the search result that genuinely corresponds to the requested
     * track, or null if none does. Visible for testing.
     */
    internal fun bestMatchingCandidate(
        array: JSONArray,
        title: String,
        artist: String,
        durationMs: Long,
    ): JSONObject? {
        val wantTitle = normalizeForMatch(title)
        val wantArtists = splitArtists(artist)
        val wantSeconds = (durationMs / 1000).takeIf { durationMs > 0 }

        var best: JSONObject? = null
        var bestDeltaSeconds = Long.MAX_VALUE
        var bestIsExactTitle = false

        for (index in 0 until array.length()) {
            val candidate = array.optJSONObject(index) ?: continue
            val candidateTitle = normalizeForMatch(candidate.optString("trackName"))
            if (candidateTitle.isEmpty() || wantTitle.isEmpty()) continue
            if (!titlesCorrespond(wantTitle, candidateTitle)) continue

            val candidateArtists = splitArtists(candidate.optString("artistName"))
            if (wantArtists.isNotEmpty() && candidateArtists.isNotEmpty() &&
                !artistsCorrespond(wantArtists, candidateArtists)
            ) {
                continue
            }

            val candidateSeconds = candidate.optDouble("duration", -1.0)
                .takeIf { it > 0.0 }
                ?.toLong()
            val deltaSeconds = if (wantSeconds != null && candidateSeconds != null) {
                kotlin.math.abs(candidateSeconds - wantSeconds)
            } else {
                // No duration to compare on either side: allowed through on
                // title+artist alone, but ranked below anything that did
                // match on duration.
                DURATION_TOLERANCE_SECONDS
            }
            if (deltaSeconds > DURATION_TOLERANCE_SECONDS) continue

            // An exactly-matching title always beats a whole-word containment
            // match, however close the latter's duration happens to be.
            val isExactTitle = candidateTitle == wantTitle
            val betterThanBest = when {
                isExactTitle && !bestIsExactTitle -> true
                !isExactTitle && bestIsExactTitle -> false
                else -> deltaSeconds < bestDeltaSeconds
            }
            if (betterThanBest) {
                best = candidate
                bestDeltaSeconds = deltaSeconds
                bestIsExactTitle = isExactTitle
            }
        }
        return best
    }

    /**
     * Lowercases, drops parenthesised/bracketed qualifiers (`(From "Ikkis")`,
     * `[Official Video]`, `- Lyrical`) and strips punctuation, so the same
     * song titled slightly differently on YouTube and on LRCLIB still
     * matches.
     */
    private fun normalizeForMatch(raw: String): String = java.text.Normalizer
        .normalize(raw.lowercase(), java.text.Normalizer.Form.NFKD)
        .replace(LATIN_ACCENT_REGEX, "")
        .replace(PARENTHETICAL_REGEX, " ")
        .replace(NOISE_WORDS_REGEX, " ")
        .replace(NON_ALPHANUMERIC_REGEX, " ")
        .trim()
        .replace(WHITESPACE_RUN_REGEX, " ")

    /** Splits a possibly multi-artist credit ("A, B & C feat. D") into normalized names. */
    private fun splitArtists(raw: String): List<String> = raw
        .split(',', '&', '/', ';')
        .flatMap { it.split(" feat. ", " ft. ", " featuring ", ignoreCase = true) }
        .map { normalizeForMatch(it) }
        .filter { it.isNotEmpty() }

    /**
     * Whether two normalized titles refer to the same song.
     *
     * Exact equality always wins. Containment is allowed only because YouTube
     * titles routinely carry extra words the LRCLIB entry doesn't, but it is
     * deliberately restricted: the shorter title must be a whole-word run
     * inside the longer one AND be substantial enough to be meaningful on its
     * own. Without that restriction a short title matched any unrelated longer
     * title containing it as a substring — "Go" vs "Let It Go", "One" vs
     * "Someone", "Sun" vs "Sunflower" — which, once artist and duration
     * happened to be close, put the wrong song's lyrics on screen and
     * re-violated the "lyrics are never fabricated" guarantee this matching was
     * added to protect.
     */
    private fun titlesCorrespond(want: String, candidate: String): Boolean {
        if (want == candidate) return true
        val shorter = if (want.length <= candidate.length) want else candidate
        val longer = if (shorter === want) candidate else want
        if (shorter.length < MIN_SUBSTRING_TITLE_CHARS) return false
        // Whole-word containment only, so "go" can't match inside "goodbye"
        // and "one" can't match inside "someone".
        return longer == shorter ||
            longer.startsWith("$shorter ") ||
            longer.endsWith(" $shorter") ||
            longer.contains(" $shorter ")
    }

    /**
     * A YouTube track is often credited to several artists while LRCLIB
     * lists one, so sharing any single artist is enough to correspond.
     */
    private fun artistsCorrespond(want: List<String>, candidate: List<String>): Boolean =
        want.any { wanted ->
            candidate.any { found -> wanted == found || wanted.contains(found) || found.contains(wanted) }
        }

    private class Reply(val code: Int, val body: String?)

    /**
     * One request. Stops at once when the lookup is cancelled (the song
     * changed), and gives up after [CALL_TIMEOUT_S], so a stalled server
     * can't keep the lyrics screen loading.
     */
    private suspend fun fetch(url: String): Reply {
        val request = Request.Builder().url(url).header("User-Agent", USER_AGENT).build()
        return http.newCall(request).executeCancellable { Reply(it.code, it.body?.string()) }
    }

    private fun parseTrackJson(json: JSONObject): LyricsResult {
        val instrumental = json.optBoolean("instrumental", false)
        val syncedLyrics = json.optString("syncedLyrics", "").takeIf { it.isNotBlank() }
        val plainLyrics = json.optString("plainLyrics", "").takeIf { it.isNotBlank() }

        return when {
            syncedLyrics != null -> {
                val lines = parseLrc(syncedLyrics)
                if (lines.isNotEmpty()) {
                    LyricsResult.Synced(lines)
                } else {
                    plainLyrics?.let { LyricsResult.Plain(it) } ?: LyricsResult.Unavailable
                }
            }
            plainLyrics != null -> LyricsResult.Plain(plainLyrics)
            instrumental -> LyricsResult.Plain("(Instrumental — no lyrics)")
            else -> LyricsResult.Unavailable
        }
    }

    /** Standard and enhanced (word-timed) LRC, via the shared [LrcParser]. */
    private fun parseLrc(lrc: String): List<LyricLine> = LrcParser.parse(lrc)

    private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")

    companion object {
        private const val TAG = "LrcLibProvider"
        private const val BASE_URL = "https://lrclib.net"
        /** Longest any one LRCLIB request may take. */
        private const val CALL_TIMEOUT_S = 15L
        private val USER_AGENT = com.whiplash.music.domain.model.AppIdentity.userAgent(com.whiplash.music.BuildConfig.VERSION_NAME)

        /**
         * How far a candidate's duration may differ from the track being
         * played and still be considered the same song. Covers the routine
         * couple-of-seconds difference between a YouTube upload and a
         * studio release without letting an unrelated song through.
         */
        internal const val DURATION_TOLERANCE_SECONDS = 5L

        /**
         * Shortest a title may be and still be accepted as a whole-word
         * containment match rather than an exact one — see [titlesCorrespond].
         * Below this, a title carries too little information to distinguish the
         * real song from an unrelated one that merely contains the same word.
         */
        private const val MIN_SUBSTRING_TITLE_CHARS = 6

        private val PARENTHETICAL_REGEX = Regex("""[(\[][^)\]]*[)\]]""")
        private val NOISE_WORDS_REGEX =
            Regex("""\b(official|video|audio|lyrical|lyrics|full|song|hd|4k|remastered)\b""")
        // Letters of every script count (Hindi, Korean, Arabic titles), with
        // their vowel signs; only Latin accents are folded away above.
        private val NON_ALPHANUMERIC_REGEX = Regex("""[^\p{L}\p{M}\p{N}]+""")
        private val LATIN_ACCENT_REGEX = Regex("""[\u0300-\u036f]""")
        private val WHITESPACE_RUN_REGEX = Regex("""\s+""")
    }
}
