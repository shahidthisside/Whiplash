// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.playback.controller

/**
 * Pure timing rules used by [PlaybackController]: the end-of-song fade,
 * the sleep timer and when autoplay adds songs. Kept apart so they can be
 * tested without a player.
 */
internal object PlaybackRules {

    /**
     * The volume for a song with [remainingMs] left, fading out over its
     * last [fadeMs]: full outside the fade, falling evenly to 0 at the end.
     */
    fun fadeOutVolume(remainingMs: Long, fadeMs: Long): Float {
        if (fadeMs <= 0 || remainingMs >= fadeMs) return 1f
        if (remainingMs <= 0) return 0f
        return (remainingMs.toFloat() / fadeMs).coerceIn(0f, 1f)
    }

    /**
     * What a sleep timer has left after [elapsedMs] more, counting only
     * the time music was [playing]: a pause doesn't use up the timer.
     */
    fun sleepTimerRemaining(remainingMs: Long, elapsedMs: Long, playing: Boolean): Long =
        if (!playing || elapsedMs <= 0) remainingMs else (remainingMs - elapsedMs).coerceAtLeast(0L)

    /**
     * Whether autoplay should add songs now that the song at [index] has
     * started in a queue of [queueSize]: once it's one of the last
     * [leadSongs].
     */
    fun shouldExtend(index: Int, queueSize: Int, leadSongs: Int): Boolean =
        index in 0 until queueSize && index >= queueSize - leadSongs.coerceAtLeast(1)
}
