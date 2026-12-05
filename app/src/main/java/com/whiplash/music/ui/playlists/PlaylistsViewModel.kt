// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.ui.playlists

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.whiplash.music.data.repository.LibraryRepository
import com.whiplash.music.data.repository.YoutubeSearchRepository
import com.whiplash.music.domain.model.Playlist
import com.whiplash.music.domain.model.toUserFacingMessage
import com.whiplash.music.data.spotify.SpotifyImportReport
import com.whiplash.music.data.spotify.SuggestedSong
import com.whiplash.music.data.spotify.UnmatchedSong
import com.whiplash.music.ui.common.ToastController
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class PlaylistsViewModel(
    private val libraryRepository: LibraryRepository,
    private val youtubeSearchRepository: YoutubeSearchRepository,
    private val spotifyImporter: com.whiplash.music.data.spotify.SpotifyImporter? = null,
    private val reviews: com.whiplash.music.data.spotify.ImportReviewStore? = null,
    private val sources: com.whiplash.music.data.repository.PlaylistSourceStore? = null,
) : ViewModel() {

    /** The name of the playlist already imported from [link], if one exists. */
    fun alreadyImported(link: String): String? {
        val id = sources?.importedFrom(link) ?: return null
        return playlists.value.firstOrNull { it.id == id }?.name
    }

    /** The link a playlist was imported from, for sharing. */
    fun sourceOf(playlistId: Long): String? = sources?.sourceOf(playlistId)

    val playlists: StateFlow<List<Playlist>> = libraryRepository.observePlaylists()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _isImporting = MutableStateFlow(false)
    val isImporting: StateFlow<Boolean> = _isImporting

    /** Where a running import is, for the progress card; null when nothing is importing. */
    private val _importStatus = MutableStateFlow<ImportStatus?>(null)
    val importStatus: StateFlow<ImportStatus?> = _importStatus

    /** Every open import review, by playlist; kept until cleared, so closing the sheet loses nothing. */
    val importReviews: StateFlow<Map<Long, SpotifyImportReport>> = reviews?.reviews ?: MutableStateFlow(emptyMap())

    /** The review whose sheet is showing, if any. */
    private val _openReview = MutableStateFlow<Long?>(null)
    val openReview: StateFlow<Long?> = _openReview

    fun showReview(playlistId: Long) { _openReview.value = playlistId }

    private var importJob: kotlinx.coroutines.Job? = null

    /** Hides the review sheet; the review itself stays until [clearReview]. */
    fun hideReview() { _openReview.value = null }

    /** Stops a running import; nothing is saved. */
    fun cancelImport() {
        importJob?.cancel()
    }

    fun createPlaylist(name: String) {
        viewModelScope.launch {
            libraryRepository.createPlaylist(name)
            ToastController.show("Playlist \"$name\" created")
        }
    }

    fun setPinned(playlist: Playlist, pinned: Boolean) {
        viewModelScope.launch {
            val ok = libraryRepository.setPlaylistPinned(playlist.id, pinned)
            ToastController.show(
                when {
                    !ok -> "You can pin up to ${com.whiplash.music.domain.model.MAX_PINNED_PLAYLISTS} playlists"
                    pinned -> "Pinned \"${playlist.name}\""
                    else -> "Unpinned \"${playlist.name}\""
                },
            )
        }
    }

    /** Sets or clears a playlist's custom cover. */
    fun setCover(playlist: Playlist, art: com.whiplash.music.domain.model.PlaylistArt) {
        viewModelScope.launch {
            libraryRepository.setPlaylistArt(playlist.id, art)
            ToastController.show(if (art == com.whiplash.music.domain.model.PlaylistArt.Auto) "Cover reset to automatic" else "Cover updated")
        }
    }

    /** Copies a gallery picture into app storage and makes it the cover. */
    fun setGalleryCover(context: android.content.Context, playlist: Playlist, source: android.net.Uri) {
        viewModelScope.launch {
            val saved = com.whiplash.music.data.repository.PlaylistCoverStore.import(context.applicationContext, playlist.id, source)
            if (saved == null) {
                ToastController.show("Couldn't use that picture")
                return@launch
            }
            libraryRepository.setPlaylistArt(playlist.id, com.whiplash.music.domain.model.PlaylistArt.Image(saved))
            ToastController.show("Cover updated")
        }
    }

    fun deletePlaylist(id: Long, name: String) {
        viewModelScope.launch {
            libraryRepository.deletePlaylist(id)
            reviews?.remove(id)
            sources?.forget(id)
            ToastController.show("Playlist \"$name\" deleted")
        }
    }

    /** Multi-select: deletes every playlist in [playlists], one toast. */
    fun deletePlaylists(playlists: List<Playlist>) {
        viewModelScope.launch {
            playlists.forEach { libraryRepository.deletePlaylist(it.id); reviews?.remove(it.id); sources?.forget(it.id) }
            ToastController.show(if (playlists.size == 1) "Playlist \"${playlists[0].name}\" deleted" else "${playlists.size} playlists deleted")
        }
    }

    /** Multi-select: pins or unpins [playlists], stopping at the pin limit. */
    fun setPinnedAll(playlists: List<Playlist>, pinned: Boolean) {
        viewModelScope.launch {
            var changed = 0
            var hitLimit = false
            for (p in playlists) {
                if (p.pinned == pinned) continue
                if (libraryRepository.setPlaylistPinned(p.id, pinned)) changed++ else { hitLimit = true; break }
            }
            ToastController.show(
                when {
                    hitLimit -> "You can pin up to ${com.whiplash.music.domain.model.MAX_PINNED_PLAYLISTS} playlists"
                    pinned -> if (changed == 1) "Pinned 1 playlist" else "Pinned $changed playlists"
                    else -> if (changed == 1) "Unpinned 1 playlist" else "Unpinned $changed playlists"
                },
            )
        }
    }

    fun renamePlaylist(id: Long, name: String, description: String?) {
        viewModelScope.launch {
            libraryRepository.renamePlaylist(id, name, description)
            ToastController.show("Playlist renamed to \"$name\"")
        }
    }

    /**
     * Imports a YouTube/YouTube Music playlist by URL: extracts its real
     * title and tracks via [YoutubeSearchRepository.importPlaylist], then
     * creates a genuine local playlist and adds every resolved track to
     * it — the same [LibraryRepository.createPlaylist]/[LibraryRepository.addToPlaylist]
     * path a manually-created playlist uses, so an imported playlist is
     * a completely normal playlist afterward (rename/delete/reorder/play
     * all work exactly the same, since there's no separate "imported
     * playlist" concept — just a playlist that happened to be seeded
     * from an import instead of one-at-a-time adds).
     *
     * Never silently produces an empty "playlist" for a genuinely
     * invalid link: a URL that NewPipeExtractor can't resolve at all
     * throws before any playlist is created, surfaced as a plain toast
     * rather than a raw exception message (matching the app's existing
     * "no internet" / "couldn't play this song" error-toast convention).
     * A URL that resolves but whose tracks can't be matched/resolved
     * (e.g. every video since removed) still creates the playlist with
     * its real name, since that reflects what genuinely happened, but
     * reports 0 tracks imported rather than claiming success either way.
     */
    fun importPlaylist(pasted: String) {
        if (_isImporting.value) return
        // A shared message ("Check out this playlist https://…") carries the link inside it.
        val url = Regex("""https?://\S+""").find(pasted)?.value?.trimEnd('.', ',', ')', '!', '?') ?: pasted.trim()
        if (com.whiplash.music.data.spotify.SpotifyLink.looksLikeSpotify(url) && spotifyImporter != null) {
            importFromSpotify(url, spotifyImporter)
            return
        }
        importJob = viewModelScope.launch {
            _isImporting.value = true
            _importStatus.value = ImportStatus(ImportSource.YOUTUBE, name = null, done = 0, total = 0)
            var saved = false
            try {
                val imported = youtubeSearchRepository.importPlaylist(url)
                val playlistName = imported.name.ifBlank { "Imported playlist" }
                // Saved in one go so a cancel at this point can't leave a half
                // playlist; once saving starts, the import finishes and says so.
                kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                    saved = true
                    val playlistId = libraryRepository.createPlaylistWith(playlistName, imported.tracks)
                    sources?.record(playlistId, url)
                    ToastController.show(
                        if (imported.tracks.isEmpty()) {
                            "Imported \"$playlistName\" but couldn't match any tracks"
                        } else {
                            "Imported \"$playlistName\" (${imported.tracks.size} songs)"
                        },
                    )
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                if (!saved) ToastController.show("Import cancelled")
                throw e
            } catch (e: Exception) {
                ToastController.show("Couldn't import that playlist link")
            } finally {
                _isImporting.value = false
                _importStatus.value = null
                importJob = null
            }
        }
    }

    /**
     * Imports a public Spotify playlist or album: reads its songs, finds each
     * on YouTube Music ([com.whiplash.music.data.spotify.SpotifyImporter]),
     * and saves the ones found as a normal playlist in Spotify's order. The
     * playlist is only created once there is something to put in it.
     */
    private fun importFromSpotify(link: String, importer: com.whiplash.music.data.spotify.SpotifyImporter) {
        importJob = viewModelScope.launch {
            _isImporting.value = true
            _importStatus.value = ImportStatus(ImportSource.SPOTIFY, name = null, done = 0, total = 0)
            var saved = false
            try {
                val result = importer.import(link) { p ->
                    if (p is com.whiplash.music.data.spotify.SpotifyImportProgress.Matching) {
                        _importStatus.value = ImportStatus(ImportSource.SPOTIFY, p.name, p.done, p.total)
                    }
                }
                val collection = result.collection
                val name = collection.name
                when {
                    collection.tracks.isEmpty() -> ToastController.show("\"$name\" has no songs to import")
                    result.matched.isEmpty() -> ToastController.show("Couldn't find any of these songs on YouTube Music")
                    // Created, filled and its review saved in one go, so leaving the
                    // screen or a late Cancel can't leave a half-saved import.
                    else -> kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                        saved = true
                        val playlistId = libraryRepository.createPlaylistWith(name, result.matched)
                        sources?.record(playlistId, link)
                        if (result.unmatched.isEmpty() && !collection.isPartial) {
                            ToastController.show("Imported \"$name\" (${songs(result.matched.size)})")
                        } else {
                            reviews?.put(SpotifyImportReport(
                                playlistId = playlistId,
                                playlistName = name,
                                // An album's songs share one cover; a grid of it four times says nothing.
                                covers = result.matched.mapNotNull { it.artworkUri }.distinct()
                                    .take(if (collection.kind == com.whiplash.music.data.spotify.SpotifyLink.Kind.ALBUM) 1 else 4),
                                imported = result.matched.size,
                                read = collection.tracks.size,
                                unmatched = result.unmatched.mapIndexed { i, t ->
                                    UnmatchedSong(t.title, t.artistLine, result.alternatives.getOrNull(i).orEmpty().map { a -> SuggestedSong(a.track, a.difference.label) })
                                },
                                onlyFirst = if (collection.isPartial) collection.tracks.size else null,
                            ))
                            // Said here too, in case the import finished while another tab was open.
                            ToastController.show("Imported \"$name\" (${songs(result.matched.size)}). Some songs need a look in Playlists.")
                            _openReview.value = playlistId
                        }
                    }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                if (!saved) ToastController.show("Import cancelled")
                throw e
            } catch (e: com.whiplash.music.data.spotify.SpotifyNotFoundException) {
                ToastController.show("That Spotify playlist is private or no longer exists")
            } catch (e: IllegalArgumentException) {
                ToastController.show("Paste a link to a Spotify playlist or album")
            } catch (e: Exception) {
                android.util.Log.w("PlaylistsViewModel", "Spotify import failed: ${e.javaClass.simpleName}")
                ToastController.show(e.toUserFacingMessage("Couldn't import that Spotify link. Try again in a moment."))
            } finally {
                _isImporting.value = false
                _importStatus.value = null
                importJob = null
            }
        }
    }

    private fun songs(n: Int) = if (n == 1) "1 song" else "$n songs"

    /** Adds a suggested song in place of one that had no exact match. */
    fun addSuggestion(playlistId: Long, song: UnmatchedSong, suggestion: SuggestedSong) {
        val store = reviews ?: return
        viewModelScope.launch {
            val added = store.addSuggestion(playlistId, song, suggestion)
            ToastController.show(if (added) "Added \"${suggestion.track.title}\"" else "Already in this playlist")
        }
    }

    /** Adds the best suggestion for every song still missing one. */
    fun addAllSuggestions(playlistId: Long) {
        val store = reviews ?: return
        viewModelScope.launch {
            val n = store.addAllSuggestions(playlistId)
            ToastController.show(if (n == 1) "Added 1 song" else "Added $n songs")
        }
    }

    /** The listener is finished with this review; it won't be offered again. */
    fun clearReview(playlistId: Long) {
        reviews?.remove(playlistId)
        if (_openReview.value == playlistId) _openReview.value = null
    }
}

enum class ImportSource { SPOTIFY, YOUTUBE }

/** A running import: [name] once the playlist has been read, and songs matched so far ([total] 0 while reading). */
data class ImportStatus(val source: ImportSource, val name: String?, val done: Int, val total: Int)
