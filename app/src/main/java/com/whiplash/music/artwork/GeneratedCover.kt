// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.artwork

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.util.LruCache
import kotlin.math.cos
import kotlin.math.sin

/**
 * How generated covers look (Settings › Appearance › Covers for songs
 * without art). [shuffle] is mixed into every seed, so changing it gives
 * every song a new cover while each still stays the same everywhere.
 */
data class CoverConfig(val style: Style = Style.VIVID, val shuffle: Int = 0) {
    enum class Style(val label: String) {
        VIVID("Vivid"),
        PASTEL("Pastel"),
        MOODY("Moody"),
        PLAIN("Plain"),
    }
}

/**
 * The look of a generated cover for a song with no artwork of its own.
 *
 * Worked out from a seed (the song's artwork link, or its name), so the same
 * song always gets the same cover: in lists, in the player and on the lock
 * screen. Pure data, so it can be tested without Android.
 */
data class CoverStyle(
    /** Three colours (ARGB) from one of [CoverStyle.PALETTES], adjusted for the [CoverConfig.Style]. */
    val colors: IntArray,
    /** Angle of the base gradient, in degrees. */
    val angleDeg: Float,
    /** Soft colour glows laid over the base: centre (0..1), radius (fraction of the side), colour index. */
    val glows: List<Glow>,
    /** The note's colour (ARGB): white on most, dark on pastel. */
    val noteColor: Int = 0xEBFFFFFF.toInt(),
) {
    data class Glow(val x: Float, val y: Float, val radius: Float, val colorIndex: Int)

    override fun equals(other: Any?): Boolean =
        other is CoverStyle && colors.contentEquals(other.colors) && angleDeg == other.angleDeg &&
            glows == other.glows && noteColor == other.noteColor

    override fun hashCode(): Int = ((colors.contentHashCode() * 31 + angleDeg.hashCode()) * 31 + glows.hashCode()) * 31 + noteColor

    companion object {
        /** Hand-picked, colourful palettes that read well under white text and icons. */
        val PALETTES: List<IntArray> = listOf(
            intArrayOf(0xFFFF6B6B.toInt(), 0xFFFFB86B.toInt(), 0xFF7B5CFF.toInt()), // sunset
            intArrayOf(0xFF00C9A7.toInt(), 0xFF0081CF.toInt(), 0xFF845EC2.toInt()), // lagoon
            intArrayOf(0xFFFF5E9C.toInt(), 0xFFB45CFF.toInt(), 0xFF3D5AFE.toInt()), // neon
            intArrayOf(0xFF43E97B.toInt(), 0xFF38F9D7.toInt(), 0xFF2B6CB0.toInt()), // mint
            intArrayOf(0xFFF7971E.toInt(), 0xFFFF4E50.toInt(), 0xFF8E2DE2.toInt()), // ember
            intArrayOf(0xFF4FACFE.toInt(), 0xFF00F2FE.toInt(), 0xFF6A11CB.toInt()), // sky
            intArrayOf(0xFFFBC2EB.toInt(), 0xFFA18CD1.toInt(), 0xFF5B4B8A.toInt()), // lilac
            intArrayOf(0xFFFFD86F.toInt(), 0xFFFC6262.toInt(), 0xFF3A1C71.toInt()), // golden hour
            intArrayOf(0xFF30CFD0.toInt(), 0xFF330867.toInt(), 0xFFE94BA8.toInt()), // midnight
            intArrayOf(0xFF96E6A1.toInt(), 0xFF2E9E8F.toInt(), 0xFF1E3C72.toInt()), // forest
            intArrayOf(0xFFFF9A8B.toInt(), 0xFFFF6A88.toInt(), 0xFF6B48FF.toInt()), // coral
            intArrayOf(0xFF8EC5FC.toInt(), 0xFFE0C3FC.toInt(), 0xFF5E60CE.toInt()), // haze
        )

        fun forSeed(seed: String, config: CoverConfig = CoverConfig()): CoverStyle {
            val rnd = java.util.Random(fnv1a(if (config.shuffle == 0) seed else "${config.shuffle}|$seed"))
            val base = PALETTES[rnd.nextInt(PALETTES.size)]
            val angle = rnd.nextInt(360).toFloat()
            val glows = List(3) { i ->
                Glow(
                    x = 0.1f + rnd.nextFloat() * 0.8f,
                    y = 0.1f + rnd.nextFloat() * 0.8f,
                    radius = 0.45f + rnd.nextFloat() * 0.35f,
                    colorIndex = (i + rnd.nextInt(3)) % 3,
                )
            }
            val colors = when (config.style) {
                CoverConfig.Style.VIVID -> base
                CoverConfig.Style.PASTEL -> IntArray(3) { mix(base[it], 0xFFFFFFFF.toInt(), 0.5f) }
                CoverConfig.Style.MOODY -> IntArray(3) { mix(base[it], 0xFF0A0A12.toInt(), 0.55f) }
                CoverConfig.Style.PLAIN -> intArrayOf(0xFF3A3A40.toInt(), 0xFF26262B.toInt(), 0xFF303036.toInt())
            }
            val note = when (config.style) {
                CoverConfig.Style.PASTEL -> 0x8C1A1A24.toInt()
                CoverConfig.Style.PLAIN -> 0x80FFFFFF.toInt()
                else -> 0xEBFFFFFF.toInt()
            }
            return CoverStyle(colors, angle, glows, note)
        }

        /** [a] moved [t] of the way to [b], per channel, fully opaque. */
        internal fun mix(a: Int, b: Int, t: Float): Int {
            fun ch(c: Int, shift: Int) = (c shr shift) and 0xFF
            fun lerp(shift: Int) = (ch(a, shift) + (ch(b, shift) - ch(a, shift)) * t).toInt().coerceIn(0, 255)
            return (0xFF shl 24) or (lerp(16) shl 16) or (lerp(8) shl 8) or lerp(0)
        }

        /** Stable 64-bit hash, the same on every device and run (unlike String.hashCode's spread). */
        internal fun fnv1a(s: String): Long {
            var h = -0x340d631b7bdddcdbL
            for (ch in s) {
                h = h xor ch.code.toLong()
                h *= 0x100000001b3L
            }
            return h
        }
    }
}

