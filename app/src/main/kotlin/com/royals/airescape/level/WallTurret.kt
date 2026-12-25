package com.royals.airescape.level

import com.royals.airescape.entity.Entity
import com.royals.airescape.util.Vector2
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.sin

enum class TurretState {
    IDLE,
    AIMING,
    FIRING,
    COOLDOWN
}

/**
 * High-velocity plasma bolt fired by a [WallTurret].
 */
class TurretProjectile(
    startPos: Vector2,
    direction: Vector2,
    speed: Float = PROJECTILE_SPEED
) : Entity(
    position = startPos,
    velocity = direction.normalized() * speed,
    radius = 9f
) {
    private var lifeTimer: Float = 0f

    override fun update(dt: Float) {
        if (!alive) return
        position = Vector2(
            position.x + velocity.x * dt,
            position.y + velocity.y * dt
        )
        lifeTimer += dt
        if (lifeTimer >= MAX_LIFETIME) {
            alive = false
        }
    }

    companion object {
        const val PROJECTILE_SPEED = 950f
        private const val MAX_LIFETIME = 3.2f

    }
}

/**
 * Automated defense turret mounted on the left/right corridor wall or floating bunker.
 *
 * State machine: IDLE -> AIMING -> FIRING -> COOLDOWN.
 */
class WallTurret(
    startPos: Vector2,
    val isLeftMounted: Boolean = true
) : Entity(
    position = startPos,
    radius = 28f
) {
    var state: TurretState = TurretState.IDLE
        private set

    private var stateTimer: Float = 0f
    private var totalTimer: Float = 0f
    var aimAngle: Float = if (isLeftMounted) 0f else Math.PI.toFloat()
        private set
    private var lockedAimVector: Vector2 = Vector2.fromAngle(aimAngle)
    var muzzleFlashTimer: Float = 0f
        private set
    private var hasFiredInState: Boolean = false

    override fun update(dt: Float) {
        totalTimer += dt
        if (muzzleFlashTimer > 0f) {
            muzzleFlashTimer = (muzzleFlashTimer - dt).coerceAtLeast(0f)
        }
    }

    /**
     * Advances the turret state machine with [playerPos].
     * Returns a newly fired [TurretProjectile] when transitioning through FIRING, or null.
     */
    fun updateWithPlayer(dt: Float, playerPos: Vector2): TurretProjectile? {
        totalTimer += dt
        stateTimer += dt
        if (muzzleFlashTimer > 0f) {
            muzzleFlashTimer = (muzzleFlashTimer - dt).coerceAtLeast(0f)
        }

        val dx = playerPos.x - position.x
        val dy = playerPos.y - position.y
        val dist = hypot(dx, dy)

        return when (state) {
            TurretState.IDLE -> {
                // Gentle scanning sweep while idle
                val baseScanAngle = if (isLeftMounted) 0f else Math.PI.toFloat()
                aimAngle = baseScanAngle + sin(totalTimer * 1.5f) * 0.45f
                if (dist <= DETECTION_RANGE) {
                    state = TurretState.AIMING
                    stateTimer = 0f
                    aimAngle = atan2(dy, dx)
                    lockedAimVector = Vector2.fromAngle(aimAngle)
                }
                null
            }

            TurretState.AIMING -> {
                // Track player until 0.3s before firing, then lock aim so skilled players can dodge
                if (stateTimer < AIM_DURATION - AIM_LOCK_WINDOW) {
                    aimAngle = atan2(dy, dx)
                    lockedAimVector = Vector2.fromAngle(aimAngle)
                }
                if (stateTimer >= AIM_DURATION) {
                    state = TurretState.FIRING
                    stateTimer = 0f
                    hasFiredInState = false
                }
                null
            }

            TurretState.FIRING -> {
                var spawned: TurretProjectile? = null
                if (!hasFiredInState) {
                    hasFiredInState = true
                    muzzleFlashTimer = MUZZLE_FLASH_DURATION
                    val muzzlePos = Vector2(
                        position.x + lockedAimVector.x * BARREL_LENGTH,
                        position.y + lockedAimVector.y * BARREL_LENGTH
                    )
                    spawned = TurretProjectile(
                        startPos = muzzlePos,
                        direction = lockedAimVector,
                        speed = TurretProjectile.PROJECTILE_SPEED
                    )
                }
                if (stateTimer >= FIRING_DURATION) {
                    state = TurretState.COOLDOWN
                    stateTimer = 0f
                }
                spawned
            }

            TurretState.COOLDOWN -> {
                if (stateTimer >= COOLDOWN_DURATION) {
                    state = TurretState.IDLE
                    stateTimer = 0f
                }
                null
            }
        }
    }

    companion object {
        const val DETECTION_RANGE = 1100f
        const val AIM_DURATION = 1.1f
        const val AIM_LOCK_WINDOW = 0.3f
        const val FIRING_DURATION = 0.1f
        const val COOLDOWN_DURATION = 1.8f
        private const val BARREL_LENGTH = 36f
        private const val MUZZLE_FLASH_DURATION = 0.14f
    }
}
