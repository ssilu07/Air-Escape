package com.royals.airescape.ui

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface

/** Shared look of every screen: colours, type and the small set of drawing blocks they are built from. */
object Ui {
    // Colours
    val INK = 0xFF0A1220.toInt()
    val CARD = 0xD9141C28.toInt()
    val CARD_SOFT = 0xA6141C28.toInt()
    val LINE = 0x24FFFFFF
    val TEXT = 0xFFFFFFFF.toInt()
    val MUTED = 0xFFB4C4D8.toInt()
    val SKY = 0xFF55B4EE.toInt()
    val GOLD = 0xFFF6BD4B.toInt()
    val GREEN = 0xFF4CCB88.toInt()
    val RED = 0xFFFF5566.toInt()
    val ORANGE = 0xFFFF9340.toInt()

    val BOLD: Typeface = Typeface.create("sans-serif", Typeface.BOLD)
    private val BOLD_ITALIC: Typeface = Typeface.create("sans-serif", Typeface.BOLD_ITALIC)
    val MEDIUM: Typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val type = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shade = Paint()
    private val tmp = RectF()

    fun alpha(color: Int, a: Float): Int = (color and 0xFFFFFF) or (((color ushr 24) * a.coerceIn(0f, 1f)).toInt() shl 24)

    fun box(c: Canvas, r: RectF, color: Int, radius: Float) {
        fill.color = color
        c.drawRoundRect(r, radius, radius, fill)
    }

    private val grad = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ramps = HashMap<Long, LinearGradient>()
    private val place = Matrix()

    /** Sets [grad] to run from [from] at [y0] to [to] at [y1]. Gradients are kept, only their position changes. */
    private fun ramp(from: Int, to: Int, y0: Float, y1: Float) {
        val key = (from.toLong() shl 32) or (to.toLong() and 0xFFFFFFFFL)
        if (ramps.size > 160) ramps.clear()
        val g = ramps.getOrPut(key) { LinearGradient(0f, 0f, 0f, 1f, from, to, Shader.TileMode.CLAMP) }
        place.setScale(1f, y1 - y0); place.postTranslate(0f, y0)
        g.setLocalMatrix(place)
        grad.shader = g
    }

    /** Colour moved toward white (positive) or black (negative), keeping its transparency. */
    fun tone(color: Int, k: Float): Int {
        val to = if (k > 0f) 255 else 0; val t = kotlin.math.abs(k)
        fun ch(s: Int) = ((color shr s) and 255).let { (it + (to - it) * t).toInt() } shl s
        return (color and (0xFF shl 24)) or ch(16) or ch(8) or ch(0)
    }

    /** Soft drop shadow built from a few wide, faint layers. */
    private fun shadow(c: Canvas, r: RectF, radius: Float, u: Float, strength: Float) {
        for (i in 1..4) {
            val g = u * 0.75f * i
            tmp.set(r.left - g * 0.6f, r.top + g * 0.3f, r.right + g * 0.6f, r.bottom + g * 1.3f)
            fill.color = alpha(0x1A000000, strength)
            c.drawRoundRect(tmp, radius + g, radius + g, fill)
        }
    }

    /** Rounded surface lit from above, with a fine highlight along its upper rim. */
    fun surface(c: Canvas, r: RectF, color: Int, radius: Float, u: Float, raised: Boolean = true) {
        val a = (color ushr 24) / 255f
        if (raised) shadow(c, r, radius, u, a)
        ramp(tone(color, 0.13f), tone(color, -0.20f), r.top, r.bottom)
        c.drawRoundRect(r, radius, radius, grad)
        ramp(alpha(0x8CFFFFFF.toInt(), a), alpha(0x0AFFFFFF, a), r.top, r.top + r.height() * 0.7f)
        grad.style = Paint.Style.STROKE; grad.strokeWidth = u * 0.28f
        val h = u * 0.14f
        tmp.set(r.left + h, r.top + h, r.right - h, r.bottom - h)
        c.drawRoundRect(tmp, radius, radius, grad)
        grad.style = Paint.Style.FILL
    }

    /** Round version of [surface]. */
    fun orb(c: Canvas, x: Float, y: Float, radius: Float, color: Int, u: Float) =
        surface(c, RectF(x - radius, y - radius, x + radius, y + radius), color, radius, u)

    /** Large wordmark with a brushed metal fade. */
    fun wordmark(c: Canvas, s: String, x: Float, y: Float, size: Float, maxWidth: Float) {
        grad.typeface = BOLD_ITALIC; grad.textAlign = Paint.Align.CENTER; grad.letterSpacing = 0.05f
        grad.textSize = size
        val w = grad.measureText(s)
        if (w > maxWidth) grad.textSize = size * maxWidth / w
        val base = y - (grad.descent() + grad.ascent()) / 2f
        grad.shader = null
        for (i in 3 downTo 1) { grad.color = 0x38000A18; c.drawText(s, x, base + grad.textSize * 0.03f * i, grad) }
        grad.color = 0xFF000000.toInt()
        ramp(0xFFFFFFFF.toInt(), 0xFFA9BED2.toInt(), base - grad.textSize * 0.72f, base)
        c.drawText(s, x, base, grad)
    }

