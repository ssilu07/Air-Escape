package com.royals.airescape.level

import com.royals.airescape.entity.Entity
import com.royals.airescape.util.Vector2
import kotlin.math.hypot
import kotlin.random.Random

/**
 * Atmospheric lightning hazard.
 * Gives a 0.8s warning tracer line before zapping a lethal high-voltage electric arc across the sky.
 */
class LightningHazard(
    val xStart: Float,
    val yStart: Float,
    val xEnd: Float,
    val yEnd: Float,
    val strikeInterval: Float = 5.0f
) : Entity(
    position = Vector2((xStart + xEnd) / 2f, (yStart + yEnd) / 2f),
    radius = 30f
) {
    private var timer: Float = Random.nextFloat() * 2f
    var isWarning: Boolean = false
        private set
    var isStriking: Boolean = false
        private set

    /** Jagged shape of the current strike, regenerated for every strike. */
    val boltX = FloatArray(BOLT_POINTS)
    val boltY = FloatArray(BOLT_POINTS)
    private var hasBolt = false

    /** 0..1 progress of the warning phase. */
    val warningProgress: Float
        get() = (((timer % strikeInterval) - (strikeInterval - 1f)) / 0.75f).coerceIn(0f, 1f)

    override fun update(dt: Float) {
        timer += dt
        val cycle = timer % strikeInterval
        isWarning = cycle in (strikeInterval - 1.0f)..(strikeInterval - 0.25f)
        isStriking = cycle > (strikeInterval - 0.25f)

        if (isStriking && !hasBolt) {
            for (i in 0 until BOLT_POINTS) {
                val t = i / (BOLT_POINTS - 1f)
                val jitter = if (i == 0 || i == BOLT_POINTS - 1) 0f else (Random.nextFloat() - 0.5f) * 44f
                boltX[i] = xStart + (xEnd - xStart) * t + jitter
                boltY[i] = yStart + (yEnd - yStart) * t
            }
        }
        hasBolt = isStriking
    }

    fun checkCollision(targetPos: Vector2, targetRadius: Float): Boolean {
        if (!isStriking || !alive) return false

        // Distance from point to line segment
        val lineLen = hypot(xEnd - xStart, yEnd - yStart)
        if (lineLen <= 0f) return false

        val u = (((targetPos.x - xStart) * (xEnd - xStart) + (targetPos.y - yStart) * (yEnd - yStart)) / (lineLen * lineLen)).coerceIn(0f, 1f)
        val nearestX = xStart + u * (xEnd - xStart)
        val nearestY = yStart + u * (yEnd - yStart)

        val dist = hypot(targetPos.x - nearestX, targetPos.y - nearestY)
        return dist < (targetRadius + 20f)
    }

    companion object {
        const val BOLT_POINTS = 10
    }
}
