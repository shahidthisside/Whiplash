// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest

// build-origin 0x532e416e73617269
/**
 * Small square artwork thumbnail for list rows (songs/albums/artists,
 * search results, queue) — section 29: "use appropriate image sizes for
 * lists versus full-screen player" (this requests a much smaller decode
 * target than the full player's artwork). Falls back to a plain tonal
 * placeholder box when no artwork URL exists, rather than leaving a gap.
 */
@Composable
fun GlassArtworkThumbnail(
    artworkUri: String?,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    shape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(WhiplashRadius.small),
) {
    val context = LocalContext.current
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(WhiplashColors.surfaceSheet),
    ) {
        // A generated cover when there's no artwork or it can't be read, so
        // a row is never an empty dark square (device songs often have no
        // art). Not shown while a real cover loads, so it never flashes.
        var failed by androidx.compose.runtime.remember(artworkUri) { androidx.compose.runtime.mutableStateOf(false) }
        if (artworkUri == null || failed) GeneratedArtwork(artworkUri ?: "whiplash", Modifier.size(size))
        if (artworkUri != null && !failed) {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(artworkUri)
                    .crossfade(true)
                    .build(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                onError = { failed = true },
                modifier = Modifier.size(size),
            )
        }
    }
}
