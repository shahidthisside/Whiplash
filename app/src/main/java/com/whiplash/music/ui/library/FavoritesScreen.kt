// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Image
import androidx.compose.ui.unit.dp
import com.whiplash.music.ui.theme.appBackground
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.material.icons.filled.DeleteOutline
import kotlinx.coroutines.launch
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import com.whiplash.music.WhiplashApplication
import com.whiplash.music.domain.model.PlayableItem
import com.whiplash.music.ui.player.PlayableItemsList
import com.whiplash.music.ui.theme.GlassTokens
import com.whiplash.music.ui.theme.PlainIconButton
import com.whiplash.music.ui.theme.WhiplashColors

// ref wl-sa26-7f3c92
/**
 * Favorites/Liked Songs screen (sections 26, 33, 37). Backed by
 * [com.whiplash.music.data.repository.LibraryRepository.observeFavorites],
 * built in the queue/favorites work but not yet exposed in any screen.
 */
@androidx.compose.material3.ExperimentalMaterial3Api
@Composable
fun FavoritesScreen(
    onPlayQueue: (queue: List<PlayableItem>, startIndex: Int) -> Unit,
    onBack: () -> Unit = {},
    /** Space taken by the app header, kept clear while the page is empty. */
    topInset: androidx.compose.ui.unit.Dp = 0.dp,
) {
    val context = LocalContext.current
    val app = context.applicationContext as WhiplashApplication
    val viewModel: FavoritesViewModel = viewModel(factory = FavoritesViewModelFactory(app.libraryRepository))
    val favorites by viewModel.favorites.collectAsState()
    ModernFavorites(favorites, onPlayQueue, onBack, topInset)
}

/**
 * Liked songs as a collection page: gradient heart cover, song count and
 * running time, Play / Shuffle / Download, filter and sort. The system Back
 * gesture still returns to Home, as on the other tabs.
 */
@androidx.compose.material3.ExperimentalMaterial3Api
@Composable
private fun ModernFavorites(
    favorites: List<PlayableItem>,
    onPlayQueue: (List<PlayableItem>, Int) -> Unit,
    onBack: () -> Unit,
    topInset: androidx.compose.ui.unit.Dp,
) {
    val tint = LIKED_TINT
    // With songs in it, the page opens with a cover edge to edge (the latest
    // liked song's, or one the listener picked), like the other collection pages.
    val blended = favorites.isNotEmpty()
    val coverState = com.whiplash.music.ui.theme.rememberCoverScrollState()
    val coverChoice = com.whiplash.music.ui.localmusic.rememberLibraryCoverChoice("favorites")
    var changingCover by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    val app = androidx.compose.ui.platform.LocalContext.current.applicationContext as? com.whiplash.music.WhiplashApplication
    var confirmClear by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    if (confirmClear && app != null) {
        val count = favorites.size
        com.whiplash.music.ui.theme.GlassConfirmDialog(
            title = "Remove all from Favorites?",
            message = "${if (count == 1) "1 song" else "$count songs"} will be removed from Favorites.",
            confirmLabel = "Remove all",
            onConfirm = {
                confirmClear = false
                com.whiplash.music.ui.common.UiActionScope.scope.launch {
                    runCatching { app.libraryRepository.clearFavorites() }
                        .onSuccess { com.whiplash.music.ui.common.ToastController.show("Favorites cleared") }
                        .onFailure { com.whiplash.music.ui.common.ToastController.show("Couldn't clear Favorites") }
                }
            },
            onDismiss = { confirmClear = false },
        )
    }
    androidx.compose.foundation.layout.Box(
        modifier = if (blended) with(coverState) { Modifier.fillMaxSize().appBackground().coverPage() }
        else Modifier.fillMaxSize().padding(top = topInset),
    ) {
    com.whiplash.music.ui.common.TrackCollectionPage(
        items = favorites,
        eyebrow = "Collection",
        title = "Liked songs",
        tint = tint,
        cover = { m ->
            val uri = com.whiplash.music.ui.localmusic.libraryCoverUri(coverChoice, favorites)
            if (blended && uri != null) {
                com.whiplash.music.ui.theme.ArtworkWithFallback(artworkUri = uri, seed = uri, modifier = m)
            } else {
                com.whiplash.music.ui.theme.GradientIconCover(Icons.Filled.Favorite, tint, m)
            }
        },
        coverState = if (blended) coverState else null,
        onPlayQueue = onPlayQueue,
        sortKey = "favorites",
        defaultSortLabel = "Recently liked",
        modifier = if (blended) Modifier else Modifier.padding(horizontal = GlassTokens.spaceMd),
        heroActions = {
            if (favorites.isNotEmpty()) {
                com.whiplash.music.ui.common.BatchDownloadIconButton(batchName = "Liked songs", tracks = favorites)
                com.whiplash.music.ui.theme.PlainIconButton(contentDescription = "Remove all from Favorites", onClick = { confirmClear = true }) {
                    androidx.compose.material3.Icon(
                        androidx.compose.material.icons.Icons.Filled.DeleteOutline,
                        contentDescription = null,
                        tint = com.whiplash.music.ui.theme.WhiplashColors.textSecondary,
                    )
                }
            }
        },
        emptyContent = {
            com.whiplash.music.ui.theme.CollectionEmptyState(
                icon = Icons.Outlined.FavoriteBorder,
                title = "No liked songs yet",
                message = "Tap the heart in the player, or long-press any song and choose Add to favorites.",
                tint = tint,
            )
        },
    )
    if (blended) {
        com.whiplash.music.ui.theme.CoverTopBar(state = coverState, title = "Liked songs", onBack = onBack) {
            val ink = androidx.compose.material3.LocalContentColor.current
            com.whiplash.music.ui.theme.PlainIconButton(contentDescription = "Change cover of Liked songs", onClick = { changingCover = true }, size = 48.dp) {
                androidx.compose.material3.Icon(Icons.Filled.Image, contentDescription = null, tint = ink)
            }
        }
    }
    }
    if (changingCover && blended) {
        com.whiplash.music.ui.localmusic.LibraryCoverSheet(
            page = "favorites",
            title = "Liked songs",
            tracks = favorites,
            stored = coverChoice,
            onClose = { changingCover = false },
        )
    }
}

/** Pink used for the Liked songs page. */
internal val LIKED_TINT = androidx.compose.ui.graphics.Color(0xFFE0648B)
