package com.royals.airescape.entity

import com.royals.airescape.data.Constants
import com.royals.airescape.util.Vector2
import kotlin.math.sin

/**
 * A collectible star that bobs gently and sparkles.
 * Gives the player score when picked up.
 * High-value stars ([value] > 1) are placed along risky/rewarding paths and
 * render with a brighter double-aura and larger silhouette.
 */
class Star(
    startPosition: Vector2,
    val value: Int = 1
) : Entity(
    position = startPosition,
    radius = if (value > 1) Constants.STAR_RADIUS * 1.18f else Constants.STAR_RADIUS
) {
    /** Timer driving the up-down bobbing sine wave. */
    private var floatTimer: Float = 0f

    /** The base Y position (bobbing oscillates around this). */
    private val baseY: Float = startPosition.y

    val isHighValue: Boolean get() = value > 1

    // ── Update ─────────────────────────────────────────────────────

    override fun update(dt: Float) {
        floatTimer += dt

        // Gentle sine-wave bob
        val bobAmount = 6f // pixels of vertical movement
        val bobSpeed = 2.5f // radians per second
        position = Vector2(position.x, baseY + sin(floatTimer * bobSpeed) * bobAmount)
    }

    // ── Render ─────────────────────────────────────────────────────

}
