// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.ui.player

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.whiplash.music.data.lyrics.LyricsCandidate
import com.whiplash.music.data.lyrics.LyricsSearchState
import com.whiplash.music.ui.theme.GlassButton
import com.whiplash.music.ui.theme.GlassSheet
import com.whiplash.music.ui.theme.GlassTokens
import com.whiplash.music.ui.theme.WhiplashColors

/** What the lyrics screen can ask for beyond showing lyrics: try again, and Search lyrics. */
@Immutable
class LyricsActions(
    val onRetry: () -> Unit,
    /** The current song's cleaned title and first artist, to fill in the search. */
    val suggestedQuery: () -> Pair<String, String>,
    val onSearch: (title: String, artist: String) -> Unit,
    val onPick: (LyricsCandidate) -> Unit,
    val onCloseSearch: () -> Unit,
    /** Drops a picked result and goes back to the automatic lookup. */
    val onUseAutomatic: () -> Unit = {},
)

/**
 * Search lyrics: an editable title and artist, and the LRCLIB entries they
 * find. Opens with the current song filled in and searched. Picking an
 * entry uses its lyrics for this song from then on.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun LyricsSearchSheet(
    state: LyricsSearchState,
    actions: LyricsActions,
    onDismiss: () -> Unit,
) {
    val initial = remember { actions.suggestedQuery() }
    var title by remember { mutableStateOf(initial.first) }
    var artist by remember { mutableStateOf(initial.second) }
    val focus = LocalFocusManager.current
    val search = {
        focus.clearFocus()
        actions.onSearch(title, artist)
    }
    LaunchedEffect(Unit) { if (initial.first.isNotBlank()) actions.onSearch(initial.first, initial.second) }

    GlassSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().imePadding()) {
            Text(
                "Search lyrics",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = WhiplashColors.textPrimary,
            )
            Spacer(Modifier.height(GlassTokens.spaceSm))
            SearchField(value = title, onValueChange = { title = it }, label = "Song", imeAction = ImeAction.Next, onSearch = search)
            Spacer(Modifier.height(GlassTokens.spaceXs))
            SearchField(value = artist, onValueChange = { artist = it }, label = "Artist", imeAction = ImeAction.Search, onSearch = search)
            Spacer(Modifier.height(GlassTokens.spaceSm))
            GlassButton(text = "Search", onClick = search, enabled = title.isNotBlank(), modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(GlassTokens.spaceSm))
            SearchResults(
                state,
                onPick = {
                    actions.onPick(it)
                    onDismiss()
                },
            )
            Spacer(Modifier.height(GlassTokens.spaceSm))
        }
    }
}

@Composable
private fun SearchField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    imeAction: ImeAction,
    onSearch: () -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = imeAction),
        keyboardActions = KeyboardActions(onSearch = { onSearch() }),
        modifier = Modifier.fillMaxWidth(),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = WhiplashColors.textPrimary,
            unfocusedTextColor = WhiplashColors.textPrimary,
            focusedBorderColor = WhiplashColors.accent,
            unfocusedBorderColor = WhiplashColors.glassBorderStrong,
            focusedLabelColor = WhiplashColors.accent,
            unfocusedLabelColor = WhiplashColors.textSecondary,
            cursorColor = WhiplashColors.accent,
        ),
    )
}

@Composable
private fun SearchResults(state: LyricsSearchState, onPick: (LyricsCandidate) -> Unit) {
    when (state) {
        LyricsSearchState.Idle -> Unit
        LyricsSearchState.Loading -> Box(Modifier.fillMaxWidth().padding(GlassTokens.spaceLg), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = WhiplashColors.accent)
        }
        LyricsSearchState.Failed -> Note("Couldn't reach LRCLIB. Check your connection and try again.")
        is LyricsSearchState.Results -> if (state.candidates.isEmpty()) {
            Note("No lyrics found. Try a shorter song name, or check the spelling.")
        } else {
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 360.dp)) {
                items(state.candidates) { candidate ->
                    CandidateRow(candidate, onClick = { onPick(candidate) })
                }
            }
        }
    }
}

@Composable
private fun Note(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = WhiplashColors.textSecondary,
        modifier = Modifier.padding(vertical = GlassTokens.spaceMd),
    )
}

@Composable
private fun CandidateRow(candidate: LyricsCandidate, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = GlassTokens.spaceXs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                candidate.title,
                style = MaterialTheme.typography.bodyLarge,
                color = WhiplashColors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                candidateDetails(candidate),
                style = MaterialTheme.typography.bodySmall,
                color = WhiplashColors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            if (candidate.isSynced) "Synced" else "Plain",
            style = MaterialTheme.typography.labelMedium,
            color = if (candidate.isSynced) WhiplashColors.accent else WhiplashColors.textTertiary,
            modifier = Modifier.padding(start = GlassTokens.spaceSm),
        )
    }
}

/** "Artist · Album · 3:13", leaving out what LRCLIB doesn't have. Visible for testing. */
internal fun candidateDetails(candidate: LyricsCandidate): String = listOfNotNull(
    candidate.artist.takeIf { it.isNotBlank() },
    candidate.album,
    candidate.durationSec?.let { "%d:%02d".format(java.util.Locale.ROOT, it / 60, it % 60) },
).joinToString(" · ")
