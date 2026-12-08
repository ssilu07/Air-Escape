package com.royals.airescape.level

import android.graphics.Canvas
import android.graphics.Paint
import com.royals.airescape.entity.Entity
import com.royals.airescape.util.Vector2
import kotlin.math.abs
import kotlin.math.sin

/**
 * Atmospheric Crosswind / Turbulence Zone spanning a vertical band of the corridor.
 * Pushes the player plane smoothly left or right while inside, with visible animated wind streaks.
 */
class WindZone(
    val yTop: Float,
    val yBottom: Float,
    val corridorWall: CorridorWall,
    val forceX: Float // positive = pushes right, negative = pushes left
) : Entity(
    position = Vector2(corridorWall.getCenterX((yTop + yBottom) / 2f), (yTop + yBottom) / 2f),
    radius = abs(yBottom - yTop) / 2f
) {
    private var timer: Float = 0f

    private val bandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF40C4FF.toInt()
        style = Paint.Style.FILL
    }
    private val streakPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFB3E5FC.toInt()
        strokeWidth = 3.5f
        strokeCap = Paint.Cap.ROUND
        style = Paint.Style.STROKE
    }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF40C4FF.toInt()
        strokeWidth = 3f
        style = Paint.Style.STROKE
        alpha = 90
    }

    override fun update(dt: Float) {
        timer += dt
    }

    fun containsY(y: Float): Boolean = y in yTop..yBottom

    override fun render(canvas: Canvas) {
        if (!alive) return

        val midY = (yTop + yBottom) / 2f
        val leftX = corridorWall.getLeftX(midY)
        val rightX = corridorWall.getRightX(midY)
        val width = rightX - leftX
        val height = yBottom - yTop

        // Subtle translucent cyan tint band
        val pulse = 0.8f + 0.2f * sin(timer * 4f).toFloat()
        bandPaint.alpha = (26 * pulse).toInt().coerceIn(12, 45)
        canvas.drawRect(leftX, yTop, rightX, yBottom, bandPaint)
        canvas.drawLine(leftX, yTop, rightX, yTop, borderPaint)
        canvas.drawLine(leftX, yBottom, rightX, yBottom, borderPaint)

        // Animated horizontal wind streaks
        val dir = if (forceX >= 0f) 1f else -1f
        val streakCount = 12
        val speed = abs(forceX) * 2.2f
        for (i in 0 until streakCount) {
            val rowFrac = (i + 0.5f) / streakCount
            val sy = yTop + rowFrac * height
            val offset = ((timer * speed + i * 197f) % width)
            val sx = if (dir > 0f) leftX + offset else rightX - offset
            val len = 75f + (i % 3) * 35f
            val ex = (sx + dir * len).coerceIn(leftX, rightX)
            streakPaint.alpha = (95 + (i % 4) * 35).coerceIn(60, 210)
            canvas.drawLine(sx, sy, ex, sy, streakPaint)
        }
    }
}
