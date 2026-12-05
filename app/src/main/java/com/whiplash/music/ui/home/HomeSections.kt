// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.ui.home

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Spa
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.SelfImprovement
import androidx.compose.material.icons.filled.Celebration
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Check
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.whiplash.music.domain.model.HomeMood
import com.whiplash.music.domain.model.MediaSource
import com.whiplash.music.domain.model.PlayableItem
import com.whiplash.music.domain.model.QUICK_PICKS_COLUMN_ROWS
import com.whiplash.music.domain.model.speedDialIdentity
import com.whiplash.music.ui.theme.GlassArtworkThumbnail
import com.whiplash.music.ui.theme.GlassTokens
import com.whiplash.music.ui.theme.PlainIconButton
import com.whiplash.music.ui.theme.ShimmerBox
import com.whiplash.music.ui.theme.glassShadow
import com.whiplash.music.ui.theme.liquidGlass
import com.whiplash.music.ui.theme.WhiplashColors
import com.whiplash.music.ui.theme.WhiplashRadius

/*
 * Home's sections, laid out like the big streaming apps: a greeting with mood
 * chips, a two-column "Jump back in" grid, Quick Picks as columns of four
 * rows, mix cards, and titled shelves with a reason line under each title.
 */

/** The icon on each mood chip. */
private fun moodIcon(label: String): androidx.compose.ui.graphics.vector.ImageVector = when (label) {
    "Energize" -> Icons.Filled.Bolt
    "Relax" -> Icons.Filled.Spa
    "Workout" -> Icons.Filled.FitnessCenter
    "Focus" -> Icons.Filled.SelfImprovement
    "Party" -> Icons.Filled.Celebration
    "Romance" -> Icons.Filled.Favorite
    "Sad" -> Icons.Filled.WaterDrop
    "Commute" -> Icons.Filled.DirectionsCar
    else -> Icons.Filled.MusicNote
}

/** Each mood's colours; the first tints its pill's icon. */
private fun moodColors(label: String): Pair<Color, Color> = when (label) {
    "Energize" -> Color(0xFFFF8A00) to Color(0xFFE52E71)
    "Relax" -> Color(0xFF2BC0E4) to Color(0xFF1E7B9C)
    "Workout" -> Color(0xFFE53935) to Color(0xFF8E1F2F)
    "Focus" -> Color(0xFF5B6CF0) to Color(0xFF2F3A9E)
    "Party" -> Color(0xFFD13CF0) to Color(0xFF6A1B9A)
    "Romance" -> Color(0xFFFF5E8A) to Color(0xFFB0305A)
    "Sad" -> Color(0xFF5D7A99) to Color(0xFF2C3E50)
    "Commute" -> Color(0xFF11B07B) to Color(0xFF0B6E4F)
    else -> Color(0xFF607D8B) to Color(0xFF37474F)
}

/**
 * The top of Home: a card tinted with the accent colour holding the
 * greeting and a line for the time of day, then a row of mood tiles.
 */
@Composable
internal fun HomeGreetingHeader(
    showGreeting: Boolean,
    greeting: String,
    line: String,
    moods: List<HomeMood>,
    selected: HomeMood?,
    onSelect: (HomeMood) -> Unit,
) {
    val accent = WhiplashColors.accent
    Column(verticalArrangement = Arrangement.spacedBy(GlassTokens.spaceMd)) {
        // Settings › Greeting card; the mood pills stay either way.
        if (showGreeting) Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(WhiplashRadius.large))
                .background(
                    Brush.linearGradient(
                        listOf(accent.copy(alpha = 0.28f), accent.copy(alpha = 0.06f), WhiplashColors.surfaceElevated.copy(alpha = 0.5f)),
                    ),
                )
                .padding(GlassTokens.spaceMd)
                .semantics(mergeDescendants = true) { this.contentDescription = "$greeting. $line" },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(44.dp).clip(CircleShape).background(accent.copy(alpha = 0.22f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.Headphones, contentDescription = null, tint = accent, modifier = Modifier.size(24.dp))
            }
            Column(Modifier.weight(1f).padding(start = GlassTokens.spaceMd)) {
                Text(
                    text = greeting,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = WhiplashColors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = line,
                    style = MaterialTheme.typography.bodyMedium,
                    color = WhiplashColors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(GlassTokens.spaceSm),
            contentPadding = PaddingValues(end = GlassTokens.spaceMd),
        ) {
            items(moods, key = { it.label }) { mood ->
                MoodTile(mood.label, moodIcon(mood.label), moodColors(mood.label), mood == selected) { onSelect(mood) }
            }
        }
    }
}

