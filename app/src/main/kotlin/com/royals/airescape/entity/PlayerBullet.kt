package com.royals.airescape.entity

import com.royals.airescape.data.Constants
import com.royals.airescape.util.Vector2

/**
 * A bullet fired by the player when the BULLET_SHOOT power-up is active.
 * Travels in a straight line and destroys enemy missiles on contact.
 */
class PlayerBullet(
    startPosition: Vector2,
    /** Direction angle in radians. */
    val angle: Float
) : Entity(
    position = startPosition,
    radius = Constants.PLAYER_BULLET_RADIUS
) {

    override fun update(dt: Float) {
        velocity = Vector2.fromAngle(angle) * Constants.PLAYER_BULLET_SPEED
        position = position + velocity * dt
    }

}
