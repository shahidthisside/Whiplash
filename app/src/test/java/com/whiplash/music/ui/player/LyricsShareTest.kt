// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.ui.player

import com.whiplash.music.domain.model.LyricLine
import com.whiplash.music.domain.model.LyricsResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsShareTest {

    @Test
    fun `synced lyrics give their non-blank lines`() {
        val lyrics = LyricsResult.Synced(listOf(LyricLine(0, " Look at the stars "), LyricLine(1000, ""), LyricLine(2000, "Look how they shine")))
        assertEquals(listOf("Look at the stars", "Look how they shine"), shareableLyricLines(lyrics))
    }

    @Test
    fun `plain lyrics are split into lines`() {
        assertEquals(listOf("a", "b"), shareableLyricLines(LyricsResult.Plain("a\n\n  b  \n")))
    }

    @Test
    fun `nothing to share without lyrics`() {
        assertTrue(shareableLyricLines(null).isEmpty())
        assertTrue(shareableLyricLines(LyricsResult.Unavailable).isEmpty())
        assertTrue(shareableLyricLines(LyricsResult.Error("x")).isEmpty())
    }

    @Test
    fun `lines toggle, stay in order and stop at five`() {
        var picked = listOf(3)
        picked = toggleSharedLine(picked, 1)
        assertEquals(listOf(1, 3), picked)
        picked = toggleSharedLine(picked, 3)
        assertEquals(listOf(1), picked)
        picked = listOf(0, 1, 2, 3, 4)
        assertEquals(picked, toggleSharedLine(picked, 9))
        assertEquals(listOf(0, 1, 3, 4), toggleSharedLine(picked, 2))
    }

    @Test
    fun `a long-pressed chorus line maps to that line, not its first copy`() {
        val lyrics = LyricsResult.Synced(
            listOf(LyricLine(0, "Chorus"), LyricLine(1, ""), LyricLine(2, "Verse"), LyricLine(3, "Chorus")),
        )
        assertEquals(0, shareableIndexOf(lyrics, 0))
        assertEquals(2, shareableIndexOf(lyrics, 3))
        assertEquals(null, shareableIndexOf(lyrics, 1))
        assertEquals(null, shareableIndexOf(lyrics, 9))
    }
}
