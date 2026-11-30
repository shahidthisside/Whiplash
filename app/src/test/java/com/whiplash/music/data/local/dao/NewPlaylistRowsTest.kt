// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.data.local.dao

import com.whiplash.music.data.local.entity.MediaSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NewPlaylistRowsTest {

    @Test fun numbersNewSongsFromTheNextPosition() {
        val rows = newPlaylistRows(7, emptySet(), 3, listOf("a" to MediaSource.YOUTUBE, "b" to MediaSource.LOCAL), 99)
        assertEquals(listOf(3, 4), rows.map { it.position })
        assertEquals(listOf("a", "b"), rows.map { it.trackId })
        assertEquals(listOf(MediaSource.YOUTUBE, MediaSource.LOCAL), rows.map { it.source })
        assertTrue(rows.all { it.playlistId == 7L && it.addedAtEpochMs == 99L })
    }

    @Test fun skipsSongsAlreadyInThePlaylistWithoutLeavingGaps() {
        val rows = newPlaylistRows(1, setOf("a"), 5, listOf("a" to MediaSource.YOUTUBE, "b" to MediaSource.YOUTUBE), 0)
        assertEquals(listOf("b"), rows.map { it.trackId })
        assertEquals(listOf(5), rows.map { it.position })
    }

    @Test fun aSongTwiceInTheBatchIsAddedOnce() {
        val rows = newPlaylistRows(1, emptySet(), 0, listOf("a" to MediaSource.YOUTUBE, "a" to MediaSource.DOWNLOAD, "c" to MediaSource.YOUTUBE), 0)
        assertEquals(listOf("a", "c"), rows.map { it.trackId })
        assertEquals(listOf(0, 1), rows.map { it.position })
    }

    @Test fun nothingNewMeansNoRows() {
        assertTrue(newPlaylistRows(1, setOf("a"), 1, listOf("a" to MediaSource.YOUTUBE), 0).isEmpty())
    }
}
