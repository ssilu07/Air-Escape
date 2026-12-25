package com.royals.airescape.level

import com.royals.airescape.entity.Entity
import com.royals.airescape.util.Vector2
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Floating aerial magnetic mine.
 * Drifts passively until player enters proximity, then homes in slowly with a pulsing red warning.
 * Explodes violently on contact or when shot.
 */
class AirMine(
    startPos: Vector2
) : Entity(
    position = startPos,
    radius = 26f
) {
    private var timer: Float = 0f
    var triggered: Boolean = false
        private set

    override fun update(dt: Float) {
        timer += dt
    }

    fun updateWithPlayer(dt: Float, playerPos: Vector2) {
        timer += dt
        val dx = playerPos.x - position.x
        val dy = playerPos.y - position.y
        val dist = hypot(dx, dy)

        // Magnetic trigger radius (260 world units)
        if (dist < 260f) {
            triggered = true
            // Slowly drift towards player
            val angle = atan2(dy, dx)
            val driftSpeed = 65f
            position = Vector2(
                position.x + cos(angle) * driftSpeed * dt,
                position.y + sin(angle) * driftSpeed * dt
            )
        } else {
            triggered = false
            // Gentle floating bob
            position = Vector2(
                position.x + cos(timer * 2f) * 12f * dt,
                position.y + sin(timer * 2f) * 12f * dt
            )
        }
    }

}