/**
 * A mood pill styled like the Play all button: a plain pill with the mood's
 * icon in its own colour. The picked one fills with the text colour and gets
 * a tick; picking it again goes back to all of Home.
 */
@Composable
private fun MoodTile(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    colors: Pair<Color, Color>,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(WhiplashRadius.pill)
    val fill = if (selected) WhiplashColors.textPrimary else WhiplashColors.surfaceElevated
    val ink = if (selected) WhiplashColors.background else WhiplashColors.textPrimary
    // Liquid Glass: a real glass pill (lens, blur and rim) lifted off the page
    // by a soft shadow, like the theme's other controls. The picked one is
    // frosted with the text colour so it still stands out.
    val glassSource = com.whiplash.music.ui.theme.LocalContentGlassBackdrop.current
    val onGlass = glassSource != null && WhiplashColors.isGlass
    Row(
        modifier = Modifier
            .height(38.dp)
            .then(
                if (onGlass) {
                    Modifier
                        .glassShadow(shape, elevation = 6.dp, strength = 0.18f)
                        .clip(shape)
                        .liquidGlass(
                            shape = shape,
                            fallback = fill,
                            tint = if (selected) WhiplashColors.textPrimary else WhiplashColors.surfaceElevated,
                            tintAlpha = if (selected) 0.85f else null,
                            legibility = 0.3f,
                            refractionHeight = 12.dp,
                            refractionAmount = 16.dp,
                            source = glassSource,
                        )
                } else {
                    Modifier.clip(shape).background(fill)
                },
            )
            .clickable(role = Role.Button, onClickLabel = if (selected) "Show all of Home" else "Show $label", onClick = onClick)
            .semantics(mergeDescendants = true) { this.selected = selected }
            .padding(start = 12.dp, end = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            if (selected) Icons.Filled.Check else icon,
            contentDescription = null,
            tint = if (selected) ink else colors.first,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = ink,
            maxLines = 1,
        )
    }
}

/**
 * A section title, an optional reason line under it, and text actions on
 * the right ("See all", "Play all") plus an optional ⋮ menu for the rest.
 */
@Composable
internal fun HomeSectionTitle(
    title: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    menu: List<Pair<String, () -> Unit>> = emptyList(),
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = GlassTokens.spaceSm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = GlassTokens.spaceSm)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = WhiplashColors.textPrimary,
                // Long titles ("Because you listened to …") wrap to a second line
                // instead of running under the buttons.
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { this.contentDescription = title },
            )
        }
        if (actionLabel != null && onAction != null) {
            // A pill outlined in the border colour: clearly a button, and a
            // fixed size so the title next to it wraps instead of overlapping.
            Box(
                modifier = Modifier
                    .padding(bottom = 2.dp)
                    .heightIn(min = 36.dp)
                    .clip(RoundedCornerShape(WhiplashRadius.pill))
                    .background(WhiplashColors.surfaceElevated)
                    .clickable(role = Role.Button, onClick = onAction)
                    .semantics(mergeDescendants = true) { this.contentDescription = "$actionLabel, $title" }
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (actionLabel == "Play all") {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = WhiplashColors.textPrimary, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                    }
                    Text(
                        text = actionLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = WhiplashColors.textPrimary,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
        if (menu.isNotEmpty()) {
            var open by remember { mutableStateOf(false) }
            Box(Modifier.padding(start = 4.dp)) {
                PlainIconButton(contentDescription = "More for $title", onClick = { open = true }, size = 40.dp) {
                    Icon(Icons.Filled.MoreVert, contentDescription = null, tint = WhiplashColors.textSecondary)
                }
                DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                    menu.forEach { (label, action) ->
                        DropdownMenuItem(text = { Text(label) }, onClick = { open = false; action() })
                    }
                }
            }
        }
    }
}

/**
 * "Jump back in": recent and pinned songs as a two-column grid of compact
 * rows (cover left, title right), like the grid at the top of Spotify's Home.
 */
