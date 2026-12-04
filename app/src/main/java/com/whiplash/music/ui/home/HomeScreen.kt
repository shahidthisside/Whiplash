// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.ui.home
// Developed by Shahid Ansari — github.com/shahidthisside (-SA)

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.RemoveCircleOutline
import com.whiplash.music.ui.common.selectedHighlight
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.whiplash.music.WhiplashApplication
import com.whiplash.music.ui.common.ToastController
import com.whiplash.music.domain.model.PlayableItem
import com.whiplash.music.domain.model.speedDialIdentity
import com.whiplash.music.ui.player.SongActionsContent
import com.whiplash.music.ui.player.SongActionsViewModel
import com.whiplash.music.ui.player.SongActionsViewModelFactory
import com.whiplash.music.ui.theme.GlassArtworkThumbnail
import com.whiplash.music.ui.theme.PlainIconButton
import com.whiplash.music.ui.theme.GlassListItem
import com.whiplash.music.ui.theme.GlassSheet
import com.whiplash.music.ui.theme.GlassTokens
import com.whiplash.music.ui.theme.WhiplashColors
import com.whiplash.music.ui.theme.WhiplashRadius

/**
 * Home screen (section 31). "Speed dial" (YouTube-Music-style 3x3 grid of
 * recently played artwork — real listening history, not fabricated) and
 * Quick Picks (real search-backed suggestions). Sections only render when
 * they have real backing data — no empty/fake placeholder sections.
 * (built by -SA · github.com/shahidthisside)
 */
private enum class SheetOrigin { SPEED_DIAL, QUICK_PICKS, SHELF }

/** Number of skeleton rows shown while Quick Picks' first real results are loading — roughly matches how many rows fit before scrolling. */
private const val QUICK_PICKS_SKELETON_ROW_COUNT = 5

