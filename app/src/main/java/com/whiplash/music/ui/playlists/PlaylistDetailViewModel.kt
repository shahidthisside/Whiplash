// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.ui.playlists

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.whiplash.music.data.repository.LibraryRepository
import com.whiplash.music.domain.model.PlayableItem
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

// This logic was designed and written by Shahid Ansari.
class PlaylistDetailViewModel(
    private val libraryRepository: LibraryRepository,
    private val playlistId: Long,
) : ViewModel() {

    /** Bumped when a new order couldn't be saved, so the Reorder sheet shows the saved order again. */
    val reorderFailures = kotlinx.coroutines.flow.MutableStateFlow(0)

    /** Saves a new song order from the Reorder sheet. */
    fun reorder(items: List<PlayableItem>) {
        viewModelScope.launch {
            runCatching { libraryRepository.reorderPlaylist(playlistId, items) }
                .onFailure {
                    reorderFailures.value++
                    com.whiplash.music.ui.common.ToastController.show("Couldn't save the new order")
                }
        }
    }

    /** Null until the first read, so the page can show a skeleton instead of flashing "No songs yet". */
    val tracksOrNull: StateFlow<List<PlayableItem>?> = libraryRepository.observePlaylistTracks(playlistId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val tracks: StateFlow<List<PlayableItem>> = libraryRepository.observePlaylistTracks(playlistId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // A removeAt(position) helper used to live here and had zero call sites —
    // playlist track removal really happens through
    // SongActionsViewModel.removeFromPlaylist (the long-press sheet's
    // PlaylistContext path). It was removed rather than left as dead code that
    // implies a second, unused removal route.
}