/**
 * Draws [CoverStyle]s as bitmaps: a soft colour mesh with a white music
 * note, in the spirit of other players' placeholders but colourful, so a
 * song without artwork never shows an empty dark square.
 */
object GeneratedCover {

    /** The current look, from Settings; the app's screens redraw when it changes. */
    val config = kotlinx.coroutines.flow.MutableStateFlow(CoverConfig())

    private val cache = object : LruCache<String, Bitmap>(8 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    /**
     * A [sizePx] square cover for [seed] as a bitmap, for places that need
     * one (the notification and lock screen). Cached, safe from any thread.
     * The app's own screens don't use this: they call [drawInto] straight
     * onto the screen's canvas, so nothing is decoded or allocated.
     */
    fun render(seed: String, sizePx: Int): Bitmap {
        val size = sizePx.coerceIn(16, 1024)
        val cfg = config.value
        val key = "$size:${cfg.style}:${cfg.shuffle}:$seed"
        cache.get(key)?.let { return it }
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        drawInto(Canvas(bmp), CoverStyle.forSeed(seed, cfg), size.toFloat(), size.toFloat())
        cache.put(key, bmp)
        return bmp
    }

    /** Paints [style] filling a [w]×[h] area of [c] from its origin. A handful of gradient fills, well under a millisecond. */
    fun drawInto(c: Canvas, style: CoverStyle, w: Float, h: Float) {
        // Nothing to draw at zero size (mid-animation), and a 0 radius gradient throws.
        if (w <= 0f || h <= 0f) return
        // Laid out on the square of the longer side, centred, so it isn't stretched.
        val s = maxOf(w, h)
        c.save()
        c.clipRect(0f, 0f, w, h)
        c.translate((w - s) / 2f, (h - s) / 2f)
        drawSquare(c, style, s)
        c.restore()
    }

    private fun drawSquare(c: Canvas, style: CoverStyle, s: Float) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        // Base: a diagonal gradient between the first two colours.
        val a = Math.toRadians(style.angleDeg.toDouble())
        val dx = (cos(a) * s / 2).toFloat()
        val dy = (sin(a) * s / 2).toFloat()
        paint.shader = LinearGradient(s / 2 - dx, s / 2 - dy, s / 2 + dx, s / 2 + dy, style.colors[0], style.colors[1], Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, s, s, paint)

        // Glows: soft radial blobs that give it depth instead of a flat fade.
        for (g in style.glows) {
            val col = style.colors[g.colorIndex]
            paint.shader = RadialGradient(
                g.x * s, g.y * s, g.radius * s,
                intArrayOf(withAlpha(col, 0.85f), withAlpha(col, 0.35f), withAlpha(col, 0f)),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP,
            )
            c.drawRect(0f, 0f, s, s, paint)
        }

        // A gentle sheen from the top left and a darker bottom, like a lit surface.
        paint.shader = RadialGradient(s * 0.2f, s * 0.15f, s * 0.7f, 0x38FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, s, s, paint)
        paint.shader = LinearGradient(0f, s * 0.55f, 0f, s, 0x00000000, 0x40000000, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, s, s, paint)
        paint.shader = null

        // The note: one smooth outline, scaled from a cached master shape.
        val h = s * 0.40f
        val m = android.graphics.Matrix().apply {
            setScale(h / NOTE_UNITS, h / NOTE_UNITS)
            postTranslate(s / 2 - h * NOTE_CENTRE_X, s / 2 - h * 0.5f)
        }
        val note = Path()
        NOTE.transform(m, note)
        paint.color = style.noteColor
        paint.isDither = true
        c.drawPath(note, paint)
    }

