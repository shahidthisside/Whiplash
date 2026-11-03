// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.ui.playlists

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.CreationExtras
import com.whiplash.music.data.repository.LibraryRepository
import com.whiplash.music.data.repository.YoutubeSearchRepository

class PlaylistsViewModelFactory(
    private val libraryRepository: LibraryRepository,
    private val youtubeSearchRepository: YoutubeSearchRepository,
    private val spotifyImporter: com.whiplash.music.data.spotify.SpotifyImporter? = null,
    private val reviews: com.whiplash.music.data.spotify.ImportReviewStore? = null,
    private val sources: com.whiplash.music.data.repository.PlaylistSourceStore? = null,
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T {
        @Suppress("UNCHECKED_CAST")
        return PlaylistsViewModel(libraryRepository, youtubeSearchRepository, spotifyImporter, reviews, sources) as T
    }
}
