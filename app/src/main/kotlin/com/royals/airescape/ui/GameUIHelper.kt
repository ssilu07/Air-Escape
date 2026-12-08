package com.royals.airescape.ui

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.view.MotionEvent
import com.royals.airescape.data.ThemeConfig
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Interactive press & spring-bounce state for a tactile 3D Canvas button.
 */
class ArcadeButtonState {
    var isPressed: Boolean = false
    var pressProgress: Float = 0f   // 0 = raised, 1 = compressed onto lip
    var scale: Float = 1f           // spring overshoot scale on release
    private var bounceVel: Float = 0f

    fun update(dt: Float) {
        val targetPress = if (isPressed) 1f else 0f
        pressProgress += (targetPress - pressProgress) * (dt * 22f).coerceAtMost(1f)

        val targetScale = if (isPressed) 0.96f else 1f
        val stiffness = 240f
        val damping = 16f
        val force = (targetScale - scale) * stiffness
        bounceVel += force * dt
        bounceVel *= (1f - damping * dt).coerceAtLeast(0f)
        scale += bounceVel * dt
    }

    fun handleTouch(event: MotionEvent, rect: RectF): Boolean {
        val x = event.x
        val y = event.y
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (rect.contains(x, y)) {
                    isPressed = true
                    return false
                }
            }
            MotionEvent.ACTION_MOVE -> {
                if (isPressed && !rect.contains(x, y)) {
                    isPressed = false
                }
            }
            MotionEvent.ACTION_UP -> {
                val wasPressed = isPressed
                isPressed = false
                if (wasPressed && rect.contains(x, y)) {
                    bounceVel = 2.6f // Juicy release spring pop!
                    return true
                }
            }
            MotionEvent.ACTION_CANCEL -> {
                isPressed = false
            }
        }
        return false
    }
}

/**
 * Reusable celebration confetti burst for LevelCompleteScreen & GameOverScreen (new high score).
 */
class ConfettiSystem {
    private data class Piece(
        var x: Float,
        var y: Float,
        var vx: Float,
        var vy: Float,
        var size: Float,
        var angle: Float,
        var spin: Float,
        var color: Int,
        var life: Float
    )

    private val pieces = mutableListOf<Piece>()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val colors = intArrayOf(
        0xFFFFD700.toInt(), 0xFF00E676.toInt(), 0xFF00E5FF.toInt(),
        0xFFFF4081.toInt(), 0xFFFF9100.toInt(), 0xFFB388FF.toInt()
    )

    fun burst(cx: Float, cy: Float, count: Int = 55) {
        pieces.clear()
        for (i in 0 until count) {
            val angle = Random.nextFloat() * (Math.PI * 2.0).toFloat()
            val speed = 180f + Random.nextFloat() * 520f
            pieces.add(
                Piece(
                    x = cx + (Random.nextFloat() - 0.5f) * 60f,
                    y = cy + (Random.nextFloat() - 0.5f) * 40f,
                    vx = cos(angle) * speed,
                    vy = sin(angle) * speed - 260f,
                    size = 9f + Random.nextFloat() * 11f,
                    angle = Random.nextFloat() * 360f,
                    spin = (Random.nextFloat() - 0.5f) * 420f,
                    color = colors[i % colors.size],
                    life = 2.4f + Random.nextFloat() * 1.4f
                )
            )
        }
    }

    fun update(dt: Float) {
        val iter = pieces.iterator()
        while (iter.hasNext()) {
            val p = iter.next()
            p.life -= dt
            if (p.life <= 0f) {
                iter.remove()
                continue
            }
            p.vy += 640f * dt
            p.vx *= (1f - 0.6f * dt).coerceAtLeast(0.5f)
            p.x += p.vx * dt
            p.y += p.vy * dt
            p.angle += p.spin * dt
        }
    }

    fun render(canvas: Canvas) {
        for (p in pieces) {
            paint.color = p.color
            paint.alpha = ((p.life / 1.2f).coerceIn(0f, 1f) * 255).toInt()
            canvas.save()
            canvas.translate(p.x, p.y)
            canvas.rotate(p.angle)
            canvas.drawRect(-p.size * 0.5f, -p.size * 0.28f, p.size * 0.5f, p.size * 0.28f, paint)
            canvas.restore()
        }
    }
}