@Composable
internal fun JumpBackInGrid(
    items: List<PlayableItem>,
    pinnedKeys: Set<Pair<String, MediaSource>>,
    playingId: String?,
    onClick: (PlayableItem) -> Unit,
    onLongClick: (PlayableItem) -> Unit,
) {
    // Pages of eight (two columns of four) that scroll sideways and snap a
    // page at a time, each page looking exactly like the single grid did.
    val pages = items.chunked(com.whiplash.music.domain.model.JUMP_BACK_IN_COUNT)
    if (pages.size <= 1) {
        JumpBackInPage(items, pinnedKeys, playingId, onClick, onLongClick, Modifier.fillMaxWidth())
        return
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val pageWidth = maxWidth
        val state = androidx.compose.foundation.lazy.rememberLazyListState()
        LazyRow(
            state = state,
            flingBehavior = androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior(state),
            horizontalArrangement = Arrangement.spacedBy(GlassTokens.spaceMd),
        ) {
            itemsIndexed(pages, key = { index, _ -> "jbi-page:$index" }) { _, page ->
                JumpBackInPage(page, pinnedKeys, playingId, onClick, onLongClick, Modifier.width(pageWidth))
            }
        }
    }
}

/** One page of Jump back in: up to eight tiles in two columns. */
@Composable
private fun JumpBackInPage(
    items: List<PlayableItem>,
    pinnedKeys: Set<Pair<String, MediaSource>>,
    playingId: String?,
    onClick: (PlayableItem) -> Unit,
    onLongClick: (PlayableItem) -> Unit,
    modifier: Modifier,
) {
    // A lazy grid that never scrolls by itself, used for animateItem(): a
    // song played again slides to the first place instead of jumping there.
    // Its height is set from the row count.
    val rows = (items.size + 1) / 2
    val height = JUMP_BACK_IN_TILE_HEIGHT * rows + GlassTokens.spaceSm * (rows - 1).coerceAtLeast(0)
    androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
        columns = androidx.compose.foundation.lazy.grid.GridCells.Fixed(2),
        userScrollEnabled = false,
        horizontalArrangement = Arrangement.spacedBy(GlassTokens.spaceSm),
        verticalArrangement = Arrangement.spacedBy(GlassTokens.spaceSm),
        modifier = modifier.height(height),
    ) {
        items(
            count = items.size,
            key = { i -> items[i].speedDialIdentity().let { (id, source) -> "jbi:$source:$id" } },
        ) { i ->
            val item = items[i]
            JumpBackInTile(
                item = item,
                pinned = item.speedDialIdentity() in pinnedKeys,
                playing = item.id == playingId,
                onClick = { onClick(item) },
                onLongClick = { onLongClick(item) },
                modifier = Modifier.animateItem(),
            )
        }
    }
}

private val JUMP_BACK_IN_TILE_HEIGHT = 56.dp

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun JumpBackInTile(
    item: PlayableItem,
    pinned: Boolean,
    playing: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .height(56.dp)
            .clip(RoundedCornerShape(WhiplashRadius.small))
            .background(WhiplashColors.surfaceElevated)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick, onClickLabel = "Play", onLongClickLabel = "More options")
            .semantics(mergeDescendants = true) {
                contentDescription = listOfNotNull(item.title, item.artist, "pinned".takeIf { pinned }, "playing".takeIf { playing }).joinToString(", ")
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GlassArtworkThumbnail(artworkUri = item.artworkUri, size = 56.dp, shape = RoundedCornerShape(topStart = WhiplashRadius.small, bottomStart = WhiplashRadius.small))
        Text(
            text = item.title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = if (playing) WhiplashColors.accent else WhiplashColors.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(horizontal = GlassTokens.spaceSm),
        )
        // Beside the title, never over the cover: the equaliser while playing,
        // and an accent pin for pinned songs.
        if (playing || pinned) {
            Column(
                modifier = Modifier.padding(end = GlassTokens.spaceSm),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (playing) Icon(Icons.Filled.GraphicEq, contentDescription = null, tint = WhiplashColors.accent, modifier = Modifier.size(16.dp))
                if (pinned) Icon(
                    Icons.Filled.PushPin,
                    contentDescription = null,
                    tint = WhiplashColors.accent,
                    modifier = Modifier.size(15.dp).graphicsLayer { rotationZ = 45f },
                )
            }
        }
    }
}

