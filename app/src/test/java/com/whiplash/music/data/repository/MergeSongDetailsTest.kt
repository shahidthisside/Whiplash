// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.data.repository

import com.whiplash.music.data.local.entity.SongEntity
import org.junit.Assert.assertEquals
import org.junit.Test

class MergeSongDetailsTest {
    private fun song(album: String? = null, art: String? = null, albumId: String? = null, artistId: String? = null, explicit: Boolean = false, title: String = "T", duration: Long = 1000) =
        SongEntity("a", title, "A", album, art, duration, albumId, artistId, explicit, 1)

    @Test fun newSongIsSavedAsIs() {
        val fresh = song(title = "New")
        assertEquals(fresh, mergeSongDetails(null, fresh))
    }

    @Test fun savedIdsAndExplicitFlagAreKept() {
        val merged = mergeSongDetails(song(albumId = "MPRE1", artistId = "UC1", explicit = true), song(title = "Renamed"))
        assertEquals("Renamed", merged.title)
        assertEquals("MPRE1", merged.albumId)
        assertEquals("UC1", merged.artistId)
        assertEquals(true, merged.isExplicit)
    }

    @Test fun missingAlbumCoverAndLengthComeFromTheSavedCopy() {
        val merged = mergeSongDetails(song(album = "Parachutes", art = "https://x/a.jpg", duration = 5000), song(duration = 0))
        assertEquals("Parachutes", merged.album)
        assertEquals("https://x/a.jpg", merged.artworkUrl)
        assertEquals(5000L, merged.durationMs)
    }

    @Test fun newerCoverWins() {
        assertEquals("https://x/new.jpg", mergeSongDetails(song(art = "https://x/old.jpg"), song(art = "https://x/new.jpg")).artworkUrl)
    }
}
