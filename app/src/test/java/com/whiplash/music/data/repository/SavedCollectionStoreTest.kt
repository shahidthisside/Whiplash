// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.data.repository

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SavedCollectionStoreTest {
    private val saved = mapOf(
        "https://music.youtube.com/playlist?list=A" to SavedCollectionStore.Saved(18, "Parachutes"),
        "https://music.youtube.com/playlist?list=B" to SavedCollectionStore.Saved(19, "Ghost Stories"),
        "https://www.youtube.com/playlist?list=A" to SavedCollectionStore.Saved(18, "Parachutes"),
    )

    @Test fun findsEveryLinkSavedAsTheDeletedPlaylist() {
        assertEquals(
            setOf("https://music.youtube.com/playlist?list=A", "https://www.youtube.com/playlist?list=A"),
            SavedCollectionStore.urlsFor(saved, 18).toSet(),
        )
    }

    @Test fun otherPlaylistsAreLeftAlone() {
        assertEquals(listOf("https://music.youtube.com/playlist?list=B"), SavedCollectionStore.urlsFor(saved, 19))
        assertTrue(SavedCollectionStore.urlsFor(saved, 7).isEmpty())
    }
}
