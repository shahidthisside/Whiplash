// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.ui.player

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.whiplash.music.domain.model.LyricsResult
import com.whiplash.music.domain.model.PlayableItem
import com.whiplash.music.ui.common.ToastController
import com.whiplash.music.ui.theme.CollectionPillButton
import com.whiplash.music.ui.theme.GlassSheet
import com.whiplash.music.ui.theme.GlassTokens
import com.whiplash.music.ui.theme.WhiplashColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Most lines a card can hold, as on Spotify. */
internal const val MAX_SHARED_LINES = 5

/** The lines a song's lyrics can be shared from: every non-blank line, in order. */
internal fun shareableLyricLines(lyrics: LyricsResult?): List<String> = when (lyrics) {
    is LyricsResult.Synced -> lyrics.lines.map { it.text.trim() }
    is LyricsResult.Plain -> lyrics.text.lines().map { it.trim() }
    else -> emptyList()
}.filter { it.isNotEmpty() }

/**
 * Where synced line [rawIndex] sits among [shareableLyricLines] (which drops
 * blank lines), or null for a blank line or one out of range.
 */
internal fun shareableIndexOf(lyrics: LyricsResult?, rawIndex: Int): Int? {
    val raw = (lyrics as? LyricsResult.Synced)?.lines ?: return null
    if (rawIndex !in raw.indices || raw[rawIndex].text.isBlank()) return null
    return raw.take(rawIndex).count { it.text.isNotBlank() }
}

/**
 * Taps on line [index] with [picked] chosen: a picked line is dropped, an
 * unpicked one is added while there's room. Kept in lyric order.
 */
internal fun toggleSharedLine(picked: List<Int>, index: Int): List<Int> = when {
    index in picked -> picked - index
    picked.size >= MAX_SHARED_LINES -> picked
    else -> (picked + index).sorted()
}

/**
 * Share lyrics as an image card, as on Spotify: pick up to five lines, pick
 * a colour from the cover, and share. The card shows the song's cover,
 * title and artist with the lines in bold.
 */
@androidx.compose.material3.ExperimentalMaterial3Api
@Composable
fun LyricsShareSheet(
    item: PlayableItem,
    lyrics: LyricsResult?,
    colors: PlayerColors,
    /** A line long-pressed in the lyrics, matched by its text. */
    /** Index of the long-pressed line in the synced lyrics, or null to start at the top. */
    startLine: Int?,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val lines = remember(lyrics) { shareableLyricLines(lyrics) }
    if (lines.isEmpty()) {
        androidx.compose.runtime.LaunchedEffect(Unit) {
            ToastController.show("No lyrics to share")
            onDismiss()
        }
        return
    }
    // By position, not text: a chorus repeats, and the line pressed is the one meant.
    val first = remember(lyrics, startLine) { startLine?.let { shareableIndexOf(lyrics, it) } ?: 0 }
    var picked by remember(lines) { mutableStateOf(listOf(first)) }
    val palette = remember(colors) { cardColours(colors) }
    var colourIndex by remember { mutableIntStateOf(0) }
    val background = palette[colourIndex.coerceIn(0, palette.lastIndex)]
    val layer = rememberGraphicsLayer()
    val scope = rememberCoroutineScope()
    var sharing by remember { mutableStateOf(false) }

    GlassSheet(onDismissRequest = onDismiss) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                "Share lyrics",
                style = MaterialTheme.typography.titleMedium,
                color = WhiplashColors.textPrimary,
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                "Pick up to $MAX_SHARED_LINES lines · ${picked.size} picked",
                style = MaterialTheme.typography.bodySmall,
                color = WhiplashColors.textSecondary,
                modifier = Modifier.fillMaxWidth().padding(bottom = GlassTokens.spaceSm),
            )
            // The card, drawn into a layer so it can be saved as a picture.
            Box(
                Modifier
                    .width(280.dp)
                    .drawWithContent {
                        layer.record { this@drawWithContent.drawContent() }
                        drawLayer(layer)
                    },
            ) {
                // Fixed font scale: it's a picture with a fixed layout.
                androidx.compose.runtime.CompositionLocalProvider(
                    LocalDensity provides Density(LocalDensity.current.density, 1f),
                ) {
                    LyricsCard(item, picked.map { lines[it] }, background)
                }
            }
            Spacer(Modifier.height(GlassTokens.spaceSm))
            // Card colours, from the cover.
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                palette.forEachIndexed { i, c ->
                    Box(
                        Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(c)
                            .border(2.dp, if (i == colourIndex) WhiplashColors.textPrimary else Color.Transparent, CircleShape)
                            .clickable(role = Role.RadioButton, onClickLabel = "Use this colour") { colourIndex = i }
                            .semantics { selected = i == colourIndex; contentDescription = "Card colour ${i + 1}" },
                    )
                }
            }
            Spacer(Modifier.height(GlassTokens.spaceSm))
            val listState = rememberLazyListState(initialFirstVisibleItemIndex = (first - 1).coerceAtLeast(0))
            LazyColumn(state = listState, modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp)) {
                itemsIndexed(lines) { index, line ->
                    val on = index in picked
                    val full = !on && picked.size >= MAX_SHARED_LINES
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (on) WhiplashColors.accent.copy(alpha = 0.16f) else Color.Transparent)
                            .clickable(enabled = !full, role = Role.Checkbox) { picked = toggleSharedLine(picked, index) }
                            .semantics { selected = on }
                            .padding(horizontal = GlassTokens.spaceSm, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            line,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                            color = when {
                                on -> WhiplashColors.textPrimary
                                full -> WhiplashColors.textDisabled
                                else -> WhiplashColors.textSecondary
                            },
                            modifier = Modifier.weight(1f),
                        )
                        if (on) Icon(Icons.Filled.Check, contentDescription = null, tint = WhiplashColors.accent, modifier = Modifier.size(20.dp))
                    }
                }
            }
            Spacer(Modifier.height(GlassTokens.spaceMd))
            CollectionPillButton(
                text = if (sharing) "Preparing…" else "Share",
                icon = Icons.Filled.Share,
                onClick = {
                    if (sharing) return@CollectionPillButton
                    if (picked.isEmpty()) {
                        ToastController.show("Pick a line first")
                        return@CollectionPillButton
                    }
                    sharing = true
                    scope.launch {
                        runCatching { shareCard(context, layer.toImageBitmap(), item) }
                            .onSuccess { onDismiss() }
                            .onFailure {
                                if (it !is kotlinx.coroutines.CancellationException) ToastController.show("Couldn't create the image")
                            }
                        sharing = false
                    }
                },
                primary = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(GlassTokens.spaceSm))
        }
    }
}

