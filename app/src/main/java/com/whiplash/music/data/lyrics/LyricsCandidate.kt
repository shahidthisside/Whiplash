// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.data.lyrics

import com.whiplash.music.domain.model.LyricsResult

/** One LRCLIB entry offered in Search lyrics, with its lyrics already parsed. */
data class LyricsCandidate(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String?,
    val durationSec: Long?,
    val result: LyricsResult,
) {
    val isSynced: Boolean get() = result is LyricsResult.Synced
}

/** What the Search lyrics sheet shows. */
sealed interface LyricsSearchState {
    data object Idle : LyricsSearchState
    data object Loading : LyricsSearchState
    data class Results(val candidates: List<LyricsCandidate>) : LyricsSearchState
    data object Failed : LyricsSearchState
}
