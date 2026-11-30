// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.ui.playlists

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MusicOff
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.zIndex
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.whiplash.music.data.spotify.SpotifyImportReport
import com.whiplash.music.data.spotify.SpotifyLink
import com.whiplash.music.data.spotify.SuggestedSong
import com.whiplash.music.data.spotify.UnmatchedSong
import com.whiplash.music.ui.common.isReducedMotionEnabled
import com.whiplash.music.ui.theme.CollectionPillButton
import com.whiplash.music.ui.theme.GlassSheet
import com.whiplash.music.ui.theme.GlassTokens
import com.whiplash.music.ui.theme.GradientIconCover
import com.whiplash.music.ui.theme.PlainIconButton
import com.whiplash.music.ui.theme.WhiplashColors
import com.whiplash.music.ui.theme.WhiplashRadius
import com.whiplash.music.ui.theme.collectionCardColor
import com.whiplash.music.ui.theme.readableTint

/** What a pasted link is, as far as the import sheet can tell before any request. */
internal enum class LinkKind(val label: String) {
    SPOTIFY_PLAYLIST("Spotify playlist"),
    SPOTIFY_ALBUM("Spotify album"),
    SPOTIFY_SHORT("Spotify link"),
    YOUTUBE_MUSIC("YouTube Music playlist"),
    YOUTUBE("YouTube playlist"),
    SPOTIFY_OTHER("Spotify link"),
    UNKNOWN("Link"),
}

internal fun classifyImportLink(text: String): LinkKind? {
    val t = text.trim()
    if (t.isEmpty()) return null
    when (val link = SpotifyLink.parse(t)) {
        is SpotifyLink.Collection -> return if (link.kind == SpotifyLink.Kind.ALBUM) LinkKind.SPOTIFY_ALBUM else LinkKind.SPOTIFY_PLAYLIST
        is SpotifyLink.Short -> return LinkKind.SPOTIFY_SHORT
        null -> Unit
    }
    if (SpotifyLink.looksLikeSpotify(t)) return LinkKind.SPOTIFY_OTHER
    val lower = t.lowercase()
    val youtube = "youtube.com" in lower || "youtu.be" in lower
    return when {
        youtube && "list=" in lower && "music.youtube.com" in lower -> LinkKind.YOUTUBE_MUSIC
        youtube && "list=" in lower -> LinkKind.YOUTUBE
        else -> LinkKind.UNKNOWN
    }
}

private val LinkKind.importable get() = this != LinkKind.SPOTIFY_OTHER && this != LinkKind.UNKNOWN

/** The services a link can come from, with their own logo and colour. */
internal enum class ImportBrand(val label: String, val logo: Int, val color: androidx.compose.ui.graphics.Color) {
    SPOTIFY("Spotify", com.whiplash.music.R.drawable.ic_brand_spotify, androidx.compose.ui.graphics.Color(0xFF1ED760)),
    YOUTUBE_MUSIC("YouTube Music", com.whiplash.music.R.drawable.ic_brand_youtube_music, androidx.compose.ui.graphics.Color(0xFFFF0000)),
    YOUTUBE("YouTube", com.whiplash.music.R.drawable.ic_brand_youtube, androidx.compose.ui.graphics.Color(0xFFFF0000)),
}

internal val LinkKind.brand: ImportBrand?
    get() = when (this) {
        LinkKind.SPOTIFY_PLAYLIST, LinkKind.SPOTIFY_ALBUM, LinkKind.SPOTIFY_SHORT, LinkKind.SPOTIFY_OTHER -> ImportBrand.SPOTIFY
        LinkKind.YOUTUBE_MUSIC -> ImportBrand.YOUTUBE_MUSIC
        LinkKind.YOUTUBE -> ImportBrand.YOUTUBE
        LinkKind.UNKNOWN -> null
    }

