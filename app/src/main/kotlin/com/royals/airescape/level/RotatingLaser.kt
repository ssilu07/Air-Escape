package com.royals.airescape.level

import com.royals.airescape.entity.Entity
import com.royals.airescape.util.CollisionUtil
import com.royals.airescape.util.Vector2
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Rotating hazard with a central armored hub and 1 or 2 opposite laser arms.
 */
class RotatingLaser(
    centerPos: Vector2,
    val armLength: Float = 320f,
    val armCount: Int = 2,
    val angularSpeed: Float = 1.4f, // rad/s (positive = CW, negative = CCW)
    initialAngle: Float = Random.nextFloat() * (2f * PI.toFloat())
) : Entity(
    position = centerPos,
    radius = HUB_RADIUS
) {
    var angle: Float = initialAngle
        private set

    override fun update(dt: Float) {
        if (!alive) return
        angle = (angle + angularSpeed * dt) % (2f * PI.toFloat())
    }

    /**
     * Checks collision against the central hub and all rotating laser arms using
     * [CollisionUtil.circleCircle] and [CollisionUtil.segmentCircle].
     */
    fun checkCollision(targetPos: Vector2, targetRadius: Float): Boolean {
        if (!alive) return false

        if (CollisionUtil.circleCircle(position, HUB_RADIUS, targetPos, targetRadius)) {
            return true
        }

        val count = armCount.coerceIn(1, 2)
        for (i in 0 until count) {
            val armAngle = angle + i * PI.toFloat()
            val tip = Vector2(
                position.x + cos(armAngle) * armLength,
                position.y + sin(armAngle) * armLength
            )
            if (CollisionUtil.segmentCircle(position, tip, targetPos, targetRadius + BEAM_HIT_RADIUS)) {
                return true
            }
        }
        return false
    }

    companion object {
        const val HUB_RADIUS = 28f
        private const val BEAM_HIT_RADIUS = 5f
        private const val SPARK_COUNT = 5
    }
}