    fun outline(c: Canvas, r: RectF, color: Int, radius: Float, width: Float) {
        stroke.color = color; stroke.strokeWidth = width
        c.drawRoundRect(r, radius, radius, stroke)
    }

    fun card(c: Canvas, r: RectF, u: Float, color: Int = CARD, border: Int = LINE) {
        surface(c, r, color, u * 6f, u)
        if (border != LINE) outline(c, r, border, u * 6f, u * 0.3f)
    }

    fun circle(c: Canvas, x: Float, y: Float, radius: Float, color: Int) {
        fill.color = color
        c.drawCircle(x, y, radius, fill)
    }

    fun ring(c: Canvas, x: Float, y: Float, radius: Float, color: Int, width: Float) {
        stroke.color = color; stroke.strokeWidth = width
        c.drawCircle(x, y, radius, stroke)
    }

    fun arc(c: Canvas, x: Float, y: Float, radius: Float, from: Float, sweep: Float, color: Int, width: Float) {
        stroke.color = color; stroke.strokeWidth = width; stroke.strokeCap = Paint.Cap.ROUND
        tmp.set(x - radius, y - radius, x + radius, y + radius)
        c.drawArc(tmp, from, sweep, false, stroke)
        stroke.strokeCap = Paint.Cap.BUTT
    }

    /** Text centred vertically on [y]; shrinks to [maxWidth] instead of overflowing. */
    fun text(
        c: Canvas, s: String, x: Float, y: Float, size: Float, color: Int = TEXT,
        align: Paint.Align = Paint.Align.LEFT, bold: Boolean = true, maxWidth: Float = 0f, shadow: Boolean = false
    ): Float {
        type.typeface = if (bold) BOLD else MEDIUM
        type.textSize = size
        type.textAlign = align
        var w = type.measureText(s)
        if (maxWidth > 0f && w > maxWidth) {
            type.textSize = size * maxWidth / w
            w = maxWidth
        }
        val base = y - (type.descent() + type.ascent()) / 2f
        if (shadow) {
            type.color = alpha(0xB0000814.toInt(), (color ushr 24) / 255f)
            c.drawText(s, x, base + type.textSize * 0.07f, type)
        }
        type.color = color
        c.drawText(s, x, base, type)
        return w
    }

    fun measure(s: String, size: Float, bold: Boolean = true): Float {
        type.typeface = if (bold) BOLD else MEDIUM
        type.textSize = size
        return type.measureText(s)
    }

    /** Wrapped paragraph; returns the y just below the last line. */
    fun paragraph(c: Canvas, s: String, x: Float, top: Float, width: Float, size: Float, color: Int, align: Paint.Align = Paint.Align.LEFT): Float {
        val lineH = size * 1.4f
        var y = top + lineH / 2f
        var line = ""
        for (word in s.split(' ')) {
            val next = if (line.isEmpty()) word else "$line $word"
            if (line.isNotEmpty() && measure(next, size, false) > width) {
                text(c, line, x, y, size, color, align, false)
                y += lineH
                line = word
            } else line = next
        }
        text(c, line, x, y, size, color, align, false)
        return y + lineH / 2f
    }

    fun bar(c: Canvas, r: RectF, fraction: Float, color: Int, track: Int = 0x40FFFFFF) {
        val rad = r.height() / 2f
        box(c, r, track, rad)
        if (fraction > 0f) {
            tmp.set(r.left, r.top, r.left + maxOf(r.height(), r.width() * fraction.coerceAtMost(1f)), r.bottom)
            ramp(tone(color, 0.28f), tone(color, -0.12f), r.top, r.bottom)
            c.drawRoundRect(tmp, rad, rad, grad)
        }
    }

    /** Darkens the top and bottom of the 3D view so text on it stays readable. */
    fun scrim(c: Canvas, w: Float, top: Float, bottom: Float, fromAlpha: Int, toAlpha: Int) {
        shade.shader = LinearGradient(0f, top, 0f, bottom, (fromAlpha shl 24) or 0x050B16, (toAlpha shl 24) or 0x050B16, Shader.TileMode.CLAMP)
        c.drawRect(0f, top, w, bottom, shade)
    }

    fun number(n: Int): String = java.text.NumberFormat.getIntegerInstance(java.util.Locale.US).format(n)
    fun clock(seconds: Int): String = String.format(java.util.Locale.US, "%d:%02d", seconds / 60, seconds % 60)
    fun rupees(coins: Int): String = "\u20B9" + String.format(java.util.Locale.US, "%.2f", coins / com.royals.airescape.data.Constants.COINS_PER_RUPEE.toFloat())
}