internal val ImportSource.brand: ImportBrand get() = if (this == ImportSource.SPOTIFY) ImportBrand.SPOTIFY else ImportBrand.YOUTUBE

@Composable
internal fun BrandLogo(brand: ImportBrand, modifier: Modifier = Modifier) {
    androidx.compose.foundation.Image(
        painter = androidx.compose.ui.res.painterResource(brand.logo),
        contentDescription = brand.label,
        modifier = modifier,
    )
}

/** The disc behind a brand logo: near-black on dark themes, white on light ones, so it never reads as a hole. */
@Composable
internal fun brandDiscColor(): androidx.compose.ui.graphics.Color =
    if (WhiplashColors.isLight) androidx.compose.ui.graphics.Color.White else androidx.compose.ui.graphics.Color(0xFF121214)

/** A brand logo on a round badge with a soft ring of its colour. */
@Composable
private fun BrandBadge(brand: ImportBrand, size: androidx.compose.ui.unit.Dp, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(size)
            .clip(androidx.compose.foundation.shape.CircleShape)
            .background(brandDiscColor())
            .border(2.dp, brand.color.copy(alpha = 0.45f), androidx.compose.foundation.shape.CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        BrandLogo(brand, Modifier.size(size * 0.56f))
    }
}

/** The link sheet: paste a Spotify, YouTube Music or YouTube link and see at once whether it can be imported. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun PlaylistImportSheet(
    onImport: (String) -> Unit,
    onDismiss: () -> Unit,
    /** Name of the playlist already imported from a link, or null if it hasn't been. */
    alreadyImported: (String) -> String? = { null },
    /** A link shared to the app; used instead of the clipboard. */
    initialLink: String? = null,
) {
    var text by remember { mutableStateOf(initialLink?.trim().orEmpty()) }
    val clipboard = LocalClipboardManager.current
    val focus = remember { FocusRequester() }
    val kind = classifyImportLink(text)
    val canImport = kind?.importable == true
    val existing = if (canImport) remember(text) { alreadyImported(text) } else null

    // A link already on the clipboard fills itself in, as most people copy first.
    LaunchedEffect(Unit) {
        if (initialLink != null) return@LaunchedEffect
        val clip = clipboard.getText()?.text.orEmpty()
        // ...unless it's the link just imported, which is still sitting on the clipboard.
        if (classifyImportLink(clip)?.importable == true && alreadyImported(clip) == null) text = clip.trim()
        else runCatching { focus.requestFocus() }
    }

    val brand = kind?.brand
    val glow by animateColorAsState(brand?.color ?: WhiplashColors.accent, tween(GlassTokens.animSlow), label = "importGlow")

    GlassSheet(onDismissRequest = onDismiss) {
        Column(modifier = Modifier.padding(bottom = GlassTokens.spaceMd)) {
            // Hero: the three services, lit in the colour of the link once one is pasted.
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(WhiplashRadius.large))
                    .background(collectionCardColor())
                    .background(
                        if (brand == null) {
                            Brush.linearGradient(
                                listOf(
                                    ImportBrand.SPOTIFY.color.copy(alpha = 0.26f),
                                    androidx.compose.ui.graphics.Color.Transparent,
                                    ImportBrand.YOUTUBE.color.copy(alpha = 0.22f),
                                ),
                            )
                        } else {
                            Brush.verticalGradient(0f to glow.copy(alpha = 0.34f), 1f to androidx.compose.ui.graphics.Color.Transparent)
                        },
                    )
                    .padding(horizontal = GlassTokens.spaceMd, vertical = GlassTokens.spaceLg),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy((-14).dp), verticalAlignment = Alignment.CenterVertically) {
                    ImportBrand.entries.forEach { b ->
                        val lit = brand == null || brand == b
                        val scale by animateFloatAsState(if (brand == b) 1.12f else 1f, tween(GlassTokens.animRegular), label = "badgeScale")
                        val alpha by animateFloatAsState(if (lit) 1f else 0.35f, tween(GlassTokens.animRegular), label = "badgeAlpha")
                        BrandBadge(
                            b,
                            size = 60.dp,
                            modifier = Modifier.graphicsLayer { scaleX = scale; scaleY = scale; this.alpha = alpha }
                                .zIndex(if (brand == b) 1f else 0f),
                        )
                    }
                }
                Spacer(Modifier.height(GlassTokens.spaceMd))
                Text(
                    "Import a playlist",
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    color = WhiplashColors.textPrimary,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "Bring your music over from Spotify, YouTube Music or YouTube. No sign-in needed.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = WhiplashColors.textSecondary,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }

            Spacer(Modifier.height(GlassTokens.spaceMd))
            Row(horizontalArrangement = Arrangement.spacedBy(GlassTokens.spaceSm), modifier = Modifier.fillMaxWidth()) {
                // "YouTube Music" is the longest name; its chip gets the room to show it whole.
                ImportBrand.entries.forEach { b ->
                    SourceChip(b, active = brand == b && kind.importable, modifier = Modifier.weight(if (b == ImportBrand.YOUTUBE_MUSIC) 1.4f else 1f))
                }
            }

            Spacer(Modifier.height(GlassTokens.spaceMd))
            LinkField(
                value = text,
                brand = brand,
                onChange = { text = it },
                focusRequester = focus,
                onPaste = { clipboard.getText()?.text?.let { text = it.trim() } },
                onClear = { text = "" },
                onDone = { if (canImport) onImport(text.trim()) },
            )

            Spacer(Modifier.height(GlassTokens.spaceSm))
            LinkStatus(kind, existing)

            Spacer(Modifier.height(GlassTokens.spaceLg))
            CollectionPillButton(
                text = when {
                    existing != null -> "Import again"
                    canImport && brand != null -> "Import from ${brand.label}"
                    else -> "Import"
                },
                icon = Icons.Filled.Check,
                onClick = { onImport(text.trim()) },
                primary = true,
                enabled = canImport,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun SourceChip(brand: ImportBrand, active: Boolean, modifier: Modifier = Modifier) {
    val fill by animateColorAsState(if (active) brand.color.copy(alpha = 0.18f) else WhiplashColors.textPrimary.copy(alpha = 0.06f), tween(GlassTokens.animRegular), label = "chipFill")
    val edge by animateColorAsState(if (active) brand.color.copy(alpha = 0.7f) else androidx.compose.ui.graphics.Color.Transparent, tween(GlassTokens.animRegular), label = "chipEdge")
    val shape = RoundedCornerShape(WhiplashRadius.pill)
    Row(
        modifier = modifier.clip(shape).background(fill).border(1.dp, edge, shape).padding(horizontal = 8.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        BrandLogo(brand, Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(
            brand.label,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium),
            color = if (active) WhiplashColors.textPrimary else WhiplashColors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun LinkField(
    value: String,
    brand: ImportBrand?,
    onChange: (String) -> Unit,
    focusRequester: FocusRequester,
    onPaste: () -> Unit,
    onClear: () -> Unit,
    onDone: () -> Unit,
) {
    val shape = RoundedCornerShape(WhiplashRadius.medium)
    val edge by animateColorAsState(brand?.color?.copy(alpha = 0.65f) ?: WhiplashColors.textPrimary.copy(alpha = 0.10f), tween(GlassTokens.animRegular), label = "fieldEdge")
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 58.dp)
            .clip(shape)
            .background(WhiplashColors.tone(0.08f))
            .border(1.dp, edge, shape)
            .padding(start = GlassTokens.spaceMd, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AnimatedContent(targetState = brand, transitionSpec = { fadeIn(tween(GlassTokens.animRegular)) togetherWith fadeOut(tween(GlassTokens.animFast)) }, label = "fieldIcon") { b ->
            if (b == null) Icon(Icons.Filled.Link, contentDescription = null, tint = WhiplashColors.textSecondary, modifier = Modifier.size(22.dp))
            else BrandLogo(b, Modifier.size(22.dp))
        }
        Spacer(Modifier.width(GlassTokens.spaceSm + 4.dp))
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) {
                Text("Paste a playlist or album link", style = MaterialTheme.typography.bodyLarge, color = WhiplashColors.textSecondary, maxLines = 1)
            }
            BasicTextField(
                value = value,
                onValueChange = onChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = WhiplashColors.textPrimary),
                cursorBrush = SolidColor(WhiplashColors.accent),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onDone() }),
                modifier = Modifier.fillMaxWidth().focusRequester(focusRequester).padding(vertical = GlassTokens.spaceMd),
            )
        }
        if (value.isEmpty()) {
            PlainIconButton(contentDescription = "Paste link", onClick = onPaste, size = 48.dp) {
                Icon(Icons.Filled.ContentPaste, contentDescription = null, tint = WhiplashColors.textPrimary, modifier = Modifier.size(20.dp))
            }
        } else {
            PlainIconButton(contentDescription = "Clear link", onClick = onClear, size = 48.dp) {
                Icon(Icons.Filled.Close, contentDescription = null, tint = WhiplashColors.textSecondary, modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Composable
private fun LinkStatus(kind: LinkKind?, existing: String?) {
    val (icon, text, good) = when {
        kind == null -> Triple(null, "Spotify playlists and albums, and YouTube or YouTube Music playlists.", true)
        existing != null -> Triple(Icons.Filled.Info, "Already imported as \"$existing\". Importing again makes a copy.", false)
        kind.importable -> Triple(Icons.Filled.TaskAlt, "${kind.label} · ready to import", true)
        kind == LinkKind.SPOTIFY_OTHER -> Triple(Icons.Filled.ErrorOutline, "Only Spotify playlists and albums can be imported.", false)
        else -> Triple(Icons.Filled.ErrorOutline, "This doesn't look like a playlist link.", false)
    }
    val tint = when {
        kind == null -> WhiplashColors.textTertiary
        // Always the success colour: YouTube red would read as an error.
        good -> readableTint(WhiplashColors.success, 4.5f)
        else -> WhiplashColors.textSecondary
    }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 4.dp)) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(text, style = MaterialTheme.typography.bodySmall, color = tint)
    }
}

/**
 * Shown at the top of Playlists while an import runs: what's being imported,
 * which step it's on, and a bar that fills as songs are found.
 */
@Composable
internal fun ImportProgressCard(status: ImportStatus, onCancel: () -> Unit, modifier: Modifier = Modifier) {
    val brand = status.source.brand
    val tint = brand.color
    val matching = status.total > 0
    val fraction by animateFloatAsState(
        targetValue = if (matching) status.done.toFloat() / status.total else 0f,
        animationSpec = tween(if (isReducedMotionEnabled()) 0 else GlassTokens.animSlow),
        label = "importProgress",
    )
    val sourceName = if (status.source == ImportSource.SPOTIFY) "Spotify" else "YouTube"
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(WhiplashRadius.large))
            .background(collectionCardColor())
            .background(Brush.horizontalGradient(0f to tint.copy(alpha = 0.24f), 1f to tint.copy(alpha = 0.04f)))
            .border(1.dp, tint.copy(alpha = 0.22f), RoundedCornerShape(WhiplashRadius.large))
            .padding(start = GlassTokens.spaceMd, top = GlassTokens.spaceMd, end = GlassTokens.spaceXs, bottom = GlassTokens.spaceMd)
            .semantics(mergeDescendants = true) {},
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BrandBadge(brand, size = 48.dp)
            Column(modifier = Modifier.weight(1f).padding(start = GlassTokens.spaceMd)) {
                Text(
                    text = "IMPORTING FROM ${sourceName.uppercase()}",
                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.4.sp, fontWeight = FontWeight.SemiBold),
                    color = readableTint(lerp(tint, WhiplashColors.textPrimary, 0.35f), 4.5f),
                    maxLines = 1,
                )
                Text(
                    text = status.name ?: "Reading playlist…",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = WhiplashColors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            PlainIconButton(contentDescription = "Cancel import", onClick = onCancel, size = 48.dp) {
                Icon(Icons.Filled.Close, contentDescription = null, tint = WhiplashColors.textSecondary)
            }
        }
        Spacer(Modifier.height(GlassTokens.spaceMd))
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(end = GlassTokens.spaceSm + 4.dp)) {
            val barModifier = Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(WhiplashRadius.pill))
            if (matching) {
                LinearProgressIndicator(
                    progress = { fraction },
                    modifier = barModifier,
                    color = tint,
                    trackColor = WhiplashColors.textPrimary.copy(alpha = 0.10f),
                    strokeCap = StrokeCap.Round,
                    gapSize = 0.dp,
                    drawStopIndicator = {},
                )
            } else {
                LinearProgressIndicator(
                    modifier = barModifier,
                    color = tint,
                    trackColor = WhiplashColors.textPrimary.copy(alpha = 0.10f),
                    strokeCap = StrokeCap.Round,
                    gapSize = 0.dp,
                )
            }
            if (matching) {
                Text(
                    text = "${status.done} / ${status.total}",
                    style = MaterialTheme.typography.labelMedium,
                    color = WhiplashColors.textSecondary,
                    modifier = Modifier.padding(start = GlassTokens.spaceSm + 4.dp),
                )
            }
        }
    }
}

