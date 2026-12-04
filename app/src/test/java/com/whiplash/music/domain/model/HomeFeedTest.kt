// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test

class HomeFeedTest {

    private fun t(id: String, artist: String = "A") = PlayableItem.YoutubeTrack(id, "Song $id", artist, null, null, 0)

    @Test
    fun `greeting follows the time of day`() {
        assertEquals("Good morning", homeGreeting(5))
        assertEquals("Good morning", homeGreeting(11))
        assertEquals("Good afternoon", homeGreeting(12))
        assertEquals("Good evening", homeGreeting(17))
        assertEquals("Good evening", homeGreeting(21))
        assertEquals("Good night", homeGreeting(22))
        assertEquals("Good night", homeGreeting(0))
    }

    @Test
    fun `greeting line follows the same hours as the greeting`() {
        assertEquals("Start your day with something good", homeGreetingLine(8))
        assertEquals("Keep the afternoon going", homeGreetingLine(14))
        assertEquals("Wind down with your favourites", homeGreetingLine(19))
        assertEquals("Late-night listening", homeGreetingLine(2))
    }

    @Test
    fun `mood query uses the first picked language, except English`() {
        assertEquals("hindi party songs", moodQuery("party songs", listOf("Hindi", "English")))
        assertEquals("party songs", moodQuery("party songs", listOf("English")))
        assertEquals("party songs", moodQuery("party songs", emptyList()))
    }

    @Test
    fun `quick picks drop songs already in jump back in and are capped`() {
        val picks = (1..30).map { t("$it") }
        val out = quickPicksForHome(picks, setOf("1", "3"))
        assertEquals(QUICK_PICKS_HOME_MAX, out.size)
        assertEquals("2", out.first().id)
        assertEquals(false, out.any { it.id == "1" || it.id == "3" })
    }

    @Test
    fun `daily mixes take one seed per artist`() {
        val seeds = planDailyMixes(
            listOf(MixSeed("1", "Coldplay"), MixSeed("2", "coldplay, Rihanna"), MixSeed("3", "Keane"), MixSeed("4", ""), MixSeed("5", "Oasis"), MixSeed("6", "Muse")),
        )
        assertEquals(listOf("1", "3", "5"), seeds.map { it.trackId })
    }

    @Test
    fun `mix subtitle puts the seed artist first then the most frequent`() {
        assertEquals(
            "Coldplay, Keane, Oasis and more",
            mixSubtitle("Coldplay", listOf("Oasis", "Keane", "Keane", "Coldplay", "Muse", "Oasis", "Keane")),
        )
        assertEquals("Coldplay and more", mixSubtitle("Coldplay", emptyList()))
    }

    @Test
    fun `discover mix leaves out known artists, repeats and more than two per artist`() {
        val a = listOf(t("1", "Known"), t("2", "New One"), t("3", "New One"), t("4", "New One"))
        val b = listOf(t("2", "New One"), t("5", "Other"), t("6", "the known"))
        val out = discoverMix(listOf(a, b), setOf(artistMatchKey("Known")))
        assertEquals(listOf("2", "5", "3"), out.map { it.id })
    }

    @Test
    fun `discover mix stops at max`() {
        val list = (1..50).map { t("$it", "Artist $it") }
        assertEquals(10, discoverMix(listOf(list), emptySet(), max = 10).size)
    }
}
