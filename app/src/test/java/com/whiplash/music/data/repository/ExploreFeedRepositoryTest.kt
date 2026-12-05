// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.data.repository

import com.whiplash.music.domain.model.PlayableItem
import com.whiplash.music.domain.model.exploreGenre
import com.whiplash.music.domain.model.remoteExploreGenre
import com.whiplash.music.innertube.ExploreArtist
import com.whiplash.music.innertube.ExploreCategory
import com.whiplash.music.innertube.ExploreCategoryGroup
import com.whiplash.music.innertube.ExploreCollection
import com.whiplash.music.innertube.ExploreShelf
import com.whiplash.music.innertube.InnerTubeCharts
import com.whiplash.music.innertube.InnerTubeExplore
import com.whiplash.music.innertube.InnerTubeTrack
import com.whiplash.music.recommend.UploadKind
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException

class ExploreFeedRepositoryTest {

    @get:Rule val tmp = TemporaryFolder()

    private val album = ExploreCollection("OLAK5uy_a", "Dupatta", "Single · Billa", "Billa", "art", isAlbum = true)
    private val chart = ExploreCollection("PL4fGSI1", "Top 100 India", "Chart · YouTube Charts", null, null, isAlbum = false)
    private val song = InnerTubeTrack(PlayableItem.YoutubeTrack("v1", "Song", "Artist", null, null, 1000), UploadKind.AUDIO)
    private val groups = listOf(
        ExploreCategoryGroup("Moods & moments", listOf(ExploreCategory("Workout", "p1", 1), ExploreCategory("Chill", "p2", 2))),
        ExploreCategoryGroup("Genres", listOf(ExploreCategory("Punjabi", "p3", 3))),
    )

    private fun repo(
        explore: suspend () -> InnerTubeExplore = { InnerTubeExplore(listOf(album), listOf(song), "OLAK5uy_t") },
        charts: suspend () -> InnerTubeCharts = { InnerTubeCharts(listOf(chart), listOf(ExploreArtist("UC1", "Arijit", null))) },
        moods: suspend () -> List<ExploreCategoryGroup> = { groups },
        category: suspend (String) -> List<ExploreShelf> = { listOf(ExploreShelf("Chilled", listOf(chart))) },
        now: Long = 1_000L,
    ) = ExploreFeedRepository(explore, charts, moods, category, tmp.root.resolve("explore.json"), now = { now })

    @Test
    fun `load turns every page into the feed and saves it`() = runBlocking {
        val r = repo()
        val feed = r.load(null)!!
        assertEquals("https://www.youtube.com/playlist?list=OLAK5uy_a", feed.newReleases.single().url)
        assertEquals("Single · Billa", feed.newReleases.single().subtitle)
        assertEquals("v1", feed.trending.single().id)
        assertEquals("Top 100 India", feed.charts.single().title)
        assertEquals("https://www.youtube.com/channel/UC1", feed.topArtists.single().channelUrl)
        // Workout is already a Home mood pill, so it goes last.
        assertEquals(listOf("Chill", "Workout"), feed.moods.map { it.title })
        assertEquals(listOf("Punjabi"), feed.genres.map { it.title })
        assertEquals(feed, r.cached())
    }

    @Test
    fun `a page that fails keeps its previous copy`() = runBlocking {
        val first = repo().load(null)!!
        val second = repo(charts = { throw IOException("offline") }, explore = { InnerTubeExplore(emptyList(), listOf(song), null) }, now = 5_000L).load(first)!!
        assertEquals(first.charts, second.charts)
        assertEquals(first.newReleases, second.newReleases)
        assertEquals(5_000L, second.savedAtMs)
    }

    @Test
    fun `when every page fails the previous copy is returned, or null`() = runBlocking {
        val failing = repo(explore = { throw IOException() }, charts = { throw IOException() }, moods = { throw IOException() })
        assertNull(failing.load(null))
        val previous = repo().load(null)!!
        assertEquals(previous, failing.load(previous))
    }

    @Test
    fun `stale after three hours`() {
        val r = repo(now = 10 * 3_600_000L)
        assertTrue(r.isStale(com.whiplash.music.domain.model.ExploreFeed(savedAtMs = 6 * 3_600_000L)))
        assertEquals(false, r.isStale(com.whiplash.music.domain.model.ExploreFeed(savedAtMs = 8 * 3_600_000L)))
    }

    @Test
    fun `a mood page maps to playlist rows`() = runBlocking {
        val rows = repo().category("p2")
        assertEquals("Chilled", rows.single().title)
        assertEquals("https://www.youtube.com/playlist?list=PL4fGSI1", rows.single().items.single().url)
    }

    @Test
    fun `a YouTube Music genre survives being saved by id`() {
        val g = remoteExploreGenre("R&B & soul", "ggMPOg1uX1", 0xff7b3edbL)
        val back = exploreGenre(g.id)
        assertNotNull(back)
        assertEquals("R&B & soul", back!!.title)
        assertEquals("ggMPOg1uX1", back.browseParams)
        assertEquals(0xff7b3edbL, back.stripeColor)
        assertEquals("chill", exploreGenre("chill")!!.id)
    }

    @Test
    fun `a corrupt cache file is ignored`() = runBlocking {
        tmp.root.resolve("explore.json").writeText("{not json")
        assertNull(repo().cached())
    }
}
