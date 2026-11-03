// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.data.spotify

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpotifyLinkTest {

    private val id = "37i9dQZF1DXcBWIGoYBM5M"

    private fun collection(text: String) = SpotifyLink.parse(text) as SpotifyLink.Collection

    @Test fun `playlist links in every common form`() {
        listOf(
            "https://open.spotify.com/playlist/$id",
            "https://open.spotify.com/playlist/$id?si=abc123&pt=x",
            "open.spotify.com/playlist/$id",
            "https://open.spotify.com/intl-de/playlist/$id",
            "https://open.spotify.com/embed/playlist/$id",
            "http://play.spotify.com/playlist/$id",
            "spotify:playlist:$id",
            "  https://open.spotify.com/playlist/$id  ",
        ).forEach { link ->
            val c = collection(link)
            assertEquals(link, SpotifyLink.Kind.PLAYLIST, c.kind)
            assertEquals(link, id, c.id)
        }
    }

    @Test fun `album links`() {
        val c = collection("https://open.spotify.com/album/4aawyAB9vmqN3uQ7FjRGTy?si=1")
        assertEquals(SpotifyLink.Kind.ALBUM, c.kind)
        assertEquals("spotify:album:4aawyAB9vmqN3uQ7FjRGTy", c.uri)
    }

    @Test fun `link inside shared text`() {
        val c = collection("Check out Mega Hit Mix on Spotify! https://open.spotify.com/playlist/$id?si=z")
        assertEquals(id, c.id)
    }

    @Test fun `short share links are followed later`() {
        val s = SpotifyLink.parse("https://spotify.link/aBc12XyZ") as SpotifyLink.Short
        assertEquals("https://spotify.link/aBc12XyZ", s.url)
        assertEquals("https://spotify.link/aBc12XyZ", (SpotifyLink.parse("spotify.link/aBc12XyZ") as SpotifyLink.Short).url)
    }

    @Test fun `tracks, artists, wrong ids and other sites are refused`() {
        assertNull(SpotifyLink.parse("https://open.spotify.com/track/$id"))
        assertNull(SpotifyLink.parse("https://open.spotify.com/artist/$id"))
        assertNull(SpotifyLink.parse("https://open.spotify.com/playlist/short"))
        assertNull(SpotifyLink.parse("https://www.youtube.com/playlist?list=PL123"))
        assertNull(SpotifyLink.parse(""))
    }

    @Test fun `spotify text is recognised even when it can't be imported`() {
        assertTrue(SpotifyLink.looksLikeSpotify("https://open.spotify.com/track/$id"))
        assertTrue(SpotifyLink.looksLikeSpotify("spotify:user:me"))
        assertFalse(SpotifyLink.looksLikeSpotify("https://music.youtube.com/playlist?list=PL1"))
    }
}