/** After a Spotify import that missed something: a summary, the songs that weren't found, and a way to open the playlist. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun SpotifyImportReportSheet(
    report: SpotifyImportReport,
    onOpen: () -> Unit,
    onDismiss: () -> Unit,
    onAddSuggestion: (UnmatchedSong, SuggestedSong) -> Unit = { _, _ -> },
    onAddAllSuggestions: () -> Unit = {},
) {
    val clipboard = LocalClipboardManager.current
    val tint = ImportBrand.SPOTIFY.color
    GlassSheet(onDismissRequest = onDismiss) {
        Column(modifier = Modifier.padding(bottom = GlassTokens.spaceMd)) {
            // Header in the style of a collection page.
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(WhiplashRadius.large))
                    .background(collectionCardColor())
                    .background(Brush.verticalGradient(0f to tint.copy(alpha = 0.30f), 1f to androidx.compose.ui.graphics.Color.Transparent))
                    .padding(GlassTokens.spaceMd),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CoverCollage(report.covers, Modifier.size(88.dp).clip(RoundedCornerShape(WhiplashRadius.medium)))
                    Column(modifier = Modifier.weight(1f).padding(start = GlassTokens.spaceMd)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            BrandLogo(ImportBrand.SPOTIFY, Modifier.size(14.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                "IMPORTED FROM SPOTIFY",
                                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.4.sp, fontWeight = FontWeight.SemiBold),
                                color = readableTint(lerp(tint, WhiplashColors.textPrimary, 0.25f), 4.5f),
                            )
                        }
                        Text(
                            report.playlistName,
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = WhiplashColors.textPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            "${report.imported} of ${report.read} songs added",
                            style = MaterialTheme.typography.bodyMedium,
                            color = WhiplashColors.textSecondary,
                        )
                    }
                }
                Spacer(Modifier.height(GlassTokens.spaceMd))
                LinearProgressIndicator(
                    progress = { if (report.read == 0) 0f else report.imported.toFloat() / report.read },
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(WhiplashRadius.pill)),
                    color = tint,
                    trackColor = WhiplashColors.textPrimary.copy(alpha = 0.10f),
                    strokeCap = StrokeCap.Round,
                    gapSize = 0.dp,
                    drawStopIndicator = {},
                )
                Spacer(Modifier.height(GlassTokens.spaceSm + 4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(GlassTokens.spaceSm)) {
                    StatPill(Icons.Filled.TaskAlt, "${report.imported} added", tint)
                    val missing = report.unmatched.count { it.added == null }
                    if (missing > 0) StatPill(Icons.Filled.MusicOff, "$missing not found")
                }
            }

            report.onlyFirst?.let { n ->
                Row(
                    modifier = Modifier.padding(top = GlassTokens.spaceMd).fillMaxWidth()
                        .clip(RoundedCornerShape(WhiplashRadius.medium)).background(WhiplashColors.textPrimary.copy(alpha = 0.06f))
                        .padding(GlassTokens.spaceSm + 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Filled.ErrorOutline, contentDescription = null, tint = WhiplashColors.textSecondary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(GlassTokens.spaceSm))
                    Text(
                        "Spotify only shared the first $n songs of this playlist.",
                        style = MaterialTheme.typography.bodySmall,
                        color = WhiplashColors.textSecondary,
                    )
                }
            }

            if (report.unmatched.isNotEmpty()) {
                val pendingWithSuggestion = report.unmatched.count { it.added == null && it.suggestions.isNotEmpty() }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = GlassTokens.spaceLg, bottom = GlassTokens.spaceXs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("No exact match", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), color = WhiplashColors.textPrimary)
                        Text(
                            if (pendingWithSuggestion > 0) "Closest songs on YouTube Music. Add any you like." else "Couldn't find these on YouTube Music",
                            style = MaterialTheme.typography.bodySmall,
                            color = WhiplashColors.textSecondary,
                        )
                    }
                    PlainIconButton(
                        contentDescription = "Copy the list",
                        onClick = {
                            clipboard.setText(AnnotatedString(report.unmatched.joinToString("\n") { u -> if (u.artists.isBlank()) u.title else "${u.title} — ${u.artists}" }))
                            com.whiplash.music.ui.common.ToastController.show("List copied")
                        },
                        size = 48.dp,
                    ) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = null, tint = WhiplashColors.textSecondary, modifier = Modifier.size(20.dp))
                    }
                }
                LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                    items(report.unmatched.size, key = { i -> i }) { i ->
                        UnmatchedRow(report.unmatched[i], tint, onAdd = { onAddSuggestion(report.unmatched[i], it) })
                    }
                }
                if (pendingWithSuggestion > 1) {
                    Spacer(Modifier.height(GlassTokens.spaceSm))
                    CollectionPillButton(
                        "Add best match for all $pendingWithSuggestion",
                        Icons.Filled.PlaylistAdd,
                        onAddAllSuggestions,
                        primary = false,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            if (report.pending > 0) {
                Text(
                    "Closing this keeps it. Come back any time from Playlists or the playlist itself.",
                    style = MaterialTheme.typography.bodySmall,
                    color = WhiplashColors.textTertiary,
                    modifier = Modifier.padding(top = GlassTokens.spaceMd),
                )
            }
            Spacer(Modifier.height(GlassTokens.spaceMd))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                CollectionPillButton("Open playlist", Icons.AutoMirrored.Filled.QueueMusic, onOpen, primary = true, modifier = Modifier.weight(1f))
                CollectionPillButton("Done", Icons.Filled.Check, onDismiss, primary = false, modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun StatPill(icon: ImageVector, text: String, accent: androidx.compose.ui.graphics.Color? = null) {
    Row(
        modifier = Modifier.clip(RoundedCornerShape(WhiplashRadius.pill))
            .background(accent?.copy(alpha = 0.18f) ?: WhiplashColors.textPrimary.copy(alpha = 0.08f))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = accent?.let { readableTint(it, 3f) } ?: WhiplashColors.textSecondary, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(6.dp))
        Text(text, style = MaterialTheme.typography.labelMedium, color = WhiplashColors.textPrimary)
    }
}

/** Up to four covers in a 2×2 grid (one fills the tile), or the playlist icon when there are none. */
@Composable
private fun CoverCollage(covers: List<String>, modifier: Modifier) {
    when {
        covers.isEmpty() -> GradientIconCover(Icons.AutoMirrored.Filled.QueueMusic, WhiplashColors.accent, modifier)
        covers.size < 4 -> coil.compose.AsyncImage(model = covers.first(), contentDescription = null, contentScale = ContentScale.Crop, modifier = modifier)
        else -> Column(modifier) {
            for (row in 0..1) Row(Modifier.weight(1f)) {
                for (col in 0..1) {
                    coil.compose.AsyncImage(
                        model = covers[row * 2 + col],
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.weight(1f).fillMaxSize(),
                    )
                }
            }
        }
    }
}

