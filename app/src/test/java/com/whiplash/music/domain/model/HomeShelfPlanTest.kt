// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeShelfPlanTest {

    @Test
    fun `primary artist name`() {
        assertEquals("The Weeknd", primaryArtistName("The Weeknd, Daft Punk"))
        assertEquals("Dua Lipa", primaryArtistName("Dua Lipa feat. DaBaby"))
        assertEquals("Adele", primaryArtistName("Adele - Topic"))
        assertEquals("", primaryArtistName("  "))
    }

    @Test
    fun `shelf artist name keeps duos credited with an ampersand`() {
        assertEquals("Chino & Nacho", shelfArtistName("Chino & Nacho"))
        assertEquals("Chino Pacas", shelfArtistName("Chino Pacas, Fuerza Regida"))
        assertEquals("Dua Lipa", shelfArtistName("Dua Lipa (feat. DaBaby)"))
        assertEquals("Wisin", shelfArtistName("Wisin x Ozuna"))
        assertEquals("Adele", shelfArtistName("Adele - Topic"))
    }

    @Test
    fun `same artist ignores case, accents and a leading The, but not a shared word`() {
        assertTrue(isSameArtist("Beyoncé", "Beyonce"))
        assertTrue(isSameArtist("The Weeknd", "weeknd"))
        assertTrue(isSameArtist("Coldplay - Topic", "Coldplay"))
        assertTrue(isSameArtist("Chino & Nacho", "Chino & Nacho"))
        assertFalse(isSameArtist("Chino Pacas", "Chino & Nacho"))
        assertFalse(isSameArtist("Chino & Nacho", "Chino"))
        assertFalse(isSameArtist(null, "Coldplay"))
        assertFalse(isSameArtist("Coldplay", " "))
    }

    @Test
    fun `artists ranked by plays then recency, case-insensitive`() {
        val played = listOf("Adele", "The Weeknd", "the weeknd, Daft Punk", "Dua Lipa", "Adele", "Ed Sheeran", "")
        assertEquals(listOf("Adele", "The Weeknd", "Dua Lipa"), rankArtists(played, 3))
    }

    @Test
    fun `plan gives each artist one shelf, alternating similar artists and their albums`() {
        val plan = planHomeShelves(
            listOf(ShelfArtist("Coldplay", "c1"), ShelfArtist("Keane", "k1"), ShelfArtist("Oasis", "o1")),
        )
        assertEquals(ShelfSource.FORGOTTEN, plan[0].source)
        val artistShelves = plan.filter { it.title.contains("Coldplay") || it.title.contains("Keane") || it.title.contains("Oasis") }
        assertEquals(3, artistShelves.size)
        assertEquals("Because you listened to Coldplay", artistShelves[0].title)
        assertEquals(ShelfSource.RELATED, artistShelves[0].source)
        assertEquals("c1", artistShelves[0].seedId)
        assertEquals("More from Keane", artistShelves[1].title)
        assertEquals("Keane", artistShelves[1].artist)
        assertEquals("Because you listened to Oasis", artistShelves[2].title)
        assertEquals(STARTER_SHELVES.map { it.key }, plan.takeLast(STARTER_SHELVES.size).map { it.key })
    }

    @Test
    fun `an artist without a seed song gets their albums instead`() {
        val plan = planHomeShelves(listOf(ShelfArtist("Coldplay", null)))
        assertEquals("More from Coldplay", plan[1].title)
    }

    @Test
    fun `favourites follow the first artist and taste shelves come after the third`() {
        val artists = listOf("A", "B", "C", "D").map { ShelfArtist(it, "$it-1") }
        val plan = planHomeShelves(artists, listOf(TasteShelf("Rock playlists", "rock playlist")), hasFavorites = true)
        val titles = plan.map { it.title }
        assertEquals(titles.indexOf("Because you listened to A") + 1, titles.indexOf("Your favourites"))
        assertEquals(titles.indexOf("Because you listened to C") + 1, titles.indexOf("Rock playlists"))
        assertEquals(1, titles.count { it == "Rock playlists" })
    }

    @Test
    fun `no history gives favourites, taste and starter shelves only`() {
        assertEquals(STARTER_SHELVES, planHomeShelves(emptyList()))
        val plan = planHomeShelves(emptyList(), listOf(TasteShelf("Pop playlists", "pop playlist")), hasFavorites = true)
        assertEquals(listOf("Your favourites", "Pop playlists") + STARTER_SHELVES.map { it.title }, plan.map { it.title })
    }

    @Test
    fun `shelf keys differ by source and seed`() {
        val a = ShelfSpec(ShelfKind.SONGS, "t", "Coldplay", seedId = "1", source = ShelfSource.RELATED)
        val b = ShelfSpec(ShelfKind.SONGS, "t", "Coldplay")
        assertFalse(a.key == b.key)
    }
}
