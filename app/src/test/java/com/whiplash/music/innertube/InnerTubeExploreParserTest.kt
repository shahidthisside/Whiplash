// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.innertube

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Runs on trimmed copies of real YouTube Music browse responses (December 2026). */
class InnerTubeExploreParserTest {

    private fun fixture(name: String) = JSONObject(javaClass.getResource("/innertube/$name")!!.readText())

    @Test
    fun `explore page gives new albums and singles with their album playlists`() {
        val explore = InnerTubeExploreParser.explore(fixture("browse_explore.json"))
        assertTrue(explore.newReleases.isNotEmpty())
        val first = explore.newReleases.first()
        assertEquals("Dupatta", first.title)
        assertEquals("OLAK5uy_kSYYT8Mb3XQsYAV_vkB8LEj-UrDXFG-2g", first.playlistId)
        assertTrue(first.isAlbum)
        assertTrue(first.subtitle.startsWith("Single · "))
        assertEquals("Billa Sonipat Ala, Simar Kaur & Geet", first.artist)
        assertTrue(first.artworkUrl!!.contains("=w544-h544"))
        assertTrue(explore.newReleases.all { it.playlistId.startsWith("OLAK5uy") })
    }

    @Test
    fun `explore page gives trending songs and their playlist`() {
        val explore = InnerTubeExploreParser.explore(fixture("browse_explore.json"))
        assertTrue(explore.trending.isNotEmpty())
        assertEquals("2pIRdpQhvpU", explore.trending.first().track.id)
        assertEquals("Boney M. & Sachin-Jigar", explore.trending.first().track.artist)
        assertEquals("OLAK5uy_lSTp1DIuzZBUyee3kDsXwPgP25WdfwB40", explore.trendingPlaylistId)
    }

    @Test
    fun `charts page gives chart playlists and top artists`() {
        val charts = InnerTubeExploreParser.charts(fixture("browse_charts.json"))
        assertTrue(charts.charts.isNotEmpty())
        assertEquals("Trending 20 India", charts.charts.first().title)
        assertEquals("OLAK5uy_lSTp1DIuzZBUyee3kDsXwPgP25WdfwB40", charts.charts.first().playlistId)
        assertFalse(charts.charts.first().isAlbum)
        assertTrue(charts.charts.any { it.playlistId.startsWith("PL") })
        assertEquals("Alka Yagnik", charts.topArtists.first().name)
        assertEquals("UCptBkLZ6XRxoyn8SkUMc_Iw", charts.topArtists.first().channelId)
        assertTrue(charts.topArtists.all { it.channelId.startsWith("UC") })
    }

    @Test
    fun `moods and genres page gives both groups with their page params and colours`() {
        val groups = InnerTubeExploreParser.moodsAndGenres(fixture("browse_moods.json"))
        assertEquals(listOf("Moods & moments", "Genres"), groups.map { it.title })
        val chill = groups[0].categories.first()
        assertEquals("Chill", chill.title)
        assertEquals("ggMPOg1uX1JOQWZFeDByc2Jm", chill.params)
        assertEquals(0xffa4c5ffL, chill.color)
        assertTrue(groups[1].categories.size > 20)
    }

    @Test
    fun `a mood page gives titled rows of YouTube Music playlists`() {
        val shelves = InnerTubeExploreParser.category(fixture("browse_mood_category.json"))
        assertTrue(shelves.isNotEmpty())
        assertEquals("Coffee shop blends", shelves.first().title)
        val first = shelves.first().items.first()
        assertEquals("Coffee Shop Blend", first.title)
        assertTrue(first.playlistId.startsWith("RDCLAK5uy_"))
        assertFalse(first.isAlbum)
        assertEquals("Playlist · YouTube Music", first.subtitle)
    }

    @Test
    fun `cards without a playlist (videos, episodes) are skipped`() {
        val video = JSONObject(
            """{"title":{"runs":[{"text":"Kaafi Hai Na"}]},"navigationEndpoint":{"browseEndpoint":{"browseId":"MPEDn90OVV69e9A"}}}""",
        )
        assertNull(InnerTubeExploreParser.collection(video))
    }

    @Test
    fun `an unrecognised page gives nothing instead of failing`() {
        val empty = JSONObject("""{"contents":{}}""")
        assertTrue(InnerTubeExploreParser.explore(empty).newReleases.isEmpty())
        assertTrue(InnerTubeExploreParser.charts(empty).charts.isEmpty())
        assertTrue(InnerTubeExploreParser.moodsAndGenres(empty).isEmpty())
        assertTrue(InnerTubeExploreParser.category(empty).isEmpty())
    }
}
