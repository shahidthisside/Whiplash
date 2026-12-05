// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.ui.localmusic

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.whiplash.music.WhiplashApplication
import com.whiplash.music.data.repository.PlaylistCoverStore
import com.whiplash.music.domain.model.PlayableItem
import com.whiplash.music.ui.common.ToastController
import com.whiplash.music.ui.playlists.CoverOptionRow
import com.whiplash.music.ui.theme.ArtworkWithFallback
import com.whiplash.music.ui.theme.GlassArtworkThumbnail
import com.whiplash.music.ui.theme.GlassSheet
import com.whiplash.music.ui.theme.GlassTokens
import com.whiplash.music.ui.theme.WhiplashColors
import com.whiplash.music.ui.theme.WhiplashRadius
import kotlinx.coroutines.launch
import java.io.File

private const val SONG = "song:"
private const val IMAGE = "image:"
private const val FOLDER = "library_covers"
private val coverScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main.immediate)

/**
 * The cover a Library page shows: the one the listener picked, or the first
 * song's cover. A picked song cover whose song has gone, or a gallery copy
 * that was removed, falls back to the first song's.
 */
internal fun libraryCoverUri(stored: String?, tracks: List<PlayableItem>): String? {
    val auto = tracks.firstOrNull { it.artworkUri != null }?.artworkUri
    return when {
        stored == null -> auto
        stored.startsWith(SONG) -> stored.removePrefix(SONG).takeIf { uri -> tracks.any { it.artworkUri == uri } } ?: auto
        stored.startsWith(IMAGE) -> stored.removePrefix(IMAGE).takeIf { ownFile(it)?.exists() == true } ?: auto
        else -> auto
    }
}

/** The saved gallery copy behind [uri], only if it's inside our own folder. */
private fun ownFile(uri: String): File? {
    val path = runCatching { android.net.Uri.parse(uri).path }.getOrNull() ?: return null
    return if (path.contains("/$FOLDER/")) File(path) else null
}

/** What [page]'s cover is set to, from Settings (null = first song's cover). */
@Composable
internal fun rememberLibraryCoverChoice(page: String): String? {
    val app = LocalContext.current.applicationContext as? WhiplashApplication ?: return null
    val flow = remember(page) { app.settingsRepository.libraryCover(page) }
    return flow.collectAsState(initial = null).value
}

/**
 * "Change cover" for a Library page: First song's cover, Choose from songs
 * (one cover) and Choose from gallery. Shown while [open]; [onClose] hides it.
 */
@androidx.compose.material3.ExperimentalMaterial3Api
@Composable
internal fun LibraryCoverSheet(
    page: String,
    title: String,
    tracks: List<PlayableItem>,
    stored: String?,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val app = context.applicationContext as? WhiplashApplication ?: return
    // Not tied to the sheet: picking a cover closes it straight away, and the
    // save (and copying a gallery picture) must still finish.
    val scope = coverScope
    var pickingSong by remember { mutableStateOf(false) }

    fun save(value: String?) {
        scope.launch {
            val old = stored
            app.settingsRepository.setLibraryCover(page, value)
            if (old != value && old?.startsWith(IMAGE) == true) {
                runCatching { ownFile(old.removePrefix(IMAGE))?.delete() }
            }
            ToastController.show("Cover updated")
        }
    }

    val gallery = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val saved = PlaylistCoverStore.import(context.applicationContext, page.hashCode().toLong(), uri, FOLDER)
                if (saved == null) ToastController.show("Couldn't use that picture") else save(IMAGE + saved)
            }
        }
        onClose()
    }

    val choices = remember(tracks) { tracks.filter { it.artworkUri != null }.distinctBy { it.artworkUri } }
    val current = libraryCoverUri(stored, tracks)

    GlassSheet(onDismissRequest = onClose) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = GlassTokens.spaceMd)) {
                ArtworkWithFallback(
                    artworkUri = current,
                    seed = current ?: title,
                    modifier = Modifier.size(64.dp).clip(RoundedCornerShape(WhiplashRadius.small)),
                )
                Column(modifier = Modifier.padding(start = GlassTokens.spaceMd).weight(1f)) {
                    Text(if (pickingSong) "Choose a song's cover" else "Cover", style = MaterialTheme.typography.titleMedium, color = WhiplashColors.textPrimary)
                    Text(title, style = MaterialTheme.typography.bodySmall, color = WhiplashColors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (!pickingSong) {
                CoverOptionRow(
                    icon = Icons.Filled.AutoAwesome,
                    title = "First song's cover",
                    subtitle = "Changes with the first song in the list",
                    checked = stored == null,
                    onClick = { if (stored != null) save(null); onClose() },
                )
                CoverOptionRow(
                    icon = Icons.Filled.GridView,
                    title = "Choose from songs",
                    subtitle = if (choices.isNotEmpty()) "Use any song's cover" else "No song here has a cover",
                    checked = stored?.startsWith(SONG) == true,
                    enabled = choices.isNotEmpty(),
                    onClick = { pickingSong = true },
                )
                CoverOptionRow(
                    icon = Icons.Filled.PhotoLibrary,
                    title = "Choose from gallery",
                    subtitle = "Use any picture on this phone",
                    checked = stored?.startsWith(IMAGE) == true,
                    onClick = {
                        gallery.launch(
                            androidx.activity.result.PickVisualMediaRequest(
                                androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly,
                            ),
                        )
                    },
                )
            } else {
                LazyColumn(modifier = Modifier.heightIn(max = 380.dp)) {
                    items(choices, key = { it.artworkUri!! }) { track ->
                        val uri = track.artworkUri!!
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(WhiplashRadius.small))
                                .clickable(role = Role.Button) { save(SONG + uri); onClose() }
                                .padding(horizontal = GlassTokens.spaceXs, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            GlassArtworkThumbnail(artworkUri = uri)
                            Column(modifier = Modifier.padding(start = GlassTokens.spaceMd).weight(1f)) {
                                Text(track.title, style = MaterialTheme.typography.bodyLarge, color = WhiplashColors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(track.artist, style = MaterialTheme.typography.bodySmall, color = WhiplashColors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            if (uri == current) Icon(Icons.Filled.Check, contentDescription = "Current", tint = WhiplashColors.accent)
                        }
                    }
                }
                Spacer(Modifier.padding(top = GlassTokens.spaceSm))
            }
        }
    }
}