/** Placeholder shaped like [JumpBackInGrid]. */
@Composable
internal fun JumpBackInSkeleton(rows: Int = 4) {
    Column(verticalArrangement = Arrangement.spacedBy(GlassTokens.spaceSm)) {
        repeat(rows) {
            Row(horizontalArrangement = Arrangement.spacedBy(GlassTokens.spaceSm)) {
                repeat(2) {
                    ShimmerBox(Modifier.weight(1f).height(56.dp), RoundedCornerShape(WhiplashRadius.small))
                }
            }
        }
    }
}

/**
 * Quick Picks as YouTube Music lays them out: columns of four song rows that
 * scroll sideways, each column a little narrower than the screen so the next
 * one shows at the edge.
 */
@Composable
internal fun QuickPicksColumns(
    tracks: List<PlayableItem>,
    downloadedIds: Set<String>,
    playingId: String?,
    isSelected: (PlayableItem) -> Boolean,
    onClick: (PlayableItem) -> Unit,
    onLongClick: (PlayableItem) -> Unit,
    onMore: (PlayableItem) -> Unit,
    onScroll: () -> Unit = {},
    selecting: Boolean = false,
) {
    val columns = tracks.chunked(QUICK_PICKS_COLUMN_ROWS)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columnWidth = if (columns.size > 1) maxWidth * 0.88f else maxWidth
        val state = androidx.compose.foundation.lazy.rememberLazyListState()
        androidx.compose.runtime.LaunchedEffect(state) {
            androidx.compose.runtime.snapshotFlow { state.isScrollInProgress }.collect { if (it) onScroll() }
        }
        LazyRow(
            state = state,
            flingBehavior = androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior(state),
            horizontalArrangement = Arrangement.spacedBy(GlassTokens.spaceSm),
        ) {
            itemsIndexed(columns, key = { _, col -> "qpcol:${col.first().id}" }) { _, column ->
                Column(Modifier.width(columnWidth)) {
                    column.forEach { track ->
                        QuickPickRow(
                            track = track,
                            downloaded = track.id in downloadedIds,
                            playing = track.id == playingId,
                            selected = isSelected(track),
                            selecting = selecting,
                            onClick = { onClick(track) },
                            onLongClick = { onLongClick(track) },
                            onMore = { onMore(track) },
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun QuickPickRow(
    track: PlayableItem,
    downloaded: Boolean,
    playing: Boolean,
    selected: Boolean,
    selecting: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onMore: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp)
            .clip(RoundedCornerShape(WhiplashRadius.small))
            .background(if (selected) WhiplashColors.accent.copy(alpha = 0.18f) else Color.Transparent)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick, onClickLabel = if (selecting) "Select" else "Play", onLongClickLabel = "More options")
            .semantics(mergeDescendants = true) {
                contentDescription = listOfNotNull(track.title, track.artist, "downloaded".takeIf { downloaded }, "playing".takeIf { playing }).joinToString(", ")
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(contentAlignment = Alignment.Center) {
            GlassArtworkThumbnail(artworkUri = track.artworkUri, size = 52.dp)
            com.whiplash.music.ui.common.SelectionCheck(visible = selected)
        }
        Column(Modifier.weight(1f).padding(horizontal = GlassTokens.spaceSm)) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.bodyLarge,
                color = if (playing) WhiplashColors.accent else WhiplashColors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (downloaded) {
                    Icon(Icons.Filled.DownloadDone, contentDescription = null, tint = WhiplashColors.accent, modifier = Modifier.size(14.dp).padding(end = 2.dp))
                }
                Text(
                    text = track.artist,
                    style = MaterialTheme.typography.bodySmall,
                    color = WhiplashColors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (!selecting) {
            PlainIconButton(contentDescription = "More options for ${track.title}", onClick = onMore, size = 44.dp) {
                Icon(Icons.Filled.MoreVert, contentDescription = null, tint = WhiplashColors.textSecondary)
            }
        }
    }
}

/** Placeholder shaped like one [QuickPicksColumns] column. */
@Composable
internal fun QuickPicksColumnsSkeleton() {
    Column(verticalArrangement = Arrangement.spacedBy(GlassTokens.spaceSm)) {
        repeat(QUICK_PICKS_COLUMN_ROWS) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ShimmerBox(Modifier.size(52.dp), RoundedCornerShape(WhiplashRadius.small))
                Column(Modifier.padding(start = GlassTokens.spaceSm), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ShimmerBox(Modifier.width(180.dp).height(14.dp))
                    ShimmerBox(Modifier.width(110.dp).height(12.dp))
                }
            }
        }
    }
}

/** "Your mixes": large collage cards; tapping one plays it, the round button shuffles it. */
@Composable
internal fun HomeMixesRow(
    mixes: List<HomeMix>,
    onPlay: (HomeMix) -> Unit,
    onShuffle: (HomeMix) -> Unit,
) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(GlassTokens.spaceMd),
        contentPadding = PaddingValues(end = GlassTokens.spaceMd),
    ) {
        items(mixes, key = { it.id }) { mix ->
            MixCard(mix, onPlay = { onPlay(mix) }, onShuffle = { onShuffle(mix) })
        }
    }
}

/** Tints that tell the mix cards apart, as Spotify's coloured Daily Mix strips do. */
private val MIX_TINTS = listOf(Color(0xFF1DB9A0), Color(0xFFE8A33D), Color(0xFF8E6CF0), Color(0xFFE0566B), Color(0xFF3D9BE8))

@Composable
private fun MixCard(mix: HomeMix, onPlay: () -> Unit, onShuffle: () -> Unit) {
    val tint = MIX_TINTS[(mix.id.hashCode() and Int.MAX_VALUE) % MIX_TINTS.size]
    Column(
        modifier = Modifier
            .width(160.dp)
            .clickable(onClickLabel = "Play ${mix.title}", role = Role.Button, onClick = onPlay)
            .semantics(mergeDescendants = true) { contentDescription = "${mix.title}, ${mix.subtitle}, ${mix.tracks.size} songs" },
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(WhiplashRadius.medium))
                .background(WhiplashColors.surfaceElevated),
        ) {
            MixCollage(mix.tracks.mapNotNull { it.artworkUri }.distinct().take(4))
            // Coloured strip with the mix name, over the bottom of the collage.
            Box(
                Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, tint.copy(alpha = 0.92f))))
                    .padding(start = GlassTokens.spaceSm, end = 48.dp, top = GlassTokens.spaceLg, bottom = GlassTokens.spaceSm),
            ) {
                Text(mix.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
            }
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(GlassTokens.spaceSm)
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.55f))
                    .clickable(role = Role.Button, onClickLabel = "Shuffle ${mix.title}", onClick = onShuffle),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.Shuffle, contentDescription = "Shuffle ${mix.title}", tint = Color.White, modifier = Modifier.size(20.dp))
            }
        }
        Text(
            text = mix.subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = WhiplashColors.textSecondary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = GlassTokens.spaceSm),
        )
    }
}

