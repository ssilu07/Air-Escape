package com.royals.airescape.entity

import com.royals.airescape.data.Constants
import com.royals.airescape.data.Loadout
import com.royals.airescape.data.PlaneAbility
import com.royals.airescape.util.Vector2
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.exp

/**
 * The player-controlled plane entity.
 * The plane ALWAYS moves forward. [inputDirection] controls steering only —
 * the plane smoothly turns toward the joystick direction.
 */
class Player : Entity(
    radius = Constants.PLAYER_RADIUS
) {
    // ── Public input ───────────────────────────────────────────────
    /** Normalised direction from input. When non-zero the plane turns toward it. */
    var inputDirection: Vector2 = Vector2.ZERO

    // ── Visual / config ────────────────────────────────────────────
    var planeType: Int = 0
    var planeColor: Int = Constants.PLAYER_DEFAULT_COLOR.toInt()

    /** Angle the plane is facing (radians, 0 = right). Starts pointing UP. */
    var angle: Float = (-PI / 2.0).toFloat()

    /** Current angular velocity in rad/s. */
    var angularVelocity: Float = 0f
        private set

    /** Normalized banking roll (-1f = full left bank, +1f = full right bank). */
    var bankAmount: Float = 0f
        private set

    /** What this plane and its upgrades can do. */
    var loadout: Loadout = Loadout()

    /** Smoothed forward speed (px/s) with turn penalty and boost lerp. */
    private var currentSpeed: Float = Constants.PLAYER_SPEED

    /** Smooth slowdown factor used during carrier extraction landing sequence. */
    var extractionSlowdown: Boolean = false
    private var speedScale: Float = 1f

    // ── Hard-mode flag (no player speed change, kept for future use) ──
    var hardMode: Boolean = false

    // ── Shield ─────────────────────────────────────────────────────
    var shieldActive: Boolean = false
        private set
    var shieldTimer: Float = 0f
        private set

    /** Seconds of immunity left after taking a hit. */
    var invulnerableTimer: Float = 0f

    // ── Speed boost ────────────────────────────────────────────────
    var speedBoostActive: Boolean = false
        private set
    var speedBoostTimer: Float = 0f
        private set

    // ── Slow motion (slows missiles) ─────────────────────────────
    var slowMotionActive: Boolean = false
        private set
    var slowMotionTimer: Float = 0f
        private set

    // ── Missile jammer (freezes missiles) ────────────────────────
    var missileJammerActive: Boolean = false
        private set
    var missileJammerTimer: Float = 0f
        private set

    // ── Double score ─────────────────────────────────────────────
    var doubleScoreActive: Boolean = false
        private set
    var doubleScoreTimer: Float = 0f
        private set

    // ── Bullet shoot (player fires bullets at missiles) ────────
    var bulletShootActive: Boolean = false
        private set
    var bulletShootTimer: Float = 0f
        private set
    var bulletFireAccumulator: Float = 0f
    /** Plane has a permanent built-in gun (e.g. Jet, Rafale). */
    var hasBuiltInGun: Boolean = false
    /** Temporary gun while a boss is alive. */
    var bossGun: Boolean = false

    // ── Passive ability ──────────────────────────────────────────
    var ability: PlaneAbility = PlaneAbility.NONE

    // Shield regen timer (for SHIELD_REGEN ability)
    var shieldRegenTimer: Float = 0f

    // Extra life (for EXTRA_LIFE ability)
    var extraLifeAvailable: Boolean = false

    // Animation timer for pulsing visuals & afterburners
    var animTimer: Float = 0f

    // ── Public helpers ─────────────────────────────────────────────

    /** Effective movement speed accounting for boost lerp and aerodynamic turn penalty. */
    fun getSpeed(): Float = currentSpeed

    private fun getTargetSpeed(): Float {
        var speed = Constants.PLAYER_SPEED * loadout.speed
        if (speedBoostActive) speed *= Constants.SPEED_BOOST_MULTIPLIER
        val turnPenalty = 1f - abs(bankAmount) * Constants.PLAYER_TURN_SPEED_PENALTY
        return speed * turnPenalty * speedScale
    }

    fun activateShield() {
        shieldActive = true
    }

    fun activateSpeedBoost() {
        speedBoostActive = true
        speedBoostTimer = Constants.SPEED_BOOST_DURATION
    }

    fun deactivateShield() {
        shieldActive = false
        shieldTimer = 0f
    }

    fun activateSlowMotion() {
        slowMotionActive = true
        slowMotionTimer = Constants.SLOW_MOTION_DURATION
    }

    fun activateMissileJammer() {
        missileJammerActive = true
        missileJammerTimer = Constants.MISSILE_JAMMER_DURATION
    }

    fun activateDoubleScore() {
        doubleScoreActive = true
        doubleScoreTimer = Constants.DOUBLE_SCORE_DURATION
    }

    fun activateBulletShoot() {
        bulletShootActive = true
        bulletShootTimer = loadout.gunTime
        bulletFireAccumulator = 0f
    }

    // ── Update ─────────────────────────────────────────────────────

    override fun update(dt: Float) {
        animTimer += dt
        if (invulnerableTimer > 0f) invulnerableTimer = (invulnerableTimer - dt).coerceAtLeast(0f)

        // Steer toward joystick direction when active & compute angular velocity / bank
        var targetBank = 0f
        if (inputDirection.magnitude() > 0.1f && dt > 0f) {
            val targetAngle = atan2(inputDirection.y, inputDirection.x)
            var angleDiff = targetAngle - angle
            // Normalize to -PI..PI
            while (angleDiff > PI.toFloat()) angleDiff -= (2f * PI).toFloat()
            while (angleDiff < -PI.toFloat()) angleDiff += (2f * PI).toFloat()
            val maxTurn = Constants.PLAYER_TURN_RATE * loadout.turning * dt
            val angleDelta = angleDiff.coerceIn(-maxTurn, maxTurn)
            angle += angleDelta
            angularVelocity = angleDelta / dt
            targetBank = if (maxTurn > 0f) (angleDelta / maxTurn).coerceIn(-1f, 1f) else 0f
        } else {
            angularVelocity = 0f
        }

        // Smooth banking roll with exponential damping
        val bankDamp = 1f - exp(-Constants.PLAYER_BANK_SMOOTHING * dt)
        bankAmount = (bankAmount + (targetBank - bankAmount) * bankDamp).coerceIn(-1f, 1f)

        // Smooth acceleration/deceleration lerp + aerodynamic turn speed penalty
        if (extractionSlowdown) {
            val slowLerp = 1f - exp(-4.5f * dt)
            speedScale += (0.20f - speedScale) * slowLerp
        } else {
            speedScale = 1f
        }
        val targetSpeed = getTargetSpeed()
        val speedLerp = 1f - exp(-Constants.PLAYER_SPEED_LERP_RATE * dt)
        currentSpeed += (targetSpeed - currentSpeed) * speedLerp

        // ALWAYS move forward in the direction the plane faces
        velocity = Vector2.fromAngle(angle) * currentSpeed
        position = position + velocity * dt
        // No screen clamping — world is infinite, camera follows

        // Shield has no timer – it stays until a missile hit deactivates it

        // Speed boost timer
        if (speedBoostActive) {
            speedBoostTimer -= dt
            if (speedBoostTimer <= 0f) {
                speedBoostActive = false
                speedBoostTimer = 0f
            }
        }

        // Slow motion timer
        if (slowMotionActive) {
            slowMotionTimer -= dt
            if (slowMotionTimer <= 0f) {
                slowMotionActive = false
                slowMotionTimer = 0f
            }
        }

        // Missile jammer timer
        if (missileJammerActive) {
            missileJammerTimer -= dt
            if (missileJammerTimer <= 0f) {
                missileJammerActive = false
                missileJammerTimer = 0f
            }
        }

        // Double score timer
        if (doubleScoreActive) {
            doubleScoreTimer -= dt
            if (doubleScoreTimer <= 0f) {
                doubleScoreActive = false
                doubleScoreTimer = 0f
            }
        }

        // Bullet shoot timer
        if (bulletShootActive) {
            bulletShootTimer -= dt
            if (bulletShootTimer <= 0f) {
                bulletShootActive = false
                bulletShootTimer = 0f
            }
        }
        // Fire accumulator ticks when power-up active OR plane has built-in gun
        if (bulletShootActive || hasBuiltInGun || bossGun) {
            bulletFireAccumulator += dt
        }

        // Shield regen ability: auto-shield every 45 seconds if not active
        if (ability == PlaneAbility.SHIELD_REGEN && !shieldActive) {
            shieldRegenTimer += dt
            if (shieldRegenTimer >= Constants.SHIELD_REGEN_INTERVAL) {
                shieldRegenTimer = 0f
                activateShield()
            }
        }

        // Extra life: set flag at start (managed by EntityManager on first hit)
        // (no per-frame work needed)
    }
}
