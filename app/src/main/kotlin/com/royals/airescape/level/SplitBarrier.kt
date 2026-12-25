package com.royals.airescape.level

import com.royals.airescape.entity.Entity
import com.royals.airescape.util.Vector2
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * A large central rock/fortress island placed inside the flight corridor that splits
 * the corridor into two tactical lanes:
 * - Safe Lane (60% of remaining width): wider, fewer hazards, 2–3 normal stars.
 * - Danger / Reward Lane (40% of remaining width): narrower, guarded by a tight AirMine pair,
 *   packed with 6–8 high-value stars and a guaranteed PowerUp.
 *
 * Collision with the island follows the same shield / extra-life / crash rule as corridor walls.
 */
class SplitBarrier(
    val yCenter: Float,
    val corridorWidth: Float,
    val height: Float = 760f,
    val dangerOnRight: Boolean = true,
    val corridorCenterX: Float = 0f,
    val themeId: Int = 0
) : Entity(
    position = Vector2(corridorCenterX, yCenter),
    radius = height / 2f
) {
    val topY: Float = yCenter - height / 2f
    val bottomY: Float = yCenter + height / 2f

    val corridorLeftX: Float = corridorCenterX - corridorWidth / 2f
    val corridorRightX: Float = corridorCenterX + corridorWidth / 2f

    /** Width of the central fortress island (~18% of corridor width, clamped for playability). */
    val islandWidth: Float = (corridorWidth * 0.18f).coerceIn(150f, 400f)

    private val availableWidth: Float = (corridorWidth - islandWidth).coerceAtLeast(400f)
    val safeLaneWidth: Float = availableWidth * 0.60f
    val dangerLaneWidth: Float = availableWidth * 0.40f

    /** Horizontal bounds of the central island. */
    val leftX: Float = if (dangerOnRight) {
        corridorLeftX + safeLaneWidth
    } else {
        corridorLeftX + dangerLaneWidth
    }
    val rightX: Float = leftX + islandWidth
    val centerX: Float = (leftX + rightX) / 2f

    /** Center X of each lane for guided path & hazard placement. */
    val safeLaneCenterX: Float = if (dangerOnRight) {
        (corridorLeftX + leftX) / 2f
    } else {
        (rightX + corridorRightX) / 2f
    }
    val dangerLaneCenterX: Float = if (dangerOnRight) {
        (rightX + corridorRightX) / 2f
    } else {
        (corridorLeftX + leftX) / 2f
    }

    /** Bounds of each lane (minX to maxX). */
    val safeLaneLeftX: Float = if (dangerOnRight) corridorLeftX else rightX
    val safeLaneRightX: Float = if (dangerOnRight) leftX else corridorRightX
    val dangerLaneLeftX: Float = if (dangerOnRight) rightX else corridorLeftX
    val dangerLaneRightX: Float = if (dangerOnRight) corridorRightX else leftX

    /** Bevel size at top/bottom nose of the fortress island. */
    val bevel: Float = (islandWidth * 0.28f).coerceIn(40f, 90f)

    override fun update(dt: Float) = Unit

    /**
     * Returns true if a circle at [targetPos] with [targetRadius] collides with the island.
     * Accounts for corner bevels so the hitbox matches the rendered fortress silhouette.
     */
    fun checkCollision(targetPos: Vector2, targetRadius: Float): Boolean {
        if (!alive) return false
        return containsPoint(targetPos, targetRadius)
    }

    /**
     * Returns true if [point] is inside (or within [margin] of) the island geometry.
     * Used both for collision detection and to guarantee spawns never overlap the barrier.
     */
    fun containsPoint(point: Vector2, margin: Float = 0f): Boolean {
        // Quick AABB reject
        if (point.x < leftX - margin || point.x > rightX + margin ||
            point.y < topY - margin || point.y > bottomY + margin
        ) {
            return false
        }

        // Check chamfered corners: distance from corner diagonal (scaled by sqrt(2) for exact circle clearance)
        val cornerCut = bevel * 1.1f
        val diagMargin = margin * 1.415f
        val dxLeft = point.x - leftX
        val dxRight = rightX - point.x
        val dyTop = point.y - topY
        val dyBottom = bottomY - point.y

        if (dxLeft < cornerCut && dyTop < cornerCut && (dxLeft + dyTop) < cornerCut - diagMargin) return false
        if (dxRight < cornerCut && dyTop < cornerCut && (dxRight + dyTop) < cornerCut - diagMargin) return false
        if (dxLeft < cornerCut && dyBottom < cornerCut && (dxLeft + dyBottom) < cornerCut - diagMargin) return false
        if (dxRight < cornerCut && dyBottom < cornerCut && (dxRight + dyBottom) < cornerCut - diagMargin) return false

        // Closest point on inner AABB for accurate rounded corner check
        val clampedX = point.x.coerceIn(leftX, rightX)
        val clampedY = point.y.coerceIn(topY, bottomY)
        val distX = point.x - clampedX
        val distY = point.y - clampedY
        return (distX * distX + distY * distY) <= margin * margin
    }

    /**
     * Pushes a surviving player (e.g. after shield break) horizontally clear of the island.
     */
    fun pushOutPlayer(pos: Vector2, playerRadius: Float): Vector2 {
        val distToLeft = abs(pos.x - leftX)
        val distToRight = abs(rightX - pos.x)
        val safePad = playerRadius + 14f
        return if (distToLeft < distToRight) {
            Vector2(min(pos.x, leftX - safePad), pos.y)
        } else {
            Vector2(max(pos.x, rightX + safePad), pos.y)
        }
    }

}
