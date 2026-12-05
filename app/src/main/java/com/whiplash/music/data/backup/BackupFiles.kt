// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.data.backup

import com.whiplash.music.domain.model.PlaylistArt
import org.json.JSONArray
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream

/**
 * The parts of a backup that are plain files and names, kept apart from
 * [BackupManager] (which needs Room and Android) so they can be tested.
 */
internal object BackupFiles {
    const val COVERS_PREFIX = "covers/"
    const val LYRICS_PICKS_PREFIX = "lyrics_picks/"
    val COVER_FOLDERS = setOf("playlist_covers", "library_covers")

    /** Names PlaylistCoverStore gives its copies. Nothing else (no "/" or "..") is read back. */
    val COVER_FILE = Regex("[A-Za-z0-9_.-]{1,80}\\.jpg")

    /** LyricsCache's file names: a SHA-256 in hex plus ".gz". */
    val LYRICS_PICK_FILE = Regex("[0-9a-f]{64}\\.gz")

    /** Folder and file for a "covers/<folder>/<file>" entry, or null for anything else. */
    fun coverEntry(name: String): Pair<String, String>? {
        if (!name.startsWith(COVERS_PREFIX)) return null
        val parts = name.removePrefix(COVERS_PREFIX).split('/')
        if (parts.size != 2) return null
        val (folder, file) = parts
        if (folder !in COVER_FOLDERS || !COVER_FILE.matches(file) || file == "." || file == "..") return null
        return folder to file
    }

    /** File name for a "lyrics_picks/<sha>.gz" entry, or null. */
    fun lyricsPickEntry(name: String): String? =
        name.takeIf { it.startsWith(LYRICS_PICKS_PREFIX) }?.removePrefix(LYRICS_PICKS_PREFIX)?.takeIf { LYRICS_PICK_FILE.matches(it) }

    /** The rest of [input], or null (skipped) when it's bigger than [max] bytes. */
    fun readCapped(input: InputStream, max: Int): ByteArray? {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        while (true) {
            val n = input.read(buf)
            if (n < 0) return out.toByteArray()
            if (out.size() + n > max) return null
            out.write(buf, 0, n)
        }
    }

    /** The file a stored "image:file://…" cover points at, or null for any other cover. */
    fun localCoverFile(stored: String): File? {
        val uri = (PlaylistArt.parse(stored) as? PlaylistArt.Image)?.uri ?: return null
        if (!uri.startsWith("file:")) return null
        val path = runCatching { java.net.URI(uri).path }.getOrNull() ?: return null
        return File(path)
    }

    /**
     * A gallery cover saved on another phone or an earlier install points at
     * that install's folder: the same file, restored into this install's
     * [folder], gets this install's path. Anything else is returned as is.
     */
    fun relocatedCover(stored: String, filesDir: File, folder: String): String {
        val old = localCoverFile(stored) ?: return stored
        if (old.exists()) return stored
        val here = File(File(filesDir, folder), old.name)
        if (!here.exists()) return stored
        return PlaylistArt.encode(PlaylistArt.Image("file://" + here.absolutePath)) ?: stored
    }

    /** A gallery cover whose file is gone (it wasn't in the backup). */
    fun isMissingLocalCover(stored: String): Boolean = localCoverFile(stored)?.exists() == false

    /** A phone song as the backup and this phone know it. */
    data class LocalSong(val id: String, val title: String, val artist: String)

    /**
     * Maps a phone song's id in the backup to its id on this phone: the same
     * id while it's still the same song, else the song with the same title
     * and artist, else null (the row is skipped rather than pointing at
     * another song). Without saved names (older backups), or before this
     * phone has scanned its songs, ids are kept as they are.
     */
    fun localIdResolver(saved: JSONArray?, here: List<LocalSong>): (String) -> String? {
        if (saved == null || here.isEmpty()) return { it }
        val names = HashMap<String, String>()
        for (i in 0 until saved.length()) {
            val o = saved.optJSONObject(i) ?: continue
            names[o.optString("id")] = key(o.optString("title"), o.optString("artist"))
        }
        val byId = here.associateBy { it.id }
        val byName = HashMap<String, String>()
        here.forEach { byName.putIfAbsent(key(it.title, it.artist), it.id) }
        return { oldId ->
            val name = names[oldId]
            when {
                name == null -> oldId
                byId[oldId]?.let { key(it.title, it.artist) } == name -> oldId
                else -> byName[name]
            }
        }
    }

    private fun key(title: String, artist: String) = title.trim().lowercase() + "\u0000" + artist.trim().lowercase()
}
