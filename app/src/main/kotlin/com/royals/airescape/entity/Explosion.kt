package com.royals.airescape.entity

import com.royals.airescape.data.Constants
import com.royals.airescape.util.Vector2
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** Which layers of an [Explosion] are shown. */
enum class ExplosionStyle { BLAST, SPARKLE, SHATTER }

/**
 * Particle burst. The simulation lives here; the 3D scene draws the flash, shockwave, fire and
 * sparks from [elapsed] and [particles]. [scale] enlarges the whole effect.
 */
class Explosion(
    val center: Vector2,
    val baseColor: Int,
    val style: ExplosionStyle = ExplosionStyle.BLAST,
    val scale: Float = 1f
) {
    class Particle {
        var x = 0f
        var y = 0f
        var h = 0f
        var vx = 0f
        var vy = 0f
        var vh = 0f
        var radius = 0f
        var lifetime = 0f
        var maxLifetime = 1f
        val fade: Float get() = (lifetime / maxLifetime).coerceIn(0f, 1f)
    }

    val particles = Array(if (style == ExplosionStyle.BLAST) Constants.EXPLOSION_PARTICLE_COUNT else 12) { Particle() }

    var elapsed = 0f
        private set

    var alive = true
        private set

    init {
        val life = when (style) {
            ExplosionStyle.BLAST -> 0.8f
            ExplosionStyle.SPARKLE -> Constants.SPARKLE_LIFETIME
            ExplosionStyle.SHATTER -> Constants.SHIELD_SHATTER_LIFETIME
        }
        val force = when (style) {
            ExplosionStyle.BLAST -> 1f
            ExplosionStyle.SPARKLE -> 0.6f
            ExplosionStyle.SHATTER -> 1.4f
        }
        for (p in particles) {
            val a = Random.nextFloat() * 2f * PI.toFloat()
            val speed = (130f + Random.nextFloat() * 300f) * force * scale
            p.x = center.x
            p.y = center.y
            p.vx = cos(a) * speed
            p.vy = sin(a) * speed
            p.vh = (Random.nextFloat() - 0.25f) * 300f * force
            p.radius = (if (style == ExplosionStyle.BLAST) 5f + Random.nextFloat() * 7f else 3.5f + Random.nextFloat() * 4f) * scale
            p.maxLifetime = life * (0.5f + Random.nextFloat() * 0.5f)
            p.lifetime = p.maxLifetime
        }
    }

    fun update(dt: Float) {
        elapsed += dt
        var any = elapsed < DURATION && style == ExplosionStyle.BLAST
        val drag = (1f - 1.6f * dt).coerceAtLeast(0f)
        for (p in particles) {
            if (p.lifetime <= 0f) continue
            p.lifetime -= dt
            p.x += p.vx * dt
            p.y += p.vy * dt
            p.h += p.vh * dt
            p.vx *= drag
            p.vy *= drag
            p.vh -= 420f * dt
            any = true
        }
        alive = any
    }

    companion object {
        /** Length of the fireball and smoke layers of a blast. */
        const val DURATION = 0.95f
    }
}
