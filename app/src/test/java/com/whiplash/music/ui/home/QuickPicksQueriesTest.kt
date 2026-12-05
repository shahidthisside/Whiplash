// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.

package com.whiplash.music.ui.home

import org.junit.Assert.assertEquals
import org.junit.Test

class QuickPicksQueriesTest {
    @Test fun `nothing played or picked gives the default search`() {
        assertEquals(listOf(QuickPicksQueries.DEFAULT), QuickPicksQueries.blend(emptyList(), emptyList()))
    }

    @Test fun `history comes first, picks fill the rest, capped and without repeats`() {
        val out = QuickPicksQueries.blend(listOf("A", "B"), listOf("B songs", "x", "y", "z", "w"))
        assertEquals(listOf("A songs", "B songs", "x", "y", "z"), out)
    }

    @Test fun `the same day gives the same artist order`() {
        val artists = listOf("A", "B", "C", "D", "E", "F")
        assertEquals(
            QuickPicksQueries.fromTaste(emptyList(), emptyList(), artists, seed = 20_000),
            QuickPicksQueries.fromTaste(emptyList(), emptyList(), artists, seed = 20_000),
        )
    }

    @Test fun `languages become latest searches`() {
        assertEquals(listOf("latest hindi songs"), QuickPicksQueries.fromTaste(listOf("Hindi"), emptyList(), emptyList()))
    }
}
