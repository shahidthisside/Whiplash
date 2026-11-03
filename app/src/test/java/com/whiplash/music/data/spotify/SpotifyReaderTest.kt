// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.data.spotify

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** Fixtures are trimmed copies of real Spotify responses (3 Nov 2026), with the token replaced. */
class SpotifyReaderTest {

    private fun fixture(name: String) = javaClass.getResource("/spotify/$name")!!.readText()

    @Test fun `embed page gives name, songs, artists and token`() {
        val page = SpotifyPages.parseEmbed(fixture("embed_playlist.html"))
        assertEquals("Mega Hit Mix", page.name)
        assertEquals(SpotifyLink.Kind.PLAYLIST, page.kind)
        assertEquals(4, page.tracks.size)
        assertEquals(SpotifyTrack("Training Season", listOf("Dua Lipa")), page.tracks[0])
        assertEquals("TEST_TOKEN", page.token)
    }

    @Test fun `album embed splits co-credits`() {
        val page = SpotifyPages.parseEmbed(fixture("embed_album.html"))
        assertEquals(SpotifyLink.Kind.ALBUM, page.kind)
        assertEquals("Global Warming", page.name)
        assertEquals(listOf("Pitbull", "Sensato"), page.tracks[0].artists)
    }

    @Test fun `artist names with commas stay whole`() {
        assertEquals(listOf("Tyler, The Creator", "Kali Uchis"), SpotifyPages.splitArtists("Tyler, The Creator,\u00a0Kali Uchis"))
        assertEquals(listOf("Arijit Singh"), SpotifyPages.splitArtists("Arijit Singh"))
        assertEquals(emptyList<String>(), SpotifyPages.splitArtists(""))
    }

    @Test fun `missing playlist is not found`() {
        try {
            SpotifyPages.parseEmbed(fixture("embed_missing.html"))
            fail()
        } catch (_: SpotifyNotFoundException) { }
    }

    @Test fun `playlist page reads tracks, albums and total and skips local files`() {
        val page = SpotifyPages.parsePlaylistPage(fixture("pathfinder_page.json"))
        assertEquals(150, page.totalCount)
        assertEquals(4, page.itemsOnPage)
        assertEquals(3, page.tracks.size)
        assertEquals(SpotifyTrack("Clarity", listOf("Zedd", "Foxes"), "Clarity"), page.tracks[0])
    }

    @Test fun `retired query hash is recognised`() {
        try {
            SpotifyPages.parsePlaylistPage(fixture("pathfinder_unknown_query.json"))
            fail()
        } catch (_: UnknownQueryException) { }
    }

    @Test fun `query hash is found in the web player script`() {
        val hash = "a".repeat(64)
        assertEquals(hash, SpotifyPages.queryHashIn("""x=new aQ.l("fetchPlaylist","query","$hash",null),y"""))
        assertNull(SpotifyPages.queryHashIn("""new aQ.l("fetchPlaylistMetadata","query","$hash",null)"""))
        assertEquals(
            "https://open.spotifycdn.com/cdn/build/web-player/web-player.c263f3db.js",
            SpotifyPages.webPlayerScriptIn("""<script src="https://open.spotifycdn.com/cdn/build/web-player/web-player.c263f3db.js"></script>"""),
        )
    }

    // ── Reader, with HTTP answered from memory ─────────────────────────────

    private class FakeHttp(val answer: (String, Map<String, String>) -> SpotifyHttp.Reply) : SpotifyHttp {
        val urls = mutableListOf<String>()
        override suspend fun get(url: String, headers: Map<String, String>): SpotifyHttp.Reply {
            urls += url
            return answer(url, headers)
        }
    }

    private fun ok(body: String, url: String = "") = SpotifyHttp.Reply(200, body, url)

    /** An embed page listing [n] songs. */
    private fun embedWith(n: Int): String {
        val rows = (1..n).joinToString(",") { """{"title":"Song $it","subtitle":"Artist $it","entityType":"track"}""" }
        return """<script id="__NEXT_DATA__" type="application/json">{"props":{"pageProps":{"state":{"data":{"entity":{"type":"playlist","name":"Big","trackList":[$rows]}},"settings":{"session":{"accessToken":"TOK"}}}}}}</script>"""
    }

