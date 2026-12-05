// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.ui.explore

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import com.whiplash.music.data.repository.ExploreFeedRepository
import com.whiplash.music.data.repository.YoutubeSearchRepository
import com.whiplash.music.domain.model.EXPLORE_CHARTS
import com.whiplash.music.domain.model.EXPLORE_NEW_RELEASES
import com.whiplash.music.domain.model.ExploreFeed
import com.whiplash.music.domain.model.ExploreGenre
import com.whiplash.music.domain.model.PlayableItem
import com.whiplash.music.domain.model.ShelfKind
import com.whiplash.music.domain.model.ShelfSpec
import com.whiplash.music.ui.home.HomeViewModel.HomeShelf
import com.whiplash.music.ui.home.HomeViewModel.ShelfItem
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * Explore's content. The saved copy shows first; YouTube Music's own
 * Explore, Charts and Moods & genres pages are read when it's missing or a
 * few hours old. Only if those can't be read at all does Explore fall back
 * to searches for new releases and charts ([fallbackShelves]).
 */
class ExploreViewModel(
    private val search: YoutubeSearchRepository,
    private val feedRepository: ExploreFeedRepository,
) : ViewModel() {

    private val _feed = MutableStateFlow<ExploreFeed?>(null)
    val feed: StateFlow<ExploreFeed?> = _feed

    /** Search-built shelves, used only while [feed] is null. */
    private val _fallbackShelves = MutableStateFlow<List<HomeShelf>>(emptyList())
    val fallbackShelves: StateFlow<List<HomeShelf>> = _fallbackShelves

    /** True during the first load, when there's nothing to show yet. */
    private val _isLoading = MutableStateFlow(true)
    val isLoading: StateFlow<Boolean> = _isLoading

    /** True while a pull-to-refresh runs; what's on screen stays meanwhile. */
    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing

    /** Cover art for each genre tile (genre id → image URL), filled in as tiles ask for it. */
    private val _genreArt = MutableStateFlow<Map<String, String>>(emptyMap())
    val genreArt: StateFlow<Map<String, String>> = _genreArt
    private val requestedArt = mutableSetOf<String>()
    // At most three lookups at a time, so a screen of tiles doesn't fire them all at once.
    private val artLimit = kotlinx.coroutines.sync.Semaphore(3)

    /** Looks up a tile's artwork (the cover of its top playlist) once per session. */
    fun requestGenreArt(genre: ExploreGenre) {
        if (!requestedArt.add(genre.id)) return
        viewModelScope.launch {
            artLimit.acquire()
            val url = try {
                runCatching { search.searchPlaylists(genre.playlistQuery) }.getOrNull()?.firstNotNullOfOrNull { it.artworkUrl }
            } finally {
                artLimit.release()
            }
            if (url != null) _genreArt.value = _genreArt.value + (genre.id to url)
            else requestedArt.remove(genre.id) // allow a retry next time the tile appears
        }
    }

    init {
        viewModelScope.launch {
            try {
                val cached = feedRepository.cached()
                _feed.value = cached
                if (cached == null || feedRepository.isStale(cached)) {
                    val loaded = feedRepository.load(cached)
                    if (loaded != null) _feed.value = loaded else loadFallback()
                }
            } finally {
                _isLoading.value = false
            }
        }
    }

    /** Pull-to-refresh: reads YouTube Music again; on failure the current content stays. */
    fun refresh() {
        if (_isRefreshing.value || _isLoading.value) return
        viewModelScope.launch {
            _isRefreshing.value = true
            try {
                val before = _feed.value
                val loaded = feedRepository.load(before)
                when {
                    loaded != null && loaded.savedAtMs != before?.savedAtMs -> _feed.value = loaded
                    before == null -> if (!loadFallback()) com.whiplash.music.ui.common.ToastController.show("Couldn't refresh Explore")
                    else -> com.whiplash.music.ui.common.ToastController.show("Couldn't refresh Explore")
                }
            } finally {
                _isRefreshing.value = false
            }
        }
    }

    /** Retry after a first load that showed nothing. */
    fun retry() {
        if (_isLoading.value) return
        viewModelScope.launch {
            _isLoading.value = true
            try {
                val loaded = feedRepository.load(_feed.value)
                if (loaded != null) _feed.value = loaded else loadFallback()
            } finally {
                _isLoading.value = false
            }
        }
    }

    private suspend fun loadFallback(): Boolean {
        val loaded = coroutineScope {
            listOf(EXPLORE_NEW_RELEASES, EXPLORE_CHARTS).map { async { loadShelf(search, it) } }.map { it.await() }
        }.filterNotNull()
        if (loaded.isNotEmpty()) _fallbackShelves.value = loaded
        return loaded.isNotEmpty()
    }
}

