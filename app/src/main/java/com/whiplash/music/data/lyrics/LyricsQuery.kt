// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.data.lyrics

import com.whiplash.music.domain.model.MediaSource

/**
 * Turns a YouTube title and artist credit into what lyrics sites list, and
 * builds the lyrics cache keys. Shared by every provider, the lyrics sheet
 * and the download prefetch so they all ask for, and store, the same thing.
 */
object LyricsQuery {

    private val BRACKETS = Regex("""[(\[][^)\]]*[)\]]""")
    private val FEAT = Regex("""\s+(feat\.?|ft\.?|featuring)\s+.*$""", RegexOption.IGNORE_CASE)
    private val DASH_SUFFIX = Regex("""\s+-\s+(official|lyric|lyrics|audio|video|remaster).*$""", RegexOption.IGNORE_CASE)
    private val TOPIC = Regex("""\s+-\s+Topic$""", RegexOption.IGNORE_CASE)
    private val SPACES = Regex("""\s+""")

    /**
     * Drops "(Official Video)", "[Remastered]", "(feat. X)", "- Lyrics" and
     * similar. Returns the original title if cleaning would leave nothing.
     */
    fun cleanTitle(title: String): String {
        val cleaned = title
            .replace(BRACKETS, " ")
            .replace(DASH_SUFFIX, "")
            .replace(FEAT, "")
            .replace(SPACES, " ")
            .trim()
        return cleaned.ifEmpty { title.trim() }
    }

    /** First credited artist only, without "feat. X" or " - Topic". */
    fun primaryArtist(artist: String): String = artist
        .split(',', '&', '/', ';')
        .first()
        .replace(FEAT, "")
        .replace(TOPIC, "")
        .trim()

    /**
     * Cache key for a song's lyrics from [preference]. A downloaded song
     * shares the key of the streamed one: the audio, and so the lyrics, are
     * the same.
     */
    fun cacheKey(preference: LyricsSourcePreference, source: MediaSource, id: String): String =
        "${preference.name}:${sameSong(source).name}:$id"

    /** Key for lyrics the listener picked by hand (Search lyrics). Checked before [cacheKey]. */
    fun manualKey(source: MediaSource, id: String): String = "MANUAL:${sameSong(source).name}:$id"

    private fun sameSong(source: MediaSource): MediaSource =
        if (source == MediaSource.DOWNLOAD) MediaSource.YOUTUBE else source
}
