// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.

package com.whiplash.music.ui.home

/**
 * The searches Quick Picks is built from. Shared by Home and the startup
 * preloader, so the preloader warms the same searches Home then runs.
 */
internal object QuickPicksQueries {
    const val DEFAULT = "popular music 2026"
    const val MAX = 5
    private const val DAY_MS = 24L * 60 * 60 * 1000

    /** Top artists first, onboarding picks fill the rest; nothing at all gives [DEFAULT]. */
    fun blend(topArtists: List<String>, taste: List<String>): List<String> {
        val fromHistory = topArtists.map { "$it songs" }
        if (fromHistory.isEmpty() && taste.isEmpty()) return listOf(DEFAULT)
        return (fromHistory + taste).distinct().take(MAX)
    }

    /**
     * Onboarding picks as searches, artists, genres and languages taken in turn.
     * The artists are shuffled by [seed] (the day by default), so the mix changes
     * daily and Home and the preloader pick the same ones on the same day.
     */
    fun fromTaste(
        languages: List<String>,
        genres: List<String>,
        artists: List<String>,
        seed: Long = System.currentTimeMillis() / DAY_MS,
    ): List<String> {
        val artistQ = artists.shuffled(kotlin.random.Random(seed)).map { "$it songs" }
        val genreQ = genres.mapIndexedNotNull { i, name ->
            val q = com.whiplash.music.ui.onboarding.OnboardingCatalog.genre(name)?.query ?: return@mapIndexedNotNull null
            val lang = languages.getOrNull(i % languages.size.coerceAtLeast(1))
            if (lang != null && lang != "English") "${lang.lowercase()} $q" else q
        }
        val languageQ = languages.map { "latest ${it.lowercase()} songs" }
        val lists = listOf(artistQ, genreQ, languageQ)
        val out = mutableListOf<String>()
        for (i in 0 until (lists.maxOfOrNull { it.size } ?: 0)) for (l in lists) l.getOrNull(i)?.let { out += it }
        return out
    }
}
