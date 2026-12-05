// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.whiplash.music.ui.theme.fullBleed
import com.whiplash.music.domain.model.PlayableItem
import com.whiplash.music.ui.player.PlayableItemsList
import com.whiplash.music.ui.player.PlaylistContext
import com.whiplash.music.ui.theme.CollectionHero
import com.whiplash.music.ui.theme.GlassSearchField
import com.whiplash.music.ui.theme.GlassTokens
import com.whiplash.music.ui.theme.PlainIconButton
import com.whiplash.music.ui.theme.TrackSort
import com.whiplash.music.ui.theme.TrackSortSheet
import com.whiplash.music.ui.theme.WhiplashColors
import com.whiplash.music.ui.theme.collectionSummary

/**
 * A song collection page body: the [CollectionHero] header, then a filter
 * field and sort button, then the songs. The header scrolls with the list
 * so large covers never trap the songs below the fold.
 *
 * Play and Shuffle use what's on screen, so a sorted or filtered view plays
 * in the order shown. [emptyContent] replaces the list when there are no
 * songs at all.
 */
@androidx.compose.material3.ExperimentalMaterial3Api
@Composable
fun TrackCollectionPage(
    items: List<PlayableItem>,
    eyebrow: String,
    title: String,
    tint: Color,
    cover: @Composable (Modifier) -> Unit,
    onPlayQueue: (List<PlayableItem>, Int) -> Unit,
    sortKey: String,
    defaultSortLabel: String,
    emptyContent: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    subtitlePrefix: String? = null,
    playlistContext: PlaylistContext? = null,
    heroActions: @Composable RowScope.() -> Unit = {},
    /**
     * When set, the page uses the edge-to-edge blended cover header (album
     * page style) instead of [CollectionHero], drawn from the top of the
     * screen. The caller draws its own [com.whiplash.music.ui.theme.CoverTopBar].
     */
    coverState: com.whiplash.music.ui.theme.CoverScrollState? = null,
    /** Shown under the header, e.g. an import review reminder. */
    headerExtra: @Composable () -> Unit = {},
) {
    var sortName by rememberSaveable(sortKey) { mutableStateOf(TrackSort.DEFAULT.name) }
    val sort = TrackSort.valueOf(sortName)
    var query by rememberSaveable(sortKey) { mutableStateOf("") }
    var showSort by remember { mutableStateOf(false) }

    // The filter field only shows with 2+ songs; with fewer the filter is off,
    // or a leftover one would hide every song with no way to clear it.
    val filterOn = items.size >= 2
    val visible = remember(items, sort, query, filterOn) {
        val q = if (filterOn) query.trim() else ""
        val filtered = if (q.isEmpty()) items else items.filter {
            it.title.contains(q, ignoreCase = true) ||
                it.artist.contains(q, ignoreCase = true) ||
                it.album?.contains(q, ignoreCase = true) == true
        }
        sort.apply(filtered)
    }
    val summary = listOfNotNull(subtitlePrefix, collectionSummary(items)).joinToString(" · ")

    val header: @Composable () -> Unit = {
        Column {
            val heroSubtitle = if (items.isEmpty()) listOfNotNull(subtitlePrefix, "No songs yet").joinToString(" · ") else summary
            val onPlay: (() -> Unit)? = if (visible.isNotEmpty()) ({ onPlayQueue(visible, 0) }) else null
            val onShuffle: (() -> Unit)? = if (visible.isNotEmpty()) ({ onPlayQueue(visible.shuffled(), 0) }) else null
            if (coverState != null) {
                BlendedCollectionHero(eyebrow, title, heroSubtitle, cover, onPlay, onShuffle, coverState, heroActions)
            } else {
                CollectionHero(
                    eyebrow = eyebrow,
                    title = title,
                    subtitle = heroSubtitle,
                    tint = tint,
                    cover = cover,
                    onPlay = onPlay,
                    onShuffle = onShuffle,
                    actions = heroActions,
                )
            }
            headerExtra()
            if (items.size >= 2) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = GlassTokens.spaceXs, bottom = GlassTokens.spaceXs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GlassSearchField(
                        query = query,
                        onQueryChange = { query = it },
                        placeholder = "Filter songs",
                        modifier = Modifier.weight(1f),
                    )
                    PlainIconButton(
                        contentDescription = "Sort songs, ${if (sort == TrackSort.DEFAULT) defaultSortLabel else sort.label}",
                        onClick = { showSort = true },
                        size = 48.dp,
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.Sort,
                            contentDescription = null,
                            tint = if (sort == TrackSort.DEFAULT) WhiplashColors.textSecondary else WhiplashColors.accent,
                        )
                    }
                }
            }
            if (items.isNotEmpty() && visible.isEmpty()) {
                Text(
                    text = "No songs match \"${query.trim()}\"",
                    style = MaterialTheme.typography.bodyMedium,
                    color = WhiplashColors.textSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(vertical = GlassTokens.spaceLg),
                )
            }
        }
    }

    if (items.isEmpty()) {
        Column(modifier = modifier.fillMaxSize().then(if (coverState != null) Modifier.padding(horizontal = GlassTokens.spaceMd) else Modifier)) {
            header()
            Box(modifier = Modifier.weight(1f)) { emptyContent() }
        }
    } else {
        PlayableItemsList(
            items = visible,
            onPlayQueue = onPlayQueue,
            modifier = modifier.fillMaxSize(),
            contentPadding = if (coverState != null) {
                // Side padding on the rows only, so the cover can run edge to edge.
                androidx.compose.foundation.layout.PaddingValues(
                    start = GlassTokens.spaceMd,
                    end = GlassTokens.spaceMd,
                    bottom = GlassTokens.miniPlayerReservedHeight,
                )
            } else {
                androidx.compose.foundation.layout.PaddingValues(bottom = GlassTokens.miniPlayerReservedHeight)
            },
            header = header,
            playlistContext = playlistContext,
        )
    }

    if (showSort) {
        TrackSortSheet(
            current = sort,
            defaultLabel = defaultSortLabel,
            onSelect = { sortName = it.name; showSort = false },
            onDismiss = { showSort = false },
        )
    }
}