/**
 * Shared Play-Store-grade 3D Arcade Canvas UI renderer.
 * Zero per-frame Paint allocations; reuses all Paint & RectF instances.
 */
object GameUIHelper {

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
    private val tmpPath = Path()

    // ── Outlined Arcade Typography ───────────────────────────────────

    fun drawOutlinedText(
        canvas: Canvas,
        text: String,
        x: Float,
        y: Float,
        size: Float,
        fillColor: Int = UITheme.TEXT_WHITE,
        outlineColor: Int = UITheme.OUTLINE_DARK,
        align: Paint.Align = Paint.Align.CENTER,
        useDisplayFont: Boolean = true,
        outlineWidth: Float = (size * 0.14f).coerceIn(3f, 12f),
        alpha: Int = 255
    ) {
        val tf: Typeface = if (useDisplayFont) UITheme.displayFont else UITheme.bodyFont

        // 1. Subtle drop shadow
        textFillPaint.typeface = tf
        textFillPaint.textSize = size
        textFillPaint.textAlign = align
        textFillPaint.color = 0x99000000.toInt()
        textFillPaint.alpha = (alpha * 0.55f).toInt()
        canvas.drawText(text, x, y + size * 0.08f, textFillPaint)

        // 2. Crisp dark outline
        textStrokePaint.typeface = tf
        textStrokePaint.textSize = size
        textStrokePaint.textAlign = align
        textStrokePaint.strokeWidth = outlineWidth
        textStrokePaint.color = outlineColor
        textStrokePaint.alpha = alpha
        canvas.drawText(text, x, y, textStrokePaint)

        // 3. Vibrant fill
        textFillPaint.color = fillColor
        textFillPaint.alpha = alpha
        canvas.drawText(text, x, y, textFillPaint)
    }

    // ── Tactile 3D Arcade Button ─────────────────────────────────────

