// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.heightIn
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.clickable
import androidx.compose.runtime.CompositionLocalProvider

// build-origin 0x532e416e73617269
/**
 * Primary glass button with press feedback (section 52: micro-interactions
 * must not block interaction — feedback is a lightweight alpha/scale nudge).
 */
@Composable
fun GlassButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    // opacityElevated (0.65) — the same value used for elevated card
    // surfaces — reads as a plain mid-gray for a light accent color like
    // Classic Graphite's cream (visually confirmed via a real on-device
    // pixel sample: (155,154,149), nearly identical to the math for 0.65
    // alpha over black, and clearly NOT distinguishable from the disabled
    // state at 0.38 alpha the way a toggle switch's fully-opaque knob is).
    // A primary action button (Play/Shuffle/Retry/Clear cache) needs to
    // read as genuinely solid/bright, matching how real apps render their
    // primary pill buttons — so this uses a much higher, near-opaque
    // value specifically for GlassButton's enabled state, while still
    // keeping GlassTokens.opacityDisabled for the real "not currently
    // actionable" affordance.
    val opacity by animateFloatAsState(
        targetValue = when {
            !enabled -> GlassTokens.opacityDisabled
            pressed -> 0.92f
            else -> 1.0f
        },
        animationSpec = tween(GlassTokens.animFast),
        label = "glassButtonOpacity",
    )
    val shape = RoundedCornerShape(WhiplashRadius.pill)

    Box(
        modifier = modifier
            .clip(shape)
            .background(WhiplashColors.accent.copy(alpha = opacity))
            .border(GlassTokens.borderWidth, WhiplashColors.glassBorderStrong, shape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = GlassTokens.spaceLg, vertical = GlassTokens.spaceSm),
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalContentColor provides WhiplashColors.onAccent) {
            Text(text = text, style = WhiplashTypography.labelLarge)
        }
    }
}

/**
 * Circular glass icon button. Minimum touch target respects accessibility
 * guidance (section 55): 48dp default.
 */