/** Up to four covers in a 2×2 square; one cover fills it. */
@Composable
private fun MixCollage(arts: List<String>) {
    val context = LocalContext.current
    @Composable
    fun Cover(url: String, modifier: Modifier) = AsyncImage(
        model = ImageRequest.Builder(context).data(url).crossfade(true).build(),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = modifier,
    )
    when {
        arts.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = WhiplashColors.textSecondary, modifier = Modifier.size(40.dp))
        }
        arts.size < 4 -> Cover(arts.first(), Modifier.fillMaxSize())
        else -> Column(Modifier.fillMaxSize()) {
            Row(Modifier.weight(1f)) {
                Cover(arts[0], Modifier.weight(1f).fillMaxHeight())
                Cover(arts[1], Modifier.weight(1f).fillMaxHeight())
            }
            Row(Modifier.weight(1f)) {
                Cover(arts[2], Modifier.weight(1f).fillMaxHeight())
                Cover(arts[3], Modifier.weight(1f).fillMaxHeight())
            }
        }
    }
}

/** The end of Home: a way on to Explore instead of an endless feed. */
@Composable
internal fun HomeExploreMore(onExplore: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().padding(vertical = GlassTokens.spaceLg),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(WhiplashRadius.pill))
                .background(WhiplashColors.surfaceElevated)
                .clickable(role = Role.Button, onClick = onExplore)
                .padding(horizontal = GlassTokens.spaceLg),
            contentAlignment = Alignment.Center,
        ) {
            Text("Explore more music", style = MaterialTheme.typography.labelLarge, color = WhiplashColors.textPrimary)
        }
    }
}
