// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.ui.explore

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.whiplash.music.WhiplashApplication
import com.whiplash.music.domain.model.EXPLORE_GENRES
import com.whiplash.music.domain.model.ExploreGenre
import com.whiplash.music.domain.model.PlayableItem
import com.whiplash.music.domain.model.YoutubeArtistResult
import com.whiplash.music.domain.model.YoutubePlaylistResult
import com.whiplash.music.ui.common.ToastController
import com.whiplash.music.ui.home.HomeSectionTitle
import com.whiplash.music.ui.home.HomeShelfRow
import com.whiplash.music.ui.home.HomeViewModel.ShelfItem
import com.whiplash.music.ui.home.ShelfSkeleton
import com.whiplash.music.ui.player.PlayableItemsList
import com.whiplash.music.ui.theme.GlassButton
import com.whiplash.music.ui.theme.GlassSheet
import com.whiplash.music.ui.theme.GlassTokens
import com.whiplash.music.ui.theme.PlainIconButton
import com.whiplash.music.ui.theme.WhiplashColors
import com.whiplash.music.ui.theme.WhiplashRadius
import kotlinx.coroutines.launch

/** Genre tile colours (start, end), dark enough for white text. */
private val TILE_COLORS = listOf(
    Color(0xFF1E6F5C) to Color(0xFF0F3D33),
    Color(0xFFB23A48) to Color(0xFF5E1A24),
    Color(0xFF3A5BA0) to Color(0xFF1C2E55),
    Color(0xFF8E44AD) to Color(0xFF4A1F5C),
    Color(0xFFC0506F) to Color(0xFF65233A),
    Color(0xFF2C3E70) to Color(0xFF141C38),
    Color(0xFF9A6B1E) to Color(0xFF4F370E),
    Color(0xFFD46A2E) to Color(0xFF6E3413),
    Color(0xFF1F8AA8) to Color(0xFF0E4656),
    Color(0xFF5B5B5B) to Color(0xFF262626),
    Color(0xFF7A2E2E) to Color(0xFF3B1414),
    Color(0xFFB8860B) to Color(0xFF5C4305),
)

