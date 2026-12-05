// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.data.repository

import com.whiplash.music.data.local.dao.LocalAlbumDao
import com.whiplash.music.data.local.dao.LocalArtistDao
import com.whiplash.music.data.local.dao.LocalSongDao
import com.whiplash.music.data.local.entity.LocalSongEntity
import com.whiplash.music.domain.model.LocalAlbum
import com.whiplash.music.domain.model.LocalArtist
import com.whiplash.music.domain.model.PlayableItem
import com.whiplash.music.localmedia.MediaStoreScanner
import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Bridges the [MediaStoreScanner] and Room DAOs, and exposes the local
 * library as domain models to the UI layer (section 30: refresh
 * intelligently rather than rescanning everything on every launch — the
 * caller decides when [refresh] runs, e.g. on first launch, pull-to-refresh,
 * or a MediaStore change observer added in a future iteration).
 */
class LocalLibraryRepository(
    private val scanner: MediaStoreScanner,
    private val localSongDao: LocalSongDao,
    private val localAlbumDao: LocalAlbumDao,
    private val localArtistDao: LocalArtistDao,
    private val database: com.whiplash.music.data.local.WhiplashDatabase,
) {

    fun observeSongs(): Flow<List<PlayableItem.LocalTrack>> =
        localSongDao.observeAll().map { it.map(LocalSongEntity::toDomain) }

    fun observeSongsByAlbum(albumId: Long): Flow<List<PlayableItem.LocalTrack>> =
        localSongDao.observeByAlbum(albumId).map { it.map(LocalSongEntity::toDomain) }

    fun observeSongsByArtist(artistId: Long): Flow<List<PlayableItem.LocalTrack>> =
        localSongDao.observeByArtist(artistId).map { it.map(LocalSongEntity::toDomain) }

    fun search(query: String): Flow<List<PlayableItem.LocalTrack>> =
        // "%" and "_" are wildcards in LIKE; searched for, they mean themselves.
        localSongDao.search(query.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_"))
            .map { it.map(LocalSongEntity::toDomain) }

    /**
     * A cover for each album, by album id: its first song's artwork. Keyed
     * by id, not title, so two albums with the same name (two "Greatest
     * Hits") each show their own cover.
     */
    fun observeAlbumArtworks(): Flow<Map<Long, String>> =
        localSongDao.observeAll().map { songs -> albumArtworksById(songs) }

    fun observeAlbums(): Flow<List<LocalAlbum>> =
        localAlbumDao.observeAll().map { albums ->
            albums.map { LocalAlbum(id = it.albumId, title = it.title, artist = it.artist, songCount = it.songCount, year = it.year) }
        }

    fun observeArtists(): Flow<List<LocalArtist>> =
        localArtistDao.observeAll().map { artists ->
            artists.map { LocalArtist(id = it.artistId, name = it.name, trackCount = it.trackCount, albumCount = it.albumCount) }
        }

    fun observeSongCount(): Flow<Int> = localSongDao.observeCount()

    /**
     * Runs a full MediaStore scan and reconciles the result into Room:
     * upserts everything found, then deletes rows for songs/albums/artists
     * that no longer exist on-device (handles deleted/moved files per
     * section 30).
     */
    suspend fun refresh() {
        // Saved durations are reused for unchanged files (see MediaStoreScanner.scan).
        val known = runCatching { localSongDao.getAll() }.getOrDefault(emptyList()).associateBy { it.mediaStoreId }
        val result = scanner.scan(known)

        // The scan itself stays outside the transaction (it's MediaStore I/O,
        // not database work, and can take a while on a large library), but the
        // reconciliation below is wrapped so it is atomic. Previously these
        // were six independent writes: an upsert and a delete for each of
        // songs, albums and artists. A cancellation or process death between
        // any two of them — entirely possible, since refresh() is triggered by
        // a ContentObserver that can fire at any moment — left the local
        // library in a visibly inconsistent state, e.g. songs already removed
        // while their albums/artists still listed them, or album counts
        // disagreeing with the songs actually present.
        database.withTransaction {
            reconcileScanResult(result)
        }
    }

    /**
     * Writes only what changed: rows that are new or differ from the saved
     * ones, and deletes for rows that are gone. A rescan that finds nothing
     * new writes nothing, so the song, album and artist lists don't reload.
     */
    private suspend fun reconcileScanResult(result: MediaStoreScanner.ScanResult) {
        val songs = diffRows(localSongDao.getAll(), result.songs) { it.mediaStoreId }
        if (songs.changed.isNotEmpty()) localSongDao.upsertAll(songs.changed)
        // Deleted in chunks: `deleteByIds` binds one variable per id, and
        // SQLite caps a statement at 999 on API < 30 (minSdk 26). Deleting a
        // folder of 1000+ songs at once would otherwise throw and abort the
        // whole reconcile.
        songs.removed.chunked(SQLITE_MAX_VARIABLES).forEach { localSongDao.deleteByIds(it) }

        val albums = diffRows(localAlbumDao.getAll(), result.albums) { it.albumId }
        if (albums.changed.isNotEmpty()) localAlbumDao.upsertAll(albums.changed)
        albums.removed.chunked(SQLITE_MAX_VARIABLES).forEach { localAlbumDao.deleteByIds(it) }

        val artists = diffRows(localArtistDao.getAll(), result.artists) { it.artistId }
        if (artists.changed.isNotEmpty()) localArtistDao.upsertAll(artists.changed)
        artists.removed.chunked(SQLITE_MAX_VARIABLES).forEach { localArtistDao.deleteByIds(it) }
    }

    private companion object {
        /**
         * Max ids per `WHERE id IN (:ids)` statement. Kept well under
         * SQLite's SQLITE_MAX_VARIABLE_NUMBER (999 on the SQLite shipped with
         * API < 30) so a bulk reconcile never overflows a single statement.
         */
        const val SQLITE_MAX_VARIABLES = 900
    }
}

/** The first song's artwork for each album id (songs without an album id are skipped). */
internal fun albumArtworksById(songs: List<LocalSongEntity>): Map<Long, String> {
    val art = LinkedHashMap<Long, String>()
    songs.forEach { song ->
        val albumId = song.albumId ?: return@forEach
        if (albumId !in art) art[albumId] = com.whiplash.music.domain.model.localArtworkUri(song.mediaStoreId.toString())
    }
    return art
}

private fun LocalSongEntity.toDomain(): PlayableItem.LocalTrack = PlayableItem.LocalTrack(
    id = mediaStoreId.toString(),
    title = title,
    artist = artist,
    album = album,
    artworkUri = com.whiplash.music.domain.model.localArtworkUri(mediaStoreId.toString()),
    durationMs = durationMs,
    mediaStoreUri = uri,
)

/** What a rescan has to write: rows new or different from [saved], and keys no longer found. */
internal class RowDiff<T, K>(val changed: List<T>, val removed: List<K>)

internal fun <T, K> diffRows(saved: List<T>, scanned: List<T>, key: (T) -> K): RowDiff<T, K> {
    val before = saved.associateBy(key)
    val changed = scanned.filter { before[key(it)] != it }
    val scannedKeys = scanned.mapTo(HashSet(), key)
    val removed = before.keys.filter { it !in scannedKeys }
    return RowDiff(changed, removed)
}
