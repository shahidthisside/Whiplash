// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.innertube

import com.whiplash.music.domain.model.SuggestionItem
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Runs on trimmed copies of real YouTube Music suggestion responses (December 2026). */
class InnerTubeSuggestionParserTest {

    private fun fixture(name: String) = JSONObject(javaClass.getResource("/innertube/$name")!!.readText())

    @Test
    fun `phrases come first and in order`() {
        val s = InnerTubeSuggestionParser.parse(fixture("search_suggestions.json"))
        assertEquals("arijit singh", s.queries.first())
        assertEquals(6, s.queries.size)
    }

    @Test
    fun `artist, playlist and songs are read with covers`() {
        val s = InnerTubeSuggestionParser.parse(fixture("search_suggestions.json"))
        val artist = s.items[0] as SuggestionItem.Artist
        assertEquals("Arijit Singh", artist.artist.name)
        assertEquals("https://www.youtube.com/channel/UCDxKh1gFWeYsqePvgVzmPoQ", artist.artist.channelUrl)
        assertTrue(artist.artist.artworkUrl!!.startsWith("https://"))

        val playlist = s.items[1] as SuggestionItem.Collection
        assertEquals("Spotlight: Arijit Singh", playlist.collection.title)
        assertEquals("https://www.youtube.com/playlist?list=RDCLAK5uy_lSaqe-XXsDL1jXiSYdfKKuWDU2vnU6uaE", playlist.collection.url)

        val songs = s.items.filterIsInstance<SuggestionItem.Song>()
        assertEquals(listOf("mEdpZ7r_x84", "XPDec1vxj6s", "ldfeUnod0tw"), songs.map { it.track.id })
        assertEquals("Mon Majhi Re", songs[2].track.title)
        assertEquals("Arijit Singh", songs[2].track.artist)
        assertTrue(songs.all { it.track.artworkUri != null })
    }

    @Test
    fun `albums are left out`() {
        val s = InnerTubeSuggestionParser.parse(fixture("search_suggestions_album.json"))
        assertTrue(s.items.none { it is SuggestionItem.Collection && it.collection.isAlbum })
        assertTrue(s.queries.isNotEmpty())
    }

    @Test
    fun `an empty or odd response gives nothing`() {
        val s = InnerTubeSuggestionParser.parse(JSONObject("""{"contents":[{"x":1}]}"""))
        assertTrue(s.queries.isEmpty() && s.items.isEmpty())
    }
}