/**
 * 4.3 Explore, shown on Search's start screen, from YouTube Music's own
 * pages: Trending songs (numbered, with Play all), a few Moods tiles, New
 * releases, Charts, Top artists, then the Genres tiles. When those pages can't be read it
 * falls back to searched shelves and the built-in genre tiles. Tapping an
 * album/playlist opens it; long-press opens its menu; a tile opens its page.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun ExploreSection(
    onOpenCollection: (YoutubePlaylistResult) -> Unit,
    onOpenGenre: (ExploreGenre) -> Unit,
    onPlayQueue: (List<PlayableItem>, Int) -> Unit,
    onOpenArtist: (YoutubeArtistResult) -> Unit,
    fallbackArtists: @Composable () -> Unit = {},
) {
    val app = LocalContext.current.applicationContext as WhiplashApplication
    val viewModel: ExploreViewModel = viewModel(factory = ExploreViewModelFactory(app.youtubeSearchRepository, app.exploreFeedRepository))
    val feed by viewModel.feed.collectAsState()
    val fallback by viewModel.fallbackShelves.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val genreArt by viewModel.genreArt.collectAsState()
    var sheetCollection by remember { mutableStateOf<YoutubePlaylistResult?>(null) }
    var sheetSong by remember { mutableStateOf<PlayableItem?>(null) }
    val haptic = LocalHapticFeedback.current

    val onClick: (ShelfItem) -> Unit = { item ->
        when (item) {
            is ShelfItem.Collection -> onOpenCollection(item.collection)
            is ShelfItem.Track -> onPlayQueue(listOf(item.track), 0)
        }
    }
    val onLongClick: (ShelfItem) -> Unit = { item ->
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        when (item) {
            is ShelfItem.Collection -> sheetCollection = item.collection
            is ShelfItem.Track -> sheetSong = item.track
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(GlassTokens.spaceLg)) {
        val f = feed
        when {
            f != null -> {
                if (f.trending.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(GlassTokens.spaceSm)) {
                        HomeSectionTitle(
                            title = "Trending",
                            actionLabel = "Play all",
                            onAction = { onPlayQueue(f.trending, 0) },
                        )
                        RankedSongColumns(
                            f.trending,
                            onPlay = { i -> onPlayQueue(f.trending, i) },
                            onLongClick = { track ->
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                sheetSong = track
                            },
                        )
                    }
                }
                GenreGroup("Moods & moments", f.moods.ifEmpty { EXPLORE_GENRES.take(8) }, onOpenGenre, genreArt, viewModel::requestGenreArt, collapsedCount = 4)
                if (f.newReleases.isNotEmpty()) {
                    HomeShelfRow(
                        title = "New releases",
                        items = f.newReleases.map { ShelfItem.Collection(it) },
                        onClick = onClick,
                        onLongClick = onLongClick,
                    )
                }
                if (f.charts.isNotEmpty()) {
                    HomeShelfRow(
                        title = "Charts",
                        items = f.charts.map { ShelfItem.Collection(it) },
                        onClick = onClick,
                        onLongClick = onLongClick,
                    )
                }
                if (f.topArtists.isNotEmpty()) {
                    com.whiplash.music.ui.search.TrendingArtistsShelf(
                        artists = f.topArtists,
                        fallbackNames = emptyList(),
                        onOpenArtist = onOpenArtist,
                        onSearchName = {},
                        title = "Top artists",
                    )
                } else {
                    fallbackArtists()
                }
                GenreGroup("Genres", f.genres.ifEmpty { EXPLORE_GENRES.drop(8) }, onOpenGenre, genreArt, viewModel::requestGenreArt)
            }
            fallback.isNotEmpty() -> {
                fallback.forEach { shelf ->
                    HomeShelfRow(
                        title = shelf.spec.title,
                        items = shelf.items,
                        onClick = onClick,
                        onLongClick = onLongClick,
                    )
                }
                fallbackArtists()
                GenreGroup("Moods & genres", EXPLORE_GENRES, onOpenGenre, genreArt, viewModel::requestGenreArt)
            }
            isLoading -> {
                ShelfSkeleton()
                ShelfSkeleton()
            }
            else -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Couldn't load Explore.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = WhiplashColors.textSecondary,
                        modifier = Modifier.weight(1f),
                    )
                    GlassButton(text = "Retry", onClick = viewModel::retry)
                }
                fallbackArtists()
                GenreGroup("Moods & genres", EXPLORE_GENRES, onOpenGenre, genreArt, viewModel::requestGenreArt)
            }
        }
    }

    com.whiplash.music.ui.search.CollectionMenuSheet(sheetCollection, onDismiss = { sheetCollection = null }, onOpen = onOpenCollection)
    com.whiplash.music.ui.player.SongMenuSheet(sheetSong, onDismiss = { sheetSong = null })
}

/** Songs in columns of four with their chart position, scrolling sideways like Home's Quick picks. */
@Composable
private fun RankedSongColumns(
    songs: List<PlayableItem.YoutubeTrack>,
    onPlay: (Int) -> Unit,
    onLongClick: (PlayableItem.YoutubeTrack) -> Unit,
) {
    val columns = songs.withIndex().toList().chunked(RANKED_ROWS)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columnWidth = if (columns.size > 1) maxWidth * 0.88f else maxWidth
        val state = androidx.compose.foundation.lazy.rememberLazyListState()
        LazyRow(
            state = state,
            flingBehavior = androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior(state),
            horizontalArrangement = Arrangement.spacedBy(GlassTokens.spaceSm),
        ) {
            items(columns.size, key = { "rank:" + columns[it].first().value.id }) { c ->
                Column(Modifier.width(columnWidth)) {
                    columns[c].forEach { (index, track) ->
                        RankedSongRow(rank = index + 1, track = track, onClick = { onPlay(index) }, onLongClick = { onLongClick(track) })
                    }
                }
            }
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun RankedSongRow(rank: Int, track: PlayableItem.YoutubeTrack, onClick: () -> Unit, onLongClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp)
            .clip(RoundedCornerShape(WhiplashRadius.small))
            .combinedClickable(
                role = Role.Button,
                onClickLabel = "Play",
                onClick = onClick,
                onLongClickLabel = "More options",
                onLongClick = onLongClick,
            )
            .semantics(mergeDescendants = true) { contentDescription = "$rank, ${track.title}, ${track.artist}" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = rank.toString(),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = WhiplashColors.textSecondary,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            modifier = Modifier.width(32.dp),
        )
        com.whiplash.music.ui.theme.GlassArtworkThumbnail(artworkUri = track.artworkUri, size = 52.dp)
        Column(Modifier.weight(1f).padding(horizontal = GlassTokens.spaceSm)) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.bodyLarge,
                color = WhiplashColors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = track.artist,
                style = MaterialTheme.typography.bodySmall,
                color = WhiplashColors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * A titled grid of slim mood or genre tiles, two to a row. Long lists show
 * their first rows with a Show all pill.
 */
@Composable
private fun GenreGroup(
    title: String,
    genres: List<ExploreGenre>,
    onOpenGenre: (ExploreGenre) -> Unit,
    artwork: Map<String, String>,
    requestArt: (ExploreGenre) -> Unit,
    collapsedCount: Int = COLLAPSED_TILES,
) {
    if (genres.isEmpty()) return
    var expanded by androidx.compose.runtime.saveable.rememberSaveable(title) { mutableStateOf(false) }
    val collapsible = genres.size > collapsedCount
    val shown = if (expanded || !collapsible) genres else genres.take(collapsedCount)
    Column(verticalArrangement = Arrangement.spacedBy(GlassTokens.spaceSm)) {
        HomeSectionTitle(
            title = title,
            actionLabel = if (collapsible) (if (expanded) "Show less" else "Show all") else null,
            onAction = if (collapsible) ({ expanded = !expanded }) else null,
        )
        shown.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(GlassTokens.spaceSm)) {
                pair.forEach { genre ->
                    androidx.compose.runtime.LaunchedEffect(genre.id) { requestArt(genre) }
                    GenreTile(genre, artwork[genre.id], { onOpenGenre(genre) }, Modifier.weight(1f))
                }
                if (pair.size == 1) Box(Modifier.weight(1f))
            }
        }
    }
}

