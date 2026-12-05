// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.ui.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.whiplash.music.data.lyrics.LyricsCache
import com.whiplash.music.data.lyrics.LyricsCandidate
import com.whiplash.music.data.lyrics.LyricsQuery
import com.whiplash.music.data.lyrics.LyricsSearchState
import com.whiplash.music.playback.provider.lrclib.LrcLibProvider
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.whiplash.music.data.lyrics.LyricsLookup
import com.whiplash.music.data.lyrics.LyricsProviderChain
import com.whiplash.music.domain.model.LyricsResult
import com.whiplash.music.domain.model.PlayableItem
import com.whiplash.music.playback.controller.PlaybackController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext

// SA-WHIPLASH-2026: proprietary, see LICENSE section 2.
/**
 * Drives the lyrics sheet (CLAUDE.md section 20). Reactively re-fetches
 * whenever the currently playing track changes (keyed on source+id, not
 * the whole [PlayableItem], so an artwork-only metadata refresh doesn't
 * needlessly re-hit the network). Results go through [LyricsCache] (memory
 * LRU + GZIP disk), so replays — even after a restart or offline — don't refetch.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class LyricsViewModel(
    private val controller: PlaybackController,
    private val providerChain: LyricsProviderChain,
    private val settingsRepository: com.whiplash.music.data.repository.SettingsRepository,
    private val lyricOffsetStore: com.whiplash.music.data.repository.LyricOffsetStore,
    private val lyricsCache: LyricsCache,
    private val lrcLib: LrcLibProvider? = null,
    /** Lyrics picked in Search lyrics; kept apart from the cache so Clear cache and expiry don't drop them. */
    private val picks: LyricsCache = lyricsCache,
) : ViewModel() {

    private val _picked = MutableStateFlow(false)

    /** Whether the current song shows lyrics picked in Search lyrics. */
    val picked: StateFlow<Boolean> = _picked

    /** Bumped by [retry] and [useCandidate] to look the current song up again. */
    private val reload = MutableStateFlow(0)

    /** Current lookup (result + which provider found it); null while loading or with nothing playing. */
    private val lookup: StateFlow<LyricsLookup?> = kotlinx.coroutines.flow.combine(
        controller.state
            .map { it.currentItem }
            .distinctUntilChanged { old, new -> trackKey(old) == trackKey(new) },
        settingsRepository.lyricsSource.distinctUntilChanged(),
        reload,
    ) { item, source, _ -> item to source }
        .flatMapLatest { (item, source) ->
            if (item == null) {
                _picked.value = false
                flowOf<LyricsLookup?>(null)
            } else {
                // The source preference is part of the key, so switching providers
                // shows that provider's answer rather than a cached one from another.
                val key = LyricsQuery.cacheKey(source, item.source, item.id)
                val manualKey = LyricsQuery.manualKey(item.source, item.id)
                kotlinx.coroutines.flow.flow<LyricsLookup?> {
                    // Memory hit is instant; a disk hit is a small GZIP read, off the main thread.
                    // Lyrics the listener picked in Search lyrics win over any lookup.
                    val pick = withContext(Dispatchers.IO) { picks.get(manualKey) ?: lyricsCache.get(manualKey) }
                    _picked.value = pick != null
                    // Lyrics saved with a download (see LyricsPrefetcher) outlive the cache.
                    val cached = pick ?: withContext(Dispatchers.IO) { lyricsCache.get(key) ?: picks.get(key) }
                    if (cached != null) {
                        emit(cached)
                    } else {
                        emit(null) // Loading — represented as null, distinct from a real Unavailable result.
                        val result = providerChain.lookup(source, item.title, item.artist, item.durationMs)
                        // Plain lyrics found while the synced source was down aren't
                        // kept, so the synced ones are tried again next time.
                        if (result.settled) withContext(Dispatchers.IO) { lyricsCache.put(key, result) }
                        emit(result)
                    }
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val lyrics: StateFlow<LyricsResult?> = lookup
        .map { it?.result }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    /**
     * The listener's timing offset for the current track's synced lyrics
     * (see [com.whiplash.music.domain.model.normalizeLyricOffsetMs] for the
     * sign convention). Keyed on the bare track id rather than source+id, so
     * a song keeps its correction after it is downloaded and plays from the
     * device instead of the stream: the audio, and so the timing, is the same.
     */
    val lyricOffsetMs: StateFlow<Long> = kotlinx.coroutines.flow.combine(
        controller.state.map { it.currentItem?.id }.distinctUntilChanged(),
        lyricOffsetStore.offsets,
    ) { id, offsets -> id?.let { offsets[it] } ?: 0L }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)

    /** Nudges the current track's offset by [deltaMs] (clamped and snapped). */
    fun adjustLyricOffset(deltaMs: Long) {
        val id = controller.state.value.currentItem?.id ?: return
        lyricOffsetStore.setOffset(id, lyricOffsetStore.offsetFor(id) + deltaMs)
    }

    /** Clears the current track's offset back to the LRC file's own timing. */
    fun resetLyricOffset() {
        val id = controller.state.value.currentItem?.id ?: return
        lyricOffsetStore.setOffset(id, 0L)
    }

    private val _search = MutableStateFlow<LyricsSearchState>(LyricsSearchState.Idle)

    /** Search lyrics results for the sheet. */
    val search: StateFlow<LyricsSearchState> = _search
    private var searchJob: Job? = null

    /** The current song's title and first artist, cleaned, to fill in the search fields. */
    fun suggestedQuery(): Pair<String, String> {
        val item = controller.state.value.currentItem ?: return "" to ""
        return LyricsQuery.cleanTitle(item.title) to LyricsQuery.primaryArtist(item.artist)
    }

    /** Forgets the current song's saved result and looks it up again. */
    fun retry() {
        val item = controller.state.value.currentItem ?: return
        viewModelScope.launch {
            val source = settingsRepository.lyricsSource.first()
            withContext(Dispatchers.IO) { lyricsCache.remove(LyricsQuery.cacheKey(source, item.source, item.id)) }
            reload.update { it + 1 }
        }
    }

    /** Searches LRCLIB for [title] and [artist]; results land in [search]. */
    fun searchLyrics(title: String, artist: String) {
        val provider = lrcLib ?: return
        searchJob?.cancel()
        if (title.isBlank()) {
            _search.value = LyricsSearchState.Results(emptyList())
            return
        }
        _search.value = LyricsSearchState.Loading
        searchJob = viewModelScope.launch {
            _search.value = try {
                LyricsSearchState.Results(provider.search(title, artist))
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                LyricsSearchState.Failed
            }
        }
    }

    /** Uses [candidate] for the current song from now on, and closes the search. */
    fun useCandidate(candidate: LyricsCandidate) {
        val item = controller.state.value.currentItem ?: return
        val lookup = LyricsLookup(candidate.result, com.whiplash.music.data.lyrics.LyricsSourcePreference.LRCLIB.name)
        clearSearch()
        viewModelScope.launch {
            withContext(Dispatchers.IO) { picks.put(LyricsQuery.manualKey(item.source, item.id), lookup) }
            reload.update { it + 1 }
        }
    }

    /** Drops the lyrics picked for the current song and looks them up automatically again. */
    fun useAutomatic() {
        val item = controller.state.value.currentItem ?: return
        viewModelScope.launch {
            val manualKey = LyricsQuery.manualKey(item.source, item.id)
            val source = settingsRepository.lyricsSource.first()
            withContext(Dispatchers.IO) {
                picks.remove(manualKey)
                lyricsCache.remove(manualKey)
                lyricsCache.remove(LyricsQuery.cacheKey(source, item.source, item.id))
            }
            reload.update { it + 1 }
        }
    }

    /** Closes the search and drops its results. */
    fun clearSearch() {
        searchJob?.cancel()
        _search.value = LyricsSearchState.Idle
    }

    private fun trackKey(item: PlayableItem?): String? = item?.let { "${it.source}:${it.id}" }

}
