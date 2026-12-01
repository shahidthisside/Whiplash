// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.ui.playlists

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.whiplash.music.domain.model.PlayableItem
import com.whiplash.music.ui.player.QueueReorderState
import com.whiplash.music.ui.theme.GlassArtworkThumbnail
import com.whiplash.music.ui.theme.GlassButton
import com.whiplash.music.ui.theme.GlassSheet
import com.whiplash.music.ui.theme.GlassTokens
import com.whiplash.music.ui.theme.WhiplashColors
import com.whiplash.music.ui.theme.WhiplashRadius

private fun PlayableItem.reorderKey() = "${source}:$id"

/**
 * Drag a song's handle to change the playlist's order. Uses the queue's
 * drag code ([QueueReorderState]); each drop is saved at once through
 * [onMove], so closing the sheet never loses a change.
 */
@androidx.compose.material3.ExperimentalMaterial3Api
@Composable
internal fun PlaylistReorderSheet(
    tracks: List<PlayableItem>,
    onMove: (List<PlayableItem>) -> Unit,
    onDismiss: () -> Unit,
    /** Changes when a move couldn't be saved: the list goes back to [tracks]. */
    resetSignal: Int = 0,
) {
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    // The order on screen; follows the playlist unless a drag is under way.
    var order by remember { mutableStateOf(tracks) }
    val latestOrder by rememberUpdatedState(order)
    val reorder = remember(listState) {
        QueueReorderState(
            listState = listState,
            scope = scope,
            movableKeys = { latestOrder.map { it.reorderKey() } },
            onSwap = { fromKey, toKey ->
                val list = latestOrder.toMutableList()
                val from = list.indexOfFirst { it.reorderKey() == fromKey }
                val to = list.indexOfFirst { it.reorderKey() == toKey }
                if (from >= 0 && to >= 0) {
                    list.add(to, list.removeAt(from))
                    order = list
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
            },
        )
    }
    LaunchedEffect(tracks, resetSignal) { if (reorder.draggingKey == null) order = tracks }
    val density = LocalDensity.current
    LaunchedEffect(reorder.draggingKey) {
        if (reorder.draggingKey != null) {
            reorder.autoScroll(edgePx = with(density) { 64.dp.toPx() }, maxStepPx = with(density) { 14.dp.toPx() })
        }
    }

    fun save(list: List<PlayableItem>) {
        if (list.map { it.reorderKey() } != tracks.map { it.reorderKey() }) onMove(list)
    }

    fun endDrag() {
        if (reorder.draggingKey == null) return
        reorder.stop()
        save(latestOrder)
    }

    fun moveBy(index: Int, by: Int) {
        val target = index + by
        if (index !in latestOrder.indices || target !in latestOrder.indices) return
        val list = latestOrder.toMutableList().apply { add(target, removeAt(index)) }
        order = list
        save(list)
    }

    GlassSheet(onDismissRequest = onDismiss) {
        Column(modifier = Modifier.padding(bottom = GlassTokens.spaceMd)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = GlassTokens.spaceSm)) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Reorder songs", style = MaterialTheme.typography.titleMedium, color = WhiplashColors.textPrimary)
                    Text(
                        "Drag a song by its handle. Changes are saved as you go.",
                        style = MaterialTheme.typography.bodySmall,
                        color = WhiplashColors.textSecondary,
                    )
                }
                GlassButton(text = "Done", onClick = onDismiss)
            }
            val maxHeight = (LocalConfiguration.current.screenHeightDp * 0.7f).dp
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxWidth().heightIn(max = maxHeight),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                itemsIndexed(order, key = { _, item -> item.reorderKey() }) { index, item ->
                    val key = item.reorderKey()
                    val dragging = reorder.draggingKey == key
                    ReorderRow(
                        item = item,
                        dragging = dragging,
                        translationY = { reorder.translationFor(key) },
                        onDragStart = {
                            reorder.start(key)
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        },
                        onDrag = reorder::dragBy,
                        onDragEnd = { endDrag() },
                        actions = buildList {
                            if (index > 0) add("Move up" to { moveBy(latestOrder.indexOfFirst { it.reorderKey() == key }, -1) })
                            if (index < order.lastIndex) add("Move down" to { moveBy(latestOrder.indexOfFirst { it.reorderKey() == key }, 1) })
                        },
                        modifier = if (dragging) Modifier.animateItem(placementSpec = null) else Modifier.animateItem(),
                    )
                }
            }
        }
    }
}

@Composable
private fun ReorderRow(
    item: PlayableItem,
    dragging: Boolean,
    translationY: () -> Float,
    onDragStart: () -> Unit,
    onDrag: (Float) -> Unit,
    onDragEnd: () -> Unit,
    actions: List<Pair<String, () -> Unit>>,
    modifier: Modifier = Modifier,
) {
    val lift by animateFloatAsState(if (dragging) 1f else 0f, tween(GlassTokens.animFast), label = "reorderLift")
    val shape = RoundedCornerShape(WhiplashRadius.small)
    Row(
        modifier = modifier
            .zIndex(if (dragging) 1f else 0f)
            .graphicsLayer {
                this.translationY = translationY()
                val s = 1f + 0.02f * lift
                scaleX = s
                scaleY = s
            }
            .fillMaxWidth()
            .shadow((8 * lift).dp, shape, clip = false)
            .clip(shape)
            .background(if (dragging) WhiplashColors.surfaceElevated else WhiplashColors.surfaceSheet.copy(alpha = 0f))
            // One TalkBack stop per song, carrying Move up and Move down.
            .semantics(mergeDescendants = true) {
                customActions = actions.map { (label, action) -> CustomAccessibilityAction(label) { action(); true } }
            }
            .padding(start = GlassTokens.spaceXs, top = GlassTokens.spaceXs, bottom = GlassTokens.spaceXs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GlassArtworkThumbnail(artworkUri = item.artworkUri, size = 48.dp)
        Column(modifier = Modifier.weight(1f).padding(horizontal = GlassTokens.spaceMd)) {
            Text(item.title, style = MaterialTheme.typography.bodyLarge, color = WhiplashColors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (item.artist.isNotBlank()) {
                Text(item.artist, style = MaterialTheme.typography.bodySmall, color = WhiplashColors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        // Hidden from TalkBack; Move up and Move down are the row's actions there.
        Box(
            modifier = Modifier
                .size(48.dp)
                .pointerInput(item.id) {
                    detectVerticalDragGestures(
                        onDragStart = { onDragStart() },
                        onDragEnd = { onDragEnd() },
                        onDragCancel = { onDragEnd() },
                        onVerticalDrag = { change, dy ->
                            change.consume()
                            onDrag(dy)
                        },
                    )
                }
                .clearAndSetSemantics { },
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.DragHandle, contentDescription = null, tint = if (dragging) WhiplashColors.accent else WhiplashColors.textTertiary)
        }
    }
}
