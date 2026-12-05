// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SharedLinkTest {

    @Test fun youtubeSongLinks() {
        val song = SharedLink.Song("8Xv_Hg8o1fw")
        assertEquals(song, SharedLink.parse("https://youtu.be/8Xv_Hg8o1fw?si=abc"))
        assertEquals(song, SharedLink.parse("https://www.youtube.com/watch?v=8Xv_Hg8o1fw&t=30"))
        assertEquals(song, SharedLink.parse("https://m.youtube.com/watch?v=8Xv_Hg8o1fw"))
        assertEquals(song, SharedLink.parse("https://music.youtube.com/watch?v=8Xv_Hg8o1fw&feature=share"))
        assertEquals(song, SharedLink.parse("https://youtube.com/shorts/8Xv_Hg8o1fw"))
    }

    @Test fun aSongSharedFromAPlaylistPlaysTheSong() {
        assertEquals(SharedLink.Song("8Xv_Hg8o1fw"), SharedLink.parse("https://music.youtube.com/watch?v=8Xv_Hg8o1fw&list=OLAK5uy_mO6LoBQmkXq6ZPyLQ6snqEs_IBlmbZAao"))
    }

    @Test fun linkInsideSharedText() {
        assertEquals(SharedLink.Song("8Xv_Hg8o1fw"), SharedLink.parse("Listen to Clocks by Coldplay: https://youtu.be/8Xv_Hg8o1fw."))
    }

    @Test fun playlistsAndAlbumsOpenTheirPage() {
        assertEquals(
            SharedLink.Collection("https://music.youtube.com/playlist?list=OLAK5uy_mO6LoBQmkXq6ZPyLQ6snqEs_IBlmbZAao"),
            SharedLink.parse("https://music.youtube.com/playlist?list=OLAK5uy_mO6LoBQmkXq6ZPyLQ6snqEs_IBlmbZAao&si=x"),
        )
        assertEquals(
            SharedLink.Collection("https://www.youtube.com/playlist?list=PLx0sYbCqOb8TBPRdmBHs5Iftvv9TPboYG"),
            SharedLink.parse("https://youtube.com/playlist?list=PLx0sYbCqOb8TBPRdmBHs5Iftvv9TPboYG"),
        )
    }

    @Test fun channelsOpenTheArtistPage() {
        assertEquals(SharedLink.Artist("https://www.youtube.com/channel/UCDPM_n1atn2ijUwHd0NNRQw"), SharedLink.parse("https://music.youtube.com/channel/UCDPM_n1atn2ijUwHd0NNRQw"))
        assertEquals(SharedLink.Artist("https://www.youtube.com/@coldplay"), SharedLink.parse("https://www.youtube.com/@coldplay"))
    }

    @Test fun spotifyPlaylistsAndAlbumsGoToImport() {
        val link = "https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M?si=1"
        assertEquals(SharedLink.Import(link), SharedLink.parse("Check this out $link"))
        assertEquals(SharedLink.Import("https://open.spotify.com/album/4LH4d3cOWNNsVw41Gqt2kv"), SharedLink.parse("https://open.spotify.com/album/4LH4d3cOWNNsVw41Gqt2kv"))
        assertEquals(SharedLink.Import("https://spotify.link/AbC123xyz"), SharedLink.parse("https://spotify.link/AbC123xyz"))
    }

    @Test fun spotifyTrackSaysWhatCanBeImported() {
        val result = SharedLink.parse("https://open.spotify.com/track/4uLU6hMCjMI75M1A2tKUQC")
        assertTrue(result is SharedLink.Unsupported && result.message.contains("playlists and albums"))
    }

    @Test fun otherLinksAreUnsupported() {
        assertTrue(SharedLink.parse("https://example.com/watch?v=8Xv_Hg8o1fw") is SharedLink.Unsupported)
        assertTrue(SharedLink.parse("https://www.youtube.com/feed/trending") is SharedLink.Unsupported)
        assertTrue(SharedLink.parse("https://www.youtube.com/watch?v=short") is SharedLink.Unsupported)
        assertTrue(SharedLink.parse("https://youtu.be/") is SharedLink.Unsupported)
    }

    @Test fun noLinkAtAll() {
        assertNull(SharedLink.parse("just some words"))
        assertNull(SharedLink.parse(""))
        assertNull(SharedLink.parse(null))
    }

    @Test fun aStrayPercentInTheLinkStillOpensTheSong() {
        assertEquals(SharedLink.Song("8Xv_Hg8o1fw"), SharedLink.parse("https://www.youtube.com/watch?v=8Xv_Hg8o1fw&si=50%"))
    }

    @Test fun aWatchLinkWithOnlyAListOpensThePlaylist() {
        assertEquals(
            SharedLink.Collection("https://music.youtube.com/playlist?list=OLAK5uy_mO6LoBQmkXq6ZPyLQ6snqEs_IBlmbZAao"),
            SharedLink.parse("https://music.youtube.com/watch?list=OLAK5uy_mO6LoBQmkXq6ZPyLQ6snqEs_IBlmbZAao"),
        )
    }
}
