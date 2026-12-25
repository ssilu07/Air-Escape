package com.royals.airescape.level

import com.royals.airescape.entity.Entity
import com.royals.airescape.util.Vector2

/**
 * Pulsing high-energy laser barrier spanning horizontally across the flight corridor.
 * Cycles between ACTIVE (deadly beam) and INACTIVE (safe window to slip through).
 */
class LaserGate(
    val yPosition: Float,
    val xStart: Float,
    val xEnd: Float,
    private val cyclePeriod: Float = 3.6f, // total time of one on/off cycle
    private val activeRatio: Float = 0.65f // active 65% of the time
) : Entity(
    position = Vector2((xStart + xEnd) / 2f, yPosition),
    radius = (xEnd - xStart) / 2f
) {
    private var timer: Float = 0f

    /** 0..1 while the beam is off and about to return, so the renderer can show a countdown. */
    val rechargeProgress: Float
        get() {
            val t = timer % cyclePeriod
            val on = cyclePeriod * activeRatio
            return if (t < on) 0f else ((t - on) / (cyclePeriod - on)).coerceIn(0f, 1f)
        }

    var isBeamActive: Boolean = true
        private set

    override fun update(dt: Float) {
        timer += dt
        val cycleTime = timer % cyclePeriod
        isBeamActive = cycleTime < (cyclePeriod * activeRatio)
    }

    /**
     * Checks if a point entity (like player or missile) collides with the active laser beam.
     */
    fun checkCollision(targetPos: Vector2, targetRadius: Float): Boolean {
        if (!isBeamActive || !alive) return false

        // Check vertical proximity to the laser line
        if (targetPos.y in (yPosition - targetRadius - 4f)..(yPosition + targetRadius + 4f)) {
            // Check horizontal bounds
            if (targetPos.x in (xStart - targetRadius)..(xEnd + targetRadius)) {
                return true
            }
        }
        return false
    }

}
