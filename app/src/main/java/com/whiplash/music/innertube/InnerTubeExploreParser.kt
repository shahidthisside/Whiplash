// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.innertube

import org.json.JSONObject

/** An album, single or playlist card from a YouTube Music browse page. */
data class ExploreCollection(
    /** The YouTube playlist id that holds its songs (OLAK5uy… for albums). */
    val playlistId: String,
    val title: String,
    /** YouTube Music's own line under the card, e.g. "Single · Arijit Singh". */
    val subtitle: String,
    val artist: String?,
    val artworkUrl: String?,
    val isAlbum: Boolean,
)

/** A tile on the Moods & genres page; [params] opens its page. */
data class ExploreCategory(val title: String, val params: String, val color: Long)

data class ExploreCategoryGroup(val title: String, val categories: List<ExploreCategory>)

data class ExploreArtist(val channelId: String, val name: String, val artworkUrl: String?)

/** A titled row of cards on a mood or genre page. */
data class ExploreShelf(val title: String, val items: List<ExploreCollection>)

/** The parts of YouTube Music's Explore page that Whiplash shows. */
class InnerTubeExplore(
    val newReleases: List<ExploreCollection>,
    val trending: List<InnerTubeTrack>,
    /** The playlist behind Trending's "More", if any. */
    val trendingPlaylistId: String?,
)

class InnerTubeCharts(val charts: List<ExploreCollection>, val topArtists: List<ExploreArtist>)

/**
 * Reads YouTube Music's browse pages (Explore, Charts, Moods & genres and a
 * mood's own page). Pure, and tolerant: anything it doesn't recognise is
 * skipped, so a changed page gives fewer cards rather than an error.
 */
object InnerTubeExploreParser {

    fun explore(json: JSONObject): InnerTubeExplore = with(InnerTubeParser) {
        val shelves = mutableListOf<JSONObject>()
        collect(json, "musicCarouselShelfRenderer", shelves)
        var newReleases = emptyList<ExploreCollection>()
        var trending = emptyList<InnerTubeTrack>()
        var trendingId: String? = null
        for (shelf in shelves) {
            val header = shelf.optJSONObject("header")?.optJSONObject("musicCarouselShelfBasicHeaderRenderer")
            val title = header?.optJSONObject("title").text()
            val more = header?.optJSONObject("moreContentButton")?.let { findFirst(it, "browseEndpoint") }?.optString("browseId").orEmpty()
            val contents = shelf.optJSONArray("contents").objects()
            when {
                newReleases.isEmpty() && (more == "FEmusic_new_releases_albums" || title.equals("New albums & singles", ignoreCase = true)) ->
                    newReleases = contents.mapNotNull { it.optJSONObject("musicTwoRowItemRenderer")?.let(::collection) }.distinctBy { it.playlistId }
                trending.isEmpty() && title.equals("Trending", ignoreCase = true) -> {
                    trending = contents.mapNotNull { it.optJSONObject("musicResponsiveListItemRenderer")?.let(::listTrack) }.distinctBy { it.track.id }
                    trendingId = more.removePrefix("VL").takeIf { more.startsWith("VL") && it.isNotEmpty() }
                }
            }
        }
        InnerTubeExplore(newReleases, trending, trendingId)
    }

    fun charts(json: JSONObject): InnerTubeCharts = with(InnerTubeParser) {
        val cards = mutableListOf<JSONObject>()
        collect(json, "musicTwoRowItemRenderer", cards)
        val rows = mutableListOf<JSONObject>()
        collect(json, "musicResponsiveListItemRenderer", rows)
        val artists = rows.mapNotNull { r ->
            val browseId = r.optJSONObject("navigationEndpoint")?.optJSONObject("browseEndpoint")?.optString("browseId").orEmpty()
            if (!browseId.startsWith("UC")) return@mapNotNull null
            val name = r.optJSONArray("flexColumns").objects().firstOrNull()
                ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")?.optJSONObject("text").text()
            if (name.isBlank()) null
            else ExploreArtist(browseId, name, artwork(findFirst(r, "musicThumbnailRenderer")?.optJSONObject("thumbnail")))
        }
        InnerTubeCharts(cards.mapNotNull(::collection).distinctBy { it.playlistId }, artists.distinctBy { it.channelId })
    }

