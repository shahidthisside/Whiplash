// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.data.repository

import android.content.SharedPreferences
import androidx.core.content.edit
import com.whiplash.music.data.spotify.SpotifyLink

/**
 * Which link each imported playlist came from: shared along with the
 * playlist, and used so the import sheet doesn't offer a link that has
 * already been imported (it stayed on the clipboard after the import).
 */
class PlaylistSourceStore(private val prefs: SharedPreferences?) {

    private val memory = HashMap<String, String>()

    /** Remembers that playlist [playlistId] was imported from [link]. */
    fun record(playlistId: Long, link: String) {
        val key = linkKey(link) ?: return
        val url = link.trim()
        if (prefs == null) {
            memory[ID + playlistId] = url
            memory[KEY + key] = playlistId.toString()
        } else {
            prefs.edit { putString(ID + playlistId, url).putString(KEY + key, playlistId.toString()) }
        }
    }

    /** The link [playlistId] was imported from, if it was imported. */
    fun sourceOf(playlistId: Long): String? = read(ID + playlistId)

    /** The playlist already imported from [link], if any. */
    fun importedFrom(link: String): Long? = linkKey(link)?.let { read(KEY + it) }?.toLongOrNull()

    /** Forgets [playlistId], so its link can be imported afresh. */
    fun forget(playlistId: Long) {
        val url = sourceOf(playlistId) ?: return
        val key = linkKey(url)
        if (prefs == null) {
            memory.remove(ID + playlistId); key?.let { memory.remove(KEY + it) }
        } else {
            prefs.edit { remove(ID + playlistId); key?.let { remove(KEY + it) } }
        }
    }

    private fun read(k: String): String? = if (prefs == null) memory[k] else prefs.getString(k, null)

    companion object {
        private const val ID = "playlist:"
        private const val KEY = "link:"

        /**
         * What a link points at, ignoring tracking parameters and share-text
         * around it: `spotify:playlist:<id>` or `youtube:<list id>`. Null for
         * anything that isn't an importable playlist link.
         */
        fun linkKey(text: String): String? {
            (SpotifyLink.parse(text) as? SpotifyLink.Collection)?.let { return it.uri }
            if ("youtube.com" !in text.lowercase() && "youtu.be" !in text.lowercase()) return null
            return Regex("[?&]list=([A-Za-z0-9_-]+)").find(text)?.groupValues?.get(1)?.let { "youtube:$it" }
        }
    }
}
