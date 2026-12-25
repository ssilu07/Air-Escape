package com.royals.airescape.entity

import com.royals.airescape.data.Constants
import com.royals.airescape.util.Vector2
import kotlin.math.PI
import kotlin.math.atan2

/**
 * Types of missiles in the game.
 */
enum class MissileType {
    /** Classic homing missile — tracks the player, speed ramps over time. */
    HOMING,
    /** Fast straight-line missile — no tracking, high speed. */
    STRAIGHT,
    /** Bounces off viewport edges up to N times. */
    BOUNCING,
    /** Splits into mini missiles on death. */
    CLUSTER,
    /** Periodically turns invisible. */
    STEALTH
}

/**
 * A missile entity. Behaviour varies by [missileType].
 *
 * The default [MissileType.HOMING] gradually steers toward [targetPosition],
 * ramping speed from [Constants.MISSILE_INITIAL_SPEED] toward
 * [Constants.MISSILE_MAX_SPEED] over [Constants.MISSILE_SPEED_RAMP_TIME] seconds.
 */
class Missile(
    startPosition: Vector2,
    initialAngle: Float,
    /** Live reference to the position the missile should home toward. */
    var targetPosition: Vector2 = Vector2(),
    /** The type of this missile — determines behaviour and colour. */
    val missileType: MissileType = MissileType.HOMING
) : Entity(
    position = startPosition,
    radius = Constants.MISSILE_RADIUS
) {
    /** Current heading in radians. */
    var angle: Float = initialAngle

    /** Current forward speed (px / s). */
    var speed: Float = when (missileType) {
        MissileType.STRAIGHT -> Constants.STRAIGHT_MISSILE_SPEED
        MissileType.BOUNCING -> Constants.BOUNCING_MISSILE_SPEED
        else -> Constants.MISSILE_INITIAL_SPEED
    }

    /** How long this missile has been alive (used for speed ramp). */
    var spawnTime: Float = 0f

    /** Turn rate in rad / s. */
    var turnRate: Float = when (missileType) {
        MissileType.STRAIGHT -> 0f   // no homing
        else -> Constants.MISSILE_TURN_RATE
    }

    /** Level or difficulty multiplier applied to the flight speed of every type. */
    var speedScale: Float = 1f

    /** True when this is a mini-missile spawned by a cluster explosion. */
    var isClusterMini: Boolean = false

    /** True when player successfully pulled off a close-call near miss evasion. */
    var nearMissTriggered: Boolean = false

    /** Smallest gap to the player during the current pass, or a huge value when not passing. */
    var passGap: Float = Float.MAX_VALUE

    /** Remaining lifetime for cluster mini missiles. */
    var remainingLifetime: Float = Float.MAX_VALUE

    // ── Bouncing state ───────────────────────────────────────────────
    var bounceCount: Int = 0

    // Viewport bounds for bounce detection (set by EntityManager)
    var viewLeft: Float = 0f
    var viewRight: Float = 0f
    var viewTop: Float = 0f
    var viewBottom: Float = 0f

    // ── Stealth state ────────────────────────────────────────────────
    private var stealthTimer: Float = 0f
    /** Whether the stealth missile is currently visible. */
    var stealthVisible: Boolean = true
        private set
    /** Smooth alpha multiplier for stealth cloaking/uncloaking (also fades smoke). */
    var stealthAlpha: Float = 1f
        private set

    /** The ARGB colour used for the fallback triangle (when no bitmap). */
    val missileColor: Long
        get() = Constants.MISSILE_COLOR

    // ── Update ─────────────────────────────────────────────────────

    override fun update(dt: Float) {
        spawnTime += dt

        // Lifetime check for cluster minis
        if (isClusterMini) {
            remainingLifetime -= dt
            if (remainingLifetime <= 0f) {
                alive = false
                return
            }
        }

        when (missileType) {
            MissileType.HOMING -> updateHoming(dt)
            MissileType.STRAIGHT -> updateStraight(dt)
            MissileType.BOUNCING -> updateBouncing(dt)
            MissileType.CLUSTER -> updateHoming(dt)   // cluster homes like normal until death
            MissileType.STEALTH -> updateStealth(dt)
        }

    }

    /** Standard homing behaviour (used by HOMING and CLUSTER). */
    private fun updateHoming(dt: Float) {
        val dx = targetPosition.x - position.x
        val dy = targetPosition.y - position.y
        val desiredAngle = atan2(dy, dx)

        var diff = desiredAngle - angle
        while (diff > PI.toFloat()) diff -= (2f * PI).toFloat()
        while (diff < -PI.toFloat()) diff += (2f * PI).toFloat()

        // Speed ramp
        val rampT = (spawnTime / Constants.MISSILE_SPEED_RAMP_TIME).coerceIn(0f, 1f)
        speed = Constants.MISSILE_INITIAL_SPEED +
                (Constants.MISSILE_MAX_SPEED - Constants.MISSILE_INITIAL_SPEED) * rampT

        val effectiveTurnRate = turnRate * (Constants.MISSILE_INITIAL_SPEED / speed)
        val maxTurn = effectiveTurnRate * dt
        angle += diff.coerceIn(-maxTurn, maxTurn)

        velocity = Vector2.fromAngle(angle) * (speed * speedScale)
        position = position + velocity * dt
    }

    /** Straight-line — no steering, constant high speed. */
    private fun updateStraight(dt: Float) {
        velocity = Vector2.fromAngle(angle) * (speed * speedScale)
        position = position + velocity * dt
    }

    /** Bouncing — reflects off viewport edges. */
    private fun updateBouncing(dt: Float) {
        // Mild homing so it's not completely random
        val dx = targetPosition.x - position.x
        val dy = targetPosition.y - position.y
        val desiredAngle = atan2(dy, dx)
        var diff = desiredAngle - angle
        while (diff > PI.toFloat()) diff -= (2f * PI).toFloat()
        while (diff < -PI.toFloat()) diff += (2f * PI).toFloat()
        val mildTurn = turnRate * 0.3f * dt
        angle += diff.coerceIn(-mildTurn, mildTurn)

        velocity = Vector2.fromAngle(angle) * (speed * speedScale)
        position = position + velocity * dt

        // Bounce off viewport edges
        var bounced = false
        if (position.x - radius <= viewLeft) {
            angle = PI.toFloat() - angle
            position = Vector2(viewLeft + radius, position.y)
            bounced = true
        } else if (position.x + radius >= viewRight) {
            angle = PI.toFloat() - angle
            position = Vector2(viewRight - radius, position.y)
            bounced = true
        }
        if (position.y - radius <= viewTop) {
            angle = -angle
            position = Vector2(position.x, viewTop + radius)
            bounced = true
        } else if (position.y + radius >= viewBottom) {
            angle = -angle
            position = Vector2(position.x, viewBottom - radius)
            bounced = true
        }
        if (bounced) {
            bounceCount++
            if (bounceCount >= Constants.BOUNCING_MISSILE_MAX_BOUNCES) {
                alive = false
            }
        }
    }

    /** Stealth — homing with periodic invisibility. */
    private fun updateStealth(dt: Float) {
        updateHoming(dt)

        stealthTimer += dt
        val cycleDuration = Constants.STEALTH_VISIBLE_TIME + Constants.STEALTH_INVISIBLE_TIME
        val phase = stealthTimer % cycleDuration
        stealthVisible = phase < Constants.STEALTH_VISIBLE_TIME
        val targetAlpha = if (stealthVisible) 1f else 0f
        stealthAlpha += (targetAlpha - stealthAlpha) * (dt * 10f).coerceIn(0f, 1f)
    }

}
