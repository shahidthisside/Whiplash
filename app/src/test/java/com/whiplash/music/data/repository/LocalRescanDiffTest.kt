// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.data.repository

import com.whiplash.music.data.local.entity.LocalSongEntity
import com.whiplash.music.localmedia.MediaStoreScanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalRescanDiffTest {

    private fun song(id: Long, title: String = "Song $id", modified: Long = 100, size: Long = 5_000, duration: Long = 180_000) = LocalSongEntity(
        mediaStoreId = id, title = title, artist = "A", album = null, albumArtist = null, durationMs = duration,
        uri = "content://media/external/audio/media/$id", trackNumber = null, year = null, genre = null,
        albumId = null, artistId = null, sizeBytes = size, dateAddedEpochSec = 1, dateModifiedEpochSec = modified, mimeType = "audio/mpeg",
    )

    @Test fun unchangedLibraryWritesNothing() {
        val saved = listOf(song(1), song(2))
        val diff = diffRows(saved, listOf(song(2), song(1))) { it.mediaStoreId }
        assertTrue(diff.changed.isEmpty())
        assertTrue(diff.removed.isEmpty())
    }

    @Test fun onlyNewAndChangedRowsAreWritten() {
        val saved = listOf(song(1), song(2), song(3))
        val scanned = listOf(song(1), song(2, modified = 200), song(4))
        val diff = diffRows(saved, scanned) { it.mediaStoreId }
        assertEquals(listOf(2L, 4L), diff.changed.map { it.mediaStoreId })
        assertEquals(listOf(3L), diff.removed)
    }

    @Test fun aRetaggedFileIsWrittenEvenWithTheSameStamp() {
        val diff = diffRows(listOf(song(1)), listOf(song(1, title = "New name"))) { it.mediaStoreId }
        assertEquals(listOf("New name"), diff.changed.map { it.title })
    }

    @Test fun savedDurationIsReusedForAnUnchangedFile() {
        assertEquals(180_000L, MediaStoreScanner.reusableDurationMs(song(1), 100, 5_000))
    }

    @Test fun durationIsReadAgainWhenTheFileChanged() {
        assertNull(MediaStoreScanner.reusableDurationMs(song(1), 101, 5_000))
        assertNull(MediaStoreScanner.reusableDurationMs(song(1), 100, 6_000))
    }

    @Test fun noSavedRowMeansRead() {
        assertNull(MediaStoreScanner.reusableDurationMs(null, 100, 5_000))
    }

    @Test fun anUnreadableUnchangedFileIsNotReadAgain() {
        assertEquals(0L, MediaStoreScanner.reusableDurationMs(song(1, duration = 0), 100, 5_000))
    }
}
