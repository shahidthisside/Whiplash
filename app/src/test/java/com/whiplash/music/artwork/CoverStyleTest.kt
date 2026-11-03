// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.artwork

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CoverStyleTest {

    @Test fun theSameSongAlwaysGetsTheSameCover() {
        val seed = "content://media/external/audio/media/42/albumart"
        assertEquals(CoverStyle.forSeed(seed), CoverStyle.forSeed(seed))
    }

    @Test fun differentSongsGetDifferentCovers() {
        val styles = (1..40).map { CoverStyle.forSeed("content://media/external/audio/media/$it/albumart") }.toSet()
        // Not all 40 alike: palettes, angles and glows spread across songs.
        assertTrue("only ${styles.size} distinct covers", styles.size >= 35)
        val palettes = styles.map { s -> CoverStyle.PALETTES.indexOfFirst { it.contentEquals(s.colors) } }.toSet()
        assertTrue("only ${palettes.size} palettes used", palettes.size >= 8)
    }

    @Test fun everyCoverUsesAKnownPaletteAndStaysInBounds() {
        repeat(200) { i ->
            val s = CoverStyle.forSeed("song $i")
            assertTrue(CoverStyle.PALETTES.any { it.contentEquals(s.colors) })
            assertTrue(s.angleDeg in 0f..360f)
            assertEquals(3, s.glows.size)
            s.glows.forEach { g ->
                assertTrue(g.x in 0f..1f && g.y in 0f..1f)
                assertTrue(g.radius in 0.4f..0.85f)
                assertTrue(g.colorIndex in 0..2)
            }
        }
    }

    @Test fun theHashIsStableAcrossRuns() {
        // Fixed value: a change here would give every song a new cover after an update.
        assertEquals(-5808556873153909620L, CoverStyle.fnv1a("a"))
        assertNotEquals(CoverStyle.fnv1a("ab"), CoverStyle.fnv1a("ba"))
    }

    @Test fun shuffleGivesNewCoversAndResetBringsBackTheOriginals() {
        val seeds = (1..20).map { "song $it" }
        val original = seeds.map { CoverStyle.forSeed(it) }
        val shuffled = seeds.map { CoverStyle.forSeed(it, CoverConfig(shuffle = 3)) }
        assertTrue(original.zip(shuffled).count { (a, b) -> a != b } >= 18)
        assertEquals(original, seeds.map { CoverStyle.forSeed(it, CoverConfig(shuffle = 0)) })
    }

    @Test fun stylesChangeOnlyTheColours() {
        val vivid = CoverStyle.forSeed("x")
        val pastel = CoverStyle.forSeed("x", CoverConfig(CoverConfig.Style.PASTEL))
        val moody = CoverStyle.forSeed("x", CoverConfig(CoverConfig.Style.MOODY))
        assertEquals(vivid.glows, pastel.glows)
        assertEquals(vivid.angleDeg, moody.angleDeg, 0f)
        // Pastel is lighter, moody darker, than vivid.
        fun lum(c: Int) = ((c shr 16) and 0xFF) + ((c shr 8) and 0xFF) + (c and 0xFF)
        assertTrue(lum(pastel.colors[0]) > lum(vivid.colors[0]))
        assertTrue(lum(moody.colors[0]) < lum(vivid.colors[0]))
        // The note stays readable: dark on pastel, white elsewhere.
        assertTrue(lum(pastel.noteColor) < 200)
        assertEquals(0xEBFFFFFF.toInt(), moody.noteColor)
    }

    @Test fun mixBlendsEachChannel() {
        assertEquals(0xFF808080.toInt(), CoverStyle.mix(0xFF000000.toInt(), 0xFFFFFFFF.toInt(), 0.5f + 0.5f / 255f))
        assertEquals(0xFFFF0000.toInt(), CoverStyle.mix(0xFFFF0000.toInt(), 0xFF00FF00.toInt(), 0f))
    }
}
