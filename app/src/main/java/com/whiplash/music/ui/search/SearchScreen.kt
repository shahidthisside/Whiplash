// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.ui.search

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import com.whiplash.music.ui.theme.appBackground
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.NorthWest
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.requiredWidthIn
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.whiplash.music.WhiplashApplication
import com.whiplash.music.domain.model.PlayableItem
import com.whiplash.music.domain.model.YoutubeArtistResult
import com.whiplash.music.domain.model.YoutubePlaylistResult
import com.whiplash.music.ui.player.PlayableItemsList
import com.whiplash.music.ui.theme.GlassArtworkThumbnail
import com.whiplash.music.ui.theme.GlassButton
import com.whiplash.music.ui.theme.GlassCard
import com.whiplash.music.ui.theme.GlassSearchField
import com.whiplash.music.ui.theme.GlassTabRow
import com.whiplash.music.ui.theme.GlassTokens
import com.whiplash.music.ui.theme.PlainIconButton
import com.whiplash.music.ui.theme.WhiplashColors

enum class SearchResultTab(val label: String) {
    SONGS("Songs"),
    ALBUMS("Albums"),
    ARTISTS("Artists"),
    PLAYLISTS("Playlists"),
}

/**
 * YouTube Music search screen — the app's primary user-facing entry point
 * into the online playback feature (search -> tap result -> play, wired to
 * the already-verified [com.whiplash.music.playback.controller.PlaybackController]
 * end-to-end path built in Phase 7d).
 *
 * Section 32/37: real Songs/Albums/Artists/Playlists tabs, each backed by a
 * distinct, genuine NewPipeExtractor search content filter (confirmed via
 * direct inspection of the library's compiled constants — music_songs/
 * music_albums/music_playlists/music_artists all exist and return real
 * metadata, not fabricated). Tapping a song result plays just that track
 * (not the whole result list — queuing every visible search result would
 * fight with the autoplay/recommendation system, which is the actual
 * source of "what plays next" once this track is resolved). Long-press on
 * a song gives play-next/add-to-queue/favorite actions via the shared
 * [PlayableItemsList].
 */