/**
 * One mood or genre page. A mood or genre from YouTube Music's list shows
 * its own rows of playlists; a built-in one (used when that list couldn't
 * be read) shows playlists found by search. Both get a song list for Play.
 */
class GenreViewModel(
    private val search: YoutubeSearchRepository,
    private val feedRepository: ExploreFeedRepository,
    private val genre: ExploreGenre,
) : ViewModel() {

    private val _shelves = MutableStateFlow<List<HomeShelf>>(emptyList())
    val shelves: StateFlow<List<HomeShelf>> = _shelves

    private val _songs = MutableStateFlow<List<PlayableItem.YoutubeTrack>>(emptyList())
    val songs: StateFlow<List<PlayableItem.YoutubeTrack>> = _songs

    private val _isLoading = MutableStateFlow(true)
    val isLoading: StateFlow<Boolean> = _isLoading

    private val _failed = MutableStateFlow(false)
    val failed: StateFlow<Boolean> = _failed

    private val playlistSpec = ShelfSpec(ShelfKind.PLAYLISTS, "${genre.title} playlists", genre.playlistQuery)
    private val songQuery = genre.songQuery

    /** True while a pull-to-refresh runs; the current page stays on screen meanwhile. */
    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing

    init { load() }

    private suspend fun fetch(): Pair<List<HomeShelf>, List<PlayableItem.YoutubeTrack>> = coroutineScope {
        val s = async { runCatching { search.search(songQuery) }.getOrDefault(emptyList()) }
        val rows = genre.browseParams?.let { params ->
            runCatching { feedRepository.category(params) }
                .onFailure { android.util.Log.w("Explore", "Couldn't read the ${genre.title} page", it) }
                .getOrDefault(emptyList()).map { row ->
                HomeShelf(
                    ShelfSpec(ShelfKind.PLAYLISTS, row.title.ifBlank { "${genre.title} playlists" }, genre.playlistQuery),
                    row.items.map { ShelfItem.Collection(it) }.take(MAX_ROW_ITEMS),
                )
            }
        }.orEmpty().ifEmpty { listOfNotNull(loadShelf(search, playlistSpec)) }
        rows to s.await()
    }

    /**
     * Pull-to-refresh: reloads the rows and songs. Each part is only
     * replaced if its reload returned something, so a failed refresh never
     * blanks a page that was showing fine.
     */
    fun refresh() {
        if (_isLoading.value || _isRefreshing.value) return
        viewModelScope.launch {
            _isRefreshing.value = true
            try {
                val hadContent = _shelves.value.isNotEmpty() || _songs.value.isNotEmpty()
                val (rows, songs) = fetch()
                if (rows.isNotEmpty()) _shelves.value = rows
                if (songs.isNotEmpty()) _songs.value = songs
                if (rows.isEmpty() && songs.isEmpty() && hadContent) {
                    com.whiplash.music.ui.common.ToastController.show("Couldn't refresh ${genre.title}")
                }
                _failed.value = _shelves.value.isEmpty() && _songs.value.isEmpty()
            } finally {
                _isRefreshing.value = false
            }
        }
    }

    fun load() {
        viewModelScope.launch {
            _isLoading.value = true
            _failed.value = false
            try {
                val (rows, songs) = fetch()
                _shelves.value = rows
                _songs.value = songs
                _failed.value = rows.isEmpty() && songs.isEmpty()
            } finally {
                _isLoading.value = false
            }
        }
    }

    private companion object {
        const val MAX_ROW_ITEMS = 20
    }
}

private suspend fun loadShelf(search: YoutubeSearchRepository, spec: ShelfSpec): HomeShelf? {
    val items: List<ShelfItem> = runCatching {
        when (spec.kind) {
            ShelfKind.ALBUMS -> search.searchAlbums(spec.query).map { ShelfItem.Collection(it) }
            ShelfKind.PLAYLISTS -> search.searchPlaylists(spec.query).map { ShelfItem.Collection(it) }
            ShelfKind.SONGS -> search.search(spec.query).map { ShelfItem.Track(it) }
        }
    }.getOrDefault(emptyList()).distinctBy { it.key }.take(12)
    return if (items.isEmpty()) null else HomeShelf(spec, items)
}

class ExploreViewModelFactory(
    private val search: YoutubeSearchRepository,
    private val feedRepository: ExploreFeedRepository,
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T {
        @Suppress("UNCHECKED_CAST")
        return ExploreViewModel(search, feedRepository) as T
    }
}

class GenreViewModelFactory(
    private val search: YoutubeSearchRepository,
    private val feedRepository: ExploreFeedRepository,
    private val genre: ExploreGenre,
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T {
        @Suppress("UNCHECKED_CAST")
        return GenreViewModel(search, feedRepository, genre) as T
    }
}
