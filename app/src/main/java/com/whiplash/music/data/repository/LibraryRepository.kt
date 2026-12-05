// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.data.repository

import com.whiplash.music.data.local.dao.DownloadDao
import com.whiplash.music.data.local.dao.FavoriteDao
import com.whiplash.music.data.local.dao.HistoryDao
import com.whiplash.music.data.local.dao.LocalSongDao
import com.whiplash.music.data.local.dao.PinnedDao
import com.whiplash.music.data.local.dao.PlaylistDao
import com.whiplash.music.data.local.dao.SongDao
import com.whiplash.music.data.local.entity.FavoriteEntity
import com.whiplash.music.data.local.entity.HistoryEntity
import com.whiplash.music.data.local.entity.PinnedEntity
import com.whiplash.music.data.local.entity.SongEntity
import com.whiplash.music.domain.model.MediaSource
import com.whiplash.music.domain.model.PlayableItem
import com.whiplash.music.domain.model.Playlist
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import com.whiplash.music.data.local.entity.MediaSource as EntityMediaSource

private fun MediaSource.toEntity(): EntityMediaSource = when (this) {
    MediaSource.YOUTUBE -> EntityMediaSource.YOUTUBE
    MediaSource.LOCAL -> EntityMediaSource.LOCAL
    MediaSource.DOWNLOAD -> EntityMediaSource.DOWNLOAD
}

private fun EntityMediaSource.toDomain(): MediaSource = when (this) {
    EntityMediaSource.YOUTUBE -> MediaSource.YOUTUBE
    EntityMediaSource.LOCAL -> MediaSource.LOCAL
    EntityMediaSource.DOWNLOAD -> MediaSource.DOWNLOAD
}

/**
 * Ties together history, favorites, and playlists (sections 21, 26, 33, 38)
 * with the two metadata caches ([SongDao] for YouTube tracks, [LocalSongDao]
 * for device tracks) so those features can resolve full, displayable
 * [PlayableItem]s from a bare (trackId, source) reference rather than
 * needing a fresh network/MediaStore fetch every time.
 *
 * [cacheSong] must be called whenever a YouTube track starts playing (see
 * [com.whiplash.music.playback.controller.PlaybackController]) so its
 * metadata is available here later — history/favorites/playlists only ever
 * store references, never full metadata themselves (avoids duplicating the
 * same title/artist/artwork across many tables).
 */
