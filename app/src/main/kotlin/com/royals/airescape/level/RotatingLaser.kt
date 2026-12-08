package com.royals.airescape.level

import android.graphics.Canvas
import android.graphics.Paint
import com.royals.airescape.entity.Entity
import com.royals.airescape.util.Vector2
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Rotating Laser Turret obstacle.
 * An armored central pylon with 2, 3, or 4 sweeping laser beams that rotate continuously.
 * Forces the player to read rotation timing and arc around the beams.
 */
class RotatingLaser(
    centerPos: Vector2,
    val armLength: Float = 260f,
    val armCount: Int = 2,
    val angularSpeed: Float = 1.15f, // radians per second (can be negative for CCW)
    initialAngle: Float = 0f,
    val beamColor: Int = 0xFFFF1744.toInt()
) : Entity(
    position = centerPos,
    radius = 28f
) {
    private var angle: Float = initialAngle
    private var timer: Float = 0f

    private val hubOuterPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF263238.toInt()
        style = Paint.Style.FILL
    }
    private val hubRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = beamColor
        style = Paint.Style.STROKE
        strokeWidth = 4f
    }
    private val hubCorePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        style = Paint.Style.FILL
    }
    private val beamGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = beamColor
        strokeWidth = 18f
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val beamCorePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        strokeWidth = 5f
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val tipPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = beamColor
        style = Paint.Style.FILL
    }

    override fun update(dt: Float) {
        timer += dt
        angle += angularSpeed * dt
    }

    fun checkCollision(targetPos: Vector2, targetRadius: Float): Boolean {
        if (!alive) return false

        // 1. Check central armored hub collision
        if (hypot(targetPos.x - position.x, targetPos.y - position.y) < (radius + targetRadius)) {
            return true
        }

        // 2. Check each rotating beam arm
        val step = (2.0 * PI / armCount).toFloat()
        for (i in 0 until armCount) {
            val a = angle + i * step
            val x1 = position.x
            val y1 = position.y
            val x2 = x1 + cos(a) * armLength
            val y2 = y1 + sin(a) * armLength

            val dx = x2 - x1
            val dy = y2 - y1
            val lenSq = dx * dx + dy * dy
            if (lenSq <= 0f) continue
            val u = (((targetPos.x - x1) * dx + (targetPos.y - y1) * dy) / lenSq).coerceIn(0f, 1f)
            val nx = x1 + u * dx
            val ny = y1 + u * dy
            val dist = hypot(targetPos.x - nx, targetPos.y - ny)
            if (dist < targetRadius + 7f) {
                return true
            }
        }
        return false
    }

    override fun render(canvas: Canvas) {
        if (!alive) return

        val pulse = 0.7f + 0.3f * sin(timer * 10f).toFloat()
        val step = (2.0 * PI / armCount).toFloat()

        // Draw sweeping beams
        beamGlowPaint.alpha = (155 * pulse).toInt().coerceIn(80, 220)
        for (i in 0 until armCount) {
            val a = angle + i * step
            val ex = position.x + cos(a) * armLength
            val ey = position.y + sin(a) * armLength
            canvas.drawLine(position.x, position.y, ex, ey, beamGlowPaint)
            canvas.drawLine(position.x, position.y, ex, ey, beamCorePaint)
            canvas.drawCircle(ex, ey, 7f, tipPaint)
        }

        // Draw central hub
        canvas.drawCircle(position.x, position.y, radius, hubOuterPaint)
        canvas.drawCircle(position.x, position.y, radius * 0.78f, hubRingPaint)
        canvas.drawCircle(position.x, position.y, radius * 0.36f * (0.9f + 0.15f * pulse), hubCorePaint)
    }
}
