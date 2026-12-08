package com.royals.airescape.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.core.content.res.ResourcesCompat
import com.royals.airescape.R

/**
 * Core 3D Arcade Canvas UI Kit for AirEscape.
 * Provides custom bundled arcade typography (res/font/arcade_bold.ttf),
 * tactile 3D beveled buttons with press compression, 3D panels, top HUD pills,
 * and bottom dock icon buttons. Zero per-frame Paint allocations.
 */
object GameUI {

    var arcadeFont: Typeface = Typeface.DEFAULT_BOLD
        private set

    private var initialized = false

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }
    private val textFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val textStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }
    private val tmpRect = RectF()
    private val glossRect = RectF()

    const val OUTLINE_DARK = 0xFF0A1120.toInt()

    fun init(context: Context) {
        if (initialized) return
        initialized = true
        try {
            arcadeFont = ResourcesCompat.getFont(context, R.font.arcade_bold) ?: Typeface.DEFAULT_BOLD
        } catch (_: Exception) {
            arcadeFont = Typeface.DEFAULT_BOLD
        }
    }

    /**
     * Draws bold arcade text with drop shadow + dark STROKE outline + bright FILL.
     */
    fun drawArcadeText(
        canvas: Canvas,
        text: String,
        x: Float,
        y: Float,
        size: Float,
        fillColor: Int = Color.WHITE,
        outlineColor: Int = OUTLINE_DARK,
        align: Paint.Align = Paint.Align.CENTER,
        outlineWidth: Float = (size * 0.14f).coerceIn(3f, 12f),
        alpha: Int = 255
    ) {
        // Drop shadow
        textFillPaint.typeface = arcadeFont
        textFillPaint.textSize = size
        textFillPaint.textAlign = align
        textFillPaint.color = 0x99000000.toInt()
        textFillPaint.alpha = (alpha * 0.55f).toInt()
        canvas.drawText(text, x, y + size * 0.08f, textFillPaint)

        // Dark stroke outline
        textStrokePaint.typeface = arcadeFont
        textStrokePaint.textSize = size
        textStrokePaint.textAlign = align
        textStrokePaint.strokeWidth = outlineWidth
        textStrokePaint.color = outlineColor
        textStrokePaint.alpha = alpha
        canvas.drawText(text, x, y, textStrokePaint)

        // Vibrant fill
        textFillPaint.color = fillColor
        textFillPaint.alpha = alpha
        canvas.drawText(text, x, y, textFillPaint)
    }

    /**
     * Draws a tactile 3D arcade button with:
     * 1) Darker 3D bottom lip
     * 2) Vertical LinearGradient body
     * 3) Glossy top white highlight strip
     * 4) Crisp rounded border
     * 5) Real press compression shifting the button face down onto its lip when [isPressed] is true.
     */
    fun drawArcadeButton(
        canvas: Canvas,
        rect: RectF,
        text: String,
        topColor: Int,
        bottomColor: Int,
        lipColor: Int,
        isPressed: Boolean = false,
        borderColor: Int = OUTLINE_DARK,
        textColor: Int = Color.WHITE,
        cornerRadius: Float = (rect.height() * 0.28f).coerceIn(14f, 34f),
        lipHeight: Float = (rect.height() * 0.13f).coerceIn(6f, 14f),
        pulseScale: Float = 1f,
        subtitle: String? = null
    ) {
        val pressOffset = if (isPressed) lipHeight * 0.85f else 0f
        val scale = if (isPressed) 0.97f * pulseScale else pulseScale

        canvas.save()
        if (scale != 1f) {
            canvas.scale(scale, scale, rect.centerX(), rect.centerY())
        }

        // Ground shadow
        fillPaint.shader = null
        fillPaint.color = 0x55000000
        tmpRect.set(rect.left + 2f, rect.top + lipHeight + 5f, rect.right - 2f, rect.bottom + lipHeight + 5f)
        canvas.drawRoundRect(tmpRect, cornerRadius, cornerRadius, fillPaint)

        // 3D bottom lip
        fillPaint.color = lipColor
        tmpRect.set(rect.left, rect.top + lipHeight, rect.right, rect.bottom + lipHeight)
        canvas.drawRoundRect(tmpRect, cornerRadius, cornerRadius, fillPaint)

        // Vertical gradient body shifted down when pressed
        tmpRect.set(rect.left, rect.top + pressOffset, rect.right, rect.bottom + pressOffset)
        fillPaint.shader = LinearGradient(
            0f, tmpRect.top, 0f, tmpRect.bottom,
            topColor, bottomColor, Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(tmpRect, cornerRadius, cornerRadius, fillPaint)
        fillPaint.shader = null

        // Glossy top white highlight strip
        fillPaint.color = 0x48FFFFFF
        val inset = (rect.height() * 0.10f).coerceAtLeast(4f)
        glossRect.set(
            tmpRect.left + inset * 1.4f,
            tmpRect.top + inset * 0.55f,
            tmpRect.right - inset * 1.4f,
            tmpRect.top + tmpRect.height() * 0.42f
        )
        canvas.drawRoundRect(glossRect, cornerRadius * 0.7f, cornerRadius * 0.7f, fillPaint)

        // Crisp rounded border
        strokePaint.color = borderColor
        strokePaint.strokeWidth = 3.5f
        canvas.drawRoundRect(tmpRect, cornerRadius, cornerRadius, strokePaint)

        // Auto-fitted outlined label
        val baseSize = if (subtitle != null) (rect.height() * 0.35f).coerceAtMost(56f)
        else (rect.height() * 0.44f).coerceAtMost(64f)
        textFillPaint.typeface = arcadeFont
        textFillPaint.textSize = baseSize
        val maxW = rect.width() * 0.86f
        val measured = textFillPaint.measureText(text)
        val finalSize = if (measured > maxW && measured > 0f) baseSize * (maxW / measured) else baseSize
        textFillPaint.textSize = finalSize

        val centerY = tmpRect.centerY() - if (subtitle != null) rect.height() * 0.11f else 0f
        val textY = centerY - (textFillPaint.descent() + textFillPaint.ascent()) / 2f
        drawArcadeText(canvas, text, tmpRect.centerX(), textY, finalSize, textColor, borderColor)

        if (subtitle != null) {
            val subSize = (rect.height() * 0.19f).coerceIn(15f, 26f)
            val subY = tmpRect.centerY() + rect.height() * 0.25f
            drawArcadeText(canvas, subtitle, tmpRect.centerX(), subY, subSize, 0xFFE2E8F0.toInt(), borderColor, outlineWidth = 3f)
        }

        canvas.restore()
    }

    /**
     * Draws a 3D arcade card/modal panel with bottom lip, dark aviation gradient,
     * glossy top highlight, and glowing accent border.
     */
    fun drawArcadePanel(
        canvas: Canvas,
        rect: RectF,
        accentColor: Int = 0xFF38BDF8.toInt(),
        cornerRadius: Float = 24f,
        topColor: Int = 0xF21A2B4C.toInt(),
        bottomColor: Int = 0xF50B1428.toInt()
    ) {
        val lip = 7f
        fillPaint.shader = null
        fillPaint.color = 0x60000000
        tmpRect.set(rect.left + 2f, rect.top + lip + 5f, rect.right - 2f, rect.bottom + lip + 5f)
        canvas.drawRoundRect(tmpRect, cornerRadius, cornerRadius, fillPaint)

        fillPaint.color = 0xFF060C18.toInt()
        tmpRect.set(rect.left, rect.top + lip, rect.right, rect.bottom + lip)
        canvas.drawRoundRect(tmpRect, cornerRadius, cornerRadius, fillPaint)

        fillPaint.shader = LinearGradient(0f, rect.top, 0f, rect.bottom, topColor, bottomColor, Shader.TileMode.CLAMP)
        canvas.drawRoundRect(rect, cornerRadius, cornerRadius, fillPaint)
        fillPaint.shader = null

        fillPaint.color = 0x1AFFFFFF
        glossRect.set(rect.left + 6f, rect.top + 4f, rect.right - 6f, rect.top + rect.height() * 0.28f)
        canvas.drawRoundRect(glossRect, cornerRadius * 0.8f, cornerRadius * 0.8f, fillPaint)

        strokePaint.color = accentColor
        strokePaint.strokeWidth = 3.2f
        canvas.drawRoundRect(rect, cornerRadius, cornerRadius, strokePaint)
    }

    /**
     * Draws a floating translucent top HUD/currency pill with a circular icon badge and outlined value.
     */
    fun drawTopPill(
        canvas: Canvas,
        rect: RectF,
        icon: String,
        value: String,
        accentColor: Int,
        iconBgColor: Int = accentColor
    ) {
        val r = rect.height() / 2f
        fillPaint.shader = null
        fillPaint.color = 0xCC0A1326.toInt()
        canvas.drawRoundRect(rect, r, r, fillPaint)

        strokePaint.color = accentColor
        strokePaint.strokeWidth = 2.6f
        canvas.drawRoundRect(rect, r, r, strokePaint)

        val badgeR = r * 0.78f
        val bx = rect.left + r
        val by = rect.centerY()
        fillPaint.color = iconBgColor
        canvas.drawCircle(bx, by, badgeR, fillPaint)

        val iconSize = badgeR * 1.12f
        textFillPaint.typeface = arcadeFont
        textFillPaint.textSize = iconSize
        val iconY = by - (textFillPaint.descent() + textFillPaint.ascent()) / 2f
        drawArcadeText(canvas, icon, bx, iconY, iconSize, Color.WHITE, OUTLINE_DARK)

        val valSize = (rect.height() * 0.44f).coerceIn(20f, 38f)
        textFillPaint.textSize = valSize
        val valY = by - (textFillPaint.descent() + textFillPaint.ascent()) / 2f
        drawArcadeText(canvas, value, rect.right - r * 0.50f, valY, valSize, Color.WHITE, OUTLINE_DARK, Paint.Align.RIGHT)
    }

    /**
     * Draws a sleek 3D bottom dock icon button (icon + compact label) with press shift.
     */
    fun drawDockIcon(
        canvas: Canvas,
        rect: RectF,
        icon: String,
        label: String,
        topColor: Int,
        bottomColor: Int,
        lipColor: Int,
        isPressed: Boolean = false
    ) {
        val lip = 7f
        val r = (rect.width() * 0.24f).coerceIn(14f, 24f)
        val offsetY = if (isPressed) lip * 0.85f else 0f

        fillPaint.shader = null
        fillPaint.color = lipColor
        tmpRect.set(rect.left, rect.top + lip, rect.right, rect.bottom + lip)
        canvas.drawRoundRect(tmpRect, r, r, fillPaint)

        tmpRect.set(rect.left, rect.top + offsetY, rect.right, rect.bottom + offsetY)
        fillPaint.shader = LinearGradient(0f, tmpRect.top, 0f, tmpRect.bottom, topColor, bottomColor, Shader.TileMode.CLAMP)
        canvas.drawRoundRect(tmpRect, r, r, fillPaint)
        fillPaint.shader = null

        fillPaint.color = 0x3DFFFFFF
        glossRect.set(tmpRect.left + 5f, tmpRect.top + 4f, tmpRect.right - 5f, tmpRect.top + tmpRect.height() * 0.42f)
        canvas.drawRoundRect(glossRect, r * 0.7f, r * 0.7f, fillPaint)

        strokePaint.color = OUTLINE_DARK
        strokePaint.strokeWidth = 3f
        canvas.drawRoundRect(tmpRect, r, r, strokePaint)

        val iconSize = (rect.height() * 0.40f).coerceIn(24f, 44f)
        drawArcadeText(canvas, icon, tmpRect.centerX(), tmpRect.centerY() + iconSize * 0.08f, iconSize, Color.WHITE, OUTLINE_DARK)

        val lblSize = (rect.height() * 0.18f).coerceIn(13f, 21f)
        drawArcadeText(canvas, label, tmpRect.centerX(), tmpRect.bottom - lblSize * 0.55f, lblSize, Color.WHITE, OUTLINE_DARK, outlineWidth = 3f)
    }
}