/** One song without an exact match: its Spotify name, then the closest YouTube Music songs, each addable. */
@Composable
private fun UnmatchedRow(song: UnmatchedSong, tint: androidx.compose.ui.graphics.Color, onAdd: (SuggestedSong) -> Unit) {
    var expanded by remember(song.title, song.artists) { mutableStateOf(song.suggestions.isNotEmpty()) }
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(WhiplashRadius.medium))
                .then(if (song.suggestions.isNotEmpty()) Modifier.clickable { expanded = !expanded } else Modifier)
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier.size(44.dp).clip(RoundedCornerShape(WhiplashRadius.small))
                    .background(if (song.added != null) tint.copy(alpha = 0.18f) else WhiplashColors.textPrimary.copy(alpha = 0.06f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (song.added != null) Icons.Filled.TaskAlt else Icons.Filled.MusicOff,
                    contentDescription = null,
                    tint = if (song.added != null) readableTint(tint, 3f) else WhiplashColors.textTertiary,
                    modifier = Modifier.size(20.dp),
                )
            }
            Column(modifier = Modifier.weight(1f).padding(start = GlassTokens.spaceSm + 4.dp)) {
                Text(song.title, style = MaterialTheme.typography.bodyLarge, color = WhiplashColors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val sub = when {
                    song.added != null -> "Alternative added"
                    song.suggestions.isEmpty() -> song.artists.ifBlank { "No close songs found" }
                    else -> listOf(song.artists, if (song.suggestions.size == 1) "1 alternative" else "${song.suggestions.size} alternatives").filter { it.isNotBlank() }.joinToString(" · ")
                }
                Text(sub, style = MaterialTheme.typography.bodySmall, color = WhiplashColors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (song.suggestions.isNotEmpty()) {
                val turn by animateFloatAsState(if (expanded) 180f else 0f, tween(GlassTokens.animRegular), label = "chevron")
                Icon(
                    Icons.Filled.ExpandMore,
                    contentDescription = if (expanded) "Hide alternatives" else "Show alternatives",
                    tint = WhiplashColors.textSecondary,
                    modifier = Modifier.padding(horizontal = 8.dp).graphicsLayer { rotationZ = turn },
                )
            }
        }
        androidx.compose.animation.AnimatedVisibility(
            visible = expanded && song.suggestions.isNotEmpty(),
            enter = fadeIn(tween(GlassTokens.animRegular)) + androidx.compose.animation.expandVertically(tween(GlassTokens.animRegular)),
            exit = fadeOut(tween(GlassTokens.animFast)) + androidx.compose.animation.shrinkVertically(tween(GlassTokens.animFast)),
        ) {
            Column(
                modifier = Modifier
                    .padding(start = 22.dp, top = 6.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(WhiplashRadius.medium))
                    .background(WhiplashColors.textPrimary.copy(alpha = 0.04f))
                    .padding(vertical = 4.dp),
            ) {
                song.suggestions.forEach { s -> SuggestionRow(s, isAdded = song.added == s.track.id, anyAdded = song.added != null, tint = tint, onAdd = { onAdd(s) }) }
            }
        }
    }
}