class LibraryRepository(
    private val historyDao: HistoryDao,
    private val favoriteDao: FavoriteDao,
    private val playlistDao: PlaylistDao,
    private val songDao: SongDao,
    private val localSongDao: LocalSongDao,
    private val pinnedDao: PinnedDao,
    private val downloadDao: DownloadDao,
    private val replayTallyDao: com.whiplash.music.data.local.dao.ReplayTallyDao,
    private val playEventDao: com.whiplash.music.data.local.dao.PlayEventDao? = null,
    /** Forgets what the radio learned from listening (called with history clears). */
    private val forgetRadioLearning: () -> Unit = {},
    /** Forgets records that point at a deleted playlist (for example "Save to Playlists"). */
    private val onPlaylistDeleted: (Long) -> Unit = {},
) {

    /** Caches metadata for a YouTube track so it can be resolved later by id alone. */
    suspend fun cacheSong(track: PlayableItem.YoutubeTrack) {
        val fresh = track.toSongEntity(System.currentTimeMillis())
        songDao.upsert(mergeSongDetails(runCatching { songDao.getById(track.id) }.getOrNull(), fresh))
    }

    private fun PlayableItem.YoutubeTrack.toSongEntity(now: Long) = SongEntity(
        id = id,
        title = title,
        artist = artist,
        album = album,
        artworkUrl = artworkUri,
        durationMs = durationMs,
        albumId = null,
        artistId = null,
        cachedAtEpochMs = now,
    )

    suspend fun recordPlayed(item: PlayableItem) {
        historyDao.insert(
            HistoryEntity(
                trackId = item.id,
                source = item.source.toEntity(),
                playedAtEpochMs = System.currentTimeMillis(),
            ),
        )
        // Actually enforce the documented history cap. Without this the
        // table grew by one row per play forever and the "200 recently
        // played" limit existed only as a LIMIT clause on the read side —
        // see HistoryDao.trimToMostRecent.
        runCatching { historyDao.trimToMostRecent(MAX_HISTORY_ENTRIES) }
    }

    fun observeRecentlyPlayed(limit: Int = 50): Flow<List<PlayableItem>> =
        historyDao.observeRecentlyPlayed(limit)
            .map { it.map { h -> h.trackId to h.source.toDomain() } }
            .flatMapResolve()

    /**
     * Clears play history. Replay's monthly tally is listening history too,
     * so it's cleared with it — "clear my history" shouldn't leave a recap
     * of the same plays behind.
     */
    /** Saved details of online songs by id, in [ids] order; ids with no saved details are dropped. */
    suspend fun youtubeTracks(ids: List<String>): List<PlayableItem.YoutubeTrack> {
        if (ids.isEmpty()) return emptyList()
        val byId = ids.distinct().chunked(SQLITE_MAX_VARIABLES).flatMap { songDao.getByIds(it) }.associateBy { it.id }
        return ids.mapNotNull { id ->
            byId[id]?.let {
                PlayableItem.YoutubeTrack(it.id, it.title, it.artist, it.album, it.artworkUrl, it.durationMs)
            }
        }
    }

    suspend fun clearHistory() {
        historyDao.clear()
        replayTallyDao.clear()
        // The radio's skip/complete log is listening history as well.
        playEventDao?.clear()
        forgetRadioLearning()
    }

    // ── 4.7 Monthly Replay ───────────────────────────────────────────────

    private fun PlayableItem.replayRow(nowMs: Long) = com.whiplash.music.data.local.entity.ReplayTallyEntity(
        monthKey = com.whiplash.music.domain.model.replayMonthKey(nowMs),
        trackId = id,
        source = source.toEntity(),
        title = title,
        artist = artist,
        artworkUrl = artworkUri,
        durationMs = durationMs,
        plays = 1,
        listenedMs = 0,
        lastPlayedAtEpochMs = nowMs,
    )

    /** Counts one play of [item] in this month's Replay. */
    suspend fun recordReplayPlay(item: PlayableItem) {
        replayTallyDao.recordPlay(item.replayRow(System.currentTimeMillis()))
    }

    /** Adds [ms] of real listening time for [item] to this month's Replay. */
    suspend fun recordReplayListened(item: PlayableItem, ms: Long) {
        if (ms <= 0) return
        replayTallyDao.recordListened(item.replayRow(System.currentTimeMillis()), ms)
    }

    fun observeReplayMonths(): Flow<List<String>> = replayTallyDao.observeMonths()

    fun observeReplayMonth(monthKey: String): Flow<List<com.whiplash.music.domain.model.ReplayTrackStat>> =
        replayTallyDao.observeMonth(monthKey).map { rows ->
            rows.map {
                com.whiplash.music.domain.model.ReplayTrackStat(
                    trackId = it.trackId,
                    source = it.source.toDomain(),
                    title = it.title,
                    artist = it.artist,
                    artworkUrl = it.artworkUrl,
                    durationMs = it.durationMs,
                    plays = it.plays,
                    listenedMs = it.listenedMs,
                    lastPlayedAtEpochMs = it.lastPlayedAtEpochMs,
                )
            }
        }

    /**
     * Playable items for Replay's songs, in order. Downloads and local files
     * resolve to their files; a streamed song that's no longer in the song
     * cache is rebuilt from Replay's own snapshot so it still plays.
     */
    suspend fun resolveReplayTracks(stats: List<com.whiplash.music.domain.model.ReplayTrackStat>): List<PlayableItem> {
        // Keyed like favorites, since a removed download now resolves to
        // the streamed song (DOWNLOAD and YOUTUBE are the same song).
        val resolved = kotlinx.coroutines.flow.flowOf(stats.map { it.trackId to it.source }).flatMapResolve().first()
            .associateBy { favoriteKey(it.id, it.source) }
        return stats.mapNotNull { stat ->
            resolved[favoriteKey(stat.trackId, stat.source)] ?: if (stat.source == MediaSource.LOCAL) {
                null
            } else {
                PlayableItem.YoutubeTrack(
                    id = stat.trackId,
                    title = stat.title,
                    artist = stat.artist,
                    album = null,
                    artworkUri = stat.artworkUrl,
                    durationMs = stat.durationMs,
                )
            }
        }
    }

    /**
     * Removes [item] from history only (the History screen's own per-item
     * "Remove from history" action) — deliberately distinct from
     * [removeFromSpeedDial], which also unpins: a history-only removal
     * should never silently change a song's pinned status. Pinned songs
     * still show in Speed dial afterward exactly as before, since Speed
     * dial's own query already sources pinned tracks independently of
     * history (see [observePinned]/[speedDial] composition in
     * HomeViewModel).
     */
    suspend fun removeFromHistory(item: PlayableItem) {
        historyDao.removeAllForTrack(item.id, item.source.toEntity())
        // Removing a song from history also takes it out of Replay.
        replayTallyDao.removeTrack(item.id)
    }

    /**
     * Removes [item] from Speed dial (section 31): deletes every history
     * entry for it (so it stops surfacing as "recently played") AND unpins
     * it if it was pinned, since "remove" should fully remove it from the
     * grid regardless of how it got there.
     */
    suspend fun removeFromSpeedDial(item: PlayableItem) {
        historyDao.removeAllForTrack(item.id, item.source.toEntity())
        pinnedDao.remove(item.id, item.source.toEntity())
    }

    /**
     * Favorites, newest first. A song liked once streamed and once from its
     * download is one favorite: only its most recent row is shown.
     */
    fun observeFavorites(): Flow<List<PlayableItem>> =
        favoriteDao.observeAll()
            .map { it.map { fav -> fav.trackId to fav.source.toDomain() } }
            .flatMapResolve()
            .map { it.distinctBy { item -> favoriteKey(item.id, item.source) } }

    fun observeIsFavorite(item: PlayableItem): Flow<Boolean> =
        favoriteDao.observeIsFavorite(item.id, item.source.toEntity())

    suspend fun toggleFavorite(item: PlayableItem, isCurrentlyFavorite: Boolean) {
        if (isCurrentlyFavorite) {
            favoriteDao.remove(item.id, item.source.toEntity())
        } else {
            if (item is PlayableItem.YoutubeTrack) cacheSong(item)
            favoriteDao.add(FavoriteEntity(item.id, item.source.toEntity(), System.currentTimeMillis()))
        }
    }

    /** "SOURCE:id" of every favorite, for showing whether a whole album or playlist is already liked. */
    fun observeFavoriteKeys(): Flow<Set<String>> =
        favoriteDao.observeAll().map { list -> list.mapTo(HashSet()) { favoriteKey(it.trackId, it.source.toDomain()) } }

    /**
     * Adds every song in [items] to Favorites (an album or playlist in one
     * tap). Songs already there are left as they are. The new ones are dated
     * so Favorites lists them in the collection's own order. Returns how
     * many were newly added.
     */
    suspend fun addAllToFavorites(items: List<PlayableItem>): Int {
        val existing = favoriteDao.observeAll().first().mapTo(HashSet()) { favoriteKey(it.trackId, it.source.toDomain()) }
        val toAdd = items.distinctBy { favoriteKey(it.id, it.source) }.filter { favoriteKey(it.id, it.source) !in existing }
        if (toAdd.isEmpty()) return 0
        val youtube = toAdd.filterIsInstance<PlayableItem.YoutubeTrack>()
        if (youtube.isNotEmpty()) youtube.forEach { cacheSong(it) }
        val now = System.currentTimeMillis()
        favoriteDao.addAll(
            toAdd.mapIndexed { i, item -> FavoriteEntity(item.id, item.source.toEntity(), now + (toAdd.size - 1 - i)) },
        )
        return toAdd.size
    }

    /** Empties Favorites (the "Remove all" on the Liked songs page). */
    suspend fun clearFavorites() = favoriteDao.clearAll()

    /** Removes every song in [items] from Favorites. */
    suspend fun removeAllFromFavorites(items: List<PlayableItem>) {
        items.distinctBy { favoriteKey(it.id, it.source) }.forEach { favoriteDao.remove(it.id, it.source.toEntity()) }
    }

    /** Tracks pinned to the Home screen's Speed dial grid (section 31), most-recently-pinned first. */
    fun observePinned(): Flow<List<PlayableItem>> =
        pinnedDao.observeAll()
            .map { it.map { p -> p.trackId to p.source.toDomain() } }
            .flatMapResolve()
            // A removed download now shows as the streamed song, so a song
            // pinned both ways must appear once (Speed dial keys tiles by it).
            .map { it.distinctBy { item -> favoriteKey(item.id, item.source) } }

    fun observeIsPinned(item: PlayableItem): Flow<Boolean> =
        pinnedDao.observeIsPinned(item.id, item.source.toEntity())

    suspend fun togglePinned(item: PlayableItem, isCurrentlyPinned: Boolean) {
        if (isCurrentlyPinned) {
            pinnedDao.remove(item.id, item.source.toEntity())
        } else {
            if (item is PlayableItem.YoutubeTrack) cacheSong(item)
            pinnedDao.add(PinnedEntity(item.id, item.source.toEntity(), System.currentTimeMillis()))
        }
    }

    /** Ids of every playlist that holds the track [trackId]. */
    fun observePlaylistIdsContaining(trackId: String): Flow<Set<Long>> =
        playlistDao.observePlaylistIdsContaining(trackId).map { it.toSet() }

    /** Pinned playlists first (in the order they were pinned), then the rest by last change. */
    fun observePlaylists(): Flow<List<Playlist>> = playlistDao.observeAll().map { entities ->
        com.whiplash.music.domain.model.orderPlaylists(
            entities.map { it to it.pinnedAtEpochMs },
        ).map { Playlist(id = it.id, name = it.name, description = it.description, artworkUrl = it.artworkUrl, pinned = it.pinnedAtEpochMs != null) }
    }

    /**
     * Pins or unpins a playlist. Returns false (and changes nothing) when
     * pinning would exceed [com.whiplash.music.domain.model.MAX_PINNED_PLAYLISTS].
     */
    suspend fun setPlaylistPinned(id: Long, pinned: Boolean): Boolean {
        if (!pinned) {
            playlistDao.setPinnedAt(id, null)
            return true
        }
        val all = playlistDao.observeAll().first()
        if (all.firstOrNull { it.id == id }?.pinnedAtEpochMs != null) return true
        if (!com.whiplash.music.domain.model.canPinAnother(all.count { it.pinnedAtEpochMs != null })) return false
        playlistDao.setPinnedAt(id, System.currentTimeMillis())
        return true
    }

    suspend fun createPlaylist(name: String): Long {
        val now = System.currentTimeMillis()
        return playlistDao.insert(
            com.whiplash.music.data.local.entity.PlaylistEntity(
                name = name,
                createdAtEpochMs = now,
                updatedAtEpochMs = now,
            ),
        )
    }

    /**
     * Creates a playlist holding [items]. If adding the songs fails, the new
     * playlist is deleted again so an import never leaves an empty one behind.
     */
    suspend fun createPlaylistWith(name: String, items: List<PlayableItem>): Long {
        val id = createPlaylist(name)
        try {
            addAllToPlaylist(id, items)
        } catch (e: Exception) {
            runCatching { deletePlaylist(id) }
            throw e
        }
        return id
    }

    suspend fun renamePlaylist(id: Long, name: String, description: String?) {
        playlistDao.rename(id, name, description, System.currentTimeMillis())
    }

    suspend fun deletePlaylist(id: Long) {
        val old = playlistDao.getArtwork(id)
        playlistDao.delete(id)
        deleteOwnCoverFile(old)
        runCatching { onPlaylistDeleted(id) }
    }

    /**
     * Sets a playlist's cover ([PlaylistArt.Auto] clears it). A gallery
     * picture it replaces is deleted from app storage.
     */
    suspend fun setPlaylistArt(id: Long, art: com.whiplash.music.domain.model.PlaylistArt) {
        val old = playlistDao.getArtwork(id)
        val new = com.whiplash.music.domain.model.PlaylistArt.encode(art)
        playlistDao.setArtwork(id, new)
        if (old != new) deleteOwnCoverFile(old)
    }

    /** Deletes a gallery cover copy, but only one inside our own playlist_covers folder. */
    private fun deleteOwnCoverFile(stored: String?) {
        val art = com.whiplash.music.domain.model.PlaylistArt.parse(stored) as? com.whiplash.music.domain.model.PlaylistArt.Image ?: return
        val path = runCatching { android.net.Uri.parse(art.uri).path }.getOrNull() ?: return
        if (!path.contains("/playlist_covers/")) return
        runCatching { java.io.File(path).delete() }
    }

    /**
     * Real, reported crash: rows already inserted before [PlaylistDao.addTrack]'s
     * own duplicate check existed (or from any future code path that
     * bypasses it) leave the same (trackId, source) pair at two different
     * positions in the same playlist — every screen showing a playlist's
     * tracks keys each row by "${item.source}:${item.id}"
     * (PlayableItemsList.itemsIndexed), so a genuine duplicate crashes
     * Compose outright (IllegalArgumentException: "Key ... was already
     * used") rather than just rendering the same song twice. distinctBy
     * here is a permanent safety net independent of the DB-level
     * duplicate check — it makes this method itself correct regardless
     * of whatever state already exists in the table, with no migration
     * required to repair a playlist that became corrupted before the fix.
     */
    fun observePlaylistTracks(playlistId: Long): Flow<List<PlayableItem>> =
        playlistDao.observeTracks(playlistId)
            .map { it.map { t -> t.trackId to t.source.toDomain() } }
            .flatMapResolve()
            .map { it.distinctBy { item -> "${item.source}:${item.id}" } }

    /**
     * Song count and up to four covers for the Playlists page, read with
     * two small queries instead of loading the whole playlist. Gives the
     * same count and covers as [observePlaylistTracks].
     */
    fun observePlaylistSummary(playlistId: Long): Flow<com.whiplash.music.domain.model.PlaylistSummary> =
        kotlinx.coroutines.flow.combine(
            playlistDao.observeShownCount(playlistId),
            playlistDao.observeCoverRows(playlistId),
        ) { count, covers ->
            com.whiplash.music.domain.model.PlaylistSummary(
                songCount = count,
                artworks = covers.mapNotNull { coverUri(it) },
            )
        }.distinctUntilChanged()

    private fun coverUri(row: com.whiplash.music.data.local.dao.PlaylistCoverRow): String? = when (row.art) {
        null -> null
        com.whiplash.music.data.local.dao.LOCAL_ART ->
            row.trackId.toLongOrNull()?.let { com.whiplash.music.domain.model.localArtworkUri(it.toString()) }
        else -> row.art
    }

    /**
     * Adds many songs at once, for imports: the songs' details are saved in
     * one write and the playlist rows in one transaction. Songs already in
     * the playlist are skipped, as with [addToPlaylist]. Returns how many
     * were added.
     */
    suspend fun addAllToPlaylist(playlistId: Long, items: List<PlayableItem>): Int {
        if (items.isEmpty()) return 0
        val now = System.currentTimeMillis()
        val fresh = items.filterIsInstance<PlayableItem.YoutubeTrack>().distinctBy { it.id }.map { it.toSongEntity(now) }
        if (fresh.isNotEmpty()) {
            // Details already saved (album and artist ids, explicit flag from
            // sync) are kept, not wiped by the lighter search result.
            val saved = fresh.map { it.id }.chunked(SQLITE_MAX_VARIABLES).flatMap { songDao.getByIds(it) }.associateBy { it.id }
            songDao.upsertAll(fresh.map { mergeSongDetails(saved[it.id], it) })
        }
        return playlistDao.addTracks(playlistId, items.map { it.id to it.source.toEntity() }, now)
    }

    /** Returns true if [item] was actually added, false if it was already in [playlistId] (see [PlaylistDao.addTrack]'s own doc — a real, reported duplicate-track crash). */
    suspend fun addToPlaylist(playlistId: Long, item: PlayableItem): Boolean {
        if (item is PlayableItem.YoutubeTrack) cacheSong(item)
        return playlistDao.addTrack(playlistId, item.id, item.source.toEntity(), System.currentTimeMillis())
    }

    /** Saves the playlist in the order [items] are listed (see [PlaylistDao.reorder]). */
    suspend fun reorderPlaylist(playlistId: Long, items: List<PlayableItem>): Boolean =
        playlistDao.reorder(playlistId, items.map { it.id })

    suspend fun removeFromPlaylistAt(playlistId: Long, position: Int) =
        playlistDao.removeTrackAt(playlistId, position)

    /**
     * Removes [item] from [playlistId] by id (see [PlaylistDao.removeTrack]
     * for why this is id-based rather than position-based) — backs the
     * Playlist detail screen's "Remove from playlist" action.
     */
    suspend fun removeFromPlaylist(playlistId: Long, item: PlayableItem) =
        playlistDao.removeTrack(playlistId, item.id)

    /**
     * Moves [item] from [fromPlaylistId] to [toPlaylistId] — the
     * "Move to other playlist" action. Removal from the source playlist
     * only runs if the add to the target actually happened (a genuinely
     * new row, not a duplicate) — see [PlaylistDao.addTrack]'s doc.
     *
     * This was previously unconditional (add-then-remove regardless of
     * the add's outcome): a real, reported bug where moving a song into
     * a playlist it was *already* in correctly showed "Already in X" but
     * still silently deleted the song from the source playlist — the
     * user's song vanished from where they were looking at it, with no
     * playlist actually gaining anything, since it was already there.
     * Now a "song already exists in target" outcome is a true no-op: the
     * source is left completely untouched, matching the toast's own
     * "nothing happened" message. Only a genuine move (added = true)
     * removes the source-side row, so the song ends up in exactly one
     * place either way — never in both playlists (the old add-then-
     * remove could momentarily leave it in both, but only ever as an
     * intermediate step toward a state where it now stays in both by design,
     * not because of a partial-failure edge case) and never in neither.
     */
    suspend fun moveToPlaylist(fromPlaylistId: Long, toPlaylistId: Long, item: PlayableItem): Boolean {
        val added = addToPlaylist(toPlaylistId, item)
        if (added) {
            removeFromPlaylist(fromPlaylistId, item)
        }
        return added
    }

    // --- Offline downloads (Library > Downloads, YouTube-Music-style) ---

    /** Completed downloads, most recent first — backs the Downloads tab. */
    fun observeDownloads(): Flow<List<PlayableItem.DownloadedTrack>> =
        downloadDao.observeCompleted().map { entities ->
            entities.map {
                PlayableItem.DownloadedTrack(
                    id = it.id,
                    title = it.title,
                    artist = it.artist,
                    album = it.album,
                    artworkUri = it.artworkPath,
                    durationMs = it.durationMs,
                    fileUri = it.filePath,
                )
            }
        }

    /** Set of ids of every completed download — used to render the small checkmark badge on any matching track anywhere it appears. */
    fun observeDownloadedIds(): Flow<Set<String>> = downloadDao.observeCompletedIds().map { it.toSet() }

    suspend fun removeDownload(id: String, filePath: String) {
        downloadDao.getById(id)?.let { rememberDownloadedSong(it) }
        runCatching { java.io.File(filePath).delete() }
        downloadDao.delete(id)
    }

    /**
     * Keeps a downloaded song's details in the song cache, so favorites,
     * playlists and History can still show it as a streamed song after the
     * download is removed. An existing entry (with its online cover) is
     * left as it is; the download's own cover is a local file that's
     * deleted with it, so it isn't used.
     */
    suspend fun rememberDownloadedSong(download: com.whiplash.music.data.local.entity.DownloadEntity) {
        runCatching {
            if (songDao.getById(download.id) != null) return
            songDao.upsert(
                SongEntity(
                    id = download.id,
                    title = download.title,
                    artist = download.artist,
                    album = download.album,
                    artworkUrl = null,
                    durationMs = download.durationMs,
                    albumId = null,
                    artistId = null,
                    cachedAtEpochMs = System.currentTimeMillis(),
                ),
            )
        }
    }

    /** Resolves a list of (trackId, source) pairs into displayable [PlayableItem]s, silently dropping any that no longer resolve. */
    private fun Flow<List<Pair<String, MediaSource>>>.flatMapResolve(): Flow<List<PlayableItem>> = map { refs ->
        if (refs.isEmpty()) return@map emptyList()

        // DOWNLOAD ids are YouTube ids too: their song details are also read,
        // so a liked or playlisted download still shows once its file is removed.
        val youtubeIds = refs.filter { it.second == MediaSource.YOUTUBE || it.second == MediaSource.DOWNLOAD }.map { it.first }.distinct()
        val localIds = refs.filter { it.second == MediaSource.LOCAL }.mapNotNull { it.first.toLongOrNull() }
        val downloadIds = refs.filter { it.second == MediaSource.DOWNLOAD }.map { it.first }

        val songs = if (youtubeIds.isNotEmpty()) {
            // Chunked to stay under SQLite's SQLITE_MAX_VARIABLE_NUMBER (999 on
            // API < 30, minSdk 26): `getByIds` binds one variable per id, and a
            // large imported YouTube playlist (the app supports pasting a whole
            // playlist link) can hold well over 999 tracks — resolving it in
            // one IN (:ids) query would throw "too many SQL variables" and
            // crash the screen showing that playlist.
            youtubeIds.chunked(SQLITE_MAX_VARIABLES).flatMap { songDao.getByIds(it) }.associateBy { it.id }
        } else {
            emptyMap()
        }
        // One query per chunk rather than one per song.
        val localSongs = if (localIds.isNotEmpty()) {
            localIds.distinct().chunked(SQLITE_MAX_VARIABLES).flatMap { localSongDao.getByIds(it) }.associateBy { it.mediaStoreId.toString() }
        } else {
            emptyMap()
        }
        val downloads = if (downloadIds.isNotEmpty()) {
            downloadIds.distinct().chunked(SQLITE_MAX_VARIABLES).flatMap { downloadDao.getByIds(it) }.associateBy { it.id }
        } else {
            emptyMap()
        }

        fun streamed(id: String) = songs[id]?.let {
            PlayableItem.YoutubeTrack(
                id = it.id,
                title = it.title,
                artist = it.artist,
                album = it.album,
                artworkUri = it.artworkUrl,
                durationMs = it.durationMs,
            )
        }

        refs.mapNotNull { (id, source) ->
            when (source) {
                MediaSource.YOUTUBE -> streamed(id)
                MediaSource.LOCAL -> localSongs[id]?.let {
                    PlayableItem.LocalTrack(
                        id = it.mediaStoreId.toString(),
                        title = it.title,
                        artist = it.artist,
                        album = it.album,
                        // Was null, so a device song in Favorites, History,
                        // a playlist or Speed dial always showed a blank tile.
                        artworkUri = com.whiplash.music.domain.model.localArtworkUri(it.mediaStoreId.toString()),
                        durationMs = it.durationMs,
                        mediaStoreUri = it.uri,
                    )
                }
                // The downloaded file while it exists; once it's removed, the
                // same song streamed. It used to disappear from Favorites,
                // playlists and History instead, with nothing telling you why.
                MediaSource.DOWNLOAD -> downloads[id]?.let {
                    PlayableItem.DownloadedTrack(
                        id = it.id,
                        title = it.title,
                        artist = it.artist,
                        album = it.album,
                        artworkUri = it.artworkPath,
                        durationMs = it.durationMs,
                        fileUri = it.filePath,
                    )
                } ?: streamed(id)
            }
        }
    }

    private companion object {
        /**
         * The real, enforced cap on stored play history — matches the 200
         * the History screen reads (HistoryViewModel.observeRecentlyPlayed)
         * so the table can no longer grow past what is actually reachable.
         */
        const val MAX_HISTORY_ENTRIES = 200

        /**
         * Max ids per `WHERE id IN (:ids)` statement (see [flatMapResolve]).
         * Kept well under SQLite's SQLITE_MAX_VARIABLE_NUMBER (999 on the
         * SQLite shipped with API < 30; minSdk here is 26).
         */
        const val SQLITE_MAX_VARIABLES = 900
    }
}