@androidx.compose.material3.ExperimentalMaterial3Api
@Composable
fun SearchScreen(
    onPlayTrack: (PlayableItem.YoutubeTrack) -> Unit,
    onOpenAlbum: (YoutubePlaylistResult) -> Unit = {},
    onOpenArtist: (YoutubeArtistResult) -> Unit = {},
    selectedTab: SearchResultTab = SearchResultTab.SONGS,
    onSelectedTabChange: (SearchResultTab) -> Unit = {},
    onOpenGenre: (com.whiplash.music.domain.model.ExploreGenre) -> Unit = {},
    /** Changed (above 0) to put the cursor in the search box, e.g. from the Search shortcut. */
    focusKey: Int = 0,
) {
    val context = LocalContext.current
    val app = context.applicationContext as WhiplashApplication
    val viewModel: SearchViewModel = viewModel(factory = SearchViewModelFactory(app.youtubeSearchRepository))
    val state by viewModel.state.collectAsState()
    val recentSearches by viewModel.recentSearches.collectAsState()
    // 4.3: Settings → Explore in Search. While off, Explore isn't composed, so it fetches nothing.
    val exploreEnabled by app.settingsRepository.exploreEnabled.collectAsState(initial = false)
    val trendingArtists by viewModel.trendingArtists.collectAsState()
    val trendingArtistResults by viewModel.trendingArtistResults.collectAsState()
    val trendingRefreshing by viewModel.isRefreshingTrending.collectAsState()
    // Same activity-scoped instance ExploreSection uses. Only created while
    // Explore is on, since creating it starts loading.
    val exploreViewModel: com.whiplash.music.ui.explore.ExploreViewModel? = if (exploreEnabled) {
        viewModel(factory = com.whiplash.music.ui.explore.ExploreViewModelFactory(app.youtubeSearchRepository, app.exploreFeedRepository))
    } else null
    val exploreRefreshing = (exploreViewModel?.isRefreshing?.collectAsState()?.value ?: false) || trendingRefreshing
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    // "Clear all" recent searches is destructive and irreversible, same as
    // Speed dial's own "Clear" button — same confirmation pattern (section:
    // destructive actions need a confirmation step) rather than wiping the
    // whole list on a single accidental tap.
    var showClearSearchHistoryConfirm by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    // As in YouTube Music: tapping the empty search box swaps Explore for
    // your recent searches until you search or leave the box.
    var searchFocused by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }

    // Tapping any result to act on it (play a song, open an album/artist)
    // should close the keyboard automatically — leaving it open after the
    // user has clearly moved on to a result is a real, reported UX gap,
    // not just a cosmetic nit (it blocks part of the screen and requires
    // an extra manual dismiss for no benefit).
    fun dismissKeyboard() {
        keyboardController?.hide()
        focusManager.clearFocus()
    }
    val handlePlayTrack: (PlayableItem.YoutubeTrack) -> Unit = { track ->
        dismissKeyboard()
        onPlayTrack(track)
    }
    val handleOpenAlbum: (YoutubePlaylistResult) -> Unit = { album ->
        dismissKeyboard()
        onOpenAlbum(album)
    }
    val handleOpenArtist: (YoutubeArtistResult) -> Unit = { artist ->
        dismissKeyboard()
        onOpenArtist(artist)
    }

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = GlassTokens.spaceMd)) {
        val searchFocus = androidx.compose.runtime.remember { androidx.compose.ui.focus.FocusRequester() }
        androidx.compose.runtime.LaunchedEffect(focusKey) {
            if (focusKey > 0) {
                // The tab may still be coming in; give the field a frame to attach.
                kotlinx.coroutines.delay(150)
                runCatching { searchFocus.requestFocus() }
                keyboardController?.show()
            }
        }
        GlassSearchField(
            query = state.query,
            focusRequester = searchFocus,
            onQueryChange = viewModel::onQueryChanged,
            placeholder = "Search songs, artists...",
            onSearchAction = {
                dismissKeyboard()
                viewModel.submitSearch(state.query)
            },
            onFocusChange = { searchFocused = it },
            modifier = Modifier.fillMaxWidth(),
        )
        // Back leaves the search box (and its history) before leaving Search.
        androidx.activity.compose.BackHandler(enabled = searchFocused && state.query.isBlank()) { dismissKeyboard() }

        androidx.compose.foundation.layout.Spacer(Modifier.padding(top = GlassTokens.spaceMd))

        when {
            // A blank query always means idle/recent-searches, full stop.
            state.query.isBlank() -> IdleState(
                recentSearches = recentSearches,
                trendingArtists = trendingArtists,
                onSuggestionTap = { query ->
                    dismissKeyboard()
                    viewModel.submitSearch(query)
                },
                onRemoveRecentSearch = viewModel::removeRecentSearch,
                onClearRecentSearches = { showClearSearchHistoryConfirm = true },
                onFillRecentSearch = { q -> viewModel.onQueryChanged("$q ") },
                exploreEnabled = exploreEnabled,
                showHistory = searchFocused,
                exploreRefreshing = exploreRefreshing,
                onRefreshExplore = {
                    exploreViewModel?.refresh()
                    viewModel.refreshTrending()
                },
                trendingArtistResults = trendingArtistResults,
                onOpenArtist = { artist -> dismissKeyboard(); onOpenArtist(artist) },
                explore = if (!exploreEnabled) ({}) else ({
                    com.whiplash.music.ui.explore.ExploreSection(
                        onOpenCollection = onOpenAlbum,
                        onOpenGenre = onOpenGenre,
                        onPlayQueue = { queue, index -> app.playbackController.playQueue(queue, index) },
                        onOpenArtist = { artist -> dismissKeyboard(); onOpenArtist(artist) },
                        // Shown only when YouTube Music's Top artists couldn't be read.
                        fallbackArtists = {
                            TrendingArtistsShelf(
                                artists = trendingArtistResults,
                                fallbackNames = trendingArtists,
                                onOpenArtist = { artist -> dismissKeyboard(); onOpenArtist(artist) },
                                onSearchName = { name -> dismissKeyboard(); viewModel.submitSearch(name) },
                            )
                        },
                    )
                }),
            )
            // YouTube Music/Spotify-style: typing alone only ever narrows
            // live autocomplete suggestions — it never runs a real search.
            // A real search only happens once the user commits (tapping a
            // suggestion/recent search, or the keyboard's search action —
            // see submitSearch). isSearching is checked *before* this
            // suggestions branch (not after) — a real, reported bug:
            // the instant a suggestion is tapped, hasSearched is still
            // false for a frame or two (it only flips true once the real
            // search's results actually land), so with isSearching
            // checked second, that whole "actively searching but not
            // done yet" window matched this branch instead and rendered
            // a bare blank screen once submitSearch clears suggestions
            // (the same field this branch reads) — the loading skeleton
            // never got a chance to show at all, and for a search that
            // fully resolved in a few hundred ms, a plain black gap
            // was often all a real device/network combination made
            // actually visible.
            state.isSearching && state.results.isEmpty() && state.albums.isEmpty() &&
                state.artists.isEmpty() && state.playlists.isEmpty() -> LoadingState()
            !state.hasSearched -> ModernSuggestions(
                query = state.query,
                suggestions = state.suggestions,
                items = state.suggestionItems,
                onSuggestionTap = { suggestion ->
                    dismissKeyboard()
                    viewModel.onSuggestionTapped(suggestion)
                },
                onFill = { suggestion -> viewModel.onQueryChanged("$suggestion ") },
                onPlaySong = { track -> dismissKeyboard(); viewModel.recordQuery(state.query); onPlayTrack(track) },
                onOpenArtist = { artist -> dismissKeyboard(); viewModel.recordQuery(state.query); onOpenArtist(artist) },
                onOpenCollection = { c -> dismissKeyboard(); viewModel.recordQuery(state.query); onOpenAlbum(c) },
            )
            // Songs failed and nothing else came back: one error for the whole
            // search. If albums, playlists or artists did load, their tabs show
            // and the Songs tab carries the error.
            state.results.isEmpty() && state.errorMessage != null &&
                state.albums.isEmpty() && state.playlists.isEmpty() && state.artists.isEmpty() ->
                ErrorState(state.errorMessage!!, onRetry = viewModel::retry)
            // Only claim "no results" when every category genuinely came back
            // empty. If a category actually *failed*, fall through to the tab
            // rows so its own retryable error state can be shown instead of a
            // misleading "nothing found".
            state.results.isEmpty() && state.albums.isEmpty() && state.artists.isEmpty() &&
                state.playlists.isEmpty() && state.hasSearched &&
                state.albumsError == null && state.playlistsError == null && state.artistsError == null -> NoResultsState()
            else -> {
                val countFor: (SearchResultTab) -> Int = { tab ->
                    when (tab) {
                        SearchResultTab.SONGS -> state.results.size
                        SearchResultTab.ALBUMS -> state.albums.size
                        SearchResultTab.ARTISTS -> state.artists.size
                        SearchResultTab.PLAYLISTS -> state.playlists.size
                    }
                }
                ModernSearchFilters(selected = selectedTab, count = countFor, onSelect = onSelectedTabChange)
                androidx.compose.foundation.layout.Spacer(Modifier.padding(top = GlassTokens.spaceMd))
                // Songs/Albums/Playlists/Artists sub-tab crossfade — a
                // plain fade (not a directional slide) since these
                // sub-tabs, like the outer bottom-nav tabs, have no
                // spatial forward/back relationship to each other. Only
                // wraps the rendering transition; selectedTab and every
                // branch's own logic below are unchanged.
                AnimatedContent(
                    targetState = selectedTab,
                    transitionSpec = {
                        fadeIn(animationSpec = tween(GlassTokens.animRegular))
                            .togetherWith(fadeOut(animationSpec = tween(GlassTokens.animFast)))
                    },
                    label = "searchResultTabContent",
                ) { tab ->
                    when (tab) {
                        SearchResultTab.SONGS -> if (state.results.isEmpty() && state.errorMessage != null) {
                            ErrorState(state.errorMessage!!, onRetry = viewModel::retry)
                        } else ModernSongsTab(
                            results = state.results,
                            isRefreshing = state.isSearching,
                            onPlayTrack = handlePlayTrack,
                            onLoadMore = { viewModel.loadMore(SearchResultTab.SONGS) },
                            isLoadingMore = state.isLoadingMoreSongs,
                        )
                        SearchResultTab.ALBUMS -> if (state.albums.isEmpty() && state.loadingAlbums) {
                            com.whiplash.music.ui.theme.CoverGridSkeleton(modifier = Modifier.padding(horizontal = GlassTokens.spaceMd))
                        } else if (state.albums.isEmpty() && state.albumsError != null) {
                            ErrorState(state.albumsError!!, onRetry = viewModel::retry)
                        } else {
                            ModernCollectionGrid(
                                items = state.albums,
                                isAlbum = true,
                                onOpen = handleOpenAlbum,
                                onLoadMore = { viewModel.loadMore(SearchResultTab.ALBUMS) },
                                isLoadingMore = state.isLoadingMoreAlbums,
                            )
                        }
                        SearchResultTab.PLAYLISTS -> if (state.playlists.isEmpty() && state.loadingPlaylists) {
                            com.whiplash.music.ui.theme.CoverGridSkeleton(modifier = Modifier.padding(horizontal = GlassTokens.spaceMd))
                        } else if (state.playlists.isEmpty() && state.playlistsError != null) {
                            ErrorState(state.playlistsError!!, onRetry = viewModel::retry)
                        } else {
                            ModernCollectionGrid(
                                items = state.playlists,
                                isAlbum = false,
                                onOpen = handleOpenAlbum,
                                onLoadMore = { viewModel.loadMore(SearchResultTab.PLAYLISTS) },
                                isLoadingMore = state.isLoadingMorePlaylists,
                            )
                        }
                        SearchResultTab.ARTISTS -> if (state.artists.isEmpty() && state.loadingArtists) {
                            com.whiplash.music.ui.theme.CoverGridSkeleton(round = true, modifier = Modifier.padding(horizontal = GlassTokens.spaceMd))
                        } else if (state.artists.isEmpty() && state.artistsError != null) {
                            ErrorState(state.artistsError!!, onRetry = viewModel::retry)
                        } else {
                            ModernArtistGrid(
                                items = state.artists,
                                onOpen = handleOpenArtist,
                                onLoadMore = { viewModel.loadMore(SearchResultTab.ARTISTS) },
                                isLoadingMore = state.isLoadingMoreArtists,
                            )
                        }
                    }
                }
            }
        }
    }

    if (showClearSearchHistoryConfirm) {
        com.whiplash.music.ui.theme.GlassConfirmDialog(
            title = "Clear recent searches?",
            message = "This removes all of your recent searches. This can't be undone.",
            onConfirm = {
                viewModel.clearRecentSearches()
                showClearSearchHistoryConfirm = false
            },
            onDismiss = { showClearSearchHistoryConfirm = false },
        )
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun IdleState(
    recentSearches: List<String>,
    trendingArtists: List<String>,
    onSuggestionTap: (String) -> Unit,
    onRemoveRecentSearch: (String) -> Unit,
    onClearRecentSearches: () -> Unit,
    onFillRecentSearch: ((String) -> Unit)? = null,
    exploreEnabled: Boolean = false,
    /** The search box has the cursor: with Explore on, show recent searches instead. */
    showHistory: Boolean = false,
    exploreRefreshing: Boolean = false,
    onRefreshExplore: () -> Unit = {},
    trendingArtistResults: List<YoutubeArtistResult> = emptyList(),
    onOpenArtist: (YoutubeArtistResult) -> Unit = {},
    explore: @Composable () -> Unit = {},
) {
    // With Explore on, Explore fills the screen and recent searches show
    // while the search box has the cursor. With it off, the screen is
    // exactly the original: recent searches, then trending artists.
    // With Explore on, pulling the screen down refreshes it (same spinner
    // as Home, held until the reload really finishes). Off, no pull at all.
    // Explore stays composed (and keeps its place) under the history list.
    Box(Modifier.fillMaxSize()) {
    val pullState = androidx.compose.material3.pulltorefresh.rememberPullToRefreshState()
    PullToRefreshIf(
        active = exploreEnabled,
        isRefreshing = exploreRefreshing,
        onRefresh = onRefreshExplore,
        state = pullState,
    ) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            // Explore's first shelf brings its own space above it.
            .padding(top = if (exploreEnabled) 0.dp else GlassTokens.spaceLg, bottom = GlassTokens.miniPlayerReservedHeight),
    ) {
        if (!exploreEnabled) {
            RecentSearchesList(recentSearches, onSuggestionTap, onRemoveRecentSearch, onClearRecentSearches, onFillRecentSearch)
        }

        // 4.3 Explore: new releases, charts, moods & genres. With Explore
        // turned off in Settings this adds nothing at all, so the screen is
        // exactly what it was before Explore existed.
        explore()

        // With Explore on, artists are part of Explore (YouTube Music's Top
        // artists, or the trending artists when those can't be read). Off,
        // it's the original plain list of names.
        if (!exploreEnabled)
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "Trending artists",
                style = MaterialTheme.typography.labelMedium,
                color = WhiplashColors.textSecondary,
                modifier = Modifier.fillMaxWidth(),
            )
            androidx.compose.foundation.layout.Spacer(Modifier.padding(top = GlassTokens.spaceSm))
            // Plain vertical rows, matching the recent-searches list right
            // above (and how Spotify/YouTube Music present this kind of
            // "try searching" list) — a real, reported UI issue: the
            // previous version used bordered/pill-shaped GlassChip tags in
            // a wrapping row, which read as visually heavy/inconsistent
            // next to the plain rows used everywhere else on this screen.
            trendingArtists.forEach { artist ->
                androidx.compose.foundation.layout.Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSuggestionTap(artist) }
                        .padding(vertical = GlassTokens.spaceSm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Filled.Search,
                        contentDescription = null,
                        tint = WhiplashColors.textTertiary,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = artist,
                        style = MaterialTheme.typography.bodyMedium,
                        color = WhiplashColors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = GlassTokens.spaceMd),
                    )
                }
            }
        }
    }
    }
    if (exploreEnabled && showHistory) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .appBackground()
                .verticalScroll(rememberScrollState())
                .padding(top = GlassTokens.spaceSm, bottom = GlassTokens.miniPlayerReservedHeight),
        ) {
            if (recentSearches.isEmpty()) {
                Text(
                    text = "No recent searches",
                    style = MaterialTheme.typography.bodyMedium,
                    color = WhiplashColors.textSecondary,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(vertical = GlassTokens.spaceLg),
                )
            } else {
                RecentSearchesList(recentSearches, onSuggestionTap, onRemoveRecentSearch, onClearRecentSearches, onFillRecentSearch)
            }
        }
    }
    }
}

