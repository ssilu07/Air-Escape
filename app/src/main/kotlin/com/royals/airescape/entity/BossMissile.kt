package com.royals.airescape.entity

import com.royals.airescape.data.Constants
import com.royals.airescape.util.Vector2
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

class BossMissile(
    startPosition: Vector2,
    var angle: Float,
    var targetPosition: Vector2,
    val maxHp: Int = Constants.BOSS_HP,
    /** Guard bosses fly at [station] facing the player instead of ramming. */
    val guard: Boolean = false
) : Entity(
    position = startPosition,
    radius = Constants.BOSS_RADIUS
) {
    var hp: Int = maxHp
        private set
    var station: Vector2 = startPosition
    /** Current movement per second, used for leading shots. */
    var drift: Vector2 = Vector2.ZERO
        private set
    private val speed: Float = Constants.BOSS_SPEED
    private val turnRate: Float = Constants.BOSS_TURN_RATE
    /** Counts down after a hit so the renderer can flash the hull. */
    var hitFlashTimer: Float = 0f
        private set

    override fun update(dt: Float) {
        hitFlashTimer = (hitFlashTimer - dt).coerceAtLeast(0f)

        // Steer toward target
        val dx = targetPosition.x - position.x
        val dy = targetPosition.y - position.y
        val targetAngle = atan2(dy, dx)

        var angleDiff = targetAngle - angle
        while (angleDiff > Math.PI) angleDiff -= (Math.PI * 2).toFloat()
        while (angleDiff < -Math.PI) angleDiff += (Math.PI * 2).toFloat()

        val maxTurn = turnRate * dt
        angle += angleDiff.coerceIn(-maxTurn, maxTurn)

        if (guard) {
            val old = position
            val follow = (2.4f * dt).coerceAtMost(1f)
            position = Vector2(
                position.x + (station.x - position.x) * follow,
                position.y + (station.y - position.y) * follow
            )
            if (dt > 0f) drift = Vector2((position.x - old.x) / dt, (position.y - old.y) / dt)
            return
        }

        // Move forward
        val vx = cos(angle) * speed
        val vy = sin(angle) * speed
        drift = Vector2(vx, vy)
        position = Vector2(position.x + vx * dt, position.y + vy * dt)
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
