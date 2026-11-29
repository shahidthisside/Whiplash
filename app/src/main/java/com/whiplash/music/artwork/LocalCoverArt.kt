// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.artwork

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.LruCache
import java.io.ByteArrayOutputStream
import java.util.concurrent.ConcurrentHashMap

/**
 * The generated cover, as image bytes, for a device song that has no art.
 *
 * The notification, lock screen and OEM media surfaces are handed a song's
 * artwork link and load it themselves. A device song with no embedded art
 * has a link that fails to load, and many of those surfaces then show no
 * picture at all, whatever the app's own loader does. Giving them the
 * generated cover as bytes, with no link, leaves nothing for them to fail on.
 */
object LocalCoverArt {

    /** Artwork link → whether it has a real picture. Device files rarely change their art. */
    private val hasArt = ConcurrentHashMap<String, Boolean>()

    /** The generated cover bytes if [artworkUri] is already known to have no art; null if it has art or isn't checked yet. */
    fun cachedFor(artworkUri: String): ByteArray? =
        if (hasArt[artworkUri] == false) encode(artworkUri) else null

    /** Whether [artworkUri] has already been checked. */
    fun isChecked(artworkUri: String): Boolean = hasArt.containsKey(artworkUri)

    /**
     * Checks [artworkUri] (blocking I/O, call off the main thread) and
     * returns the generated cover bytes when it has no picture, else null.
     */
    fun resolve(context: Context, artworkUri: String): ByteArray? {
        val present = hasArt[artworkUri] ?: try {
            (context.contentResolver.openAssetFileDescriptor(Uri.parse(artworkUri), "r")
                ?.use { it.length != 0L } ?: false)
                .also { hasArt[artworkUri] = it }
        } catch (_: java.io.FileNotFoundException) {
            // MediaStore's answer for a song with no embedded picture.
            false.also { hasArt[artworkUri] = it }
        } catch (_: Exception) {
            // Something transient (provider not ready, permission): don't
            // remember an answer, so the next play checks again.
            return null
        }
        return if (present) null else encode(artworkUri)
    }

    /** Seeded by the artwork link, the same seed the app's screens use, so the covers match. */
    private fun encode(seed: String): ByteArray {
        val cfg = GeneratedCover.config.value
        val key = "${cfg.style}:${cfg.shuffle}:$seed"
        bytes.get(key)?.let { return it }
        val out = ByteArrayOutputStream(64 * 1024)
        GeneratedCover.render(seed, SIZE_PX).compress(Bitmap.CompressFormat.JPEG, 95, out)
        return out.toByteArray().also { bytes.put(key, it) }
    }

    private val bytes = object : LruCache<String, ByteArray>(2 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ByteArray) = value.size
    }

    private const val SIZE_PX = 512
}
