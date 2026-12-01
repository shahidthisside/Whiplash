// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.ui.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.CreationExtras
import com.whiplash.music.playback.controller.PlaybackController

class LyricsViewModelFactory(
    private val controller: PlaybackController,
    private val providerChain: com.whiplash.music.data.lyrics.LyricsProviderChain,
    private val settingsRepository: com.whiplash.music.data.repository.SettingsRepository,
    private val lyricOffsetStore: com.whiplash.music.data.repository.LyricOffsetStore,
    private val lyricsCache: com.whiplash.music.data.lyrics.LyricsCache,
    private val lrcLib: com.whiplash.music.playback.provider.lrclib.LrcLibProvider? = null,
    private val picks: com.whiplash.music.data.lyrics.LyricsCache = lyricsCache,
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T {
        @Suppress("UNCHECKED_CAST")
        return LyricsViewModel(controller, providerChain, settingsRepository, lyricOffsetStore, lyricsCache, lrcLib, picks) as T
    }
}
