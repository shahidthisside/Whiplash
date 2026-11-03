// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.ui.theme

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.whiplash.music.artwork.CoverStyle
import com.whiplash.music.artwork.GeneratedCover

/**
 * A generated cover for [seed], painted directly on the screen's canvas
 * (no bitmap, no background work), so it's there on the very first frame.
 */
@Composable
fun GeneratedArtwork(seed: String, modifier: Modifier = Modifier) {
    val config by GeneratedCover.config.collectAsState()
    val style = remember(seed, config) { CoverStyle.forSeed(seed, config) }
    Box(
        modifier = modifier.drawBehind {
            drawIntoCanvas { GeneratedCover.drawInto(it.nativeCanvas, style, size.width, size.height) }
        },
    )
}

/**
 * The song's own artwork, or a generated cover when there's none or it
 * can't be read (a device song with no embedded art, an offline
 * thumbnail). The generated cover isn't shown while a real one loads, so
 * online songs never flash it.
 *
 * [seed] picks the generated cover; by default the artwork link, which
 * for device songs is unique per song and matches the lock screen's cover.
 */
@Composable
fun ArtworkWithFallback(
    artworkUri: String?,
    modifier: Modifier = Modifier,
    seed: String? = null,
    crossfade: Boolean = true,
    sizePx: Int? = null,
) {
    var failed by remember(artworkUri) { mutableStateOf(false) }
    Box(modifier = modifier) {
        if (artworkUri == null || failed) GeneratedArtwork(seed ?: artworkUri ?: "whiplash", Modifier.fillMaxSize())
        if (artworkUri != null && !failed) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(artworkUri)
                    .crossfade(crossfade)
                    .apply { if (sizePx != null) size(sizePx) }
                    .build(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                onError = { failed = true },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}
