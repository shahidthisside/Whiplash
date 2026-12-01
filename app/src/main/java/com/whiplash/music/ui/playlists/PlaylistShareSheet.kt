// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.ui.playlists

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.whiplash.music.domain.model.PlayableItem
import com.whiplash.music.domain.model.PlaylistShare
import com.whiplash.music.ui.common.ToastController
import com.whiplash.music.ui.theme.GlassSheet
import com.whiplash.music.ui.theme.GlassTokens
import com.whiplash.music.ui.theme.PlainIconButton
import com.whiplash.music.ui.theme.WhiplashColors
import com.whiplash.music.ui.theme.WhiplashRadius
import com.whiplash.music.ui.theme.collectionCardColor

/**
 * Ways to share a playlist. A Whiplash playlist exists only on this phone,
 * so each option is something the other person can open without the app.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun PlaylistShareSheet(name: String, tracks: List<PlayableItem>, sourceUrl: String?, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val link = PlaylistShare.youtubeLink(tracks)
    val leftOut = PlaylistShare.leftOutOfLink(tracks)
    val sourceBrand = sourceUrl?.let { classifyImportLink(it)?.brand }

    GlassSheet(onDismissRequest = onDismiss) {
        Column(modifier = Modifier.padding(bottom = GlassTokens.spaceMd)) {
            Text(
                "Share \"$name\"",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = WhiplashColors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                if (tracks.size == 1) "1 song" else "${tracks.size} songs",
                style = MaterialTheme.typography.bodyMedium,
                color = WhiplashColors.textSecondary,
                modifier = Modifier.padding(bottom = GlassTokens.spaceMd),
            )

            if (link != null) {
                ShareOption(
                    leading = { BrandLogo(ImportBrand.YOUTUBE, Modifier.size(24.dp)) },
                    accent = ImportBrand.YOUTUBE.color,
                    title = "YouTube playlist link",
                    subtitle = if (leftOut > 0) "Plays the first ${PlaylistShare.LINK_LIMIT} songs. Opens for anyone, no app needed."
                    else "Plays every song. Opens for anyone, no app needed.",
                    onShare = { send(context, "Share playlist", PlaylistShare.linkMessage(name, link)); onDismiss() },
                    onCopy = { copy(clipboard, link); onDismiss() },
                )
            }
            ShareOption(
                leading = { Icon(Icons.Filled.FormatListNumbered, contentDescription = null, tint = WhiplashColors.textPrimary) },
                accent = WhiplashColors.accent,
                title = "Song list",
                subtitle = "Every title and artist, each with a YouTube Music link",
                onShare = { send(context, "Share song list", PlaylistShare.songList(name, tracks, sourceUrl)); onDismiss() },
                onCopy = { copy(clipboard, PlaylistShare.songList(name, tracks, sourceUrl)); onDismiss() },
            )
            if (sourceUrl != null) {
                ShareOption(
                    leading = {
                        if (sourceBrand != null) BrandLogo(sourceBrand, Modifier.size(24.dp))
                        else Icon(Icons.AutoMirrored.Filled.QueueMusic, contentDescription = null, tint = WhiplashColors.textPrimary)
                    },
                    accent = sourceBrand?.color ?: WhiplashColors.accent,
                    title = "Original ${sourceBrand?.label ?: ""} link".replace("  ", " "),
                    subtitle = "The playlist this was imported from",
                    onShare = { send(context, "Share playlist", sourceUrl); onDismiss() },
                    onCopy = { copy(clipboard, sourceUrl); onDismiss() },
                )
            }
        }
    }
}

@Composable
private fun ShareOption(
    leading: @Composable () -> Unit,
    accent: Color,
    title: String,
    subtitle: String,
    onShare: () -> Unit,
    onCopy: () -> Unit,
) {
    val shape = RoundedCornerShape(WhiplashRadius.large)
    Row(
        modifier = Modifier
            .padding(bottom = GlassTokens.spaceSm)
            .fillMaxWidth()
            .clip(shape)
            .background(collectionCardColor())
            .background(Brush.horizontalGradient(0f to accent.copy(alpha = 0.14f), 1f to Color.Transparent))
            .border(1.dp, accent.copy(alpha = 0.16f), shape)
            .clickable(role = Role.Button, onClick = onShare)
            .padding(start = GlassTokens.spaceMd, top = 12.dp, bottom = 12.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.size(44.dp).clip(CircleShape).background(brandDiscColor()),
            contentAlignment = Alignment.Center,
        ) { leading() }
        Column(modifier = Modifier.weight(1f).padding(start = GlassTokens.spaceSm + 4.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), color = WhiplashColors.textPrimary)
            Spacer(Modifier.height(2.dp))
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = WhiplashColors.textSecondary, maxLines = 2)
        }
        PlainIconButton(contentDescription = "Copy $title", onClick = onCopy, size = 44.dp) {
            Icon(Icons.Filled.ContentCopy, contentDescription = null, tint = WhiplashColors.textSecondary, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(2.dp))
        Icon(Icons.Filled.Share, contentDescription = null, tint = WhiplashColors.textSecondary, modifier = Modifier.padding(end = 10.dp).size(20.dp))
    }
}

private fun send(context: Context, chooserTitle: String, text: String) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    runCatching { context.startActivity(Intent.createChooser(send, chooserTitle)) }
        .onFailure { ToastController.show("Couldn't open share") }
}

private fun copy(clipboard: androidx.compose.ui.platform.ClipboardManager, text: String) {
    // A very long song list can be too big for the clipboard.
    runCatching { clipboard.setText(AnnotatedString(text)) }
        .onSuccess { ToastController.show("Copied") }
        .onFailure { ToastController.show("This list is too long to copy. Use Share instead.") }
}
