// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.ui.home

import com.whiplash.music.domain.model.PlayableItem
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class HomeMixesTest {

    private val track = PlayableItem.YoutubeTrack("id1", "Clocks", "Coldplay", "A Rush of Blood", "https://img/1", 307_000)

    @Test
    fun `mixes survive encode and decode`() {
        val mixes = listOf(HomeMix("daily:1", "Daily Mix 1", "Coldplay and more", listOf(track)))
        val (day, back) = HomeMixes.decode(HomeMixes.encode("2026-12-04", mixes))
        assertEquals("2026-12-04", day)
        assertEquals(mixes, back)
    }

    @Test
    fun `mixes built today are reused, and a failed build keeps the old ones`() = runBlocking {
        val file = File.createTempFile("mixes", ".json").apply { deleteOnExit() }
        val saved = listOf(HomeMix("daily:1", "Daily Mix 1", "Coldplay and more", listOf(track)))
        file.writeText(HomeMixes.encode("2026-12-04", saved))
        var radioCalls = 0
        val mixes = HomeMixes(dao = null, radio = { radioCalls++; emptyList() }, related = { emptyList() }, file = file, today = { "2026-12-04" })
        assertEquals(saved, mixes.load(force = false))
        // A new day with nothing to build from (no history here): yesterday's stay.
        val nextDay = HomeMixes(dao = null, radio = { radioCalls++; emptyList() }, related = { emptyList() }, file = file, today = { "2026-12-05" })
        assertEquals(saved, nextDay.load(force = false))
        assertEquals(0, radioCalls)
    }

    @Test
    fun `no file means no mixes`() = runBlocking {
        val mixes = HomeMixes(dao = null, radio = { emptyList() }, related = { emptyList() }, file = File("/nonexistent/whiplash/mixes.json"))
        assertTrue(mixes.load(force = true).isEmpty())
    }
}
