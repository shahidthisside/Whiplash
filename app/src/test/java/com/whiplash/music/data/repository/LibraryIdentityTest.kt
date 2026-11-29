// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.data.repository

import com.whiplash.music.data.local.entity.LocalSongEntity
import com.whiplash.music.domain.model.MediaSource
import com.whiplash.music.domain.model.localArtworkUri
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LibraryIdentityTest {

    @Test
    fun `a download and its streamed song are one favorite`() {
        assertEquals(favoriteKey("abc", MediaSource.YOUTUBE), favoriteKey("abc", MediaSource.DOWNLOAD))
        assertEquals("YOUTUBE:abc", favoriteKey("abc", MediaSource.DOWNLOAD))
    }

    @Test
    fun `device songs are never merged with online songs`() {
        assertNotEquals(favoriteKey("42", MediaSource.LOCAL), favoriteKey("42", MediaSource.YOUTUBE))
        assertNotEquals(favoriteKey("42", MediaSource.LOCAL), favoriteKey("42", MediaSource.DOWNLOAD))
        assertEquals("LOCAL:42", favoriteKey("42", MediaSource.LOCAL))
    }

    @Test
    fun `different songs keep different keys`() {
        assertNotEquals(favoriteKey("abc", MediaSource.YOUTUBE), favoriteKey("abd", MediaSource.DOWNLOAD))
    }

    @Test
    fun `liking a song both ways shows it once`() {
        val keys = listOf("abc" to MediaSource.YOUTUBE, "abc" to MediaSource.DOWNLOAD, "xyz" to MediaSource.YOUTUBE)
            .distinctBy { (id, source) -> favoriteKey(id, source) }
        assertEquals(listOf("abc", "xyz"), keys.map { it.first })
    }

    private fun song(id: Long, album: String?, albumId: Long?) = LocalSongEntity(
        mediaStoreId = id, title = "t$id", artist = "a", album = album, albumArtist = null,
        durationMs = 1_000, uri = "content://media/$id", trackNumber = null, year = null, genre = null,
        albumId = albumId, artistId = null, sizeBytes = 1, dateAddedEpochSec = 0, dateModifiedEpochSec = 0, mimeType = null,
    )

    @Test
    fun `two albums with the same title get their own covers`() {
        val art = albumArtworksById(
            listOf(song(1, "Greatest Hits", albumId = 10), song(2, "Greatest Hits", albumId = 20)),
        )
        assertEquals(localArtworkUri("1"), art[10])
        assertEquals(localArtworkUri("2"), art[20])
    }

    @Test
    fun `an album's cover is its first song's`() {
        val art = albumArtworksById(listOf(song(5, "A", 10), song(6, "A", 10)))
        assertEquals(mapOf(10L to localArtworkUri("5")), art)
    }

    @Test
    fun `songs without an album id are skipped`() {
        val art = albumArtworksById(listOf(song(7, null, null)))
        assertFalse(art.isNotEmpty())
        assertNull(art[0])
    }
}
