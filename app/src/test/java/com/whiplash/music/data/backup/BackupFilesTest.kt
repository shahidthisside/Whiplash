// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.data.backup

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.File

class BackupFilesTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun coverEntriesAreReadOnlyFromTheTwoFolders() {
        assertEquals("playlist_covers" to "12_1700.jpg", BackupFiles.coverEntry("covers/playlist_covers/12_1700.jpg"))
        assertEquals("library_covers" to "-99_1.jpg", BackupFiles.coverEntry("covers/library_covers/-99_1.jpg"))
        assertNull(BackupFiles.coverEntry("covers/../shared_prefs/x.jpg"))
        assertNull(BackupFiles.coverEntry("covers/playlist_covers/../../databases/whiplash.db"))
        assertNull(BackupFiles.coverEntry("covers/playlist_covers/a/b.jpg"))
        assertNull(BackupFiles.coverEntry("covers/other/a.jpg"))
        assertNull(BackupFiles.coverEntry("covers/playlist_covers/a.png"))
        assertNull(BackupFiles.coverEntry("whiplash_backup.json"))
    }

    @Test fun lyricsPickEntriesNeedTheCacheFileName() {
        val sha = "a".repeat(64) + ".gz"
        assertEquals(sha, BackupFiles.lyricsPickEntry("lyrics_picks/$sha"))
        assertNull(BackupFiles.lyricsPickEntry("lyrics_picks/../x.gz"))
        assertNull(BackupFiles.lyricsPickEntry("lyrics_picks/abc.gz"))
    }

    @Test fun anEntryOverTheLimitIsSkipped() {
        val bytes = ByteArray(40_000) { it.toByte() }
        assertEquals(40_000, BackupFiles.readCapped(ByteArrayInputStream(bytes), 40_000)?.size)
        assertNull(BackupFiles.readCapped(ByteArrayInputStream(bytes), 39_999))
    }

    @Test fun aCoverFromAnotherInstallFindsItsRestoredCopy() {
        val files = tmp.newFolder("files")
        File(files, "playlist_covers").mkdirs()
        val restored = File(files, "playlist_covers/7_123.jpg").apply { writeText("x") }
        val stored = "image:file:///data/user/0/com.whiplash.music/files/playlist_covers/7_123.jpg"
        assertEquals("image:file://${restored.absolutePath}", BackupFiles.relocatedCover(stored, files, "playlist_covers"))
        assertFalse(BackupFiles.isMissingLocalCover("image:file://${restored.absolutePath}"))
    }

    @Test fun othersCoversAreLeftAlone() {
        val files = tmp.newFolder("files2")
        val web = "image:https://lh3.googleusercontent.com/x"
        assertEquals(web, BackupFiles.relocatedCover(web, files, "playlist_covers"))
        assertFalse(BackupFiles.isMissingLocalCover(web))
        val songs = "song:https://i.ytimg.com/vi/a/hq.jpg"
        assertEquals(songs, BackupFiles.relocatedCover(songs, files, "library_covers"))
        val gone = "image:file:///nowhere/playlist_covers/1_1.jpg"
        assertEquals(gone, BackupFiles.relocatedCover(gone, files, "playlist_covers"))
        assertTrue(BackupFiles.isMissingLocalCover(gone))
    }

    private fun saved(vararg songs: Triple<String, String, String>) = JSONArray().apply {
        songs.forEach { (id, t, a) -> put(JSONObject().put("id", id).put("title", t).put("artist", a)) }
    }

    @Test fun phoneSongsAreMatchedByName() {
        val here = listOf(BackupFiles.LocalSong("500", "Tum Hi Ho", "Arijit Singh"), BackupFiles.LocalSong("12", "Other", "X"))
        val map = BackupFiles.localIdResolver(saved(Triple("12", "tum hi ho ", "ARIJIT SINGH"), Triple("9", "Gone", "Y")), here)
        // Id 12 is a different song on this phone: the name wins.
        assertEquals("500", map("12"))
        // Not on this phone: skipped, not pointed at something else.
        assertNull(map("9"))
        // Not in the saved names (older backup rows): kept.
        assertEquals("77", map("77"))
    }

    @Test fun sameSongSameIdIsKept() {
        val here = listOf(BackupFiles.LocalSong("12", "Song", "A"))
        assertEquals("12", BackupFiles.localIdResolver(saved(Triple("12", "Song", "A")), here)("12"))
    }

    @Test fun beforeTheFirstScanOrWithOldBackupsIdsAreKept() {
        assertEquals("12", BackupFiles.localIdResolver(saved(Triple("12", "Song", "A")), emptyList())("12"))
        assertEquals("12", BackupFiles.localIdResolver(null, listOf(BackupFiles.LocalSong("1", "a", "b")))("12"))
    }
}