/**
 * Genre tile: colour gradient with the name, and (once found) the cover of the
 * genre's top playlist tucked tilted into the right edge, Spotify-style. The
 * tile looks complete without artwork, so nothing jumps when it arrives.
 */
@Composable
private fun GenreTile(genre: ExploreGenre, artworkUrl: String?, onClick: () -> Unit, modifier: Modifier) {
    val (start, end) = TILE_COLORS[genre.colorIndex % TILE_COLORS.size]
    Box(
        modifier = modifier
            .height(72.dp)
            .clip(RoundedCornerShape(WhiplashRadius.medium))
            .background(Brush.linearGradient(listOf(start, end)))
            .clickable(role = Role.Button, onClickLabel = "Open ${genre.title}", onClick = onClick),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (artworkUrl != null) {
            coil.compose.AsyncImage(
                model = coil.request.ImageRequest.Builder(LocalContext.current).data(artworkUrl).crossfade(true).build(),
                contentDescription = null,
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = 14.dp, y = 10.dp)
                    .size(64.dp)
                    .graphicsLayer { rotationZ = 22f }
                    .clip(RoundedCornerShape(6.dp)),
            )
        }
        Text(
            text = genre.title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            maxLines = 2,
            modifier = Modifier.padding(start = GlassTokens.spaceMd, end = 64.dp),
        )
    }
}

private const val RANKED_ROWS = 4
private const val COLLAPSED_TILES = 8