/**
 * Identity of a favorite across sources ("YOUTUBE:abc", "LOCAL:42"). A
 * download has the YouTube id it came from, so DOWNLOAD and YOUTUBE give
 * the same key: one song, whichever way it was liked.
 */
fun favoriteKey(id: String, source: com.whiplash.music.domain.model.MediaSource): String {
    val same = if (source == com.whiplash.music.domain.model.MediaSource.DOWNLOAD) com.whiplash.music.domain.model.MediaSource.YOUTUBE else source
    return "${same.name}:$id"
}

/**
 * A song's saved details updated with a newer copy: the newer title, artist
 * and cover win, but fields the newer copy doesn't know (album and artist
 * ids, the explicit flag, an album or cover it lacks) keep their saved value.
 */
internal fun mergeSongDetails(saved: SongEntity?, fresh: SongEntity): SongEntity {
    if (saved == null) return fresh
    return fresh.copy(
        album = fresh.album ?: saved.album,
        artworkUrl = fresh.artworkUrl ?: saved.artworkUrl,
        durationMs = fresh.durationMs.takeIf { it > 0 } ?: saved.durationMs,
        albumId = fresh.albumId ?: saved.albumId,
        artistId = fresh.artistId ?: saved.artistId,
        isExplicit = fresh.isExplicit || saved.isExplicit,
    )
}
