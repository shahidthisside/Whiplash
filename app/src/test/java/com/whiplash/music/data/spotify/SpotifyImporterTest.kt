// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.data.spotify

import com.whiplash.music.domain.model.PlayableItem
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger

class SpotifyImporterTest {

    private fun yt(id: String, title: String, artist: String) = MatchCandidate(PlayableItem.YoutubeTrack(id, title, artist, null, null, 0L))

    private val reader = SpotifyReader(object : SpotifyHttp {
        override suspend fun get(url: String, headers: Map<String, String>) = SpotifyHttp.Reply(200, "", url)
    })

    /** A search that answers "<name> <artist>" with that song, and anything else with nothing. */
    private val catalogue = mapOf(
        "Song 1 Artist 1" to listOf(yt("v1", "Song 1", "Artist 1")),
        "Song 2 Artist 2" to listOf(yt("v2", "Song 2 (Live)", "Artist 2")),
        "Song 2" to listOf(yt("v2b", "Song 2", "Artist 2")),
        "Song 3 Artist 3" to listOf(yt("v3", "Song 3", "Artist 3")),
    )

    @Test fun `songs keep playlist order, misses are listed, and the wider search is tried`() = runTest {
        val tracks = listOf(
            SpotifyTrack("Song 3", listOf("Artist 3")),
            SpotifyTrack("Song 1", listOf("Artist 1")),
            SpotifyTrack("Missing", listOf("Nobody")),
            SpotifyTrack("Song 2", listOf("Artist 2")),
        )
        val progress = mutableListOf<Int>()
        val importer = SpotifyImporter(reader, { q -> catalogue[q].orEmpty() })
        val (matched, unmatched) = importer.match("P", tracks, onProgress = { if (it is SpotifyImportProgress.Matching) progress += it.done })
        assertEquals(listOf("v3", "v1", "v2b"), matched.map { it.id })
        assertEquals(listOf("Missing"), unmatched.map { it.title })
        assertEquals(listOf(0, 1, 2, 3, 4), progress.sorted())
    }

    @Test fun `a song listed twice is searched once and added once`() = runTest {
        val calls = AtomicInteger()
        val importer = SpotifyImporter(reader, { q -> calls.incrementAndGet(); catalogue[q].orEmpty() })
        val track = SpotifyTrack("Song 1", listOf("Artist 1"))
        val (matched, _) = importer.match("P", listOf(track, track))
        assertEquals(listOf("v1"), matched.map { it.id })
        assertEquals(1, calls.get())
    }

    @Test fun `searches run in parallel up to the limit`() = runTest {
        val running = AtomicInteger()
        var peak = 0
        val importer = SpotifyImporter(reader, { q ->
            peak = maxOf(peak, running.incrementAndGet())
            delay(50)
            running.decrementAndGet()
            listOf(yt(q, q.substringBeforeLast(" Artist"), "Artist"))
        }, parallelism = 4)
        val tracks = (1..20).map { SpotifyTrack("Song $it", listOf("Artist")) }
        val (matched, _) = importer.match("P", tracks)
        assertEquals(20, matched.size)
        assertEquals(4, peak)
    }

    @Test fun `a failed search is retried, then the fallback is asked`() = runTest {
        var first = 0
        val importer = SpotifyImporter(
            reader,
            searchSongs = { q -> if (first++ == 0) throw IOException("blip") else catalogue[q].orEmpty() },
        )
        assertEquals(listOf("v1"), importer.match("P", listOf(SpotifyTrack("Song 1", listOf("Artist 1")))).first.map { it.id })

        val withFallback = SpotifyImporter(reader, searchSongs = { throw IOException("down") }, fallbackSearch = { q -> catalogue[q].orEmpty() })
        assertEquals(listOf("v1"), withFallback.match("P", listOf(SpotifyTrack("Song 1", listOf("Artist 1")))).first.map { it.id })
    }

