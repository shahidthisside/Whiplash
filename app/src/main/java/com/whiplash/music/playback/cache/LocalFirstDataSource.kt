// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.whiplash.music.playback.cache

import android.net.Uri
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener

/**
 * Sends files on the phone (device songs' `content://`, downloads' `file://`)
 * straight to [local], and everything else (YouTube streams and the
 * `cache://` placeholder) to [network], the caching, chunked chain.
 *
 * Device songs used to go through the network chain too, which broke them:
 * [ChunkedDataSource] splits reads into 2 MB ranges and only learns the
 * total length from an HTTP Content-Range header, which a content provider
 * never sends. ExoPlayer was told the file's length was unknown, so an Ogg
 * or Opus file had no duration (the player showed 0:00) and couldn't be
 * seeked. The disk cache also copied every device song it played into the
 * space meant for streamed songs, pushing those out.
 */
class LocalFirstDataSourceFactory(
    private val local: DataSource.Factory,
    private val network: DataSource.Factory,
) : DataSource.Factory {
    override fun createDataSource(): DataSource = LocalFirstDataSource(local.createDataSource(), network.createDataSource())

    companion object {
        private val LOCAL_SCHEMES = setOf("content", "file", "android.resource", "asset", "rawresource", "data")

        /** Whether [uri] is read from the phone itself rather than the network. */
        fun isLocal(uri: Uri): Boolean = isLocalScheme(uri.scheme)

        /** Whether a link with [scheme] is a file on the phone (no scheme means a plain path). */
        fun isLocalScheme(scheme: String?): Boolean = scheme == null || scheme.lowercase() in LOCAL_SCHEMES
    }
}

private class LocalFirstDataSource(
    private val local: DataSource,
    private val network: DataSource,
) : DataSource {
    private var active: DataSource? = null

    override fun addTransferListener(transferListener: TransferListener) {
        local.addTransferListener(transferListener)
        network.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        val source = if (LocalFirstDataSourceFactory.isLocal(dataSpec.uri)) local else network
        active = source
        return source.open(dataSpec)
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
        (active ?: throw IllegalStateException("read() before open()")).read(buffer, offset, length)

    override fun getUri(): Uri? = active?.uri

    override fun getResponseHeaders(): Map<String, List<String>> = active?.responseHeaders ?: emptyMap()

    override fun close() {
        try {
            active?.close()
        } finally {
            active = null
        }
    }
}
