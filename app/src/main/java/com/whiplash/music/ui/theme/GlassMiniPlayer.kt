// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * Persistent mini-player (section 47): artwork, title, artist, and
 * previous/play-pause/next. The song's progress is a ring around the
 * play button. Tap to open the full player; swipe to skip.
 * Fully opaque (not translucent) — it always sits directly above list
 * content, and a translucent chrome there reads as a rendering bug (list
 * items visible through it) rather than a premium glass effect.
 */
@Composable
fun GlassMiniPlayer(
    title: String,
    artist: String,
    artworkUri: String?,
    isPlaying: Boolean,
    isBuffering: Boolean,
    progressFraction: Float,
    onTogglePlayPause: () -> Unit,
    onExpand: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
    /**
     * Fill colour. Null keeps the original raised sheet look (surface colour
     * plus shadow); a colour draws a flat, tinted card with a hairline edge,
     * used with the modern navigation bar.
     */
    containerColor: androidx.compose.ui.graphics.Color? = null,
) {
    val shape = RoundedCornerShape(24.dp)
    val haptic = LocalHapticFeedback.current
    var dragAccumulatedPx by remember { mutableFloatStateOf(0f) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (containerColor == null) {
                    Modifier
                        .shadow(elevation = GlassTokens.elevationElevated, shape = shape, clip = false)
                        .clip(shape)
                        .background(WhiplashColors.surfaceSheet)
                } else {
                    // Liquid Glass theme: real glass over the page behind it;
                    // other themes: the flat tinted card with a hairline edge.
                    Modifier
                        .clip(shape)
                        .liquidGlass(shape = shape, fallback = containerColor, tint = WhiplashColors.surfaceElevated, legibility = 0.35f)
                        .then(
                            if (LocalGlassBackdrop.current == null) {
                                Modifier.border(0.5.dp, WhiplashColors.glassBorder, shape)
                            } else {
                                Modifier
                            },
                        )
                },
            )
            .clickable(onClick = onExpand)
            // Section 58: swipe the mini-player left/right for next/
            // previous — an additive gesture layered on top of the
            // already-working, accessible Previous/Next buttons (section
            // 58's own explicit requirement: "important actions must
            // still have accessible buttons" — this is never the only
            // way to skip a track).
            .pointerInput(onNext, onPrevious) {
                detectHorizontalDragGestures(
                    onDragEnd = { dragAccumulatedPx = 0f },
                    onDragCancel = { dragAccumulatedPx = 0f },
                ) { _, dragAmount ->
                    dragAccumulatedPx += dragAmount
                    if (dragAccumulatedPx <= -SWIPE_THRESHOLD_PX) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onNext()
                        dragAccumulatedPx = 0f
                    } else if (dragAccumulatedPx >= SWIPE_THRESHOLD_PX) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onPrevious()
                        dragAccumulatedPx = 0f
                    }
                }
            },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 8.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlassArtworkThumbnail(artworkUri = artworkUri, size = 48.dp, shape = RoundedCornerShape(14.dp))

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                        shadow = glassTextShadow(),
                    ),
                    color = WhiplashColors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = artist,
                    style = MaterialTheme.typography.bodySmall.copy(shadow = glassTextShadow()),
                    color = WhiplashColors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            // Previous and next stay as buttons (swiping is only a shortcut).
            PlainIconButton(contentDescription = "Previous", onClick = onPrevious, size = 48.dp) {
                Icon(
                    imageVector = Icons.Filled.SkipPrevious,
                    contentDescription = null,
                    tint = WhiplashColors.textPrimary,
                    modifier = Modifier.size(24.dp),
                )
            }
            MiniPlayButton(
                isPlaying = isPlaying,
                isBuffering = isBuffering,
                progressFraction = progressFraction,
                onClick = {
                    // Section 57: subtle haptic on play/pause.
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onTogglePlayPause()
                },
            )
            PlainIconButton(contentDescription = "Next", onClick = onNext, size = 48.dp) {
                Icon(
                    imageVector = Icons.Filled.SkipNext,
                    contentDescription = null,
                    tint = WhiplashColors.textPrimary,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
    }
}

/**
 * Play/pause as a solid disc in the theme's accent, with the song's
 * progress drawn as a ring around it. While a song loads, the ring spins.
 */
@Composable
private fun MiniPlayButton(
    isPlaying: Boolean,
    isBuffering: Boolean,
    progressFraction: Float,
    onClick: () -> Unit,
) {
    val onGlass = LocalGlassBackdrop.current != null
    val track = WhiplashColors.surfaceElevated
    val ring = WhiplashColors.accent
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = if (isPlaying) "Pause" else "Play" },
        contentAlignment = Alignment.Center,
    ) {
        if (isBuffering) {
            CircularProgressIndicator(
                modifier = Modifier.size(44.dp),
                strokeWidth = 2.5.dp,
                color = ring,
                trackColor = track,
            )
        } else {
            Canvas(Modifier.size(44.dp)) {
                val stroke = 2.5.dp.toPx()
                val inset = stroke / 2
                val arcSize = Size(size.width - stroke, size.height - stroke)
                drawArc(track, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
                drawArc(
                    ring, -90f, 360f * progressFraction.coerceIn(0f, 1f), false,
                    Offset(inset, inset), arcSize, style = Stroke(stroke, cap = StrokeCap.Round),
                )
            }
        }
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(if (onGlass) WhiplashColors.surfaceElevated else WhiplashColors.accent),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                contentDescription = null,
                tint = if (onGlass) WhiplashColors.textPrimary else WhiplashColors.onAccent,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

/** Minimum horizontal drag distance (px) before a mini-player swipe counts as a skip gesture. */
private const val SWIPE_THRESHOLD_PX = 120f