/** Explore-style artist shelf: a Home-style title, then round photos with names, sideways scrolling. */
@Composable
internal fun TrendingArtistsShelf(
    artists: List<YoutubeArtistResult>,
    fallbackNames: List<String>,
    onOpenArtist: (YoutubeArtistResult) -> Unit,
    onSearchName: (String) -> Unit,
    title: String = "Trending artists",
) {
    if (artists.isEmpty() && fallbackNames.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(GlassTokens.spaceSm)) {
        com.whiplash.music.ui.home.HomeSectionTitle(title = title)
        androidx.compose.foundation.lazy.LazyRow(
            horizontalArrangement = Arrangement.spacedBy(GlassTokens.spaceMd),
        ) {
            if (artists.isNotEmpty()) {
                items(artists.size) { i ->
                    val a = artists[i]
                    ArtistCircle(a.name, a.artworkUrl) { onOpenArtist(a) }
                }
            } else {
                // Before the live list loads (or if it fails): the built-in names,
                // as letter circles that search for the artist.
                items(fallbackNames.size) { i ->
                    val name = fallbackNames[i]
                    ArtistCircle(name, null) { onSearchName(name) }
                }
            }
        }
        androidx.compose.foundation.layout.Spacer(Modifier.padding(top = GlassTokens.spaceSm))
    }
}