    private const val NOTE_UNITS = 1000f

    /** The note's optical centre across its width, as a fraction of its height. */
    private const val NOTE_CENTRE_X = 0.47f

    /**
     * An eighth note [NOTE_UNITS] tall, as a single outline: the head, stem
     * and flag are merged with [Path.op], so there are no seams, steps or
     * overlapping edges for the anti-aliasing to show.
     */
    private val NOTE: Path by lazy {
        val u = NOTE_UNITS
        fun x(f: Float) = f * u
        fun y(f: Float) = f * u
        // Head: a tilted oval.
        val rx = 0.23f
        val ry = 0.145f
        val hx = 0.39f
        val hy = 0.845f
        val tilt = Math.toRadians(-24.0)
        val head = Path().apply {
            addOval(RectF(x(hx - rx), y(hy - ry), x(hx + rx), y(hy + ry)), Path.Direction.CW)
            transform(android.graphics.Matrix().apply { setRotate(Math.toDegrees(tilt).toFloat(), x(hx), y(hy)) })
        }
        // The head's rightmost point, where its edge runs straight up and down.
        // The stem's right side ends exactly there, so it flows into the head
        // with no corner or bump.
        val t = kotlin.math.atan2(-ry * sin(tilt), rx * cos(tilt))
        val stemR = (hx + rx * cos(t) * cos(tilt) - ry * sin(t) * sin(tilt)).toFloat()
        val joinY = (hy + rx * cos(t) * sin(tilt) + ry * sin(t) * cos(tilt)).toFloat()
        val stemL = stemR - 0.10f
        // Stem: rounded at the top, square at the bottom where it sits inside the head.
        val r = x(0.05f)
        val stem = Path().apply {
            addRoundRect(
                RectF(x(stemL), y(0.02f), x(stemR), y(joinY)),
                floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f),
                Path.Direction.CW,
            )
        }
        // Flag: sweeps out from the top of the stem and tapers to a soft tip.
        val flag = Path().apply {
            moveTo(x(stemL), y(0.06f))
            cubicTo(x(stemL), y(0.00f), x(stemR + 0.02f), y(0.00f), x(stemR + 0.04f), y(0.06f))
            cubicTo(x(0.70f), y(0.20f), x(0.96f), y(0.26f), x(0.90f), y(0.58f))
            cubicTo(x(0.89f), y(0.62f), x(0.85f), y(0.62f), x(0.85f), y(0.58f))
            cubicTo(x(0.86f), y(0.42f), x(0.74f), y(0.36f), x(stemR), y(0.34f))
            lineTo(x(stemL), y(0.34f))
            close()
        }
        Path().apply {
            op(head, stem, Path.Op.UNION)
            op(flag, Path.Op.UNION)
        }
    }

    private fun withAlpha(color: Int, alpha: Float): Int =
        ((alpha * 255).toInt().coerceIn(0, 255) shl 24) or (color and 0x00FFFFFF)
}