// provenance: V2hpcGxhc2ggLSBTaGFoaWQgQW5zYXJp
/** A mood/genre page: its playlists shelf, then songs (with the usual song menus). */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun GenreScreen(
    genre: ExploreGenre,
    onBack: () -> Unit,
    onOpenCollection: (YoutubePlaylistResult) -> Unit,
    onPlayQueue: (List<PlayableItem>, Int) -> Unit,
) {
    val app = LocalContext.current.applicationContext as WhiplashApplication
    val viewModel: GenreViewModel = viewModel(
        key = "genre:${genre.id}",
        factory = GenreViewModelFactory(app.youtubeSearchRepository, app.exploreFeedRepository, genre),
    )
    val shelves by viewModel.shelves.collectAsState()
    val songs by viewModel.songs.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val failed by viewModel.failed.collectAsState()
    val isRefreshing by viewModel.isRefreshing.collectAsState()
    var sheetCollection by remember { mutableStateOf<YoutubePlaylistResult?>(null) }
    val haptic = LocalHapticFeedback.current
    // Pull down to reload this genre's playlists and songs (same spinner as
    // Home and Explore, held until the reload finishes).
    val pullState = androidx.compose.material3.pulltorefresh.rememberPullToRefreshState()
    androidx.compose.material3.pulltorefresh.PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = viewModel::refresh,
        state = pullState,
        // Drawn under the status bar like the other pages opened from Search.
        modifier = Modifier.fillMaxSize().padding(top = com.whiplash.music.ui.theme.LocalStatusBarTop.current),
        indicator = {
            com.whiplash.music.ui.home.HomeRefreshIndicator(pullState, isRefreshing, Modifier.align(Alignment.TopCenter))
        },
    ) {
    PlayableItemsList(
        items = songs,
        onPlayQueue = onPlayQueue,
        modifier = Modifier.fillMaxSize().padding(horizontal = GlassTokens.spaceMd),
        header = {
            Column(verticalArrangement = Arrangement.spacedBy(GlassTokens.spaceMd)) {
                PlainIconButton(contentDescription = "Back", onClick = onBack, size = 48.dp) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = WhiplashColors.textPrimary)
                }
                val heroArt = (shelves.firstOrNull()?.items?.firstOrNull() as? ShelfItem.Collection)?.collection?.artworkUrl
                val playlistCount = shelves.sumOf { it.items.size }
                GenreHero(
                    genre = genre,
                    artworkUrl = heroArt,
                    summary = listOfNotNull(
                        songs.size.takeIf { it > 0 }?.let { if (it == 1) "1 song" else "$it songs" },
                        playlistCount.takeIf { it > 0 }?.let { if (it == 1) "1 playlist" else "$it playlists" },
                    ).joinToString(" · ").ifBlank { if (isLoading) "Loading…" else "" },
                    onPlay = if (songs.isNotEmpty()) ({ onPlayQueue(songs, 0) }) else null,
                    onShuffle = if (songs.isNotEmpty()) ({ onPlayQueue(songs.shuffled(), 0) }) else null,
                )
                when {
                    shelves.isNotEmpty() -> shelves.forEach { shelf ->
                        HomeShelfRow(
                            title = shelf.spec.title,
                            items = shelf.items,
                            onClick = { (it as? ShelfItem.Collection)?.let { c -> onOpenCollection(c.collection) } },
                            onLongClick = {
                                (it as? ShelfItem.Collection)?.let { c ->
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    sheetCollection = c.collection
                                }
                            },
                        )
                    }
                    isLoading -> ShelfSkeleton()
                }
                if (failed) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "Couldn't load ${genre.title}.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = WhiplashColors.textSecondary,
                            modifier = Modifier.weight(1f),
                        )
                        GlassButton(text = "Retry", onClick = viewModel::load)
                    }
                } else if (songs.isNotEmpty()) {
                    Box(Modifier.semantics { heading() }) { HomeSectionTitle(title = "Songs") }
                } else if (isLoading) {
                    repeat(4) { com.whiplash.music.ui.theme.ShimmerSkeletonRow() }
                }
            }
        },
    )
    }

    com.whiplash.music.ui.search.CollectionMenuSheet(sheetCollection, onDismiss = { sheetCollection = null }, onOpen = onOpenCollection)
}

/**
 * Genre page banner in the genre's own tile colours: its top playlist's
 * cover tilted into the right edge (larger than on the tile), a small
 * "Mood & genre" label, the name, what's on the page, and Play / Shuffle.
 */
@Composable
private fun GenreHero(
    genre: ExploreGenre,
    artworkUrl: String?,
    summary: String,
    onPlay: (() -> Unit)?,
    onShuffle: (() -> Unit)?,
) {
    val (start, end) = TILE_COLORS[genre.colorIndex % TILE_COLORS.size]
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(Brush.linearGradient(listOf(start, end))),
    ) {
        if (artworkUrl != null) {
            coil.compose.AsyncImage(
                model = coil.request.ImageRequest.Builder(LocalContext.current)
                    .data(com.whiplash.music.ui.common.artworkAtSize(artworkUrl, 544)).crossfade(true).build(),
                contentDescription = null,
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 26.dp, y = 18.dp)
                    .size(132.dp)
                    .graphicsLayer { rotationZ = 18f }
                    .clip(RoundedCornerShape(14.dp)),
            )
        }
        Column(Modifier.fillMaxWidth().padding(18.dp)) {
            Text(
                text = genre.title,
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                color = Color.White,
                maxLines = 2,
                modifier = Modifier
                    .padding(top = 2.dp, end = 96.dp)
                    .semantics { heading(); contentDescription = "${genre.title} page" },
            )
            if (summary.isNotBlank()) {
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.8f),
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            Row(
                modifier = Modifier.padding(top = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                com.whiplash.music.ui.theme.CollectionPillButton(
                    text = "Play",
                    icon = Icons.Filled.PlayArrow,
                    onClick = { onPlay?.invoke() },
                    primary = true,
                    enabled = onPlay != null,
                )
                com.whiplash.music.ui.theme.CollectionPillButton(
                    text = "Shuffle",
                    icon = Icons.Filled.Shuffle,
                    onClick = { onShuffle?.invoke() },
                    primary = false,
                    enabled = onShuffle != null,
                )
            }
        }
    }
}
