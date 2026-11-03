// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.data.spotify

import com.whiplash.music.innertube.InnerTubeClient
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.util.concurrent.TimeUnit

/**
 * Real Spotify and YouTube Music, for checking the import by hand. Skipped
 * unless the environment has WHIPLASH_LIVE=1:
 *
 *     WHIPLASH_LIVE=1 ./gradlew :app:testDebugUnitTest --tests '*SpotifyLiveCheck*' --rerun
 */
class SpotifyLiveCheck {

    private val links = (System.getenv("WHIPLASH_SPOTIFY_LINKS") ?: listOf(
        "https://open.spotify.com/playlist/37i9dQZF1DX5Ejj0EkURtP", // All Out 2010s, longer than the embed shows
        "https://open.spotify.com/playlist/37i9dQZF1DX0XUfTFmNBRM", // Hot Hits Hindi
        "https://open.spotify.com/album/4aawyAB9vmqN3uQ7FjRGTy",
    ).joinToString(",")).split(",")

    @Test fun importRealPlaylists() = runBlocking {
        assumeTrue(System.getenv("WHIPLASH_LIVE") == "1")
        val http = OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(20, TimeUnit.SECONDS).build()
        val innerTube = InnerTubeClient(http)
        val importer = SpotifyImporter(
            SpotifyReader(OkHttpSpotifyHttp(http)),
            searchSongs = { q -> innerTube.searchSongs(q).map { MatchCandidate(it.track, it.kind) } },
            searchVideos = { q -> innerTube.searchVideos(q).map { MatchCandidate(it.track, it.kind) } },
        )
        for (link in links) {
            val t0 = System.currentTimeMillis()
            val c = SpotifyReader(OkHttpSpotifyHttp(http)).read(link)
            val t1 = System.currentTimeMillis()
            val lines = java.util.Collections.synchronizedList(mutableListOf<String>())
            val (matched, unmatched) = importer.match(c.name, c.tracks, onDecided = { sp, yt ->
                lines += if (yt == null) "  - MISSED  ${sp.title} — ${sp.artistLine}" else "  + ${sp.title} — ${sp.artistLine}   =>   ${yt.title} — ${yt.artist}"
            })
            val t2 = System.currentTimeMillis()
            println("\n=== ${c.name} (${c.kind}): read ${c.tracks.size}/${c.totalCount} in ${t1 - t0} ms, matched ${matched.size}, missed ${unmatched.size} in ${t2 - t1} ms")
            lines.sorted().forEach(::println)
            assertTrue(c.tracks.isNotEmpty())
            assertTrue("matched too few in ${c.name}", matched.size >= c.tracks.size * 0.8)
        }
    }
}