    @Test fun `a song only uploaded as an official video is found among videos`() = runTest {
        val video = MatchCandidate(PlayableItem.YoutubeTrack("omv", "Hotline Bling", "Drake", null, null, 0L), com.whiplash.music.recommend.UploadKind.OFFICIAL_VIDEO)
        val fan = MatchCandidate(PlayableItem.YoutubeTrack("ugc", "Hotline Bling", "Drake", null, null, 0L), com.whiplash.music.recommend.UploadKind.USER_VIDEO)
        val importer = SpotifyImporter(reader, searchSongs = { emptyList() }, searchVideos = { listOf(fan, video) })
        assertEquals(listOf("omv"), importer.match("P", listOf(SpotifyTrack("Hotline Bling", listOf("Drake")))).first.map { it.id })
        val onlyFan = SpotifyImporter(reader, searchSongs = { emptyList() }, searchVideos = { listOf(fan) })
        assertEquals(1, onlyFan.match("P", listOf(SpotifyTrack("Hotline Bling", listOf("Drake")))).second.size)
    }

    @Test fun `import keeps the closest songs for each miss`() = runTest {
        val http = object : SpotifyHttp {
            override suspend fun get(url: String, headers: Map<String, String>) = SpotifyHttp.Reply(
                200,
                """<script id="__NEXT_DATA__" type="application/json">{"props":{"pageProps":{"state":{"data":{"entity":{"type":"playlist","name":"P","trackList":[{"title":"Song 1","subtitle":"Artist 1"},{"title":"Song 9 - Live","subtitle":"Artist 9"}]}},"settings":{"session":{}}}}}}</script>""",
                url,
            )
        }
        val importer = SpotifyImporter(SpotifyReader(http), { q ->
            catalogue[q] ?: if (q.startsWith("Song 9")) listOf(yt("s9", "Song 9", "Artist 9")) else emptyList()
        })
        val r = importer.import("spotify:playlist:37i9dQZF1DXbYM3nMM0oPk")
        assertEquals(listOf("v1"), r.matched.map { it.id })
        assertEquals(listOf("Song 9 - Live"), r.unmatched.map { it.title })
        assertEquals(listOf("s9"), r.alternatives.single().map { it.track.id })
    }

    @Test fun `no connection at all is an error, not a playlist of misses`() = runTest {
        val importer = SpotifyImporter(reader, searchSongs = { throw IOException("offline") })
        try {
            importer.match("P", listOf(SpotifyTrack("Song 1", listOf("Artist 1"))))
            fail()
        } catch (e: IOException) {
            assertTrue(e.message!!.contains("every song"))
        }
    }

    @Test fun `songs whose search failed mid-import are searched again`() = runTest {
        val tracks = listOf(SpotifyTrack("Song 1", listOf("Artist 1")), SpotifyTrack("Song 3", listOf("Artist 3")), SpotifyTrack("Missing", listOf("Nobody")))
        val failedOnce = HashSet<String>()
        // "Song 3" fails the first time (both tries and both queries), then works.
        val importer = SpotifyImporter(reader, searchSongs = { q ->
            if (q.startsWith("Song 3") && failedOnce.size < 4) { failedOnce += q + failedOnce.size; throw IOException("drop") }
            catalogue[q].orEmpty()
        })
        val (matched, unmatched) = importer.match("P", tracks)
        assertEquals(listOf("v1", "v3"), matched.map { it.id })
        assertEquals(listOf("Missing"), unmatched.map { it.title })
    }

    @Test fun `most searches failing is a connection error, not a playlist of misses`() = runTest {
        val tracks = listOf(SpotifyTrack("Song 1", listOf("Artist 1")), SpotifyTrack("Song 2", listOf("Artist 2")), SpotifyTrack("Song 3", listOf("Artist 3")))
        val importer = SpotifyImporter(reader, searchSongs = { q -> if (q.startsWith("Song 1")) catalogue[q].orEmpty() else throw IOException("down") })
        try {
            importer.match("P", tracks)
            fail()
        } catch (e: IOException) {
            assertTrue(e.message.orEmpty().contains("2 of 3"))
        }
    }
}
