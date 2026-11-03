// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.data.spotify

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.whiplash.music.domain.model.PlayableItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The Spotify import's text handling on Android's own regex engine (ICU),
 * which is stricter than the desktop JVM the unit tests run on: an unescaped
 * "]" passed every unit test and crashed the app on its first import.
 */
@RunWith(AndroidJUnit4::class)
class SpotifyOnDeviceTest {

    private fun c(id: String, title: String, artist: String) = MatchCandidate(PlayableItem.YoutubeTrack(id, title, artist, null, null, 0L))

    @Test fun matcherWorksOnDevice() {
        val target = SpotifyTrack("Kesariya (From \"Brahmastra\")", listOf("Pritam", "Arijit Singh"))
        assertEquals("k", SpotifyMatcher.best(target, listOf(c("x", "Kesariya [Slowed] {Lofi}", "Arijit Singh"), c("k", "Kesariya", "Arijit Singh")))?.candidate?.track?.id)
        assertNull(SpotifyMatcher.best(SpotifyTrack("Song - Live", listOf("A")), listOf(c("s", "Song (feat. B)", "A"))))
        assertEquals("तुम ही हो", SpotifyMatcher.normalize("तुम ही हो"))
        assertEquals("Kesariya Pritam", SpotifyMatcher.query(target))
    }

    @Test fun linksAndPagesParseOnDevice() {
        val link = SpotifyLink.parse("Listen: https://open.spotify.com/intl-de/playlist/37i9dQZF1DXcBWIGoYBM5M?si=1") as SpotifyLink.Collection
        assertEquals("37i9dQZF1DXcBWIGoYBM5M", link.id)
        assertEquals("https://spotify.link/abc", (SpotifyLink.parse("spotify.link/abc") as SpotifyLink.Short).url)
        val html = """<script id="__NEXT_DATA__" type="application/json">{"props":{"pageProps":{"state":{"data":{"entity":{"type":"playlist","name":"P","trackList":[{"title":"A","subtitle":"X,\u00a0Y","entityType":"track"}]}},"settings":{"session":{"accessToken":"T"}}}}}}</script>"""
        assertEquals(listOf("X", "Y"), SpotifyPages.parseEmbed(html).tracks.single().artists)
        assertEquals("a".repeat(64), SpotifyPages.queryHashIn(""""fetchPlaylist","query","${"a".repeat(64)}""""))
        assertNull(SpotifyPages.webPlayerScriptIn("<html></html>"))
    }
}
