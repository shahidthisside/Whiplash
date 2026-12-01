// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.ui.playlists

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import com.whiplash.music.WhiplashApplication
import com.whiplash.music.domain.model.PlayableItem
import com.whiplash.music.domain.model.Playlist
import com.whiplash.music.ui.player.PlayableItemsList
import com.whiplash.music.ui.theme.GlassTokens
import com.whiplash.music.ui.theme.PlainIconButton
import com.whiplash.music.ui.theme.WhiplashColors

/** Playlist detail screen (section 38): all tracks in the playlist, play/shuffle, remove. */
@androidx.compose.material3.ExperimentalMaterial3Api
@Composable
fun PlaylistDetailScreen(
    playlist: Playlist,
    onBack: () -> Unit,
    onPlayQueue: (queue: List<PlayableItem>, startIndex: Int) -> Unit,
) {
    val context = LocalContext.current
    val app = context.applicationContext as WhiplashApplication
    val viewModel: PlaylistDetailViewModel = viewModel(
        // Real, reported bug: this screen's viewModel() call site never
        // changes when the open playlist changes — only the `playlist`
        // parameter's value does — so without an explicit key, Compose
        // reused the SAME PlaylistDetailViewModel instance (and therefore
        // its already-collecting `tracks` StateFlow, still bound to
        // whichever playlist.id it was FIRST constructed with) across
        // completely different playlists. That showed up as one playlist's
        // songs appearing inside another right after switching, until the
        // app was force-stopped and the ViewModel was finally torn down.
        // Keying explicitly by playlist.id forces a fresh ViewModel (and a
        // fresh tracks query) per distinct playlist.
        key = "playlist_detail_${playlist.id}",
        factory = PlaylistDetailViewModelFactory(app.libraryRepository, playlist.id),
    )
    val loadedTracks by viewModel.tracksOrNull.collectAsState()
    val tracks = loadedTracks.orEmpty()
    // An import review for this playlist, reachable here too.
    val reviews by app.importReviewStore.reviews.collectAsState()
    val review = reviews[playlist.id]?.takeIf { it.pending > 0 }
    var reviewOpen by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    var shareOpen by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    if (shareOpen) {
        PlaylistShareSheet(playlist.name, tracks, app.playlistSourceStore.sourceOf(playlist.id), onDismiss = { shareOpen = false })
    }
    var reorderOpen by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    // Fewer than two songs left (removed elsewhere): nothing to reorder, so the sheet closes for good.
    androidx.compose.runtime.LaunchedEffect(tracks.size, loadedTracks == null) {
        if (loadedTracks != null && tracks.size < 2) reorderOpen = false
    }
    if (reorderOpen && tracks.size >= 2) {
        val failures by viewModel.reorderFailures.collectAsState()
        PlaylistReorderSheet(tracks = tracks, onMove = viewModel::reorder, onDismiss = { reorderOpen = false }, resetSignal = failures)
    }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    ModernPlaylistDetail(
        playlist, tracks, onBack, onPlayQueue,
        loading = loadedTracks == null,
        onShare = { shareOpen = true },
        onReorder = { reorderOpen = true },
    ) {
        if (review != null) {
            ImportReviewBanner(
                review = review,
                onReview = { reviewOpen = true },
                onClear = { app.importReviewStore.remove(playlist.id) },
                showName = false,
                modifier = Modifier.padding(bottom = GlassTokens.spaceSm),
            )
        }
    }
    reviews[playlist.id]?.takeIf { reviewOpen }?.let { r ->
        SpotifyImportReportSheet(
            report = r,
            onOpen = { reviewOpen = false },
            onDismiss = { reviewOpen = false },
            onAddSuggestion = { song, s ->
                scope.launch {
                    val added = app.importReviewStore.addSuggestion(playlist.id, song, s)
                    com.whiplash.music.ui.common.ToastController.show(if (added) "Added \"${s.track.title}\"" else "Already in this playlist")
                }
            },
            onAddAllSuggestions = {
                scope.launch {
                    val n = app.importReviewStore.addAllSuggestions(playlist.id)
                    com.whiplash.music.ui.common.ToastController.show(if (n == 1) "Added 1 song" else "Added $n songs")
                }
            },
        )
    }
}


/**
 * Playlist page as a collection: back row, then a hero with the cover
 * mosaic (or a tinted tile for an empty playlist), song count and running
 * time, Play / Shuffle / Download, filter and sort, then the songs.
 */
@androidx.compose.material3.ExperimentalMaterial3Api
@Composable
private fun ModernPlaylistDetail(
    playlist: Playlist,
    tracks: List<PlayableItem>,
    onBack: () -> Unit,
    onPlayQueue: (List<PlayableItem>, Int) -> Unit,
    loading: Boolean = false,
    onShare: () -> Unit = {},
    onReorder: () -> Unit = {},
    /** Shown under the back row, e.g. an import review reminder. */
    banner: @Composable () -> Unit = {},
) {
    val tint = com.whiplash.music.ui.theme.tintForName(playlist.name)
    Column(modifier = Modifier.fillMaxSize().padding(horizontal = GlassTokens.spaceMd)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = GlassTokens.spaceXs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PlainIconButton(contentDescription = "Back", onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = WhiplashColors.textPrimary)
            }
            androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
            if (tracks.size >= 2) {
                PlainIconButton(contentDescription = "Reorder songs in ${playlist.name}", onClick = onReorder, size = 48.dp) {
                    Icon(Icons.Filled.SwapVert, contentDescription = null, tint = WhiplashColors.textPrimary)
                }
            }
            if (tracks.isNotEmpty()) {
                PlainIconButton(contentDescription = "Share ${playlist.name}", onClick = onShare, size = 48.dp) {
                    Icon(Icons.Filled.Share, contentDescription = null, tint = WhiplashColors.textPrimary)
                }
            }
        }
        banner()
        if (loading) {
            com.whiplash.music.ui.theme.CollectionPageSkeleton(rows = 6)
            return@Column
        }
        com.whiplash.music.ui.common.TrackCollectionPage(
            items = tracks,
            eyebrow = if (playlist.pinned) "Pinned playlist" else "Playlist",
            title = playlist.name,
            tint = tint,
            cover = { m ->
                PlaylistArtwork(
                    playlist = playlist,
                    tracks = tracks,
                    modifier = m,
                    cornerRadius = com.whiplash.music.ui.theme.WhiplashRadius.medium,
                    emptyTile = { em -> com.whiplash.music.ui.theme.GradientIconCover(Icons.AutoMirrored.Filled.QueueMusic, tint, em) },
                )
            },
            onPlayQueue = onPlayQueue,
            sortKey = "playlist_${playlist.id}",
            defaultSortLabel = "Playlist order",
            playlistContext = com.whiplash.music.ui.player.PlaylistContext(playlist.id, playlist.name),
            heroActions = {
                if (tracks.isNotEmpty()) {
                    com.whiplash.music.ui.common.FavoriteAllIconButton(name = playlist.name, tracks = tracks)
                    com.whiplash.music.ui.common.BatchDownloadIconButton(batchName = playlist.name, tracks = tracks)
                }
            },
            emptyContent = {
                com.whiplash.music.ui.theme.CollectionEmptyState(
                    icon = Icons.AutoMirrored.Filled.QueueMusic,
                    title = "This playlist is empty",
                    message = "Long-press any song, or open its \u22ee menu, and choose Add to playlist.",
                    tint = tint,
                )
            },
        )
    }
}
