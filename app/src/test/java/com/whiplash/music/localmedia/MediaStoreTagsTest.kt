// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.localmedia

import com.whiplash.music.domain.model.localArtworkUri
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MediaStoreTagsTest {

    @Test fun androidsUnknownPlaceholderIsTreatedAsMissing() {
        assertNull(MediaStoreScanner.cleanTag("<unknown>"))
        assertNull(MediaStoreScanner.cleanTag("<UNKNOWN>"))
        assertNull(MediaStoreScanner.cleanTag("   "))
        assertNull(MediaStoreScanner.cleanTag(null))
    }

    @Test fun realTagsAreKeptTrimmed() {
        assertEquals("Coldplay", MediaStoreScanner.cleanTag("  Coldplay "))
        assertEquals("<unknown> remix", MediaStoreScanner.cleanTag("<unknown> remix"))
    }

    @Test fun eachDeviceSongHasItsOwnCoverLink() {
        assertEquals("content://media/external/audio/media/42/albumart", localArtworkUri("42"))
    }
}
