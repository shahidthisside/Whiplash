// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.whiplash.music.data.local.entity.PlaylistEntity
import com.whiplash.music.data.local.entity.PlaylistTrackEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface PlaylistDao {

    @Query("SELECT * FROM playlists ORDER BY updatedAtEpochMs DESC")
    fun observeAll(): Flow<List<PlaylistEntity>>

    @Query("SELECT * FROM playlists")
    suspend fun getAll(): List<PlaylistEntity>

    @Query("SELECT * FROM playlists WHERE id = :id")
    fun observeById(id: Long): Flow<PlaylistEntity?>

    @Insert
    suspend fun insert(playlist: PlaylistEntity): Long

    @Query("UPDATE playlists SET name = :name, description = :description, updatedAtEpochMs = :updatedAtEpochMs WHERE id = :id")
    suspend fun rename(id: Long, name: String, description: String?, updatedAtEpochMs: Long)

    /** Pins (non-null time) or unpins (null). Deliberately leaves updatedAtEpochMs alone. */
    @Query("UPDATE playlists SET pinnedAtEpochMs = :pinnedAtEpochMs WHERE id = :id")
    suspend fun setPinnedAt(id: Long, pinnedAtEpochMs: Long?)

    @Query("UPDATE playlists SET artworkUrl = :artworkUrl WHERE id = :id")
    suspend fun setArtwork(id: Long, artworkUrl: String?)

    @Query("SELECT artworkUrl FROM playlists WHERE id = :id")
    suspend fun getArtwork(id: Long): String?

    @Query("DELETE FROM playlists WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("SELECT * FROM playlist_tracks WHERE playlistId = :playlistId ORDER BY position ASC")
    fun observeTracks(playlistId: Long): Flow<List<PlaylistTrackEntity>>

    /**
     * How many songs the playlist shows, counted in SQL instead of loading
     * every song. Matches LibraryRepository.observePlaylistTracks: rows whose
     * song can't be found are left out, a download whose file was removed
     * counts as the streamed song, and the same song twice counts once.
     */
    @Query(
        """
        SELECT COUNT(*) FROM (
            SELECT DISTINCT t.trackId, $EFFECTIVE_SOURCE
            FROM playlist_tracks t
            WHERE t.playlistId = :playlistId AND $RESOLVES
        )
        """
    )
    fun observeShownCount(playlistId: Long): Flow<Int>

    /** The first four song covers in playlist order, for the Playlists page mosaic (see [observeShownCount]). */
    @Query(
        """
        SELECT t.trackId AS trackId, $EFFECTIVE_SOURCE AS src, MIN(t.position) AS firstPosition,
            CASE
                WHEN t.source = 'YOUTUBE' THEN (SELECT s.artworkUrl FROM songs s WHERE s.id = t.trackId)
                WHEN t.source = 'LOCAL' THEN '$LOCAL_ART'
                WHEN EXISTS (SELECT 1 FROM downloads d WHERE d.id = t.trackId)
                    THEN (SELECT d.artworkPath FROM downloads d WHERE d.id = t.trackId)
                ELSE (SELECT s.artworkUrl FROM songs s WHERE s.id = t.trackId)
            END AS art
        FROM playlist_tracks t
        WHERE t.playlistId = :playlistId AND $RESOLVES
        GROUP BY t.trackId, src
        HAVING art IS NOT NULL
        ORDER BY firstPosition ASC
        LIMIT 4
        """
    )
    fun observeCoverRows(playlistId: Long): Flow<List<PlaylistCoverRow>>

    @Query("SELECT * FROM playlist_tracks WHERE playlistId = :playlistId ORDER BY position ASC")
    suspend fun getTracks(playlistId: Long): List<PlaylistTrackEntity>

    @Query("UPDATE playlist_tracks SET position = :newPosition WHERE playlistId = :playlistId AND position = :oldPosition")
    suspend fun setPosition(playlistId: Long, oldPosition: Int, newPosition: Int)

    @Query("UPDATE playlist_tracks SET position = -position - 1 WHERE playlistId = :playlistId AND position < 0")
    suspend fun settleMovedPositions(playlistId: Long)

    /**
     * Puts the playlist's songs in [shownOrder] (track ids, as the playlist
     * page lists them). Rows the page doesn't show stay with the song above
     * them. Positions are the primary key with the playlist id, so moved rows
     * go to temporary negative places first and are then settled, and no two
     * rows ever share a place. Returns false when nothing changed.
     */
    @Transaction
    suspend fun reorder(playlistId: Long, shownOrder: List<String>): Boolean {
        val rows = getTracks(playlistId)
        val ordered = reorderedRows(rows, shownOrder) ?: return false
        ordered.forEachIndexed { index, row ->
            if (row.position != index) setPosition(playlistId, row.position, -index - 1)
        }
        settleMovedPositions(playlistId)
        return true
    }

    @Query("SELECT trackId FROM playlist_tracks WHERE playlistId = :playlistId")
    suspend fun trackIds(playlistId: Long): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTracks(tracks: List<PlaylistTrackEntity>)

    /**
     * Adds many songs in one transaction, for imports: one read of what's
     * already there and one insert, instead of three statements per song.
     * Same rules as [addTrack]: a song already in the playlist (or twice in
     * [tracks]) is skipped. Returns how many were added.
     */
    @Transaction
    suspend fun addTracks(
        playlistId: Long,
        tracks: List<Pair<String, com.whiplash.music.data.local.entity.MediaSource>>,
        addedAtEpochMs: Long,
    ): Int {
        val rows = newPlaylistRows(playlistId, trackIds(playlistId).toSet(), nextPosition(playlistId), tracks, addedAtEpochMs)
        if (rows.isNotEmpty()) insertTracks(rows)
        return rows.size
    }

    /** Every playlist holding [trackId], for "Saved in …" labels and ticks in the playlist picker. */
    @Query("SELECT DISTINCT playlistId FROM playlist_tracks WHERE trackId = :trackId")
    fun observePlaylistIdsContaining(trackId: String): Flow<List<Long>>

    /**
     * Real, reported crash: [addTrack] had no duplicate check, so adding
     * the same song to the same playlist twice (e.g. via "Add to
     * playlist" from two different screens, or twice from the same
     * screen before the first add's toast even appeared) inserted two
     * separate rows at different positions with the same trackId. Every
     * screen that displays a playlist's tracks
     * (PlayableItemsList.itemsIndexed) keys each row by
     * "${item.source}:${item.id}" — a real Compose crash
     * (IllegalArgumentException: "Key ... was already used") the moment
     * a playlist ever contained the same track twice. [addTrack] now
     * checks this first and no-ops if the track is already present,
     * rather than relying on a UNIQUE constraint + OnConflict (which
     * would need to silently pick one of the two rows to keep in a way
     * that isn't easily made position-stable) or a Room migration.
     */
    @Query("SELECT COUNT(*) FROM playlist_tracks WHERE playlistId = :playlistId AND trackId = :trackId")
    suspend fun containsTrack(playlistId: Long, trackId: String): Int

    @Query("SELECT COALESCE(MAX(position), -1) + 1 FROM playlist_tracks WHERE playlistId = :playlistId")
    suspend fun nextPosition(playlistId: Long): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTrack(track: PlaylistTrackEntity)

    @Query("DELETE FROM playlist_tracks WHERE playlistId = :playlistId AND position = :position")
    suspend fun removeTrackAt(playlistId: Long, position: Int)

    /**
     * Removes a track by id rather than by position — used by the
     * playlist-scoped "Remove from playlist"/"Move to other playlist"
     * actions (see LibraryRepository.removeTrackFromPlaylist). Position-
     * based removal is unsafe for that use case: the *displayed* track
     * list a user actually sees (LibraryRepository.observePlaylistTracks,
     * via flatMapResolve) silently drops any track whose underlying
     * source row no longer resolves (e.g. a removed download), so its
     * on-screen list index can diverge from this table's own `position`
     * column. Removing by trackId is exact regardless of that drift.
     */
    @Query("DELETE FROM playlist_tracks WHERE playlistId = :playlistId AND trackId = :trackId")
    suspend fun removeTrack(playlistId: Long, trackId: String)

    @Query("DELETE FROM playlist_tracks WHERE playlistId = :playlistId")
    suspend fun clearTracks(playlistId: Long)

    @Transaction
    suspend fun addTrack(playlistId: Long, trackId: String, source: com.whiplash.music.data.local.entity.MediaSource, addedAtEpochMs: Long): Boolean {
        if (containsTrack(playlistId, trackId) > 0) return false
        val position = nextPosition(playlistId)
        insertTrack(
            PlaylistTrackEntity(
                playlistId = playlistId,
                position = position,
                trackId = trackId,
                source = source,
                addedAtEpochMs = addedAtEpochMs,
            )
        )
        return true
    }
}

/** One cover for the Playlists page; [art] is [LOCAL_ART] for a song on the phone. */
data class PlaylistCoverRow(
    val trackId: String,
    val src: String,
    val firstPosition: Int,
    val art: String?,
)

/** Stands in for a phone song's cover, which is built from its id. */
const val LOCAL_ART = "local"

/** A download whose file is gone shows as the streamed song (see LibraryRepository.flatMapResolve). */
private const val EFFECTIVE_SOURCE =
    "CASE WHEN t.source = 'DOWNLOAD' AND NOT EXISTS (SELECT 1 FROM downloads d WHERE d.id = t.trackId) THEN 'YOUTUBE' ELSE t.source END"

/** The row's song can be found, so the playlist page shows it. */
private const val RESOLVES = """(
    (t.source = 'YOUTUBE' AND EXISTS (SELECT 1 FROM songs s WHERE s.id = t.trackId))
    OR (t.source = 'LOCAL' AND EXISTS (SELECT 1 FROM local_songs l WHERE l.mediaStoreId = CAST(t.trackId AS INTEGER)))
    OR (t.source = 'DOWNLOAD' AND (EXISTS (SELECT 1 FROM downloads d WHERE d.id = t.trackId)
        OR EXISTS (SELECT 1 FROM songs s WHERE s.id = t.trackId)))
)"""

/** The rows [PlaylistDao.addTracks] inserts: new songs only, numbered from [nextPosition]. */
internal fun newPlaylistRows(
    playlistId: Long,
    existing: Set<String>,
    nextPosition: Int,
    tracks: List<Pair<String, com.whiplash.music.data.local.entity.MediaSource>>,
    addedAtEpochMs: Long,
): List<PlaylistTrackEntity> {
    val seen = HashSet(existing)
    var position = nextPosition
    return tracks.mapNotNull { (id, source) ->
        if (!seen.add(id)) return@mapNotNull null
        PlaylistTrackEntity(playlistId = playlistId, position = position++, trackId = id, source = source, addedAtEpochMs = addedAtEpochMs)
    }
}

/**
 * [rows] (in playlist order) rearranged to follow [shownOrder], or null if
 * the order doesn't change. Each shown song carries its hidden rows along:
 * a second row for the same song, and rows whose song can't be shown (they
 * stay after the song above them). Rows before the first shown song stay first.
 */
internal fun reorderedRows(rows: List<PlaylistTrackEntity>, shownOrder: List<String>): List<PlaylistTrackEntity>? {
    val shown = shownOrder.toHashSet()
    val lead = mutableListOf<PlaylistTrackEntity>()
    val blocks = LinkedHashMap<String, MutableList<PlaylistTrackEntity>>()
    var current: MutableList<PlaylistTrackEntity>? = null
    for (row in rows) {
        val own = blocks[row.trackId]
        when {
            own != null -> own += row
            row.trackId in shown -> current = mutableListOf(row).also { blocks[row.trackId] = it }
            else -> (current ?: lead) += row
        }
    }
    // Every block is led by a shown song, so the shown order places them all.
    val result = lead + shownOrder.distinct().mapNotNull { blocks[it] }.flatten()
    return if (result.map { it.position } == rows.map { it.position }) null else result
}
