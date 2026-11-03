// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.whiplash.music.playback.service

import android.graphics.Bitmap
import android.net.Uri
import androidx.media3.common.util.BitmapLoader
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import com.whiplash.music.artwork.GeneratedCover

/**
 * The notification and lock screen's cover loader. When a song's cover
 * can't be loaded (a device song with no embedded art), it hands back the
 * same generated cover the app shows, seeded by the same link, instead of
 * leaving the lock screen without a picture.
 */
class FallbackBitmapLoader(private val inner: BitmapLoader) : BitmapLoader {
    override fun supportsMimeType(mimeType: String): Boolean = inner.supportsMimeType(mimeType)

    override fun decodeBitmap(data: ByteArray): ListenableFuture<Bitmap> = inner.decodeBitmap(data)

    override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> {
        val loaded = try {
            inner.loadBitmap(uri)
        } catch (e: Exception) {
            Futures.immediateFailedFuture(e)
        }
        return Futures.catching(
            loaded,
            Throwable::class.java,
            { GeneratedCover.render(uri.toString(), SIZE_PX) },
            MoreExecutors.directExecutor(),
        )
    }

    private companion object {
        const val SIZE_PX = 512
    }
}