    /** The Moods & genres page: one group per heading ("Moods & moments", "Genres"). */
    fun moodsAndGenres(json: JSONObject): List<ExploreCategoryGroup> = with(InnerTubeParser) {
        val grids = mutableListOf<JSONObject>()
        collect(json, "gridRenderer", grids)
        grids.mapNotNull { grid ->
            val title = grid.optJSONObject("header")?.optJSONObject("gridHeaderRenderer")?.optJSONObject("title").text()
            val categories = grid.optJSONArray("items").objects().mapNotNull { item ->
                val button = item.optJSONObject("musicNavigationButtonRenderer") ?: return@mapNotNull null
                val name = button.optJSONObject("buttonText").text().ifBlank { return@mapNotNull null }
                val endpoint = button.optJSONObject("clickCommand")?.optJSONObject("browseEndpoint") ?: return@mapNotNull null
                val params = endpoint.optString("params").ifEmpty { return@mapNotNull null }
                ExploreCategory(name, params, button.optJSONObject("solid")?.optLong("leftStripeColor") ?: 0L)
            }
            if (categories.isEmpty()) null else ExploreCategoryGroup(title, categories)
        }
    }

    /** A mood or genre page: its titled rows of playlists. */
    fun category(json: JSONObject): List<ExploreShelf> = with(InnerTubeParser) {
        val shelves = mutableListOf<JSONObject>()
        collect(json, "musicCarouselShelfRenderer", shelves)
        val out = shelves.mapNotNull { shelf ->
            val title = shelf.optJSONObject("header")?.optJSONObject("musicCarouselShelfBasicHeaderRenderer")?.optJSONObject("title").text()
            val items = shelf.optJSONArray("contents").objects().mapNotNull { it.optJSONObject("musicTwoRowItemRenderer")?.let(::collection) }
            if (items.isEmpty()) null else ExploreShelf(title, items)
        }.toMutableList()
        val grids = mutableListOf<JSONObject>()
        collect(json, "gridRenderer", grids)
        grids.forEach { grid ->
            val title = grid.optJSONObject("header")?.optJSONObject("gridHeaderRenderer")?.optJSONObject("title").text()
            val items = grid.optJSONArray("items").objects().mapNotNull { it.optJSONObject("musicTwoRowItemRenderer")?.let(::collection) }
            if (items.isNotEmpty()) out += ExploreShelf(title, items)
        }
        out
    }

    /**
     * One card. Albums keep their songs in an OLAK5uy… playlist (named in the
     * card's play and shuffle buttons); playlists and charts are "VL" + id.
     * Videos and episodes have neither and are skipped.
     */
    internal fun collection(item: JSONObject): ExploreCollection? = with(InnerTubeParser) {
        val title = item.optJSONObject("title").text().ifBlank { return null }
        val browse = item.optJSONObject("navigationEndpoint")?.optJSONObject("browseEndpoint")
        val browseId = browse?.optString("browseId").orEmpty()
        val pageType = browse?.optJSONObject("browseEndpointContextSupportedConfigs")
            ?.optJSONObject("browseEndpointContextMusicConfig")?.optString("pageType").orEmpty()
        val isAlbum = pageType == "MUSIC_PAGE_TYPE_ALBUM" || browseId.startsWith("MPREb")
        val playlistId = when {
            browseId.startsWith("VL") -> browseId.removePrefix("VL")
            isAlbum -> {
                val ids = mutableListOf<String>()
                collectStrings(item, "playlistId", ids)
                ids.firstOrNull { it.startsWith("OLAK5uy") } ?: ids.firstOrNull { !it.startsWith("RDAM") }
            }
            else -> null
        }?.takeIf { it.isNotBlank() } ?: return null
        val runs = item.optJSONObject("subtitle")?.optJSONArray("runs").objects()
        val subtitle = runs.joinToString("") { it.optString("text") }.replace(" • ", " · ").trim()
        // An album's line is "Single · A, B & C"; the part after the kind is
        // the full credit, including artists without a page of their own.
        val parts = subtitle.split(" · ")
        val artist = parts.getOrNull(1)?.takeIf { isAlbum && parts.size >= 2 && it.isNotBlank() }
            ?: runs.filter { pageType(it) == "MUSIC_PAGE_TYPE_ARTIST" }.joinToString(", ") { it.optString("text") }.ifBlank { null }
        ExploreCollection(
            playlistId = playlistId,
            title = title,
            subtitle = subtitle,
            artist = artist,
            artworkUrl = artwork(findFirst(item, "musicThumbnailRenderer")?.optJSONObject("thumbnail")),
            isAlbum = isAlbum,
        )
    }
}
