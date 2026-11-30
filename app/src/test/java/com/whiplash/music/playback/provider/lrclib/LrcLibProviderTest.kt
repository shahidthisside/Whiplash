// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.playback.provider.lrclib

import com.whiplash.music.data.lyrics.LyricsCandidate
import com.whiplash.music.domain.model.LyricsResult
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class LrcLibProviderTest {

    private val requests = mutableListOf<okhttp3.HttpUrl>()

    /** Answers each request with [reply] for its URL: (code, body). */
    private fun provider(reply: (okhttp3.HttpUrl) -> Pair<Int, String>) = LrcLibProvider(
        OkHttpClient.Builder().addInterceptor { chain ->
            val url = chain.request().url
            requests += url
            val (code, body) = reply(url)
            Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(code)
                .message("x")
                .body(body.toResponseBody("application/json".toMediaType()))
                .build()
        }.build(),
    )

    private val track = """{"id":1,"trackName":"Zumba He Zumba Ha","artistName":"Dj Mam's","duration":193,"syncedLyrics":"[00:02.30] Oye mi gente","plainLyrics":"Oye mi gente"}"""

    private val rawTitle = "Zumba He Zumba Ha (remix 2012) (feat. Jessy Matador & Luis Guisao)"

    @Test
    fun `exact lookup falls back to the cleaned title before searching`() = runTest {
        val p = provider { url ->
            if (url.encodedPath == "/api/get" && url.queryParameter("track_name") == "Zumba He Zumba Ha") 200 to track else 404 to "{}"
        }
        val r = p.getLyrics(rawTitle, "Dj Mam's", 193_000)
        assertTrue(r is LyricsResult.Synced)
        assertEquals(listOf("/api/get", "/api/get"), requests.map { it.encodedPath })
        assertEquals("193", requests[1].queryParameter("duration"))
    }

    @Test
    fun `without a duration the cleaned exact lookup is skipped and the search is checked`() = runTest {
        val p = provider { url ->
            when (url.encodedPath) {
                "/api/search" -> 200 to "[$track]"
                else -> 404 to "{}"
            }
        }
        val r = p.getLyrics(rawTitle, "Dj Mam's, Jessy Matador", 0)
        assertTrue(r is LyricsResult.Synced)
        assertEquals(listOf("/api/get", "/api/search"), requests.map { it.encodedPath })
        assertEquals("Zumba He Zumba Ha", requests[1].queryParameter("track_name"))
        assertEquals("Dj Mam's", requests[1].queryParameter("artist_name"))
    }

    @Test
    fun `a search hit for another song is still rejected`() = runTest {
        val other = """{"id":2,"trackName":"Something Else","artistName":"Dj Mam's","duration":193,"plainLyrics":"x"}"""
        val p = provider { url -> if (url.encodedPath == "/api/search") 200 to "[$other]" else 404 to "{}" }
        assertEquals(LyricsResult.Unavailable, p.getLyrics(rawTitle, "Dj Mam's", 193_000))
    }

    @Test
    fun `a clean title is looked up exactly once`() = runTest {
        val p = provider { url -> if (url.encodedPath == "/api/get") 200 to track else 404 to "[]" }
        p.getLyrics("Zumba He Zumba Ha", "Dj Mam's", 193_000)
        assertEquals(1, requests.size)
    }

    @Test
    fun `search lists entries with lyrics, synced first, and leaves out the artist when blank`() = runTest {
        val plainOnly = """{"id":3,"trackName":"Yellow","artistName":"Coldplay","albumName":"Parachutes","duration":266.4,"plainLyrics":"Look at the stars"}"""
        val empty = """{"id":4,"trackName":"Yellow","artistName":"Coldplay","duration":266,"instrumental":false}"""
        val synced = """{"id":5,"trackName":"Yellow","artistName":"Coldplay","albumName":null,"duration":269,"syncedLyrics":"[00:01.00] Look"}"""
        val p = provider { 200 to "[$plainOnly,$empty,$synced]" }
        val found = p.search(" Yellow ", "")
        assertEquals(listOf(5L, 3L), found.map(LyricsCandidate::id))
        assertEquals(null, found[0].album)
        assertEquals("Parachutes", found[1].album)
        assertEquals(266L, found[1].durationSec)
        assertEquals("Yellow", requests.single().queryParameter("track_name"))
        assertEquals(null, requests.single().queryParameter("artist_name"))
    }

    @Test(expected = IOException::class)
    fun `search reports a server error instead of an empty list`() = runTest {
        provider { 503 to "" }.search("Yellow", "Coldplay")
    }

    @Test
    fun `candidate details skip what LRCLIB doesn't have`() {
        val c = LyricsCandidate(1, "Yellow", "Coldplay", "Parachutes", 266, LyricsResult.Plain("x"))
        assertEquals("Coldplay · Parachutes · 4:26", com.whiplash.music.ui.player.candidateDetails(c))
        assertEquals("Coldplay", com.whiplash.music.ui.player.candidateDetails(c.copy(album = null, durationSec = null)))
    }
}
