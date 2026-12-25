package com.royals.airescape.level

import com.royals.airescape.entity.Entity
import com.royals.airescape.util.CollisionUtil
import com.royals.airescape.util.Vector2
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Numbered checkpoint ring for CHECKPOINT_RECON missions.
 * Only the active checkpoint glows bright cyan/gold; future ones are dimmed.
 */
class CheckpointRing(
    val index: Int,
    val totalCount: Int,
    pos: Vector2,
    radius: Float = 110f
) : Entity(
    position = pos,
    radius = radius
) {
    var cleared: Boolean = false
    var isActive: Boolean = false
    private var timer: Float = 0f

    override fun update(dt: Float) {
        timer += dt
    }

    fun checkPlayerPass(playerPos: Vector2, playerRadius: Float): Boolean {
        if (cleared || !isActive) return false
        return CollisionUtil.circleCircle(playerPos, playerRadius, position, radius)
    }

}

/**
 * Sweeping radar tower + detection cone for STEALTH_RADAR missions.
 * Performs point-in-sector math against player position.
 */
class RadarCone(
    pos: Vector2,
    var angle: Float = 0f,
    val sweepSpeed: Float = 1.1f,
    val coneHalfAngle: Float = 0.38f,
    val range: Float = 520f
) : Entity(
    position = pos,
    radius = 28f
) {
    var alertTimer: Float = 0f
    var detectedCooldown: Float = 0f
    var isPlayerInside: Boolean = false
    private var animTimer: Float = 0f

    override fun update(dt: Float) {
        animTimer += dt
        angle += sweepSpeed * dt
        if (detectedCooldown > 0f) {
            detectedCooldown = (detectedCooldown - dt).coerceAtLeast(0f)
        }
    }

    /**
     * Point-in-sector check: dist <= range and angleDiff <= coneHalfAngle.
     */
    fun isPointInCone(point: Vector2): Boolean {
        val dx = point.x - position.x
        val dy = point.y - position.y
        val dist = sqrt(dx * dx + dy * dy)
        if (dist > range) return false

        val angleToPoint = atan2(dy, dx)
        var angleDiff = angleToPoint - angle
        while (angleDiff > PI.toFloat()) angleDiff -= (2f * PI).toFloat()
        while (angleDiff < -PI.toFloat()) angleDiff += (2f * PI).toFloat()
        return abs(angleDiff) <= coneHalfAngle
    }

}

/**
 * Armored patrol drone for TARGET_STRIKE missions.
 * Projects a laser tether to the extraction barrier until destroyed.
 */
class TargetDrone(
    val patrolCenter: Vector2,
    val patrolRadius: Float = 170f,
    val patrolSpeed: Float = 1.6f,
    var hp: Int = 3,
    val maxHp: Int = 3,
    var shieldProjectionTarget: Vector2? = null
) : Entity(
    position = patrolCenter,
    radius = 34f
) {
    private var phase: Float = Random.nextFloat() * (2f * PI.toFloat())
    var hitFlashTimer: Float = 0f
        private set

    override fun update(dt: Float) {
        phase += patrolSpeed * dt
        position = Vector2(
            patrolCenter.x + cos(phase) * patrolRadius,
            patrolCenter.y + sin(phase * 2f) * (patrolRadius * 0.42f)
        )
        if (hitFlashTimer > 0f) {
            hitFlashTimer = (hitFlashTimer - dt).coerceAtLeast(0f)
        }
    }

    fun takeHit(): Boolean {
        hp--
        hitFlashTimer = 0.14f
        if (hp <= 0) {
            alive = false
            return true
        }
        return false
    }

}
