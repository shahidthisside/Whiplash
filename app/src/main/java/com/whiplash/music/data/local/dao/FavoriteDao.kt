// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.whiplash.music.data.local.entity.FavoriteEntity
import com.whiplash.music.data.local.entity.MediaSource
import kotlinx.coroutines.flow.Flow

// Whiplash internals. Owner: github.com/shahidthisside
@Dao
interface FavoriteDao {

    @Query("SELECT * FROM favorites ORDER BY addedAtEpochMs DESC")
    fun observeAll(): Flow<List<FavoriteEntity>>

    /**
     * Whether [trackId] is a favorite. A downloaded song's id is the
     * YouTube video id it came from, so YOUTUBE and DOWNLOAD count as the
     * same song (as in [PinnedDao.observeIsPinned]): liking it streamed and
     * then seeing it in Downloads shows the heart filled in both places.
     * LOCAL is a different id namespace and is never mixed with them.
     */
    @Query(
        """
        SELECT EXISTS(
            SELECT 1 FROM favorites
            WHERE trackId = :trackId
              AND (
                (:source = 'LOCAL' AND source = 'LOCAL')
                OR (:source != 'LOCAL' AND source IN ('YOUTUBE', 'DOWNLOAD'))
              )
        )
        """
    )
    fun observeIsFavorite(trackId: String, source: MediaSource): Flow<Boolean>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun add(favorite: FavoriteEntity)

    /** Adds many at once; a song that's already a favorite keeps its original date. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addAll(favorites: List<FavoriteEntity>)

    /** Sets when [trackId] was favorited, on whichever online row it has. */
    @Query("UPDATE favorites SET addedAtEpochMs = :at WHERE trackId = :trackId AND source IN ('YOUTUBE', 'DOWNLOAD')")
    suspend fun setAddedAt(trackId: String, at: Long)

    @Query("DELETE FROM favorites")
    suspend fun clearAll()

    /** Removes [trackId] from favorites; YOUTUBE and DOWNLOAD rows together, as in [observeIsFavorite]. */
    @Query(
        """
        DELETE FROM favorites
        WHERE trackId = :trackId
          AND (
            (:source = 'LOCAL' AND source = 'LOCAL')
            OR (:source != 'LOCAL' AND source IN ('YOUTUBE', 'DOWNLOAD'))
          )
        """
    )
    suspend fun remove(trackId: String, source: MediaSource)
}
