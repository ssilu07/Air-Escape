package com.royals.airescape.level

import com.royals.airescape.entity.Entity
import com.royals.airescape.util.CollisionUtil
import com.royals.airescape.util.Vector2

/**
 * The Finish Line / Aircraft Carrier Landing Deck (or Extraction Portal in Lockdown Survival).
 * Crossing this landing zone when unlocked triggers Mission Victory!
 */
class FinishLine(
    val yPosition: Float,
    val corridorWidth: Float = 2200f,
    val xPosition: Float = 0f,
    val isPortal: Boolean = false
) : Entity(
    position = Vector2(xPosition, yPosition),
    radius = if (isPortal) 115f else corridorWidth / 2f
) {
    var isLocked: Boolean = false
    var lockReason: String = ""
    private var timer: Float = 0f
    private var extractionTriggered: Boolean = false
    private var extractionX: Float = 0f

    override fun update(dt: Float) {
        timer += dt
    }

    fun triggerExtraction(playerX: Float) {
        extractionTriggered = true
        extractionX = playerX
    }

    /**
     * Checks if the player has reached/crossed the finish threshold.
     */
    fun hasPlayerReached(playerPos: Vector2): Boolean {
        return if (isPortal) {
            !isLocked && CollisionUtil.circleCircle(playerPos, 15f, position, radius)
        } else {
            playerPos.y <= (yPosition + 30f)
        }
    }

}
