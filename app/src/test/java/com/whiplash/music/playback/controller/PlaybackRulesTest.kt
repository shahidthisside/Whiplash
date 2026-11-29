// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.playback.controller

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackRulesTest {

    @Test
    fun `fade is full volume before the last seconds`() {
        assertEquals(1f, PlaybackRules.fadeOutVolume(remainingMs = 60_000, fadeMs = 5_000), 0f)
        assertEquals(1f, PlaybackRules.fadeOutVolume(remainingMs = 5_000, fadeMs = 5_000), 0f)
    }

    @Test
    fun `fade falls evenly to silence at the end`() {
        assertEquals(0.5f, PlaybackRules.fadeOutVolume(remainingMs = 2_500, fadeMs = 5_000), 0.0001f)
        assertEquals(0.1f, PlaybackRules.fadeOutVolume(remainingMs = 500, fadeMs = 5_000), 0.0001f)
        assertEquals(0f, PlaybackRules.fadeOutVolume(remainingMs = 0, fadeMs = 5_000), 0f)
        assertEquals(0f, PlaybackRules.fadeOutVolume(remainingMs = -200, fadeMs = 5_000), 0f)
    }

    @Test
    fun `seeking back out of the fade gives full volume again`() {
        val inFade = PlaybackRules.fadeOutVolume(remainingMs = 1_000, fadeMs = 5_000)
        val afterSeekBack = PlaybackRules.fadeOutVolume(remainingMs = 90_000, fadeMs = 5_000)
        assertTrue(inFade < 1f)
        assertEquals(1f, afterSeekBack, 0f)
    }

    @Test
    fun `no fade when crossfade is off`() {
        assertEquals(1f, PlaybackRules.fadeOutVolume(remainingMs = 100, fadeMs = 0), 0f)
    }

    @Test
    fun `sleep timer counts only while playing`() {
        assertEquals(29_000L, PlaybackRules.sleepTimerRemaining(30_000, elapsedMs = 1_000, playing = true))
        assertEquals(30_000L, PlaybackRules.sleepTimerRemaining(30_000, elapsedMs = 1_000, playing = false))
    }

    @Test
    fun `sleep timer uses the real time that passed and never goes below zero`() {
        assertEquals(28_700L, PlaybackRules.sleepTimerRemaining(30_000, elapsedMs = 1_300, playing = true))
        assertEquals(0L, PlaybackRules.sleepTimerRemaining(500, elapsedMs = 1_000, playing = true))
        assertEquals(30_000L, PlaybackRules.sleepTimerRemaining(30_000, elapsedMs = -5, playing = true))
    }

    @Test
    fun `a paused half hour leaves the timer untouched`() {
        var remaining = 30 * 60_000L
        repeat(10 * 60) { remaining = PlaybackRules.sleepTimerRemaining(remaining, 1_000, playing = true) }
        repeat(20 * 60) { remaining = PlaybackRules.sleepTimerRemaining(remaining, 1_000, playing = false) }
        assertEquals(20 * 60_000L, remaining)
    }

    @Test
    fun `autoplay adds songs when two are left`() {
        assertFalse(PlaybackRules.shouldExtend(index = 7, queueSize = 10, leadSongs = 2))
        assertTrue(PlaybackRules.shouldExtend(index = 8, queueSize = 10, leadSongs = 2))
        assertTrue(PlaybackRules.shouldExtend(index = 9, queueSize = 10, leadSongs = 2))
    }

    @Test
    fun `autoplay with a one-song queue and bad indices`() {
        assertTrue(PlaybackRules.shouldExtend(index = 0, queueSize = 1, leadSongs = 2))
        assertFalse(PlaybackRules.shouldExtend(index = -1, queueSize = 10, leadSongs = 2))
        assertFalse(PlaybackRules.shouldExtend(index = 10, queueSize = 10, leadSongs = 2))
        assertFalse(PlaybackRules.shouldExtend(index = 0, queueSize = 0, leadSongs = 2))
    }

    @Test
    fun `a lead of zero still extends on the last song`() {
        assertTrue(PlaybackRules.shouldExtend(index = 4, queueSize = 5, leadSongs = 0))
        assertFalse(PlaybackRules.shouldExtend(index = 3, queueSize = 5, leadSongs = 0))
    }
}
