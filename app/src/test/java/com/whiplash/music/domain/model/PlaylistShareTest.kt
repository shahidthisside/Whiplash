// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.domain.model

import com.whiplash.music.data.repository.PlaylistSourceStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaylistShareTest {

    private fun yt(id: String, title: String = "Song $id", artist: String = "Artist") = PlayableItem.YoutubeTrack(id, title, artist, null, null, 0L)
    private val local = PlayableItem.LocalTrack(
        id = "local1", title = "My Recording", artist = "", album = null, artworkUri = null, durationMs = 0L, mediaStoreUri = "content://x",
    )

    @Test fun `youtube link plays the online songs and skips local files`() {
        assertEquals(
            "https://www.youtube.com/watch_videos?video_ids=a,b",
            PlaylistShare.youtubeLink(listOf(yt("a"), local, yt("b"), yt("a"))),
        )
        assertNull(PlaylistShare.youtubeLink(listOf(local)))
    }

    @Test fun `long playlists link the first 50 and say how many are left out`() {
        val tracks = (1..73).map { yt("v$it") }
        val link = PlaylistShare.youtubeLink(tracks)!!
        assertEquals(50, link.substringAfter("=").split(",").size)
        assertEquals(23, PlaylistShare.leftOutOfLink(tracks))
        assertEquals(0, PlaylistShare.leftOutOfLink(tracks.take(10)))
    }

    @Test fun `song list numbers songs, links online ones and names the original`() {
        val text = PlaylistShare.songList("Road Trip", listOf(yt("a", "Levitating", "Dua Lipa"), local), "https://open.spotify.com/playlist/x")
        assertTrue(text.startsWith("Road Trip · 2 songs\nOriginal: https://open.spotify.com/playlist/x"))
        assertTrue("1. Levitating — Dua Lipa\n   https://music.youtube.com/watch?v=a" in text)
        assertTrue("2. My Recording\n" in text)
        assertTrue(text.endsWith("Shared from Whiplash"))
    }

    @Test fun `imported links are recognised however they're pasted`() {
        val store = PlaylistSourceStore(null)
        store.record(5L, "https://open.spotify.com/playlist/37i9dQZF1DX0XUfTFmNBRM?si=abc")
        assertEquals(5L, store.importedFrom("Listen on Spotify: https://open.spotify.com/playlist/37i9dQZF1DX0XUfTFmNBRM?si=other"))
        assertEquals(5L, store.importedFrom("spotify:playlist:37i9dQZF1DX0XUfTFmNBRM"))
        assertNull(store.importedFrom("https://open.spotify.com/album/37i9dQZF1DX0XUfTFmNBRM"))
        store.record(6L, "https://music.youtube.com/playlist?list=PL4fGSI1pDJn6puJdseH2Rt9sMvt9E2M4i&si=1")
        assertEquals(6L, store.importedFrom("https://www.youtube.com/playlist?list=PL4fGSI1pDJn6puJdseH2Rt9sMvt9E2M4i"))
        assertEquals("https://music.youtube.com/playlist?list=PL4fGSI1pDJn6puJdseH2Rt9sMvt9E2M4i&si=1", store.sourceOf(6L))
        store.forget(5L)
        assertNull(store.importedFrom("spotify:playlist:37i9dQZF1DX0XUfTFmNBRM"))
        assertNull(store.sourceOf(5L))
    }
}