/** The picture itself: cover, title and artist, then the lines. */
@Composable
private fun LyricsCard(item: PlayableItem, lines: List<String>, background: Color) {
    val ink = if (background.luminance() > 0.5f) Color(0xFF111111) else Color.White
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(
                Brush.verticalGradient(listOf(lerp(background, Color.White, 0.08f), lerp(background, Color.Black, 0.18f))),
            )
            .padding(20.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current).data(item.artworkUri).allowHardware(false).crossfade(false).build(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(44.dp).clip(RoundedCornerShape(8.dp)).background(ink.copy(alpha = 0.12f)),
            )
            Column(Modifier.padding(start = 12.dp).weight(1f)) {
                Text(item.title, color = ink, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(item.artist, color = ink.copy(alpha = 0.75f), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.height(18.dp))
        Text(
            lines.joinToString("\n").ifEmpty { " " },
            color = ink,
            fontSize = 22.sp,
            lineHeight = 29.sp,
            fontWeight = FontWeight.ExtraBold,
        )
        Spacer(Modifier.height(20.dp))
        Text("Whiplash", color = ink.copy(alpha = 0.7f), fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}

/** Card colours: the cover's own colours, made dark enough for white text, then black. */
private fun cardColours(colors: PlayerColors): List<Color> {
    val fromCover = (listOf(colors.accent) + colors.mesh)
        .map { c -> if (c.luminance() > 0.45f) lerp(c, Color.Black, 0.35f) else c }
        .distinctBy { it.value }
        .take(4)
    return (fromCover + Color(0xFF121212)).distinctBy { it.value }
}

/** Saves the card to the app's cache and opens the system share sheet. */
private suspend fun shareCard(context: Context, image: ImageBitmap, item: PlayableItem) {
    val file = withContext(Dispatchers.IO) {
        var bitmap = image.asAndroidBitmap()
        if (android.os.Build.VERSION.SDK_INT >= 26 && bitmap.config == Bitmap.Config.HARDWARE) {
            bitmap = bitmap.copy(Bitmap.Config.ARGB_8888, false)
        }
        val dir = File(context.cacheDir, "lyrics_share").apply { mkdirs() }
        // One file, replaced each time.
        File(dir, "whiplash-lyrics.png").also { out ->
            out.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_TEXT, "${item.title} · ${item.artist}")
        clipData = ClipData.newRawUri(null, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(send, "Share lyrics").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}