/**
 * Collection header in the album page style: the cover edge to edge from the
 * top of the screen, fading into the page, the title on its faded bottom,
 * the summary, then Play, Shuffle and any extra actions.
 */
@Composable
private fun BlendedCollectionHero(
    kind: String,
    title: String,
    subtitle: String?,
    cover: @Composable (Modifier) -> Unit,
    onPlay: (() -> Unit)?,
    onShuffle: (() -> Unit)?,
    coverState: com.whiplash.music.ui.theme.CoverScrollState,
    actions: @Composable RowScope.() -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(bottom = GlassTokens.spaceMd),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        com.whiplash.music.ui.theme.BlendedCover(
            modifier = with(coverState) { Modifier.fullBleed(GlassTokens.spaceMd).trackCover() },
            overlay = {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold),
                    color = WhiplashColors.textPrimary,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 24.dp)
                        .semantics { heading(); contentDescription = "$kind, $title" },
                )
            },
        ) {
            cover(Modifier.fillMaxSize())
        }
        if (!subtitle.isNullOrBlank()) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = WhiplashColors.textSecondary,
                textAlign = TextAlign.Center,
                maxLines = 2,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        if (onPlay != null || onShuffle != null) {
            androidx.compose.foundation.layout.Spacer(Modifier.padding(top = 14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (onPlay != null) {
                    com.whiplash.music.ui.theme.CollectionPillButton(
                        "Play", androidx.compose.material.icons.Icons.Filled.PlayArrow, onPlay, primary = true, modifier = Modifier.weight(1f),
                    )
                }
                if (onShuffle != null) {
                    com.whiplash.music.ui.theme.RoundActionButton(contentDescription = "Shuffle $title", onClick = onShuffle) {
                        Icon(
                            androidx.compose.material.icons.Icons.Filled.Shuffle,
                            contentDescription = null,
                            tint = WhiplashColors.textPrimary,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
                actions()
            }
        }
    }
}