@Composable
private fun ArtistCircle(name: String, artworkUrl: String?, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .then(Modifier.requiredWidthIn(max = 104.dp).widthIn(min = 104.dp))
            .clickable(role = androidx.compose.ui.semantics.Role.Button, onClickLabel = "Open $name", onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(96.dp)
                .clip(androidx.compose.foundation.shape.CircleShape)
                .background(WhiplashColors.surfaceElevated),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = name.take(1).uppercase(),
                style = MaterialTheme.typography.headlineSmall,
                color = WhiplashColors.textSecondary,
            )
            if (artworkUrl != null) {
                coil.compose.AsyncImage(
                    model = coil.request.ImageRequest.Builder(androidx.compose.ui.platform.LocalContext.current)
                        .data(artworkUrl).crossfade(true).build(),
                    contentDescription = null,
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        Text(
            text = name,
            style = MaterialTheme.typography.titleSmall,
            color = WhiplashColors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = GlassTokens.spaceSm),
        )
    }
}

/** The original recent-searches list (header with Clear all, then one row per search). */
@Composable
private fun RecentSearchesList(
    recentSearches: List<String>,
    onSuggestionTap: (String) -> Unit,
    onRemoveRecentSearch: (String) -> Unit,
    onClearRecentSearches: () -> Unit,
    /** Puts a past search back in the box to edit (the ↖ arrow); null hides it. */
    onFill: ((String) -> Unit)? = null,
) {
    Column {
        if (recentSearches.isNotEmpty()) {
            androidx.compose.foundation.layout.Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Recent searches",
                    style = MaterialTheme.typography.labelMedium,
                    color = WhiplashColors.textSecondary,
                )
                Text(
                    text = "Clear all",
                    style = MaterialTheme.typography.labelMedium,
                    color = WhiplashColors.accent,
                    modifier = Modifier.clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onClearRecentSearches),
                )
            }
            androidx.compose.foundation.layout.Spacer(Modifier.padding(top = GlassTokens.spaceSm))
            Column {
                recentSearches.forEach { query ->
                    androidx.compose.foundation.layout.Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSuggestionTap(query) }
                            .padding(vertical = GlassTokens.spaceSm),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Filled.History,
                            contentDescription = null,
                            tint = WhiplashColors.textTertiary,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = query,
                            style = MaterialTheme.typography.bodyMedium,
                            color = WhiplashColors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(start = GlassTokens.spaceMd).weight(1f),
                        )
                        if (onFill != null) {
                            PlainIconButton(
                                contentDescription = "Edit '$query'",
                                onClick = { onFill(query) },
                                size = 40.dp,
                            ) {
                                Icon(
                                    Icons.Filled.NorthWest,
                                    contentDescription = null,
                                    tint = WhiplashColors.textTertiary,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                        PlainIconButton(
                            contentDescription = "Remove '$query' from recent searches",
                            onClick = { onRemoveRecentSearch(query) },
                            size = 32.dp,
                        ) {
                            Icon(
                                Icons.Filled.Close,
                                contentDescription = null,
                                tint = WhiplashColors.textTertiary,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
            androidx.compose.foundation.layout.Spacer(Modifier.padding(top = GlassTokens.spaceLg))
        }
    }
}

/**
 * Skeleton placeholders (section 49) shown while the first search results
 * for a query are loading, shaped like the real result rows (artwork +
 * two text lines) rather than a bare spinner — gives an immediate sense
 * of "content is arriving" instead of a blank loading state, and avoids
 * the perceived-latency jump from spinner to full content. Uses the
 * shared [com.whiplash.music.ui.theme.ShimmerSkeletonRow] (also used by
 * Home's Quick Picks loading state) so every list-row skeleton in the
 * app looks and pulses identically.
 */
@Composable
private fun LoadingState() {
    Column(
        modifier = Modifier.fillMaxSize().padding(top = GlassTokens.spaceSm),
        verticalArrangement = Arrangement.spacedBy(GlassTokens.spaceMd),
    ) {
        repeat(6) { com.whiplash.music.ui.theme.ShimmerSkeletonRow() }
    }
}

// SA-WHIPLASH-2026: proprietary, see LICENSE section 2.
@Composable
private fun NoResultsState() {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(
            text = "No results found",
            style = MaterialTheme.typography.titleMedium,
            color = WhiplashColors.textSecondary,
        )
    }
}

/**
 * Plain, centered error state — no card, no border, matching the same
 * plain-centered-Column pattern as Library's PermissionRequestState
 * (LocalLibraryScreen.kt) rather than the earlier bordered GlassCard,
 * which read as a boxed-in, left-feeling block instead of a clean,
 * centered message.
 */
@Composable
private fun ErrorState(message: String, onRetry: () -> Unit) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(GlassTokens.spaceLg),
        ) {
            Text(
                text = "Search failed",
                style = MaterialTheme.typography.titleMedium,
                color = WhiplashColors.textPrimary,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            androidx.compose.foundation.layout.Spacer(Modifier.padding(top = GlassTokens.spaceSm))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = WhiplashColors.textSecondary,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            androidx.compose.foundation.layout.Spacer(Modifier.padding(top = GlassTokens.spaceMd))
            GlassButton(text = "Retry", onClick = onRetry)
        }
    }
}

/**
 * Wraps [content] in pull-to-refresh only while [active]; otherwise draws
 * it bare, so the screen behaves exactly as it did without the gesture.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun PullToRefreshIf(
    active: Boolean,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    state: androidx.compose.material3.pulltorefresh.PullToRefreshState,
    content: @Composable () -> Unit,
) {
    if (active) {
        androidx.compose.material3.pulltorefresh.PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = onRefresh,
            state = state,
            modifier = Modifier.fillMaxSize(),
            indicator = {
                com.whiplash.music.ui.home.HomeRefreshIndicator(state, isRefreshing, Modifier.align(Alignment.TopCenter))
            },
        ) { content() }
    } else {
        content()
    }
}
