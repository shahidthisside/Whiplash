// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import com.whiplash.music.WhiplashApplication
import com.whiplash.music.domain.model.PlayableItem
import com.whiplash.music.ui.theme.GlassConfirmDialog
import com.whiplash.music.ui.theme.GlassSheet
import com.whiplash.music.ui.theme.GlassTextInputDialog

/**
 * The song menu for a song card outside a song list (Explore's Trending,
 * search suggestions): Play next, Add to queue, Favorites, Add to playlist,
 * Start radio, Pin, Download and Share. Shown while [track] isn't null.
 */
@androidx.compose.material3.ExperimentalMaterial3Api
@Composable
fun SongMenuSheet(track: PlayableItem?, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext as? WhiplashApplication ?: return
    val songActions: SongActionsViewModel = viewModel(
        factory = SongActionsViewModelFactory(app.libraryRepository, app.downloadManager),
    )
    val downloadedIds by app.libraryRepository.observeDownloadedIds().collectAsState(initial = emptySet())
    var playlistFor by remember { mutableStateOf<PlayableItem?>(null) }
    var creatingFor by remember { mutableStateOf<PlayableItem?>(null) }
    var removeDownloadFor by remember { mutableStateOf<PlayableItem?>(null) }

    if (track != null) {
        val isFavorite by app.libraryRepository.observeIsFavorite(track).collectAsState(initial = false)
        val isPinned by app.libraryRepository.observeIsPinned(track).collectAsState(initial = false)
        val downloaded = track is PlayableItem.DownloadedTrack || track.id in downloadedIds
        GlassSheet(onDismissRequest = onDismiss) {
            SongActionsContent(
                item = track,
                isFavorite = isFavorite,
                onPlayNext = { app.playbackController.playNext(track); onDismiss() },
                onAddToQueue = { app.playbackController.addToQueue(track); onDismiss() },
                onToggleFavorite = { songActions.toggleFavorite(track, isCurrentlyFavorite = isFavorite); onDismiss() },
                onAddToPlaylist = { playlistFor = track; onDismiss() },
                onStartRadio = if (track is PlayableItem.YoutubeTrack) {
                    { app.playbackController.startRadio(track); onDismiss() }
                } else null,
                onShare = if (track is PlayableItem.YoutubeTrack) {
                    { shareYoutubeTrack(context, track); onDismiss() }
                } else null,
                isPinned = isPinned,
                onTogglePinned = if (track !is PlayableItem.LocalTrack) {
                    { songActions.togglePinned(track, isCurrentlyPinned = isPinned); onDismiss() }
                } else null,
                isDownloaded = downloaded,
                onDownload = if (track is PlayableItem.YoutubeTrack && !downloaded) {
                    { app.downloadManager.startDownload(track); onDismiss() }
                } else null,
                onRemoveDownload = if (downloaded) {
                    { removeDownloadFor = track; onDismiss() }
                } else null,
            )
        }
    }

    val target = playlistFor
    if (target != null) {
        val playlists by app.libraryRepository.observePlaylists().collectAsState(initial = emptyList())
        GlassSheet(onDismissRequest = { playlistFor = null }) {
            AddToPlaylistContent(
                item = target,
                playlists = playlists,
                onSelectPlaylist = { p ->
                    songActions.addToPlaylist(target, p.id, p.name)
                    playlistFor = null
                },
                onCreateNew = { creatingFor = target; playlistFor = null },
            )
        }
    }
    val creating = creatingFor
    if (creating != null) {
        GlassTextInputDialog(
            title = "New playlist",
            confirmLabel = "Create",
            onConfirm = { name ->
                songActions.createPlaylistAndAdd(name, creating)
                creatingFor = null
            },
            onDismiss = { creatingFor = null },
        )
    }
    val removing = removeDownloadFor
    if (removing != null) {
        GlassConfirmDialog(
            title = "Remove download?",
            message = "\"${removing.title}\" will be deleted from this device. You can download it again later.",
            confirmLabel = "Remove",
            dismissLabel = "Cancel",
            onConfirm = {
                songActions.removeDownload(removing.id)
                removeDownloadFor = null
            },
            onDismiss = { removeDownloadFor = null },
        )
    }
}