@Composable
fun GlassIconButton(
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    size: androidx.compose.ui.unit.Dp = 48.dp,
    content: @Composable () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val opacity by animateFloatAsState(
        targetValue = when {
            !enabled -> GlassTokens.opacityDisabled
            pressed -> GlassTokens.opacityRegular + GlassTokens.opacityPressedDelta
            else -> GlassTokens.opacityRegular
        },
        animationSpec = tween(GlassTokens.animFast),
        label = "glassIconButtonOpacity",
    )

    // Liquid Glass (a backdrop is provided, e.g. over the full player's
    // artwork): a real glass disc; otherwise the tinted round button.
    val onGlass = LocalGlassBackdrop.current != null
    Box(
        modifier = modifier
            .then(if (onGlass) Modifier.glassShadow(CircleShape, elevation = 8.dp, strength = 0.18f) else Modifier)
            .clip(CircleShape)
            .then(
                if (onGlass) {
                    Modifier.liquidGlass(
                        shape = CircleShape,
                        fallback = WhiplashColors.surfaceElevated.copy(alpha = opacity),
                        tint = WhiplashColors.surfaceElevated,
                        legibility = 0.3f,
                        refractionHeight = 14.dp,
                        refractionAmount = 18.dp,
                    )
                } else {
                    Modifier
                        .background(WhiplashColors.surfaceElevated.copy(alpha = opacity))
                        .border(GlassTokens.borderWidth, WhiplashColors.glassBorder, CircleShape)
                },
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics {
                this.contentDescription = contentDescription
                this.role = Role.Button
            }
            .then(Modifier.padding(GlassTokens.spaceSm)),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

/**
 * A plain icon-only button with no background/border/circle — used where a
 * visible glass-pill treatment would look out of place, e.g. the per-row
 * "more options" (3-dot) button in track lists, matching YouTube Music's
 * minimal inline overflow button rather than the heavier glass-button
 * style used for primary/transport controls.
 *
 * Default [size] is 48dp to actually meet the documented minimum touch
 * target. It used to default to 40dp, which put every icon-only inline
 * button in the app (per-row 3-dot overflow, mini-player prev/next, header
 * actions) below the 48dp accessibility guideline the README claims to
 * honour — a real, if quiet, a11y gap. Because this button deliberately
 * draws no background, border or ripple circle, the extra 8dp is an
 * invisible hit area: the icon inside keeps its own size and stays centred,
 * so nothing changes visually.
 */
@Composable
fun PlainIconButton(
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: androidx.compose.ui.unit.Dp = 48.dp,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .size(size)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                enabled = enabled,
                onClick = onClick,
            )
            .semantics {
                this.contentDescription = contentDescription
                this.role = Role.Button
            },
        contentAlignment = Alignment.Center,
    ) {
        val backing = LocalIconBacking.current
        if (backing > 0f) {
            // Over a cover: a soft dark disc keeps a white icon readable on
            // bright art and on lettering in the cover.
            Box(
                Modifier
                    .size(40.dp)
                    .graphicsLayer { alpha = backing }
                    .background(Color.Black.copy(alpha = 0.55f), CircleShape),
            )
        }
        content()
    }
}

/**
 * How much of a dark disc [PlainIconButton] draws behind its icon, from 0 to 1.
 * Set by [CoverTopBar] while its buttons sit over a cover.
 */
internal val LocalIconBacking = androidx.compose.runtime.compositionLocalOf { 0f }

/** Small glass chip for filters/tags (section 43). */
@Composable
fun GlassChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(WhiplashRadius.pill)

    // Only the selected chip is filled. Previously every chip carried a
    // translucent fill *and* a border, so a four-item row read as four
    // equally-active buttons with no visual answer to "which one am I on" —
    // the selected accent fill was competing with three other filled,
    // outlined boxes rather than standing alone. Letting the unselected ones
    // fall back to plain muted text is what the same control does in
    // YouTube Music and Spotify, and it costs nothing to read.
    val background by animateColorAsState(
        targetValue = if (selected) WhiplashColors.accent.copy(alpha = GlassTokens.opacityElevated) else Color.Transparent,
        animationSpec = tween(GlassTokens.animFast),
        label = "chipBackground",
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) WhiplashColors.onAccent else WhiplashColors.textSecondary,
        animationSpec = tween(GlassTokens.animFast),
        label = "chipContent",
    )

    Box(
        modifier = modifier
            .heightIn(min = CHIP_MIN_HEIGHT)
            .clip(shape)
            .background(background)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = CHIP_HORIZONTAL_PADDING),
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalContentColor provides contentColor) {
            Text(
                text = text,
                style = WhiplashTypography.labelMedium,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

/**
 * Visible size of a [GlassChip].
 *
 * Kept deliberately compact. These rows carry a result count in the label
 * ("Playlists (20)"), so they are already wide, and a taller pill on top of
 * that reads as heavy rather than substantial.
 *
 * This is only the *drawn* size — Compose expands the clickable area to the
 * 48dp interactive minimum on its own, which the on-device hierarchy
 * confirms (110dp-tall pill inside a 132px/48dp clickable node), so slimming
 * the pill costs nothing in tappability.
 */
private val CHIP_MIN_HEIGHT = 32.dp
private val CHIP_HORIZONTAL_PADDING = 12.dp

/**
 * The primary play/pause button for the full player transport row.
 *
 * Deliberately visually distinct from every other transport control, the
 * way virtually every standard music player (Spotify, YouTube Music, Apple
 * Music) treats play/pause: solid accent-color fill rather than the
 * translucent glass style used by [GlassIconButton], plus a materially
 * larger footprint than shuffle/previous/next/repeat. Section 52's
 * lightweight press feedback is a lift/shrink scale nudge rather than an
 * opacity change here, since a solid-fill button reads better with a scale
 * cue than an alpha one.
 */
@Composable
fun GlassPrimaryPlayButton(
    isPlaying: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: androidx.compose.ui.unit.Dp = 84.dp,
    // Defaults keep the theme look; the full player passes artwork-derived
    // colours here when dynamic colour is on.
    containerColor: androidx.compose.ui.graphics.Color = WhiplashColors.accent,
    contentColor: androidx.compose.ui.graphics.Color = WhiplashColors.onAccent,
    content: @Composable () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.92f else 1f,
        animationSpec = tween(GlassTokens.animFast),
        label = "primaryPlayButtonScale",
    )

    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer(scaleX = scale, scaleY = scale)
            // Clear glass gets a shadow drawn only outside the disc (an
            // elevation shadow would show through it as a smudge).
            .then(
                if (LocalGlassBackdrop.current != null) {
                    Modifier.glassShadow(CircleShape, elevation = 14.dp, strength = 0.30f)
                } else {
                    Modifier.shadow(elevation = GlassTokens.elevationElevated, shape = CircleShape, clip = false)
                },
            )
            .clip(CircleShape)
            .then(
                // Liquid Glass: clear glass like the other controls, with only
                // a faint wash of the accent; the lens and rim make it read as
                // the main button.
                if (LocalGlassBackdrop.current != null) {
                    Modifier.liquidGlass(
                        shape = CircleShape,
                        fallback = containerColor,
                        tint = containerColor,
                        // Light glass: a colourless disc (an ink-dark accent wash would
                        // just read as grey); dark glass: a faint accent wash.
                        tintAlpha = if (WhiplashColors.isLight) {
                            glassTintAlpha(WhiplashColors.glassOpacity)
                        } else {
                            (0.10f + 0.6f * WhiplashColors.glassOpacity).coerceAtMost(0.7f)
                        },
                        legibility = 0.3f,
                        refractionHeight = 20.dp,
                        refractionAmount = 26.dp,
                    )
                } else {
                    Modifier.background(containerColor)
                },
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics {
                this.contentDescription = if (isPlaying) "Pause" else "Play"
                this.role = Role.Button
            },
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalContentColor provides contentColor) {
            content()
        }
    }
}