@androidx.compose.material3.ExperimentalMaterial3Api
@ExperimentalFoundationApi
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onPlayTrack: (PlayableItem) -> Unit,
    onOpenHistory: () -> Unit,
    onPlayQueue: (queue: List<PlayableItem>, startIndex: Int) -> Unit = { _, _ -> },
    onOpenCollection: (com.whiplash.music.domain.model.YoutubePlaylistResult) -> Unit = {},
    // Hoisted by the caller so Home keeps its scroll position while an album
    // or History is open on top of it (this screen leaves composition then).
    listState: androidx.compose.foundation.lazy.LazyListState = androidx.compose.foundation.lazy.rememberLazyListState(),
    // 4.7: Monthly Replay card, drawn after Quick Picks when non-null.
    replayCard: (@Composable () -> Unit)? = null,
    /** "Explore more music" at the end of Home. */
    onOpenExplore: () -> Unit = {},
) {
    val context = LocalContext.current
    val app = context.applicationContext as WhiplashApplication
    val viewModel: HomeViewModel = viewModel(
        factory = HomeViewModelFactory(
            app.libraryRepository, app.youtubeSearchRepository, app.settingsRepository, app.cloudSyncManager.onlineChanges(),
            QuickPicksRadio(app.database.playEventDao()) { id ->
                // YT Music's "You might also like" for the seed, then its radio.
                // Radio first: its response also says where "related" lives,
                // so related needs one request instead of two, in the same time.
                val radio = runCatching { app.musicSources.radioPage(id, null).items }.getOrDefault(emptyList())
                val related = runCatching { app.musicSources.related(id) }.getOrDefault(emptyList())
                (related.take(12) + radio).distinctBy { it.id }
            },
            app.quickPicksSnapshot,
            app.speedDialSnapshot,
            network = {
                when {
                    !app.cloudSyncManager.isOnline() -> QuickPicksRefreshPolicy.Network.OFFLINE
                    app.cloudSyncManager.isMetered() -> QuickPicksRefreshPolicy.Network.METERED
                    else -> QuickPicksRefreshPolicy.Network.UNMETERED
                }
            },
            feed = remember {
                val related: suspend (String) -> List<PlayableItem.YoutubeTrack> = { id -> app.musicSources.related(id) }
                HomeFeedSources(
                    dao = app.database.playEventDao(),
                    related = related,
                    mixes = HomeMixes(
                        dao = app.database.playEventDao(),
                        radio = { id -> app.musicSources.radioPage(id, null).items },
                        related = related,
                        file = java.io.File(app.filesDir, "home_mixes.json"),
                    ),
                )
            },
        ),
    )
    // Home shown (opened again, or the app brought back): a fresh list held
    // while Quick Picks was in use appears now, and a stale one is rebuilt.
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_START) viewModel.onHomeShown()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    // Scrolling Home counts as using Quick Picks, so an automatic refresh won't move it.
    androidx.compose.runtime.LaunchedEffect(listState) {
        androidx.compose.runtime.snapshotFlow { listState.isScrollInProgress }
            .collect { if (it) viewModel.onQuickPicksTouched() }
    }
    val songActionsViewModel: SongActionsViewModel = viewModel(
        factory = SongActionsViewModelFactory(app.libraryRepository, app.downloadManager),
    )
    val downloadedIds by app.libraryRepository.observeDownloadedIds().collectAsState(initial = emptySet())
    var cancelDownloadTarget by remember { mutableStateOf<PlayableItem?>(null) }
    var removeDownloadTarget by remember { mutableStateOf<PlayableItem?>(null) }
    val speedDial by viewModel.speedDial.collectAsState()
    val isSpeedDialLoaded by viewModel.isSpeedDialLoaded.collectAsState()
    val quickPicks by viewModel.quickPicks.collectAsState()
    val isLoadingQuickPicks by viewModel.isLoadingQuickPicks.collectAsState()
    val quickPicksSettled by viewModel.quickPicksSettled.collectAsState()
    // The songs most likely to be tapped next get their streams looked up
    // in the background (Wi-Fi only), so tapping one starts it at once.
    // Waits for the finished Quick Picks, not the saved list shown first.
    val warmUpKey = if (quickPicksSettled && !isLoadingQuickPicks && isSpeedDialLoaded) {
        (speedDial.take(2) + quickPicks.take(2)).map { it.id }
    } else {
        emptyList()
    }
    androidx.compose.runtime.LaunchedEffect(warmUpKey) {
        if (warmUpKey.isEmpty()) return@LaunchedEffect
        app.playbackController.warmUpStreams(speedDial.take(2) + quickPicks.take(2))
    }
    val online by remember { app.cloudSyncManager.onlineChanges() }.collectAsState(initial = true)
    val isRefreshing by viewModel.isRefreshing.collectAsState()
    val pullState = rememberPullToRefreshState()
    val haptic = LocalHapticFeedback.current
    var actionsSheetItem by remember { mutableStateOf<PlayableItem?>(null) }
    var actionsSheetOrigin by remember { mutableStateOf(SheetOrigin.SPEED_DIAL) }

    // ---- Quick Picks multi-select (song menu → Select) --------------------
    val qpSelection = com.whiplash.music.ui.common.rememberItemSelection<PlayableItem>(quickPicks) { "${it.source}:${it.id}" }
    var qpBulkPlaylist by remember { mutableStateOf<List<PlayableItem>?>(null) }
    var qpBulkCreate by remember { mutableStateOf(false) }
    var qpUnlikeConfirm by remember { mutableStateOf<List<PlayableItem>?>(null) }
    val qpFavoriteKeys by app.libraryRepository.observeFavoriteKeys().collectAsState(initial = emptySet())
    run {
        val chosen = qpSelection.selected()
        val all = com.whiplash.music.ui.player.buildSelectionActions(
            selected = chosen,
            downloadedIds = downloadedIds,
            favoriteKeys = qpFavoriteKeys,
            playlistContext = null,
            inHistory = false,
            onPlay = { app.playbackController.playQueue(chosen, 0); qpSelection.clear() },
            onShuffle = { app.playbackController.playQueue(chosen.shuffled(), 0); qpSelection.clear() },
            onPlayNext = { app.playbackController.playAllNext(chosen); qpSelection.clear() },
            onAddToQueue = { app.playbackController.addAllToQueue(chosen); qpSelection.clear() },
            onAddToPlaylist = { qpBulkPlaylist = chosen },
            onFavorite = { songActionsViewModel.addAllToFavorites(it); qpSelection.clear() },
            onUnfavorite = { qpUnlikeConfirm = it },
            onDownload = { app.downloadManager.downloadAll(it); qpSelection.clear() },
            onRemoveFromPlaylist = {},
            onRemoveFromHistory = {},
            onRemoveDownloads = {},
            onSaveToDevice = {},
        ).filter { it.label != "Save to device" && it.label != "Delete download" } +
            // Quick Picks' own removal (the song menu offers it too); no confirm, it's only a suggestion.
            listOfNotNull(
                chosen.filterIsInstance<PlayableItem.YoutubeTrack>().takeIf { it.isNotEmpty() }?.let { yt ->
                    com.whiplash.music.ui.common.action("Remove from Quick Picks", Icons.Filled.RemoveCircleOutline, destructive = true) {
                        yt.forEach { viewModel.removeFromQuickPicks(it) }
                        com.whiplash.music.ui.common.ToastController.show(if (yt.size == 1) "Removed from Quick Picks" else "${yt.size} songs removed from Quick Picks")
                        qpSelection.clear()
                    }
                },
            )
        val third = all.firstOrNull { it.label == "Like" || it.label == "Unlike" } ?: all.firstOrNull { it.label == "Add to queue" }
        val primary = all.filter { it.label == "Play next" || it.label == "Add to playlist" } + listOfNotNull(third)
        com.whiplash.music.ui.common.SelectionChrome(
            selection = qpSelection,
            noun = "song",
            primary = primary,
            more = all.filter { it !in primary },
        )
    }
    val qpClick: (PlayableItem) -> Unit = { track ->
        viewModel.onQuickPicksTouched()
        if (qpSelection.selecting) qpSelection.toggle(track) else onPlayTrack(track)
    }
    var addToPlaylistItem by remember { mutableStateOf<PlayableItem?>(null) }
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var showClearSpeedDialConfirm by remember { mutableStateOf(false) }
    // ---- New Home layout state ----------------------------------------
    val hour = remember { java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY) }
    val greeting = com.whiplash.music.domain.model.homeGreeting(hour)
    val selectedMood by viewModel.selectedMood.collectAsState()
    val moodSongs by viewModel.moodSongs.collectAsState()
    val moodPlaylists by viewModel.moodPlaylists.collectAsState()
    val isLoadingMood by viewModel.isLoadingMood.collectAsState()
    val mixes by viewModel.mixes.collectAsState()
    val pinnedKeys by viewModel.pinnedKeys.collectAsState()
    val playingId by remember { app.playbackController.state.map { it.currentItem?.id }.distinctUntilChanged() }.collectAsState(initial = null)
    // Every Jump back in song, in pages of eight that scroll sideways.
    val jumpBackIn = speedDial
    // Quick Picks never repeats a song on Jump back in's first page.
    val homeQuickPicks = remember(quickPicks, jumpBackIn) {
        com.whiplash.music.domain.model.quickPicksForHome(quickPicks, jumpBackIn.take(com.whiplash.music.domain.model.JUMP_BACK_IN_COUNT).map { it.id }.toSet())
    }
    val openSongSheet: (PlayableItem, SheetOrigin) -> Unit = { track, origin ->
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        actionsSheetOrigin = origin
        actionsSheetItem = track
    }
    val layoutScope = androidx.compose.runtime.rememberCoroutineScope()
    // 4.1: shelves feed (can be turned off in Settings → Home shelves).
    val shelvesEnabled = viewModel.homeShelvesEnabled.collectAsState().value
    androidx.compose.runtime.LaunchedEffect(shelvesEnabled) {
        shelvesEnabled?.let { viewModel.setShelvesEnabled(it) }
    }
    val shelves by viewModel.shelves.collectAsState()
    val isLoadingShelves by viewModel.isLoadingShelves.collectAsState()
    val hasMoreShelves by viewModel.hasMoreShelves.collectAsState()
    var collectionSheetItem by remember { mutableStateOf<com.whiplash.music.domain.model.YoutubePlaylistResult?>(null) }
    val onShelfClick: (HomeViewModel.ShelfItem) -> Unit = { item ->
        when (item) {
            is HomeViewModel.ShelfItem.Track -> onPlayTrack(item.track)
            is HomeViewModel.ShelfItem.Collection -> onOpenCollection(item.collection)
        }
    }
    val onShelfLongClick: (HomeViewModel.ShelfItem) -> Unit = { item ->
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        when (item) {
            is HomeViewModel.ShelfItem.Track -> {
                actionsSheetOrigin = SheetOrigin.SHELF
                actionsSheetItem = item.track
            }
            is HomeViewModel.ShelfItem.Collection -> collectionSheetItem = item.collection
        }
    }
    // Infinite feed: fetch the next shelves once the last loaded one scrolls into view.
    val nearShelvesEnd by androidx.compose.runtime.remember {
        androidx.compose.runtime.derivedStateOf {
            val visible = listState.layoutInfo.visibleItemsInfo.map { it.key }
            visible.any { it == "shelves-end" }
        }
    }
    androidx.compose.runtime.LaunchedEffect(nearShelvesEnd, shelves.size, hasMoreShelves) {
        if (nearShelvesEnd && shelvesEnabled == true && hasMoreShelves) viewModel.loadMoreShelves()
    }

    // The truly-empty state ("no history, no Quick Picks, nothing loading")
    // must wait for isSpeedDialLoaded — otherwise this renders on every
    // single cold start for the one frame before Room's Speed dial flow
    // has emitted anything yet, replacing what should be a loading
    // skeleton with a flash of "Play something to see it here." that
    // then immediately gets replaced by real content once data arrives.
    if (isSpeedDialLoaded && speedDial.isEmpty() && quickPicks.isEmpty() && !isLoadingQuickPicks && quickPicksSettled && online) {
        // Pullable too, and deliberately so: an empty Home is the single
        // most likely place someone reaches for a pull-to-refresh, and a
        // screen that says "nothing here" while ignoring the gesture reads
        // as broken. Needs verticalScroll because pull-to-refresh is driven
        // by nested-scroll events — a plain Box emits none, so the gesture
        // would be silently dead here even though the indicator existed.
        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = { viewModel.refreshHome() },
            state = pullState,
            indicator = { HomeRefreshIndicator(pullState, isRefreshing, Modifier.align(Alignment.TopCenter)) },
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Play something to see it here.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = WhiplashColors.textSecondary,
                )
            }
        }
        return
    }

    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = { viewModel.refreshHome() },
        state = pullState,
        indicator = { HomeRefreshIndicator(pullState, isRefreshing, Modifier.align(Alignment.TopCenter)) },
        modifier = Modifier.fillMaxSize(),
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().padding(horizontal = GlassTokens.spaceMd),
            verticalArrangement = Arrangement.spacedBy(GlassTokens.spaceSm),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(top = GlassTokens.spaceXs, bottom = GlassTokens.miniPlayerReservedHeight),
        ) {
            item(key = "greeting") {
                HomeGreetingHeader(
                    greeting = greeting,
                    line = com.whiplash.music.domain.model.homeGreetingLine(hour),
                    moods = com.whiplash.music.domain.model.HOME_MOODS,
                    selected = selectedMood,
                    onSelect = { mood ->
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.selectMood(mood)
                        layoutScope.launch { listState.scrollToItem(0) }
                    },
                )
            }

            val mood = selectedMood
            if (mood != null) {
                // A mood chip turns Home into that mood: its songs, then its playlists.
                item(key = "mood-songs-title") {
                    HomeSectionTitle(
                        title = "${mood.label} songs",
                        actionLabel = if (moodSongs.isNotEmpty()) "Play all" else null,
                        onAction = { onPlayQueue(moodSongs, 0) },
                    )
                }
                if (moodSongs.isEmpty() && isLoadingMood) {
                    item(key = "mood-skeleton") { QuickPicksColumnsSkeleton() }
                } else if (moodSongs.isEmpty()) {
                    item(key = "mood-empty") {
                        Text(
                            if (online) "Nothing found for ${mood.label} right now." else "You're offline. Try again when you reconnect.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = WhiplashColors.textSecondary,
                            modifier = Modifier.padding(vertical = GlassTokens.spaceSm),
                        )
                    }
                } else {
                    item(key = "mood-songs") {
                        QuickPicksColumns(
                            tracks = moodSongs,
                            downloadedIds = downloadedIds,
                            playingId = playingId,
                            isSelected = { false },
                            onClick = { track -> onPlayQueue(moodSongs, moodSongs.indexOf(track).coerceAtLeast(0)) },
                            onLongClick = { track -> openSongSheet(track, SheetOrigin.SHELF) },
                            onMore = { track -> openSongSheet(track, SheetOrigin.SHELF) },
                        )
                    }
                }
                if (moodPlaylists.isNotEmpty()) {
                    item(key = "mood-playlists") {
                        HomeShelfRow(
                            title = "${mood.label} playlists",
                            subtitle = null,
                            items = moodPlaylists.map { HomeViewModel.ShelfItem.Collection(it) },
                            onClick = onShelfClick,
                            onLongClick = onShelfLongClick,
                        )
                    }
                }
                return@LazyColumn
            }

            // ---- Jump back in (Speed dial) ----------------------------------
            if (!isSpeedDialLoaded) {
                item(key = "jbi-title") { HomeSectionTitle(title = "Jump back in") }
                item(key = "jbi-skeleton") { JumpBackInSkeleton() }
            } else if (speedDial.isNotEmpty()) {
                item(key = "jbi-title") {
                    HomeSectionTitle(
                        title = "Jump back in",
                        // The rest are a swipe away; See all opens the full history.
                        actionLabel = "See all",
                        onAction = onOpenHistory,
                        menu = listOf(
                            "Listening history" to onOpenHistory,
                            "Clear Speed dial" to { showClearSpeedDialConfirm = true },
                        ),
                    )
                }
                item(key = "jbi-grid") {
                    JumpBackInGrid(
                        items = jumpBackIn,
                        pinnedKeys = pinnedKeys,
                        playingId = playingId,
                        onClick = onPlayTrack,
                        onLongClick = { track -> openSongSheet(track, SheetOrigin.SPEED_DIAL) },
                    )
                }
            }

            // ---- Quick Picks -------------------------------------------------
            // Shown from the very first frame (skeleton) until the first load
            // settles, instead of the whole section popping in when it arrives.
            // Offline with nothing yet: keep the skeleton up (it loads by itself on reconnect).
            val qpPending = quickPicks.isEmpty() && (isLoadingQuickPicks || !quickPicksSettled || !online)
            if (homeQuickPicks.isNotEmpty() || qpPending) {
                item(key = "qp-title") {
                    HomeSectionTitle(
                        title = "Quick picks",
                        subtitle = "Based on your listening",
                        actionLabel = if (homeQuickPicks.isNotEmpty()) "Play all" else null,
                        onAction = { onPlayQueue(homeQuickPicks, 0) },
                        menu = listOf("Refresh Quick Picks" to { viewModel.refreshQuickPicks() }),
                    )
                }
                if (qpPending && !online) {
                    item(key = "qp-offline") {
                        Row(
                            Modifier.fillMaxWidth().padding(bottom = GlassTokens.spaceXs),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            androidx.compose.material3.Icon(
                                Icons.Filled.CloudOff,
                                contentDescription = null,
                                tint = WhiplashColors.textTertiary,
                                modifier = Modifier.size(16.dp),
                            )
                            androidx.compose.foundation.layout.Spacer(Modifier.padding(start = 6.dp))
                            Text(
                                "You're offline. Quick Picks will load when you reconnect.",
                                style = MaterialTheme.typography.bodySmall,
                                color = WhiplashColors.textSecondary,
                            )
                        }
                    }
                }
                if (qpPending || (isLoadingQuickPicks && homeQuickPicks.isEmpty())) {
                    item(key = "qp-skeleton") { QuickPicksColumnsSkeleton() }
                } else {
                    item(key = "qp-columns") {
                        QuickPicksColumns(
                            tracks = homeQuickPicks,
                            downloadedIds = downloadedIds,
                            playingId = playingId,
                            isSelected = { qpSelection.isSelected(it) },
                            onClick = qpClick,
                            onLongClick = { track ->
                                viewModel.onQuickPicksTouched()
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                if (qpSelection.selecting) qpSelection.toggle(track) else openSongSheet(track, SheetOrigin.QUICK_PICKS)
                            },
                            onMore = { track -> openSongSheet(track, SheetOrigin.QUICK_PICKS) },
                            onScroll = viewModel::onQuickPicksTouched,
                            selecting = qpSelection.selecting,
                        )
                    }
                }
            }

            // ---- Your mixes ----------------------------------------------------
            if (mixes.isNotEmpty()) {
                item(key = "mixes-title") {
                    HomeSectionTitle(title = "Your mixes", subtitle = "Made for you, new every day")
                }
                item(key = "mixes") {
                    HomeMixesRow(
                        mixes = mixes,
                        onPlay = { mix -> onPlayQueue(mix.tracks, 0) },
                        onShuffle = { mix -> onPlayQueue(mix.tracks.shuffled(), 0) },
                    )
                }
            }

            if (replayCard != null) {
                item(key = "replay-card") {
                    Box(Modifier.padding(top = GlassTokens.spaceMd).animateItem()) { replayCard() }
                }
            }

            // ---- Shelves: one reason each; the feed keeps loading at the end. ----
            if (shelvesEnabled == true) {
                if (shelves.isEmpty() && isLoadingShelves) {
                    item(key = "shelf-skeleton-0") { Box(Modifier.padding(top = GlassTokens.spaceMd)) { ShelfSkeleton() } }
                }
                shelves.forEach { shelf ->
                    item(key = "shelf:${shelf.spec.key}") {
                        val tracks = shelf.items.filterIsInstance<HomeViewModel.ShelfItem.Track>().map { it.track }
                        HomeShelfRow(
                            title = shelf.spec.title,
                            subtitle = shelf.spec.subtitle,
                            items = shelf.items,
                            onClick = { item ->
                                // A song on a song shelf plays the shelf from there.
                                if (item is HomeViewModel.ShelfItem.Track && tracks.size == shelf.items.size) {
                                    onPlayQueue(tracks, tracks.indexOf(item.track).coerceAtLeast(0))
                                } else {
                                    onShelfClick(item)
                                }
                            },
                            onLongClick = onShelfLongClick,
                            onPlayAll = if (tracks.size == shelf.items.size && tracks.isNotEmpty()) {
                                { onPlayQueue(tracks, 0) }
                            } else null,
                        )
                    }
                }
                if (isLoadingShelves && shelves.isNotEmpty()) item(key = "shelf-skeleton-more") { ShelfSkeleton() }
                // Sentinel for paging (zero height).
                if (hasMoreShelves) item(key = "shelves-end") { Box(Modifier.size(1.dp)) }
                else if (shelves.isNotEmpty()) item(key = "explore-more") { HomeExploreMore(onOpenExplore) }
            }
        }
    }

    // 3-dot / long-press song actions sheet (section 51), including
    // Pin/Unpin to Speed dial — reachable via long-press on either a Speed
    // dial tile or a Quick Picks row, since Speed dial tiles have no room
    // for an inline 3-dot button of their own at that tile size.
    val collectionItem = collectionSheetItem
    if (collectionItem != null) {
        GlassSheet(onDismissRequest = { collectionSheetItem = null }) {
            CollectionActionsContent(
                collection = collectionItem,
                onOpen = {
                    collectionSheetItem = null
                    onOpenCollection(collectionItem)
                },
                onPlay = {
                    collectionSheetItem = null
                    layoutScope.launch { playCollection(app, collectionItem, shuffle = false, onPlayQueue) }
                },
                onShuffle = {
                    collectionSheetItem = null
                    layoutScope.launch { playCollection(app, collectionItem, shuffle = true, onPlayQueue) }
                },
                onShare = {
                    collectionSheetItem = null
                    val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(android.content.Intent.EXTRA_TEXT, collectionItem.url)
                    }
                    runCatching { context.startActivity(android.content.Intent.createChooser(send, "Share ${collectionItem.title}")) }
                        .onFailure { ToastController.show("Couldn't open share") }
                },
            )
        }
    }

    val sheetItem = actionsSheetItem
    if (sheetItem != null) {
        val isFavorite by app.libraryRepository.observeIsFavorite(sheetItem).collectAsState(initial = false)
        val isPinned by app.libraryRepository.observeIsPinned(sheetItem).collectAsState(initial = false)
        GlassSheet(onDismissRequest = { actionsSheetItem = null }) {
            SongActionsContent(
                item = sheetItem,
                isFavorite = isFavorite,
                onSelect = if (actionsSheetOrigin == SheetOrigin.QUICK_PICKS && quickPicks.any { it.id == sheetItem.id }) {
                    { qpSelection.start(sheetItem); actionsSheetItem = null }
                } else null,
                onPlayNext = {
                    app.playbackController.playNext(sheetItem)
                    actionsSheetItem = null
                },
                onAddToQueue = {
                    app.playbackController.addToQueue(sheetItem)
                    actionsSheetItem = null
                },
                onToggleFavorite = {
                    songActionsViewModel.toggleFavorite(sheetItem, isCurrentlyFavorite = isFavorite)
                    actionsSheetItem = null
                },
                onStartRadio = if (sheetItem is PlayableItem.YoutubeTrack) {
                    { app.playbackController.playNow(sheetItem); actionsSheetItem = null }
                } else null,
                onShare = if (sheetItem is PlayableItem.YoutubeTrack) {
                    { com.whiplash.music.ui.player.shareYoutubeTrack(context, sheetItem); actionsSheetItem = null }
                } else null,
                onAddToPlaylist = {
                    addToPlaylistItem = sheetItem
                    actionsSheetItem = null
                },
                isPinned = isPinned,
                onTogglePinned = {
                    songActionsViewModel.togglePinned(sheetItem, isCurrentlyPinned = isPinned)
                    actionsSheetItem = null
                },
                onRemoveFromSpeedDial = if (actionsSheetOrigin == SheetOrigin.SPEED_DIAL) {
                    {
                        songActionsViewModel.removeFromSpeedDial(sheetItem)
                        actionsSheetItem = null
                    }
                } else null,
                onRemoveFromQuickPicks = if (actionsSheetOrigin == SheetOrigin.QUICK_PICKS && sheetItem is PlayableItem.YoutubeTrack) {
                    {
                        viewModel.removeFromQuickPicks(sheetItem)
                        actionsSheetItem = null
                    }
                } else null,
                isDownloaded = sheetItem is PlayableItem.DownloadedTrack || sheetItem.id in downloadedIds,
                onDownload = if (sheetItem is PlayableItem.YoutubeTrack && sheetItem.id !in downloadedIds) {
                    {
                        app.downloadManager.startDownload(sheetItem)
                        actionsSheetItem = null
                    }
                } else null,
                onRemoveDownload = if (sheetItem.id in downloadedIds || sheetItem is PlayableItem.DownloadedTrack) {
                    {
                        // Same UAT-audit fix as PlayableItemsList.kt —
                        // route through a confirm dialog rather than
                        // deleting instantly, matching every other
                        // download-destructive action.
                        removeDownloadTarget = sheetItem
                        actionsSheetItem = null
                    }
                } else null,
            )
        }
    }

    val qpBulk = qpBulkPlaylist
    if (qpBulk != null) {
        val playlists by app.libraryRepository.observePlaylists().collectAsState(initial = emptyList())
        GlassSheet(onDismissRequest = { qpBulkPlaylist = null }) {
            com.whiplash.music.ui.player.AddToPlaylistContent(
                playlists = playlists,
                title = if (qpBulk.size == 1) "Add 1 song to playlist" else "Add ${qpBulk.size} songs to playlist",
                onSelectPlaylist = { p ->
                    songActionsViewModel.addAllToPlaylist(qpBulk, p.id, p.name)
                    qpBulkPlaylist = null
                    qpSelection.clear()
                },
                onCreateNew = { qpBulkCreate = true },
            )
        }
    }
    if (qpBulkCreate) {
        com.whiplash.music.ui.theme.GlassTextInputDialog(
            title = "New playlist",
            confirmLabel = "Create",
            onConfirm = { name ->
                qpBulkPlaylist?.let { songActionsViewModel.createPlaylistAndAddAll(name, it) }
                qpBulkCreate = false
                qpBulkPlaylist = null
                qpSelection.clear()
            },
            onDismiss = { qpBulkCreate = false },
        )
    }
    val qpUnlike = qpUnlikeConfirm
    if (qpUnlike != null) {
        com.whiplash.music.ui.theme.GlassConfirmDialog(
            title = if (qpUnlike.size == 1) "Remove 1 song from favorites?" else "Remove ${qpUnlike.size} songs from favorites?",
            message = "You can like them again any time.",
            confirmLabel = "Remove",
            onConfirm = {
                songActionsViewModel.removeAllFromFavorites(qpUnlike)
                qpUnlikeConfirm = null
                qpSelection.clear()
            },
            onDismiss = { qpUnlikeConfirm = null },
        )
    }

    val playlistTargetItem = addToPlaylistItem
    if (playlistTargetItem != null) {
        val playlists by app.libraryRepository.observePlaylists().collectAsState(initial = emptyList())
        GlassSheet(onDismissRequest = { addToPlaylistItem = null }) {
            com.whiplash.music.ui.player.AddToPlaylistContent(
                item = playlistTargetItem,
                playlists = playlists,
                onSelectPlaylist = { playlist ->
                    songActionsViewModel.addToPlaylist(playlistTargetItem, playlist.id, playlist.name)
                    addToPlaylistItem = null
                },
                onCreateNew = { showCreatePlaylistDialog = true },
            )
        }
    }

    if (showCreatePlaylistDialog) {
        com.whiplash.music.ui.theme.GlassTextInputDialog(
            title = "New playlist",
            confirmLabel = "Create",
            onConfirm = { name ->
                val item = playlistTargetItem
                if (item != null) songActionsViewModel.createPlaylistAndAdd(name, item)
                showCreatePlaylistDialog = false
                addToPlaylistItem = null
            },
            onDismiss = { showCreatePlaylistDialog = false },
        )
    }

    if (showClearSpeedDialConfirm) {
        com.whiplash.music.ui.theme.GlassConfirmDialog(
            title = "Clear Speed dial?",
            message = "This clears your recently played history. It also clears your Monthly Replay and what autoplay has learned from your listening. Pinned songs will stay. This can't be undone.",
            onConfirm = {
                viewModel.clearHistory()
                showClearSpeedDialConfirm = false
            },
            onDismiss = { showClearSpeedDialConfirm = false },
        )
    }

    val cancelTarget = cancelDownloadTarget
    if (cancelTarget != null) {
        com.whiplash.music.ui.theme.GlassConfirmDialog(
            title = "Cancel download?",
            message = "\"${cancelTarget.title}\" is still downloading. Canceling will delete the partial download.",
            confirmLabel = "Cancel download",
            dismissLabel = "Keep downloading",
            onConfirm = {
                app.downloadManager.cancelDownload(cancelTarget.id)
                cancelDownloadTarget = null
            },
            onDismiss = { cancelDownloadTarget = null },
        )
    }

    val removeTarget = removeDownloadTarget
    if (removeTarget != null) {
        com.whiplash.music.ui.theme.GlassConfirmDialog(
            title = "Remove download?",
            message = "\"${removeTarget.title}\" will be deleted from this device. You can download it again later.",
            confirmLabel = "Remove",
            dismissLabel = "Cancel",
            onConfirm = {
                songActionsViewModel.removeDownload(removeTarget.id)
                removeDownloadTarget = null
            },
            onDismiss = { removeDownloadTarget = null },
        )
    }
}

