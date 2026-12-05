// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.data.lyrics

import com.whiplash.music.domain.model.LyricLine
import com.whiplash.music.domain.model.LyricsResult
import com.whiplash.music.domain.model.MediaSource
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class LyricsQueryTest {

    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun `cleans a YouTube remix title with features`() {
        assertEquals(
            "Zumba He Zumba Ha",
            LyricsQuery.cleanTitle("Zumba He Zumba Ha (remix 2012) (feat. Jessy Matador & Luis Guisao & Luis Guisao)"),
        )
        assertEquals("Perfect", LyricsQuery.cleanTitle("Perfect [Official Music Video]"))
        assertEquals("Yellow", LyricsQuery.cleanTitle("Yellow - Lyrics"))
        assertEquals("Song", LyricsQuery.cleanTitle("Song ft. Someone"))
    }

    @Test
    fun `keeps a title that cleaning would empty`() {
        assertEquals("(Intro)", LyricsQuery.cleanTitle(" (Intro) "))
        assertEquals("Fix You", LyricsQuery.cleanTitle("Fix You"))
    }

    @Test
    fun `primary artist drops features, extra artists and Topic`() {
        assertEquals("Dj Mam's", LyricsQuery.primaryArtist("Dj Mam's"))
        assertEquals("Ed Sheeran", LyricsQuery.primaryArtist("Ed Sheeran feat. Beyoncé"))
        assertEquals("Kore", LyricsQuery.primaryArtist("Kore & Magic System"))
        assertEquals("Adele", LyricsQuery.primaryArtist("Adele - Topic"))
    }

    @Test
    fun `a download shares the streamed song's cache keys, a phone song doesn't`() {
        val pref = LyricsSourcePreference.AUTO
        assertEquals(
            LyricsQuery.cacheKey(pref, MediaSource.YOUTUBE, "abc"),
            LyricsQuery.cacheKey(pref, MediaSource.DOWNLOAD, "abc"),
        )
        assertNotEquals(
            LyricsQuery.cacheKey(pref, MediaSource.YOUTUBE, "abc"),
            LyricsQuery.cacheKey(pref, MediaSource.LOCAL, "abc"),
        )
        assertEquals(LyricsQuery.manualKey(MediaSource.YOUTUBE, "abc"), LyricsQuery.manualKey(MediaSource.DOWNLOAD, "abc"))
        assertNotEquals(LyricsQuery.manualKey(MediaSource.YOUTUBE, "abc"), LyricsQuery.cacheKey(pref, MediaSource.YOUTUBE, "abc"))
        // Same format as before for streamed songs, so lyrics saved earlier still count.
        assertEquals("AUTO:YOUTUBE:abc", LyricsQuery.cacheKey(pref, MediaSource.YOUTUBE, "abc"))
    }

    private class Fake(var answer: LyricsResult) : LyricsProvider {
        override val id = "LRCLIB"
        override val displayName = id
        override val supportsSync = true
        var calls = 0
        override suspend fun getLyrics(title: String, artist: String, durationMs: Long): LyricsResult {
            calls++
            return answer
        }
    }

    private val synced = LyricsResult.Synced(listOf(LyricLine(0, "a")))

    private fun prefetcher(fake: Fake, cache: LyricsCache, wifiOnly: Boolean = false, metered: Boolean = false) =
        LyricsPrefetcher(
            chain = LyricsProviderChain(listOf(fake)),
            cache = cache,
            preference = { LyricsSourcePreference.AUTO },
            wifiOnly = { wifiOnly },
            isMetered = { metered },
        )

    @Test
    fun `prefetch saves lyrics under the key the player reads`() = runTest {
        val cache = LyricsCache(tmp.root)
        val fake = Fake(synced)
        assertTrue(prefetcher(fake, cache).prefetch("abc", "t", "a", 1000))
        assertEquals(synced, cache.get(LyricsQuery.cacheKey(LyricsSourcePreference.AUTO, MediaSource.DOWNLOAD, "abc"))?.result)
    }

    @Test
    fun `prefetch skips songs already saved and Wi-Fi-only on mobile data`() = runTest {
        val cache = LyricsCache(tmp.root)
        val fake = Fake(synced)
        assertFalse(prefetcher(fake, cache, wifiOnly = true, metered = true).prefetch("abc", "t", "a", 1000))
        assertEquals(0, fake.calls)
        // Wi-Fi-only on Wi-Fi, and mobile data without Wi-Fi-only, both fetch.
        assertTrue(prefetcher(fake, cache, wifiOnly = true, metered = false).prefetch("abc", "t", "a", 1000))
        assertTrue(prefetcher(fake, cache, wifiOnly = false, metered = true).prefetch("def", "t", "a", 1000))
        assertEquals(2, fake.calls)
        assertFalse(prefetcher(fake, cache).prefetch("abc", "t", "a", 1000))
        cache.put(LyricsQuery.manualKey(MediaSource.YOUTUBE, "ghi"), LyricsLookup(synced, "LRCLIB"))
        assertFalse(prefetcher(fake, cache).prefetch("ghi", "t", "a", 1000))
        assertEquals(2, fake.calls)
    }

    @Test
    fun `a downloaded song keeps its lyrics after Clear cache`() = runTest {
        val cache = LyricsCache(tmp.newFolder("cache"))
        val saved = LyricsCache(tmp.newFolder("saved"))
        val fake = Fake(synced)
        val p = LyricsPrefetcher(
            chain = LyricsProviderChain(listOf(fake)),
            cache = cache,
            picks = saved,
            preference = { LyricsSourcePreference.AUTO },
            wifiOnly = { false },
            isMetered = { false },
        )
        assertTrue(p.prefetch("abc", "t", "a", 1000))
        cache.clear()
        val key = LyricsQuery.cacheKey(LyricsSourcePreference.AUTO, MediaSource.DOWNLOAD, "abc")
        assertEquals(synced, saved.get(key)?.result)
        assertFalse(p.prefetch("abc", "t", "a", 1000))
        assertEquals(1, fake.calls)
    }

    @Test
    fun `a failed prefetch isn't saved, so playing the song tries again`() = runTest {
        val cache = LyricsCache(tmp.root)
        val fake = Fake(LyricsResult.Error("offline"))
        assertTrue(prefetcher(fake, cache).prefetch("abc", "t", "a", 1000))
        assertNull(cache.get(LyricsQuery.cacheKey(LyricsSourcePreference.AUTO, MediaSource.YOUTUBE, "abc")))
    }
}
