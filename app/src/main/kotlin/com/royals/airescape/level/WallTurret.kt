package com.royals.airescape.level

import android.graphics.Canvas
import android.graphics.Paint
import com.royals.airescape.entity.Entity
import com.royals.airescape.util.Vector2
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Plasma bolt fired by a [WallTurret].
 */
class TurretShot(
    startPos: Vector2,
    val angle: Float,
    val speed: Float = 470f
) : Entity(
    position = startPos,
    radius = 12f
) {
    private var life: Float = 0f
    private val maxLife: Float = 3.2f

    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFD500F9.toInt()
        style = Paint.Style.FILL
        alpha = 140
    }
    private val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        style = Paint.Style.FILL
    }

    override fun update(dt: Float) {
        life += dt
        if (life >= maxLife) {
            alive = false
            return
        }
        position = Vector2(
            position.x + cos(angle) * speed * dt,
            position.y + sin(angle) * speed * dt
        )
    }

    override fun render(canvas: Canvas) {
        if (!alive) return
        canvas.drawCircle(position.x, position.y, radius * 1.6f, glowPaint)
        canvas.drawCircle(position.x, position.y, radius * 0.75f, corePaint)
    }
}

/**
 * Defense turret mounted on the left or right corridor wall.
 * Tracks the player when in range, shows a brief laser-sight lock telegraph, then fires a [TurretShot].
 * Can be destroyed by player bullets for bonus score!
 */
class WallTurret(
    pos: Vector2,
    val isLeftWall: Boolean,
    val fireInterval: Float = 2.6f,
    val range: Float = 980f
) : Entity(
    position = pos,
    radius = 28f
) {
    private var aimAngle: Float = if (isLeftWall) 0f else Math.PI.toFloat()
    private var fireTimer: Float = fireInterval * 0.55f
    private var isLocking: Boolean = false
    private var inRange: Boolean = false

    private val basePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF37474F.toInt()
        style = Paint.Style.FILL
    }
    private val barrelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF90A4AE.toInt()
        strokeWidth = 12f
        strokeCap = Paint.Cap.ROUND
        style = Paint.Style.STROKE
    }
    private val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFD500F9.toInt()
        style = Paint.Style.FILL
    }
    private val sightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFF1744.toInt()
        strokeWidth = 2.5f
        style = Paint.Style.STROKE
    }

    override fun update(dt: Float) {
        // Use updateWithPlayer
    }

    /**
     * Updates turret tracking and returns a newly fired [TurretShot] if ready.
     */
    fun updateWithPlayer(dt: Float, playerPos: Vector2): TurretShot? {
        if (!alive) return null
        val dx = playerPos.x - position.x
        val dy = playerPos.y - position.y
        val dist = hypot(dx, dy)
        inRange = dist < range && playerPos.y < position.y + 420f

        if (!inRange) {
            isLocking = false
            return null
        }

        aimAngle = atan2(dy, dx)
        fireTimer += dt
        val timeToFire = fireInterval - fireTimer
        isLocking = timeToFire in 0f..0.65f

        if (fireTimer >= fireInterval) {
            fireTimer = 0f
            isLocking = false
            val muzzle = Vector2(
                position.x + cos(aimAngle) * (radius + 14f),
                position.y + sin(aimAngle) * (radius + 14f)
            )
            return TurretShot(muzzle, aimAngle)
        }
        return null
    }

    override fun render(canvas: Canvas) {
        if (!alive) return

        // Telegraph laser sight right before firing
        if (isLocking && inRange) {
            sightPaint.alpha = 175
            canvas.drawLine(
                position.x,
                position.y,
                position.x + cos(aimAngle) * 700f,
                position.y + sin(aimAngle) * 700f,
                sightPaint
            )
        }

        // Barrel
        val bx = position.x + cos(aimAngle) * (radius + 12f)
        val by = position.y + sin(aimAngle) * (radius + 12f)
        canvas.drawLine(position.x, position.y, bx, by, barrelPaint)

        // Armored base
        canvas.drawCircle(position.x, position.y, radius, basePaint)
        corePaint.color = if (isLocking) 0xFFFF1744.toInt() else 0xFFD500F9.toInt()
        canvas.drawCircle(position.x, position.y, radius * 0.48f, corePaint)
    }
}
