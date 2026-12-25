package com.royals.airescape.level

import com.royals.airescape.util.Vector2
import kotlin.math.sin
import kotlin.random.Random

/**
 * Deterministic winding flight corridor for campaign levels.
 *
 * Uses seeded layered sine waves from y = 0f to y = -targetDistance so each level
 * has a reproducible, smooth path with physical terrain/energy boundary walls.
 */
class CorridorPath(
    val levelNumber: Int,
    val targetDistance: Float,
    val baseCorridorWidth: Float = 2200f,
    val corridorSeed: Int = levelNumber,
    val curveAmplitude: Float = 280f,
    val narrowingFactor: Float = 0.2f
) {
    // ── Deterministic curve parameters (seeded by corridorSeed) ────
    private val a1: Float
    private val a2: Float
    private val f1: Float
    private val f2: Float
    private val p1: Float
    private val p2: Float

    private val widthFreq: Float
    private val widthPhase: Float

    init {
        val rng = Random(corridorSeed * 7919 + 104729)
        a1 = curveAmplitude * (0.65f + rng.nextFloat() * 0.25f)
        a2 = curveAmplitude * (0.25f + rng.nextFloat() * 0.20f)
        f1 = 0.0012f + rng.nextFloat() * 0.0008f
        f2 = 0.0027f + rng.nextFloat() * 0.0014f
        p1 = rng.nextFloat() * (2f * Math.PI.toFloat())
        p2 = rng.nextFloat() * (2f * Math.PI.toFloat())

        widthFreq = 0.0016f + rng.nextFloat() * 0.0010f
        widthPhase = rng.nextFloat() * (2f * Math.PI.toFloat())
    }

    // ── Geometry queries ───────────────────────────────────────────

    private fun smoothstep(t: Float): Float {
        val c = t.coerceIn(0f, 1f)
        return c * c * (3f - 2f * c)
    }

    /**
     * Smoothly returns the horizontal center of the corridor at world [y].
     * Envelopes to 0f at the start (y = 0) and finish (y = -targetDistance)
     * so spawn and carrier landing deck align cleanly.
     */
    fun centerX(y: Float): Float {
        val dist = (-y).coerceIn(0f, targetDistance)
        val startFade = smoothstep(dist / 550f)
        val endFade = smoothstep((targetDistance - dist) / 550f)
        val envelope = startFade * endFade
        val raw = a1 * sin(y * f1 + p1) + a2 * sin(y * f2 + p2)
        return raw * envelope
    }

    /**
     * Returns the half-width of the playable corridor at world [y].
     * Starts wider near y = 0 for a safe spawn zone, then smoothly narrows/widens
     * according to [baseCorridorWidth] and [narrowingFactor].
     */
    fun halfWidth(y: Float): Float {
        val baseHalf = baseCorridorWidth * 0.5f
        val dist = (-y).coerceIn(0f, targetDistance)

        // Safe spawn zone near y = 0: starts 20% wider and blends in over 650 units
        val spawnBoost = (1f - smoothstep(dist / 650f)) * 0.20f

        // Smooth narrowing/widening wave + gentle progressive tightening
        val progress = if (targetDistance > 0f) (dist / targetDistance).coerceIn(0f, 1f) else 0f
        val wave = sin(y * widthFreq + widthPhase) * (narrowingFactor * 0.55f)
        val progressiveTighten = progress * (narrowingFactor * 0.45f)

        val scale = (1f + spawnBoost + wave - progressiveTighten).coerceIn(0.45f, 1.30f)
        return (baseHalf * scale).coerceAtLeast(320f)
    }

    fun getLeftWallX(y: Float): Float = centerX(y) - halfWidth(y)

    fun getRightWallX(y: Float): Float = centerX(y) + halfWidth(y)

    fun isInsideCorridor(pos: Vector2, margin: Float = 0f): Boolean {
        val leftX = getLeftWallX(pos.y) + margin
        val rightX = getRightWallX(pos.y) - margin
        return pos.x >= leftX && pos.x <= rightX
    }

    /**
     * Signed distance from [pos] to the nearest corridor wall.
     * Positive when inside the corridor, negative when outside.
     */
    fun getWallDistance(pos: Vector2): Float {
        val distLeft = pos.x - getLeftWallX(pos.y)
        val distRight = getRightWallX(pos.y) - pos.x
        return minOf(distLeft, distRight)
    }
}
