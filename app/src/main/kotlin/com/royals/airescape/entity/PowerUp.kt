package com.royals.airescape.entity

import com.royals.airescape.data.Constants
import com.royals.airescape.util.Vector2

/**
 * Types of power-ups available in the game.
 */
enum class PowerUpType {
    SHIELD,
    SPEED_BOOST,
    SLOW_MOTION,
    MISSILE_JAMMER,
    DOUBLE_SCORE,
    BULLET_SHOOT
}

/**
 * A power-up pickup that grants a temporary ability.
 * Despawns after [DESPAWN_TIME] seconds if not collected.
 */
class PowerUp(
    startPosition: Vector2,
    val type: PowerUpType
) : Entity(
    position = startPosition,
    radius = Constants.POWERUP_RADIUS
) {
    companion object {
        /** How long the pickup stays on screen before disappearing. */
        const val DESPAWN_TIME = 10f
    }

    /** Remaining time before the power-up despawns. */
    var lifetime: Float = DESPAWN_TIME
        private set

    override fun update(dt: Float) {
        lifetime -= dt
        if (lifetime <= 0f) {
            alive = false
        }
    }

}
