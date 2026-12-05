// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.innertube

import com.whiplash.music.domain.model.SearchSuggestions
import com.whiplash.music.domain.model.SuggestionItem
import com.whiplash.music.domain.model.YoutubeArtistResult
import com.whiplash.music.domain.model.YoutubePlaylistResult
import com.whiplash.music.innertube.InnerTubeParser.objects
import com.whiplash.music.innertube.InnerTubeParser.text
import org.json.JSONObject

/**
 * Reads YouTube Music's search suggestions: the phrases, and the songs,
 * artists and playlists it shows under them. Albums are left out, since
 * the response only gives their album page id, not the playlist that
 * holds their songs. Anything unrecognised is skipped.
 */
object InnerTubeSuggestionParser {

    private val KIND_WORDS = setOf("Song", "Video", "Episode")

    fun parse(json: JSONObject): SearchSuggestions {
        val queries = mutableListOf<String>()
        val items = mutableListOf<SuggestionItem>()
        json.optJSONArray("contents").objects().forEach { section ->
            section.optJSONObject("searchSuggestionsSectionRenderer")?.optJSONArray("contents").objects().forEach { entry ->
                entry.optJSONObject("searchSuggestionRenderer")?.let { s ->
                    s.optJSONObject("suggestion").text().trim().takeIf { it.isNotEmpty() }?.let(queries::add)
                }
                entry.optJSONObject("musicResponsiveListItemRenderer")?.let { r -> item(r)?.let(items::add) }
            }
        }
        return SearchSuggestions(queries.distinct(), items.distinctBy { key(it) })
    }

    private fun key(item: SuggestionItem): String = when (item) {
        is SuggestionItem.Song -> "s:" + item.track.id
        is SuggestionItem.Artist -> "a:" + item.artist.channelUrl
        is SuggestionItem.Collection -> "c:" + item.collection.url
    }

    private fun item(r: JSONObject): SuggestionItem? {
        val browse = r.optJSONObject("navigationEndpoint")?.optJSONObject("browseEndpoint")
        if (browse == null) {
            val track = InnerTubeParser.listTrack(r)?.track ?: return null
            // The credit line reads "Song • Artist • 4.1M plays"; when its
            // artist links are missing, the name is its second part.
            val artist = if (track.artist in KIND_WORDS) {
                r.optJSONArray("flexColumns").objects().getOrNull(1)
                    ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")?.optJSONObject("text").text()
                    .split(" • ").getOrNull(1)?.trim().orEmpty()
            } else track.artist
            return SuggestionItem.Song(track.copy(artist = artist))
        }
        val id = browse.optString("browseId").ifEmpty { return null }
        val pageType = browse.optJSONObject("browseEndpointContextSupportedConfigs")
            ?.optJSONObject("browseEndpointContextMusicConfig")?.optString("pageType")
        val columns = r.optJSONArray("flexColumns").objects().map {
            it.optJSONObject("musicResponsiveListItemFlexColumnRenderer")?.optJSONObject("text").text()
        }
        val title = columns.getOrNull(0)?.trim().orEmpty().ifEmpty { return null }
        val art = InnerTubeParser.artwork(InnerTubeParser.findFirst(r, "musicThumbnailRenderer")?.optJSONObject("thumbnail"))
        return when {
            pageType == "MUSIC_PAGE_TYPE_ARTIST" && id.startsWith("UC") ->
                SuggestionItem.Artist(YoutubeArtistResult("https://www.youtube.com/channel/$id", title, art, null))
            pageType == "MUSIC_PAGE_TYPE_PLAYLIST" && id.startsWith("VL") -> {
                val subtitle = columns.getOrNull(1)?.trim().orEmpty()
                SuggestionItem.Collection(
                    YoutubePlaylistResult(
                        url = "https://www.youtube.com/playlist?list=${id.removePrefix("VL")}",
                        title = title,
                        uploaderName = subtitle.substringAfter(" • ", "").ifBlank { null },
                        artworkUrl = art,
                        trackCount = null,
                        isAlbum = false,
                        subtitle = subtitle.replace(" • ", " · ").ifBlank { null },
                    ),
                )
            }
            else -> null
        }
    }
}
