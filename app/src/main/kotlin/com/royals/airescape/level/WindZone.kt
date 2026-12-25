package com.royals.airescape.level

import com.royals.airescape.entity.Entity
import com.royals.airescape.util.Vector2
import kotlin.math.hypot

/** Rectangular jetstream that pushes the player along [windForce] (units per second). */
class WindZone(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val windForce: Vector2
) : Entity(
    position = Vector2((left + right) / 2f, (top + bottom) / 2f),
    radius = hypot((right - left) / 2f, (bottom - top) / 2f)
) {
    fun contains(pos: Vector2): Boolean = pos.x in left..right && pos.y in top..bottom

    override fun update(dt: Float) = Unit
}
