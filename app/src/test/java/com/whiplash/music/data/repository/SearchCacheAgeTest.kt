// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.data.repository

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchCacheAgeTest {
    private val now = 1_800_000_000_000L
    private val hour = 3_600_000L

    @Test fun resultsUpToADayOldAreShown() {
        assertTrue(SearchCacheAge.usable(now - 23 * hour, now, YoutubeSearchRepository.DISPLAY_MAX_AGE_MS))
        assertTrue(SearchCacheAge.usable(now - 24 * hour, now, YoutubeSearchRepository.DISPLAY_MAX_AGE_MS))
    }

    @Test fun olderThanADayIsNotShown() {
        assertFalse(SearchCacheAge.usable(now - 24 * hour - 1, now, YoutubeSearchRepository.DISPLAY_MAX_AGE_MS))
    }

    @Test fun freshMeansTheLastTenMinutes() {
        assertTrue(SearchCacheAge.usable(now - 9 * 60_000L, now, YoutubeSearchRepository.FRESH_MAX_AGE_MS))
        assertFalse(SearchCacheAge.usable(now - 11 * 60_000L, now, YoutubeSearchRepository.FRESH_MAX_AGE_MS))
    }

    @Test fun rowSavedInTheFutureIsNotTrusted() {
        assertFalse(SearchCacheAge.usable(now + hour, now, YoutubeSearchRepository.DISPLAY_MAX_AGE_MS))
    }
}
