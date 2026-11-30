// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.data.local.dao

import com.whiplash.music.data.local.entity.MediaSource
import com.whiplash.music.data.local.entity.PlaylistTrackEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReorderedRowsTest {
    private fun rows(vararg ids: Pair<Int, String>) = ids.map { (pos, id) -> PlaylistTrackEntity(1, pos, id, MediaSource.YOUTUBE, 0) }
    private fun List<PlaylistTrackEntity>?.ids() = this?.map { it.trackId }

    @Test fun movesASong() {
        val r = reorderedRows(rows(0 to "a", 1 to "b", 2 to "c"), listOf("c", "a", "b"))
        assertEquals(listOf("c", "a", "b"), r.ids())
    }

    @Test fun sameOrderIsNoChange() {
        assertNull(reorderedRows(rows(0 to "a", 1 to "b"), listOf("a", "b")))
    }

    @Test fun hiddenRowsStayAfterTheSongAboveThem() {
        // "x" can't be shown (its song is missing); it travels with "a".
        val r = reorderedRows(rows(0 to "a", 1 to "x", 2 to "b"), listOf("b", "a"))
        assertEquals(listOf("b", "a", "x"), r.ids())
    }

    @Test fun hiddenRowsBeforeTheFirstSongStayFirst() {
        val r = reorderedRows(rows(0 to "x", 1 to "a", 2 to "b"), listOf("b", "a"))
        assertEquals(listOf("x", "b", "a"), r.ids())
    }

    @Test fun aSecondRowForTheSameSongMovesWithIt() {
        val r = reorderedRows(rows(0 to "a", 1 to "b", 2 to "a"), listOf("b", "a"))
        assertEquals(listOf("b", "a", "a"), r.ids())
    }

    @Test fun aSongTheListDidntShowStaysAfterTheSongAboveIt() {
        val r = reorderedRows(rows(0 to "a", 1 to "b", 2 to "c"), listOf("b", "a"))
        assertEquals(listOf("b", "c", "a"), r.ids())
    }

    @Test fun unknownIdsInTheShownListAreIgnored() {
        assertEquals(listOf("b", "a"), reorderedRows(rows(0 to "a", 1 to "b"), listOf("zz", "b", "a")).ids())
    }

    @Test fun gapsInPositionsStillCountAsUnchanged() {
        assertNull(reorderedRows(rows(0 to "a", 4 to "b", 9 to "c"), listOf("a", "b", "c")))
    }
}