    private fun pageWith(from: Int, count: Int, total: Int): String {
        val items = (from until from + count).joinToString(",") {
            """{"itemV2":{"data":{"__typename":"Track","name":"Song ${it + 1}","artists":{"items":[{"profile":{"name":"Artist ${it + 1}"}}]}}}}"""
        }
        return """{"data":{"playlistV2":{"content":{"items":[$items],"totalCount":$total}}}}"""
    }

    private fun offsetOf(url: String) =
        Regex(""""offset":(\d+)""").find(java.net.URLDecoder.decode(url, "UTF-8"))!!.groupValues[1].toInt()

    @Test fun `short playlist needs one request`() = runTest {
        val http = FakeHttp { _, _ -> ok(fixture("embed_playlist.html")) }
        val c = SpotifyReader(http).read("https://open.spotify.com/playlist/37i9dQZF1DXbYM3nMM0oPk")
        assertEquals(4, c.tracks.size)
        assertFalse(c.isPartial)
        assertEquals(listOf("https://open.spotify.com/embed/playlist/37i9dQZF1DXbYM3nMM0oPk"), http.urls)
    }

    @Test fun `long playlist is paged past the embed's 100 with the anonymous token`() = runTest {
        var auth: String? = null
        val http = FakeHttp { url, headers ->
            if ("embed" in url) ok(embedWith(100))
            else { auth = headers["Authorization"]; val off = offsetOf(url); ok(pageWith(off, minOf(SpotifyReader.PAGE_SIZE, 950 - off), 950)) }
        }
        val c = SpotifyReader(http).read("spotify:playlist:37i9dQZF1DXbYM3nMM0oPk")
        assertEquals(950, c.tracks.size)
        assertEquals(950, c.totalCount)
        assertFalse(c.isPartial)
        assertEquals("Song 950", c.tracks.last().title)
        assertEquals("Bearer TOK", auth)
        assertEquals(1 + 3, http.urls.size) // embed + pages at 100, 500, 900
    }

    @Test fun `retired hashes fall through to the one in the web player`() = runTest {
        val fresh = "b".repeat(64)
        val http = FakeHttp { url, _ ->
            val u = java.net.URLDecoder.decode(url, "UTF-8")
            when {
                "embed" in url -> ok(embedWith(100))
                url == "https://open.spotify.com/" -> ok("""<script src="https://open.spotifycdn.com/cdn/build/web-player/web-player.abc123.js">""")
                url.endsWith(".js") -> ok("""new aQ.l("fetchPlaylist","query","$fresh",null)""")
                fresh in u -> ok(pageWith(100, 20, 120))
                else -> ok(fixture("pathfinder_unknown_query.json"))
            }
        }
        val c = SpotifyReader(http).read("spotify:playlist:37i9dQZF1DXbYM3nMM0oPk")
        assertEquals(120, c.tracks.size)
        assertFalse(c.isPartial)
    }

    @Test fun `paging failure keeps the first 100 and says so`() = runTest {
        val http = FakeHttp { url, _ -> if ("embed" in url) ok(embedWith(100)) else SpotifyHttp.Reply(401, "", url) }
        val c = SpotifyReader(http).read("spotify:playlist:37i9dQZF1DXbYM3nMM0oPk")
        assertEquals(100, c.tracks.size)
        assertTrue(c.isPartial)
    }

    @Test fun `short link is followed to the playlist`() = runTest {
        val http = FakeHttp { url, _ ->
            if ("spotify.link" in url) ok("", "https://open.spotify.com/playlist/37i9dQZF1DXbYM3nMM0oPk?si=q")
            else ok(fixture("embed_playlist.html"))
        }
        assertEquals("Mega Hit Mix", SpotifyReader(http).read("https://spotify.link/xYz123").name)
    }

    @Test fun `404 and bad links are errors, not empty playlists`() = runTest {
        try {
            SpotifyReader(FakeHttp { url, _ -> SpotifyHttp.Reply(404, "", url) }).read("spotify:playlist:37i9dQZF1DXbYM3nMM0oPk")
            fail()
        } catch (_: SpotifyNotFoundException) { }
        try {
            SpotifyReader(FakeHttp { url, _ -> ok("", url) }).read("https://example.com")
            fail()
        } catch (_: IllegalArgumentException) { }
    }
}
