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

    @Query("SELECT EXISTS(SELECT 1 FROM favorites WHERE trackId = :trackId AND source = :source)")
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

    @Query("DELETE FROM favorites WHERE trackId = :trackId AND source = :source")
    suspend fun remove(trackId: String, source: MediaSource)
}
