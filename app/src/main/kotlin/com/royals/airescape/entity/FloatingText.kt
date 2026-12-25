package com.royals.airescape.entity

import com.royals.airescape.util.Vector2

/**
 * Temporary floating text popup in world coordinates.
 * Floats upward and fades out (e.g. "+1 🪙" when star is collected).
 */
class FloatingText(
    var position: Vector2,
    val text: String,
    val color: Int = 0xFFFFD700.toInt(),
    val size: Float = 26f,
    val maxLifetime: Float = 0.85f
) {
    var lifetime: Float = maxLifetime
    var alive: Boolean = true
        private set

    fun update(dt: Float) {
        // Float upward
        position = Vector2(position.x, position.y - 60f * dt)
        lifetime -= dt
        if (lifetime <= 0f) {
            alive = false
        }
    }

}