/**
 * The pull-to-refresh spinner, themed to the app's own palette rather than
 * left on Material's defaults — the stock indicator renders on a light
 * container that reads as a bright blob against this app's dark frosted
 * surfaces.
 *
 * Takes an explicit [modifier] because overriding `PullToRefreshBox`'s
 * `indicator` parameter replaces its default lambda, and that default is
 * what supplies `Modifier.align(Alignment.TopCenter)`. Without passing the
 * alignment back in, the indicator inherits the Box's `TopStart` and draws
 * jammed against the left edge of the screen instead of centred — which is
 * exactly what it did until this was caught on-device.
 *
 * Shared by both the populated and empty Home states so the gesture looks
 * identical either way.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HomeRefreshIndicator(
    state: androidx.compose.material3.pulltorefresh.PullToRefreshState,
    isRefreshing: Boolean,
    modifier: Modifier = Modifier,
) {
    PullToRefreshDefaults.Indicator(
        state = state,
        isRefreshing = isRefreshing,
        containerColor = WhiplashColors.surfaceElevated,
        color = WhiplashColors.accent,
        modifier = modifier,
    )
}

/** Fetches an album/playlist's tracks and plays them (shuffled if asked). */
private suspend fun playCollection(
    app: WhiplashApplication,
    collection: com.whiplash.music.domain.model.YoutubePlaylistResult,
    shuffle: Boolean,
    onPlayQueue: (List<PlayableItem>, Int) -> Unit,
) {
    ToastController.show("Loading ${collection.title}…")
    val tracks = runCatching { app.youtubeDetailProvider.getPlaylistDetail(collection.url).tracks }.getOrNull()
    if (tracks.isNullOrEmpty()) {
        ToastController.show("Couldn't load ${collection.title}")
        return
    }
    onPlayQueue(if (shuffle) tracks.shuffled() else tracks, 0)
}
