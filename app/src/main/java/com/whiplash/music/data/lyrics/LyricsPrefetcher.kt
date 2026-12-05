// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.data.lyrics

import com.whiplash.music.domain.model.MediaSource
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Looks up a song's lyrics when it finishes downloading, so they're there
 * when it's played offline. Skips songs whose lyrics are already saved, and
 * does nothing on mobile data when downloads are set to Wi-Fi only.
 *
 * One lookup at a time, so downloading a whole album doesn't send dozens of
 * requests to the lyrics sites at once. A failed lookup isn't saved, so the
 * song is looked up again when it's played.
 */
class LyricsPrefetcher(
    private val chain: LyricsProviderChain,
    private val cache: LyricsCache,
    private val preference: suspend () -> LyricsSourcePreference,
    private val wifiOnly: suspend () -> Boolean,
    private val isMetered: () -> Boolean,
    /** Where Search lyrics picks are kept (see WhiplashApplication.lyricsPicks). */
    private val picks: LyricsCache = cache,
) {
    private val lock = Mutex()

    /** Returns true when a lookup ran. Call from a background dispatcher: the cache reads disk. */
    suspend fun prefetch(id: String, title: String, artist: String, durationMs: Long): Boolean = lock.withLock {
        if (wifiOnly() && isMetered()) return@withLock false
        val source = preference()
        val key = LyricsQuery.cacheKey(source, MediaSource.YOUTUBE, id)
        val manual = LyricsQuery.manualKey(MediaSource.YOUTUBE, id)
        if (picks.get(manual) != null || cache.get(manual) != null || picks.get(key) != null) {
            return@withLock false
        }
        val found = cache.get(key) ?: chain.lookup(source, title, artist, durationMs)
            .also { if (it.settled) cache.put(key, it) }
        // Plain lyrics found while the synced source was down are tried again later.
        if (!found.settled) return@withLock true
        // A downloaded song's lyrics also go in app storage, so Clear cache,
        // the cache's size limit and its 30-day expiry don't take them away.
        if (found.result is com.whiplash.music.domain.model.LyricsResult.Synced ||
            found.result is com.whiplash.music.domain.model.LyricsResult.Plain
        ) {
            if (picks !== cache) picks.put(key, found)
        }
        true
    }
}
