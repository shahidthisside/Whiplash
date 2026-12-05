// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.domain.model

/** One result shown straight in the search suggestions, with its cover. */
sealed class SuggestionItem {
    data class Song(val track: PlayableItem.YoutubeTrack) : SuggestionItem()
    data class Artist(val artist: YoutubeArtistResult) : SuggestionItem()
    data class Collection(val collection: YoutubePlaylistResult) : SuggestionItem()
}

/** What's offered while typing: search phrases, then songs, artists and playlists. */
data class SearchSuggestions(
    val queries: List<String> = emptyList(),
    val items: List<SuggestionItem> = emptyList(),
)