    fun draw3DButton(
        canvas: Canvas,
        rect: RectF,
        text: String,
        style: UITheme.ButtonStyle,
        state: ArcadeButtonState? = null,
        cornerRadius: Float = (rect.height() * 0.28f).coerceIn(14f, 32f),
        lipHeight: Float = (rect.height() * 0.13f).coerceIn(6f, 14f),
        pulseScale: Float = 1f,
        subtitle: String? = null
    ) {
        val press = state?.pressProgress ?: 0f
        val scale = (state?.scale ?: 1f) * pulseScale
        val pressOffsetY = press * lipHeight * 0.85f

        canvas.save()
        if (scale != 1f) {
            canvas.scale(scale, scale, rect.centerX(), rect.centerY())
        }

        // 1. Soft ground shadow
        fillPaint.shader = null
        fillPaint.color = 0x55000000
        tmpRect.set(rect.left + 2f, rect.top + lipHeight + 5f, rect.right - 2f, rect.bottom + lipHeight + 5f)
        canvas.drawRoundRect(tmpRect, cornerRadius, cornerRadius, fillPaint)

        // 2. Darker 3D bottom lip
        fillPaint.color = style.lipColor
        tmpRect.set(rect.left, rect.top + lipHeight, rect.right, rect.bottom + lipHeight)
        canvas.drawRoundRect(tmpRect, cornerRadius, cornerRadius, fillPaint)

        // 3. Main gradient face (shifts down on press)
        tmpRect.set(rect.left, rect.top + pressOffsetY, rect.right, rect.bottom + pressOffsetY)
        fillPaint.shader = LinearGradient(
            0f, tmpRect.top, 0f, tmpRect.bottom,
            style.topColor, style.bottomColor, Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(tmpRect, cornerRadius, cornerRadius, fillPaint)
        fillPaint.shader = null

        // 4. Glossy top inner-highlight
        fillPaint.color = 0x48FFFFFF
        val glossInset = (rect.height() * 0.10f).coerceAtLeast(4f)
        val glossRect = RectF(
            tmpRect.left + glossInset * 1.4f,
            tmpRect.top + glossInset * 0.6f,
            tmpRect.right - glossInset * 1.4f,
            tmpRect.top + tmpRect.height() * 0.44f
        )
        canvas.drawRoundRect(glossRect, cornerRadius * 0.7f, cornerRadius * 0.7f, fillPaint)

        // 5. Crisp arcade border
        strokePaint.color = style.borderColor
        strokePaint.strokeWidth = 3.5f
        canvas.drawRoundRect(tmpRect, cornerRadius, cornerRadius, strokePaint)

        // 6. Outlined label (auto-shrinks to fit cleanly)
        val baseSize = if (subtitle != null) (rect.height() * 0.34f).coerceAtMost(54f)
        else (rect.height() * 0.44f).coerceAtMost(62f)
        textFillPaint.typeface = UITheme.displayFont
        textFillPaint.textSize = baseSize
        val maxW = rect.width() * 0.88f
        val measured = textFillPaint.measureText(text)
        val finalSize = if (measured > maxW && measured > 0f) baseSize * (maxW / measured) else baseSize
        textFillPaint.textSize = finalSize

        val centerY = tmpRect.centerY() - if (subtitle != null) rect.height() * 0.11f else 0f
        val textY = centerY - (textFillPaint.descent() + textFillPaint.ascent()) / 2f
        drawOutlinedText(
            canvas, text, tmpRect.centerX(), textY, finalSize,
            fillColor = style.textColor,
            outlineColor = style.borderColor,
            align = Paint.Align.CENTER,
            useDisplayFont = true
        )

        if (subtitle != null) {
            val subSize = (rect.height() * 0.20f).coerceIn(16f, 26f)
            val subY = tmpRect.centerY() + rect.height() * 0.24f
            drawOutlinedText(
                canvas, subtitle, tmpRect.centerX(), subY, subSize,
                fillColor = 0xFFE2E8F0.toInt(),
                outlineColor = style.borderColor,
                align = Paint.Align.CENTER,
                useDisplayFont = false,
                outlineWidth = 3f
            )
        }

        canvas.restore()
    }

    // ── Premium 3D Card / Modal Panel ────────────────────────────────

    fun drawPremiumCard(
        canvas: Canvas,
        rect: RectF,
        accentColor: Int = UITheme.CARD_BORDER,
        cornerRadius: Float = 26f,
        topColor: Int = UITheme.CARD_TOP,
        bottomColor: Int = UITheme.CARD_BOTTOM
    ) {
        val lip = 8f
        // Drop shadow
        fillPaint.shader = null
        fillPaint.color = 0x66000000
        tmpRect.set(rect.left + 2f, rect.top + lip + 6f, rect.right - 2f, rect.bottom + lip + 6f)
        canvas.drawRoundRect(tmpRect, cornerRadius, cornerRadius, fillPaint)

        // 3D bottom lip
        fillPaint.color = UITheme.CARD_LIP
        tmpRect.set(rect.left, rect.top + lip, rect.right, rect.bottom + lip)
        canvas.drawRoundRect(tmpRect, cornerRadius, cornerRadius, fillPaint)

        // Gradient body
        fillPaint.shader = LinearGradient(
            0f, rect.top, 0f, rect.bottom, topColor, bottomColor, Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(rect, cornerRadius, cornerRadius, fillPaint)
        fillPaint.shader = null

        // Subtle top gloss
        fillPaint.color = 0x1AFFFFFF
        tmpRect.set(rect.left + 6f, rect.top + 4f, rect.right - 6f, rect.top + rect.height() * 0.28f)
        canvas.drawRoundRect(tmpRect, cornerRadius * 0.8f, cornerRadius * 0.8f, fillPaint)

        // Crisp accent border
        strokePaint.color = accentColor
        strokePaint.strokeWidth = 3.2f
        strokePaint.alpha = 230
        canvas.drawRoundRect(rect, cornerRadius, cornerRadius, strokePaint)
    }

    // ── Floating Currency / Stat Pill ────────────────────────────────

    fun drawCurrencyPill(
        canvas: Canvas,
        rect: RectF,
        iconSymbol: String,
        valueText: String,
        accentColor: Int,
        iconBgColor: Int = accentColor
    ) {
        val r = rect.height() / 2f
        // Pill dark glass background
        fillPaint.shader = null
        fillPaint.color = UITheme.PILL_BG
        canvas.drawRoundRect(rect, r, r, fillPaint)

        // Accent border
        strokePaint.color = accentColor
        strokePaint.strokeWidth = 2.6f
        strokePaint.alpha = 210
        canvas.drawRoundRect(rect, r, r, strokePaint)

        // Left circular icon badge
        val badgeR = r * 0.78f
        val bx = rect.left + r
        val by = rect.centerY()
        fillPaint.color = iconBgColor
        canvas.drawCircle(bx, by, badgeR, fillPaint)

        val iconSize = badgeR * 1.15f
        textFillPaint.typeface = UITheme.displayFont
        textFillPaint.textSize = iconSize
        val iconY = by - (textFillPaint.descent() + textFillPaint.ascent()) / 2f
        drawOutlinedText(canvas, iconSymbol, bx, iconY, iconSize, UITheme.TEXT_WHITE, UITheme.OUTLINE_DARK)

        // Value text
        val valSize = (rect.height() * 0.46f).coerceIn(22f, 40f)
        textFillPaint.typeface = UITheme.displayFont
        textFillPaint.textSize = valSize
        val valY = by - (textFillPaint.descent() + textFillPaint.ascent()) / 2f
        drawOutlinedText(
            canvas, valueText, rect.right - r * 0.55f, valY, valSize,
            fillColor = UITheme.TEXT_WHITE, outlineColor = UITheme.OUTLINE_DARK,
            align = Paint.Align.RIGHT
        )
    }

    // ── Dock Icon Button (Menu Bottom/Side Dock) ─────────────────────

    fun drawDockIconButton(
        canvas: Canvas,
        rect: RectF,
        iconSymbol: String,
        label: String,
        style: UITheme.ButtonStyle,
        state: ArcadeButtonState? = null
    ) {
        val press = state?.pressProgress ?: 0f
        val scale = state?.scale ?: 1f
        val lip = 7f
        val r = (rect.width() * 0.24f).coerceIn(14f, 24f)
        val offsetY = press * lip * 0.85f

        canvas.save()
        if (scale != 1f) canvas.scale(scale, scale, rect.centerX(), rect.centerY())

        // Lip
        fillPaint.shader = null
        fillPaint.color = style.lipColor
        tmpRect.set(rect.left, rect.top + lip, rect.right, rect.bottom + lip)
        canvas.drawRoundRect(tmpRect, r, r, fillPaint)

        // Body
        tmpRect.set(rect.left, rect.top + offsetY, rect.right, rect.bottom + offsetY)
        fillPaint.shader = LinearGradient(0f, tmpRect.top, 0f, tmpRect.bottom, style.topColor, style.bottomColor, Shader.TileMode.CLAMP)
        canvas.drawRoundRect(tmpRect, r, r, fillPaint)
        fillPaint.shader = null

        // Gloss
        fillPaint.color = 0x3DFFFFFF
        val gRect = RectF(tmpRect.left + 6f, tmpRect.top + 4f, tmpRect.right - 6f, tmpRect.top + tmpRect.height() * 0.42f)
        canvas.drawRoundRect(gRect, r * 0.7f, r * 0.7f, fillPaint)

        // Border
        strokePaint.color = style.borderColor
        strokePaint.strokeWidth = 3f
        canvas.drawRoundRect(tmpRect, r, r, strokePaint)

        // Icon symbol
        val iconSize = (rect.height() * 0.40f).coerceIn(24f, 44f)
        drawOutlinedText(canvas, iconSymbol, tmpRect.centerX(), tmpRect.centerY() + iconSize * 0.08f, iconSize, UITheme.TEXT_WHITE, style.borderColor)

        // Compact label
        val lblSize = (rect.height() * 0.19f).coerceIn(14f, 22f)
        drawOutlinedText(canvas, label, tmpRect.centerX(), tmpRect.bottom - lblSize * 0.55f, lblSize, UITheme.TEXT_WHITE, style.borderColor, useDisplayFont = false, outlineWidth = 3f)

        canvas.restore()
    }

    // ── Multi-Stop Atmospheric Sky + Parallax Clouds/Stars ───────────

    fun drawAtmosphericSky(
        canvas: Canvas,
        width: Float,
        height: Float,
        theme: ThemeConfig,
        animTime: Float
    ) {
        // 1. Multi-stop sky gradient
        fillPaint.shader = LinearGradient(
            0f, 0f, 0f, height,
            intArrayOf(theme.skyTopColor.toInt(), theme.skyMidColor.toInt(), theme.skyBottomColor.toInt()),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, width, height, fillPaint)
        fillPaint.shader = null

        // 2. Subtle atmospheric radial sun/horizon glow
        fillPaint.shader = RadialGradient(
            width * 0.5f, height * 0.28f, width * 0.75f,
            intArrayOf(theme.horizonGlowColor.toInt(), 0x00000000),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, width, height, fillPaint)
        fillPaint.shader = null

        // 3. Twinkling stars for night/space themes
        if (theme.hasStars) {
            fillPaint.color = 0xFFFFFFFF.toInt()
            for (i in 0 until 32) {
                val sx = ((i * 197 + 43) % 1000) / 1000f * width
                val sy = (((i * 313 + 71) % 1000) / 1000f * height + animTime * (12f + (i % 3) * 8f)) % height
                val twinkle = 0.45f + 0.55f * sin(animTime * 2.5f + i).toFloat()
                fillPaint.alpha = (twinkle * 210).toInt().coerceIn(40, 220)
                canvas.drawCircle(sx, sy, 2f + (i % 3) * 1.3f, fillPaint)
            }
        }

        // 4. Layered soft parallax clouds
        fillPaint.color = theme.cloudColor.toInt()
        for (layer in 0..1) {
            val speed = if (layer == 0) 22f else 48f
            val alpha = if (layer == 0) (theme.cloudAlpha * 0.75f).toInt() else (theme.cloudAlpha * 1.2f).toInt()
            fillPaint.alpha = alpha.coerceIn(14, 95)
            for (i in 0 until 6) {
                val seed = layer * 100 + i
                val cx = ((seed * 271 + 97) % 1000) / 1000f * width
                val cy = (((seed * 419 + 31) % 1000) / 1000f * (height + 240f) + animTime * speed) % (height + 240f) - 120f
                val r = (58f + (i % 3) * 28f) * if (layer == 1) 1.2f else 0.85f
                canvas.drawCircle(cx, cy, r, fillPaint)
                canvas.drawCircle(cx + r * 0.72f, cy + r * 0.18f, r * 0.72f, fillPaint)
                canvas.drawCircle(cx - r * 0.65f, cy + r * 0.22f, r * 0.64f, fillPaint)
            }
        }
        fillPaint.alpha = 255
    }

    // ── Vector Star Rating Helper (1..3 Stars) ─────────────────────────

    fun drawStarIcon(canvas: Canvas, cx: Float, cy: Float, radius: Float, filled: Boolean) {
        tmpPath.reset()
        val inner = radius * 0.46f
        val start = (-Math.PI / 2.0).toFloat()
        val step = (Math.PI / 5.0).toFloat()
        for (i in 0 until 10) {
            val r = if (i % 2 == 0) radius else inner
            val a = start + i * step
            val px = cx + cos(a) * r
            val py = cy + sin(a) * r
            if (i == 0) tmpPath.moveTo(px, py) else tmpPath.lineTo(px, py)
        }
        tmpPath.close()

        fillPaint.shader = if (filled) {
            LinearGradient(cx, cy - radius, cx, cy + radius, 0xFFFFF59D.toInt(), 0xFFFFA000.toInt(), Shader.TileMode.CLAMP)
        } else null
        fillPaint.color = if (filled) UITheme.GOLD else 0xFF283548.toInt()
        canvas.drawPath(tmpPath, fillPaint)
        fillPaint.shader = null

        strokePaint.color = if (filled) 0xFF78350F.toInt() else 0xFF141E30.toInt()
        strokePaint.strokeWidth = (radius * 0.14f).coerceIn(2f, 5f)
        canvas.drawPath(tmpPath, strokePaint)
    }
}
