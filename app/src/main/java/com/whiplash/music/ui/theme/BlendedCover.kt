// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Height of the status bar, for pages drawn under it (album, artist and playlist pages). */
val LocalStatusBarTop = staticCompositionLocalOf { 0.dp }

/** The top bar's height under the status bar on cover pages. */
val CoverTopBarHeight = 56.dp

/**
 * Pages whose cover sits under the status bar ask for light status bar icons
 * while the cover shows there. The newest page wins, so a page opened on top
 * of another decides.
 */
object CoverStatusBar {
    private val requests = mutableStateListOf<Pair<Any, Boolean>>()

    /** True when the top page wants light (white) icons. */
    val wantsLightIcons: Boolean get() = requests.lastOrNull()?.second == true

    internal fun set(key: Any, light: Boolean) {
        val i = requests.indexOfFirst { it.first === key }
        if (i >= 0) { if (requests[i].second != light) requests[i] = key to light } else requests += key to light
    }

    internal fun clear(key: Any) { requests.removeAll { it.first === key } }
}

/**
 * How far a cover page's cover has scrolled under its top bar: 0 while the
 * cover shows, 1 once it's gone (the bar is then solid, with the title).
 */
@Stable
class CoverScrollState {
    private var pageTop by mutableFloatStateOf(0f)
    private var coverBottom by mutableFloatStateOf(Float.POSITIVE_INFINITY)
    private var coverHeight by mutableFloatStateOf(1f)
    internal var barBottom by mutableFloatStateOf(0f)

    val collapsed: Float
        get() {
            val visible = coverBottom - pageTop - barBottom
            val range = coverHeight * 0.4f
            return (1f - visible / range).coerceIn(0f, 1f)
        }

    /** On the page's root, so positions are measured from its top. */
    fun Modifier.coverPage(): Modifier = onGloballyPositioned { pageTop = it.positionInRoot().y }

    /** On the cover itself. */
    @Composable
    fun Modifier.trackCover(): Modifier {
        DisposableEffect(Unit) { onDispose { coverBottom = Float.NEGATIVE_INFINITY } }
        return onGloballyPositioned {
            coverHeight = it.size.height.toFloat().coerceAtLeast(1f)
            coverBottom = it.positionInRoot().y + it.size.height
        }
    }
}

@Composable
fun rememberCoverScrollState(): CoverScrollState = remember { CoverScrollState() }

/** Widens this element by [inset] on each side, past the list's side padding, so a cover runs edge to edge. */
fun Modifier.fullBleed(inset: Dp): Modifier = layout { measurable, constraints ->
    val extra = inset.roundToPx()
    val width = constraints.maxWidth + extra * 2
    val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
    layout(constraints.maxWidth, placeable.height) { placeable.place(-extra, 0) }
}

/**
 * A square, edge-to-edge cover that fades into whatever is behind the page
 * (the theme's background, or Liquid Glass's wallpaper), like YouTube Music
 * and Spotify. [overlay] sits on its faded bottom, typically the title.
 */
@Composable
fun BlendedCover(
    modifier: Modifier = Modifier,
    overlay: @Composable BoxScope.() -> Unit = {},
    image: @Composable BoxScope.() -> Unit,
) {
    Box(modifier.fillMaxWidth().aspectRatio(1f)) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    drawRect(
                        Brush.verticalGradient(
                            0f to Color.Black,
                            0.5f to Color.Black,
                            0.8f to Color.Black.copy(alpha = 0.45f),
                            1f to Color.Transparent,
                        ),
                        blendMode = BlendMode.DstIn,
                    )
                },
            content = image,
        )
        overlay()
    }
}

/**
 * The top bar of a cover page, over the cover: back and [actions] in white
 * on a soft shade while the cover shows; once the cover has scrolled away it
 * turns into a solid bar in the theme's colours with [title].
 */
@Composable
fun CoverTopBar(
    state: CoverScrollState?,
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val collapsed = state?.collapsed ?: 1f
    val statusTop = LocalStatusBarTop.current
    val key = remember { Any() }
    val light = collapsed < 0.5f
    DisposableEffect(key, light) {
        CoverStatusBar.set(key, light)
        onDispose { }
    }
    DisposableEffect(key) { onDispose { CoverStatusBar.clear(key) } }
    val ink = lerp(Color.White, WhiplashColors.textPrimary, collapsed)
    Box(
        modifier
            .fillMaxWidth()
            .onGloballyPositioned { c -> state?.barBottom = c.size.height.toFloat() }
            .background(WhiplashColors.background.copy(alpha = collapsed))
            .background(
                // Darker down to the buttons, so white icons stay readable on
                // bright covers (and on lettering in the cover, like album titles).
                Brush.verticalGradient(
                    0f to Color.Black.copy(alpha = 0.6f * (1f - collapsed)),
                    0.35f to Color.Black.copy(alpha = 0.45f * (1f - collapsed)),
                    0.6f to Color.Black.copy(alpha = 0.26f * (1f - collapsed)),
                    0.82f to Color.Black.copy(alpha = 0.09f * (1f - collapsed)),
                    1f to Color.Transparent,
                ),
            ),
    ) {
        CompositionLocalProvider(LocalContentColor provides ink, LocalIconBacking provides 1f - collapsed) {
            Row(
                modifier = Modifier
                    .padding(top = statusTop)
                    .height(CoverTopBarHeight)
                    .fillMaxWidth()
                    .padding(horizontal = GlassTokens.spaceXs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PlainIconButton(contentDescription = "Back", onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = ink)
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = GlassTokens.spaceSm)
                        .graphicsLayer { alpha = ((collapsed - 0.6f) / 0.4f).coerceIn(0f, 1f) },
                )
                actions()
                Spacer(Modifier.padding(end = 2.dp))
            }
        }
    }
}
