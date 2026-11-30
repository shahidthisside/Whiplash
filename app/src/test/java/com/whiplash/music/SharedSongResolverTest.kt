// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music

import com.whiplash.music.domain.model.PlayableItem
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SharedSongResolverTest {
    private fun track(id: String, title: String) = PlayableItem.YoutubeTrack(id, title, "Coldplay", null, null, 1000)

    @Test fun savedSongIsUsedWithoutTheNetwork() = runTest {
        var asked = false
        val r = SharedSongResolver({ track(it, "Saved") }, { asked = true; emptyList() }, { asked = true; null })
        assertEquals("Saved", r.resolve("a")?.title)
        assertEquals(false, asked)
    }

    @Test fun radioEntryForTheSameSongIsUsed() = runTest {
        val r = SharedSongResolver({ null }, { listOf(track("other", "Other"), track("a", "From radio")) }, { null })
        assertEquals("From radio", r.resolve("a")?.title)
    }

    @Test fun failuresFallThroughToTheVideoPage() = runTest {
        val r = SharedSongResolver({ error("db") }, { throw java.io.IOException("offline") }, { track(it, "Page") })
        assertEquals("Page", r.resolve("a")?.title)
    }

    @Test fun nothingFoundIsNull() = runTest {
        val r = SharedSongResolver({ null }, { listOf(track("b", "B")) }, { null })
        assertNull(r.resolve("a"))
    }
}
