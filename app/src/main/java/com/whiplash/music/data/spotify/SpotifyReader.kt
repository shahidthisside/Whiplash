// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.data.spotify

import com.whiplash.music.data.net.executeCancellable
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

/** The few HTTP GETs the reader makes, behind an interface so tests can answer them. */
interface SpotifyHttp {
    /** Body and status of a GET, after redirects; [finalUrl] is where the redirects ended. */
    data class Reply(val code: Int, val body: String, val finalUrl: String)

    suspend fun get(url: String, headers: Map<String, String> = emptyMap()): Reply
}

class OkHttpSpotifyHttp(private val client: OkHttpClient) : SpotifyHttp {
    override suspend fun get(url: String, headers: Map<String, String>): SpotifyHttp.Reply = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(url).header("User-Agent", SpotifyReader.USER_AGENT)
            .apply { headers.forEach { (k, v) -> header(k, v) } }
            .build()
        val call = client.newCall(request)
        call.timeout().timeout(CALL_TIMEOUT_S, TimeUnit.SECONDS)
        call.executeCancellable { r -> SpotifyHttp.Reply(r.code, r.body.string(), r.request.url.toString()) }
    }

    private companion object {
        const val CALL_TIMEOUT_S = 25L
    }
}

/**
 * Reads a public Spotify playlist or album from its link, with no Spotify
 * account.
 *
 * 1. The embed player page (what websites show a playlist in) is public and
 *    carries the name and the first [SpotifyPages.EMBED_LIMIT] songs in its
 *    page data, plus an anonymous web-player token.
 * 2. For a longer playlist, that token reads the rest through the web
 *    player's own `fetchPlaylist` query, a few hundred songs per request.
 *    The query is named by a hash the web player declares; known hashes are
 *    tried first, and if Spotify has retired them all, the current one is
 *    read from the web player's script.
 *
 * If step 2 fails for any reason, the songs from step 1 are kept and the
 * result says how many more there were when that's known.
 */
class SpotifyReader(private val http: SpotifyHttp) {

    private val hashLock = Mutex()
    @Volatile private var discoveredHash: String? = null
    /** The hash that answered last, tried first next time. */
    @Volatile private var workingHash: String? = null

    suspend fun read(text: String): SpotifyCollection {
        val link = resolve(SpotifyLink.parse(text) ?: throw IllegalArgumentException("Not a Spotify playlist or album link"))
        val reply = http.get("https://open.spotify.com/embed/${link.kind.path}/${link.id}")
        if (reply.code == 404) throw SpotifyNotFoundException("Spotify has no public playlist or album at this link")
        if (reply.code !in 200..299) throw IOException("Spotify embed: HTTP ${reply.code}")
        val embed = SpotifyPages.parseEmbed(reply.body)
        val name = embed.name.ifBlank { if (embed.kind == SpotifyLink.Kind.ALBUM) "Spotify album" else "Spotify playlist" }

        if (embed.kind != SpotifyLink.Kind.PLAYLIST || embed.rawCount < SpotifyPages.EMBED_LIMIT || embed.token == null) {
            // A full first page with no way to read further: say the import is partial.
            val cut = embed.kind == SpotifyLink.Kind.PLAYLIST && embed.rawCount >= SpotifyPages.EMBED_LIMIT
            return SpotifyCollection(name, embed.kind, embed.tracks, embed.tracks.size, truncated = cut)
        }
        return try {
            val (rest, total) = readRest(link, embed.token, offset = embed.rawCount)
            SpotifyCollection(name, embed.kind, embed.tracks + rest, maxOf(total, embed.tracks.size + rest.size))
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            Log.w(TAG, "Couldn't read past the first ${embed.tracks.size} songs: ${e.message}")
            SpotifyCollection(name, embed.kind, embed.tracks, embed.tracks.size, truncated = true)
        }
    }

