// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.util.Log
import android.widget.RemoteViews
import androidx.core.graphics.drawable.toBitmap
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.whiplash.music.MainActivity
import com.whiplash.music.R
import com.whiplash.music.WhiplashApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * The home screen player: cover, song and artist, previous, play/pause and
 * next. Tapping the cover or the names opens the app. Buttons go to the
 * same player the app uses, so the queue, autoplay and resume after a
 * restart all behave as in the app.
 */
class PlayerWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        PlayerWidget.refresh(context)
    }

    // Resized: the cover is cut again to the new shape.
    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: android.os.Bundle) {
        PlayerWidget.refresh(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val action = intent.action ?: return
        if (action !in PlayerWidget.ACTIONS) return
        val app = context.applicationContext as? WhiplashApplication ?: return
        // The app may have been started cold by this tap: wait for the saved
        // queue and the player connection before acting, within the time a
        // broadcast is allowed.
        val pending = goAsync()
        PlayerWidget.scope.launch {
            try {
                if (!app.playbackController.awaitReady(PlayerWidget.READY_WAIT_MS)) {
                    Log.w(TAG, "Player not ready for $action")
                    return@launch
                }
                val controller = app.playbackController
                when (action) {
                    PlayerWidget.ACTION_PLAY_PAUSE -> controller.togglePlayPause()
                    PlayerWidget.ACTION_NEXT -> controller.seekToNext()
                    PlayerWidget.ACTION_PREVIOUS -> controller.seekToPrevious()
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                // A widget tap must never take the app down.
                Log.w(TAG, "Widget action $action failed", e)
            } finally {
                pending.finish()
            }
        }
    }

    private companion object {
        const val TAG = "PlayerWidget"
    }
}

/** What the widget shows; a change to any of these redraws it. */
internal data class WidgetSnapshot(
    val title: String?,
    val artist: String?,
    val artworkUri: String?,
    val isPlaying: Boolean,
)

/** Draws the widget and keeps it in step with the player. */
object PlayerWidget {
    internal const val ACTION_PLAY_PAUSE = "com.whiplash.music.widget.PLAY_PAUSE"
    internal const val ACTION_NEXT = "com.whiplash.music.widget.NEXT"
    internal const val ACTION_PREVIOUS = "com.whiplash.music.widget.PREVIOUS"
    internal val ACTIONS = setOf(ACTION_PLAY_PAUSE, ACTION_NEXT, ACTION_PREVIOUS)
    internal const val READY_WAIT_MS = 7_000L
    /** The cover is decoded once at this size; each widget's backdrop is cut from it. */
    private const val COVER_PX = 512
    /** Backdrops are drawn at most this wide, to keep the update small. */
    private const val MAX_BACKDROP_PX = 720
    private const val CORNER_DP = 24f

    internal val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.Main.immediate +
            kotlinx.coroutines.CoroutineExceptionHandler { _, e -> Log.w("PlayerWidget", "Widget update failed", e) },
    )

    @Volatile private var cover: Pair<String, Bitmap>? = null

    /**
     * Follows the player from app start. Does no drawing work at all while
     * no widget is on the home screen.
     */
    fun start(app: WhiplashApplication) {
        scope.launch {
            // Before the saved queue is read the player looks empty; waiting
            // avoids a flash of "Nothing playing" after a restart.
            app.playbackController.awaitReady()
            app.playbackController.state
                .map { s ->
                    val item = s.currentItem
                    WidgetSnapshot(item?.title, item?.artist, item?.artworkUri, s.isPlaying || s.isResolvingStream)
                }
                .distinctUntilChanged()
                .collectLatest { snapshot -> if (hasWidgets(app)) draw(app, snapshot) }
        }
    }

    /** Redraws from the player's current state (a widget was added, or the system asked). */
    fun refresh(context: Context) {
        val app = context.applicationContext as? WhiplashApplication ?: return
        scope.launch {
            val s = app.playbackController.state.value
            val item = s.currentItem
            draw(app, WidgetSnapshot(item?.title, item?.artist, item?.artworkUri, s.isPlaying || s.isResolvingStream))
        }
    }

    private fun hasWidgets(context: Context): Boolean = runCatching {
        AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, PlayerWidgetProvider::class.java)).isNotEmpty()
    }.getOrDefault(false)

    /** Draws one at a time, so a slow older draw can't land after a newer one. */
    private val drawLock = kotlinx.coroutines.sync.Mutex()

    private suspend fun draw(context: Context, s: WidgetSnapshot) = drawLock.withLock { drawNow(context, s) }

    private suspend fun drawNow(context: Context, s: WidgetSnapshot) {
        val manager = AppWidgetManager.getInstance(context)
        val ids = runCatching { manager.getAppWidgetIds(ComponentName(context, PlayerWidgetProvider::class.java)) }.getOrNull()
        if (ids == null || ids.isEmpty()) return
        val art = s.artworkUri?.let { loadCover(context, it) }
        val density = context.resources.displayMetrics.density
        for (id in ids) {
            val views = RemoteViews(context.packageName, R.layout.widget_player)
            val hasSong = s.title != null
            views.setTextViewText(R.id.widget_title, s.title ?: context.getString(R.string.widget_nothing_playing))
            views.setTextViewText(R.id.widget_artist, if (hasSong) s.artist.orEmpty() else context.getString(R.string.widget_tap_to_open))
            val backdrop = art?.let { cover ->
                val (wDp, hDp) = widgetSizeDp(manager, id)
                withContext(Dispatchers.Default) { runCatching { backdrop(cover, wDp, hDp, density) }.getOrNull() }
            }
            if (backdrop != null) views.setImageViewBitmap(R.id.widget_backdrop, backdrop)
            else views.setImageViewResource(R.id.widget_backdrop, android.R.color.transparent)
            views.setImageViewResource(R.id.widget_play, if (s.isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play)
            views.setContentDescription(R.id.widget_play, context.getString(if (s.isPlaying) R.string.widget_pause else R.string.widget_play))

            val open = openAppIntent(context)
            views.setOnClickPendingIntent(R.id.widget_backdrop, open)
            views.setOnClickPendingIntent(R.id.widget_text, open)
            // With nothing to play, Play opens the app instead.
            views.setOnClickPendingIntent(R.id.widget_play, if (hasSong) actionIntent(context, ACTION_PLAY_PAUSE, 1) else open)
            views.setOnClickPendingIntent(R.id.widget_next, actionIntent(context, ACTION_NEXT, 2))
            views.setOnClickPendingIntent(R.id.widget_previous, actionIntent(context, ACTION_PREVIOUS, 3))
            views.setBoolean(R.id.widget_next, "setEnabled", hasSong)
            views.setBoolean(R.id.widget_previous, "setEnabled", hasSong)
            runCatching { manager.updateAppWidget(id, views) }.onFailure { Log.w("PlayerWidget", "updateAppWidget failed", it) }
        }
    }

    /** The widget's size in dp in portrait, as the launcher reports it (min width, max height). */
    private fun widgetSizeDp(manager: AppWidgetManager, id: Int): Pair<Float, Float> {
        val o = runCatching { manager.getAppWidgetOptions(id) }.getOrNull()
        val w = o?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)?.takeIf { it > 0 } ?: 320
        val h = o?.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)?.takeIf { it > 0 } ?: 80
        return w.toFloat() to h.toFloat()
    }

    /**
     * The cover across the whole widget: cut to the widget's shape around
     * its middle, then shaded from the left (where the names are) and
     * along the bottom, so white text and buttons read on any cover.
     */
    internal fun backdrop(cover: Bitmap, wDp: Float, hDp: Float, density: Float): Bitmap {
        var w = (wDp * density).toInt().coerceAtLeast(1)
        var h = (hDp * density).toInt().coerceAtLeast(1)
        // Bounded on both sides: RemoteViews refuses bitmaps over a memory limit.
        val shrink = minOf(1f, MAX_BACKDROP_PX / w.toFloat(), MAX_BACKDROP_PX / h.toFloat())
        if (shrink < 1f) {
            w = (w * shrink).toInt().coerceAtLeast(1)
            h = (h * shrink).toInt().coerceAtLeast(1)
        }
        val scaleToPx = w / (wDp * density)
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val radius = CORNER_DP * density * scaleToPx
        val clip = android.graphics.Path().apply { addRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), radius, radius, android.graphics.Path.Direction.CW) }
        canvas.clipPath(clip)
        // Centre-crop the cover (without any black bars) to the widget's shape.
        val area = contentBounds(cover)
        val scale = maxOf(w / area.width().toFloat(), h / area.height().toFloat())
        val sw = w / scale
        val sh = h / scale
        val left = area.left + (area.width() - sw) / 2f
        val top = area.top + (area.height() - sh) / 2f
        canvas.drawBitmap(cover, android.graphics.Rect(left.toInt(), top.toInt(), (left + sw).toInt(), (top + sh).toInt()), RectF(0f, 0f, w.toFloat(), h.toFloat()), Paint(Paint.FILTER_BITMAP_FLAG))
        val shade = Paint()
        shade.shader = android.graphics.LinearGradient(
            0f, 0f, w.toFloat(), 0f,
            intArrayOf(0xD9000000.toInt(), 0x8C000000.toInt(), 0x59000000),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), shade)
        shade.shader = android.graphics.LinearGradient(
            0f, h * 0.4f, 0f, h.toFloat(),
            0x00000000, 0x66000000,
            Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), shade)
        return out
    }

    private fun openAppIntent(context: Context): PendingIntent = PendingIntent.getActivity(
        context,
        0,
        Intent(context, MainActivity::class.java)
            .setAction(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun actionIntent(context: Context, action: String, code: Int): PendingIntent = PendingIntent.getBroadcast(
        context,
        code,
        Intent(context, PlayerWidgetProvider::class.java).setAction(action),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /**
     * The part of [cover] inside any flat bars at its sides or top and
     * bottom (a video thumbnail fitted into a square has them, in black or
     * one plain colour). A bar is a row or column whose pixels are all
     * nearly the same colour. Never trims more than a third from a side.
     */
    internal fun contentBounds(cover: Bitmap): android.graphics.Rect {
        val w = cover.width
        val h = cover.height
        fun flat(x0: Int, y0: Int, x1: Int, y1: Int): Boolean {
            var minR = 255; var minG = 255; var minB = 255
            var maxR = 0; var maxG = 0; var maxB = 0
            val stepX = maxOf(1, (x1 - x0) / 32)
            val stepY = maxOf(1, (y1 - y0) / 32)
            var y = y0
            while (y < y1) {
                var x = x0
                while (x < x1) {
                    val c = cover.getPixel(x, y)
                    val r = (c shr 16) and 0xFF; val g = (c shr 8) and 0xFF; val bl = c and 0xFF
                    minR = minOf(minR, r); maxR = maxOf(maxR, r)
                    minG = minOf(minG, g); maxG = maxOf(maxG, g)
                    minB = minOf(minB, bl); maxB = maxOf(maxB, bl)
                    x += stepX
                }
                y += stepY
            }
            return maxOf(maxR - minR, maxOf(maxG - minG, maxB - minB)) <= FLAT_SPREAD
        }
        var left = 0
        while (left < w / 3 && flat(left, 0, left + 1, h)) left++
        var right = w
        while (right > w * 2 / 3 && flat(right - 1, 0, right, h)) right--
        var top = 0
        while (top < h / 3 && flat(left, top, right, top + 1)) top++
        var bottom = h
        while (bottom > h * 2 / 3 && flat(left, bottom - 1, right, bottom)) bottom--
        // A few pixels more, past the soft edge where the bar meets the picture.
        val pad = maxOf(2, w / 100)
        if (left > 0) left = minOf(left + pad, w / 3)
        if (right < w) right = maxOf(right - pad, w * 2 / 3)
        if (top > 0) top = minOf(top + pad, h / 3)
        if (bottom < h) bottom = maxOf(bottom - pad, h * 2 / 3)
        return android.graphics.Rect(left, top, right, bottom)
    }

    /** Largest colour spread along a row or column that still counts as a flat bar. */
    private const val FLAT_SPREAD = 20

    /** The cover, decoded once; the last one is kept so Play/Pause doesn't reload it. */
    private suspend fun loadCover(context: Context, uri: String): Bitmap? {
        cover?.let { (key, bmp) -> if (key == uri && !bmp.isRecycled) return bmp }
        val bitmap = withContext(Dispatchers.IO) {
            runCatching {
                val request = ImageRequest.Builder(context)
                    .data(uri)
                    .size(COVER_PX)
                    .allowHardware(false)
                    .build()
                val result = context.imageLoader.execute(request) as? SuccessResult ?: return@runCatching null
                // Keep the cover's own shape (a wide video thumbnail stays wide)
                // so the centre-crop in [backdrop] doesn't stretch it.
                val d = result.drawable
                val iw = d.intrinsicWidth
                val ih = d.intrinsicHeight
                if (iw > 0 && ih > 0) {
                    val fit = minOf(1f, COVER_PX / maxOf(iw, ih).toFloat())
                    d.toBitmap((iw * fit).toInt().coerceAtLeast(1), (ih * fit).toInt().coerceAtLeast(1))
                } else {
                    d.toBitmap(COVER_PX, COVER_PX)
                }
            }.getOrNull()
        } ?: return null
        cover = uri to bitmap
        return bitmap
    }
}