@Composable
private fun SuggestionRow(s: SuggestedSong, isAdded: Boolean, anyAdded: Boolean, tint: androidx.compose.ui.graphics.Color, onAdd: () -> Unit) {
    Row(modifier = Modifier.fillMaxWidth().padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        coil.compose.AsyncImage(
            model = s.track.artworkUri,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(40.dp).clip(RoundedCornerShape(8.dp)).background(WhiplashColors.textPrimary.copy(alpha = 0.06f)),
        )
        Column(modifier = Modifier.weight(1f).padding(start = 10.dp)) {
            Text(s.track.title, style = MaterialTheme.typography.bodyMedium, color = WhiplashColors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    s.difference,
                    style = MaterialTheme.typography.labelSmall,
                    color = WhiplashColors.textPrimary,
                    modifier = Modifier.clip(RoundedCornerShape(WhiplashRadius.pill)).background(WhiplashColors.textPrimary.copy(alpha = 0.10f)).padding(horizontal = 6.dp, vertical = 1.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(s.track.artist, style = MaterialTheme.typography.bodySmall, color = WhiplashColors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        when {
            isAdded -> Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.TaskAlt, contentDescription = "Added", tint = readableTint(tint, 3f), modifier = Modifier.size(22.dp))
            }
            anyAdded -> Spacer(Modifier.size(48.dp))
            else -> PlainIconButton(contentDescription = "Add ${s.track.title} to the playlist", onClick = onAdd, size = 48.dp) {
                Box(
                    modifier = Modifier.size(32.dp).clip(androidx.compose.foundation.shape.CircleShape).background(tint.copy(alpha = 0.20f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, tint = readableTint(tint, 3f), modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

/**
 * A reminder that an import still has songs without an exact match. Tapping
 * it reopens the review with the alternatives; the cross clears it for good.
 */
@Composable
internal fun ImportReviewBanner(review: SpotifyImportReport, onReview: () -> Unit, onClear: () -> Unit, modifier: Modifier = Modifier, showName: Boolean = true) {
    val tint = ImportBrand.SPOTIFY.color
    val shape = RoundedCornerShape(WhiplashRadius.large)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(collectionCardColor())
            .background(Brush.horizontalGradient(0f to tint.copy(alpha = 0.20f), 1f to tint.copy(alpha = 0.03f)))
            .border(1.dp, tint.copy(alpha = 0.22f), shape)
            .clickable(onClick = onReview)
            .padding(start = GlassTokens.spaceMd, top = 10.dp, bottom = 10.dp, end = GlassTokens.spaceXs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.size(40.dp).clip(androidx.compose.foundation.shape.CircleShape).background(brandDiscColor()),
            contentAlignment = Alignment.Center,
        ) { BrandLogo(ImportBrand.SPOTIFY, Modifier.size(22.dp)) }
        Column(modifier = Modifier.weight(1f).padding(start = GlassTokens.spaceSm + 4.dp)) {
            val n = review.pending
            Text(
                if (n == 1) "1 song needs a look" else "$n songs need a look",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = WhiplashColors.textPrimary,
                maxLines = 1,
            )
            Text(
                if (showName) "${review.playlistName} · see the closest alternatives" else "See the closest alternatives",
                style = MaterialTheme.typography.bodySmall,
                color = WhiplashColors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            "Review",
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            color = readableTint(tint, 4.5f),
            modifier = Modifier.padding(horizontal = 6.dp),
        )
        PlainIconButton(contentDescription = "Stop reminding me about ${review.playlistName}", onClick = onClear, size = 44.dp) {
            Icon(Icons.Filled.Close, contentDescription = null, tint = WhiplashColors.textSecondary, modifier = Modifier.size(18.dp))
        }
    }
}