    private suspend fun resolve(link: SpotifyLink): SpotifyLink.Collection = when (link) {
        is SpotifyLink.Collection -> link
        is SpotifyLink.Short -> {
            val landed = http.get(link.url).finalUrl
            SpotifyLink.parse(landed) as? SpotifyLink.Collection
                ?: throw IllegalArgumentException("That Spotify link isn't a playlist or album")
        }
    }

    /** Songs from [offset] to the end, and the playlist's full length. */
    private suspend fun readRest(link: SpotifyLink.Collection, token: String, offset: Int): Pair<List<SpotifyTrack>, Int> {
        val out = mutableListOf<SpotifyTrack>()
        var at = offset
        var total = Int.MAX_VALUE
        while (at < total && at < MAX_TRACKS) {
            val page = fetchPage(link, token, at)
            total = page.totalCount
            out += page.tracks
            if (page.itemsOnPage == 0) break
            at += page.itemsOnPage
        }
        return out to (if (total == Int.MAX_VALUE) offset + out.size else total)
    }

    private suspend fun fetchPage(link: SpotifyLink.Collection, token: String, offset: Int): PlaylistPage {
        val tried = mutableSetOf<String>()
        for (hash in listOfNotNull(workingHash) + KNOWN_HASHES + listOfNotNull(discoveredHash)) {
            if (!tried.add(hash)) continue
            try { return query(link, token, offset, hash).also { workingHash = hash } } catch (_: UnknownQueryException) { }
        }
        val fresh = discoverHash()?.takeIf { it !in tried } ?: throw IOException("No working fetchPlaylist query")
        return query(link, token, offset, fresh).also { workingHash = fresh }
    }

    private suspend fun query(link: SpotifyLink.Collection, token: String, offset: Int, hash: String): PlaylistPage {
        val variables = """{"uri":"${link.uri}","offset":$offset,"limit":$PAGE_SIZE,"enableWatchFeedEntrypoint":false}"""
        val extensions = """{"persistedQuery":{"version":1,"sha256Hash":"$hash"}}"""
        val url = PATHFINDER.toHttpUrl().newBuilder()
            .addQueryParameter("operationName", "fetchPlaylist")
            .addQueryParameter("variables", variables)
            .addQueryParameter("extensions", extensions)
            .build().toString()
        val reply = http.get(url, mapOf("Authorization" to "Bearer $token", "App-Platform" to "WebPlayer", "Accept" to "application/json"))
        if (reply.code !in 200..299) throw IOException("fetchPlaylist: HTTP ${reply.code}")
        return SpotifyPages.parsePlaylistPage(reply.body)
    }

    /** Reads the current query hash from the web player's script; once per run of the app. */
    private suspend fun discoverHash(): String? = hashLock.withLock {
        discoveredHash?.let { return@withLock it }
        runCatching {
            val script = SpotifyPages.webPlayerScriptIn(http.get("https://open.spotify.com/").body) ?: return@runCatching null
            SpotifyPages.queryHashIn(http.get(script).body)
        }.getOrNull()?.also { discoveredHash = it }
    }

    companion object {
        private const val TAG = "SpotifyReader"
        const val USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Safari/537.36"
        private const val PATHFINDER = "https://api-partner.spotify.com/pathfinder/v1/query"
        /** Songs per `fetchPlaylist` request (Spotify answers up to 1,000; this keeps replies small). */
        internal const val PAGE_SIZE = 400
        /** Stops a runaway loop; far longer than any playlist anyone imports. */
        private const val MAX_TRACKS = 10_000
        /**
         * `fetchPlaylist` hashes that worked on 3 Nov 2026: the lighter, older
         * one first (about a fifth of the reply size), then the one the web
         * player currently declares.
         */
        internal val KNOWN_HASHES = listOf(
            "19ff1327c29e99c208c86d7a9d8f1929cfdf3d3202a0ff4253c821f1901aa94d",
            "21ea11a6ac75a5f3e01fd365d29c18e0a4a8b7dc09f89bbb5d73910190c6acaf",
        )
    }
}
