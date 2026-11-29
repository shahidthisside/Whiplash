// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.data.spotify

import com.whiplash.music.domain.model.PlayableItem
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ImportReviewStoreTest {

    private val alt = PlayableItem.YoutubeTrack("orig", "Rain Over Me (feat. Marc Anthony)", "Pitbull", "Planet Pit", "https://img", 232_000L)
    private val alt2 = PlayableItem.YoutubeTrack("love", "International Love", "Pitbull", null, null, 0L)

    private fun report(id: Long = 7L) = SpotifyImportReport(
        playlistId = id, playlistName = "Global Warming", covers = listOf("c1"), imported = 16, read = 18,
        unmatched = listOf(
            UnmatchedSong("Rain Over Me - Benny Benassi Remix", "Pitbull, Marc Anthony", listOf(SuggestedSong(alt, "Different version"))),
            UnmatchedSong("International Love - Extended Mix", "Pitbull", listOf(SuggestedSong(alt2, "Different version"))),
        ),
        onlyFirst = null,
    )

    /** Waits for the store's background file read or write. */
    private fun settle() = Thread.sleep(150)

    @Test fun `a review survives a restart with every field`() {
        val file = File.createTempFile("reviews", ".json").apply { delete() }
        ImportReviewStore(file) { _, _ -> true }.put(report())
        settle()
        val reopened = ImportReviewStore(file) { _, _ -> true }
        settle()
        assertEquals(report(), reopened.reviews.value[7L])
        assertEquals(2, reopened.reviews.value[7L]!!.pending)
    }

    @Test fun `adding alternatives updates counts, and removing ends the review`() = runBlocking {
        val added = mutableListOf<String>()
        val file = File.createTempFile("reviews", ".json").apply { delete() }
        val store = ImportReviewStore(file) { _, t -> added += t.id; true }
        settle()
        store.put(report())
        assertTrue(store.addSuggestion(7L, report().unmatched[0], report().unmatched[0].suggestions[0]))
        assertEquals(17, store.reviews.value[7L]!!.imported)
        assertEquals("orig", store.reviews.value[7L]!!.unmatched[0].added)
        assertEquals(1, store.addAllSuggestions(7L))
        assertEquals(listOf("orig", "love"), added)
        assertEquals(0, store.reviews.value[7L]!!.pending)
        store.remove(7L)
        assertNull(store.reviews.value[7L])
        settle()
        assertTrue(ImportReviewStore(file) { _, _ -> true }.also { settle() }.reviews.value.isEmpty())
    }

    @Test fun `a damaged file reads as no reviews`() {
        val file = File.createTempFile("reviews", ".json").apply { writeText("{not json") }
        val store = ImportReviewStore(file) { _, _ -> true }
        settle()
        assertTrue(store.reviews.value.isEmpty())
    }

    @Test fun `one damaged review doesn't lose the others`() {
        val good = ImportReviewStore.encode(mapOf(7L to report()))
        val mixed = good.removeSuffix("]") + """,{"playlistId":9}]"""
        assertEquals(setOf(7L), ImportReviewStore.decode(mixed).keys)
    }
}
