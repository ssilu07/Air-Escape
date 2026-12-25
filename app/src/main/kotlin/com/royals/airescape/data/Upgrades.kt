package com.royals.airescape.data

/** The four things a plane can be improved in. Every plane keeps its own levels. */
enum class Upgrade(val label: String) {
    ENGINE("Engine"), ARMOUR("Armour"), MAGNET("Magnet"), GUNS("Guns");

    /** What the plane gains at [level], in the player's words. */
    fun effect(level: Int): String = when (this) {
        ENGINE -> if (level == 0) "Standard speed and turning" else "+$level% speed, +${level * 5}% turning"
        ARMOUR -> when (level) {
            0 -> "No extra protection"
            1 -> "Longer safety after a hit"
            2 -> "Start every flight with a shield"
            3 -> "Shield, and even longer safety"
            4 -> "Shield and 1 extra hit"
            else -> "Shield, 1 extra hit, longest safety"
        }
        MAGNET -> if (level == 0) "Stars must be touched" else "Pulls stars from ${Loadout.magnetMetres(level)} m away"
        GUNS -> when (level) {
            0 -> "Standard fire rate"
            MAX -> "Twin shots, ${level * 7}% faster fire"
            else -> "${level * 7}% faster fire, gun pick-up +${level * 2} s"
        }
    }

    companion object {
        const val MAX = 5
        private val COSTS = intArrayOf(30, 60, 110, 180, 280)

        /** Parts needed to go from [level] to the next one. */
        fun cost(level: Int): Int = COSTS[level.coerceIn(0, MAX - 1)]
    }
}

/** Everything a plane and its upgrades change in flight. Defaults describe a plain starter plane. */
data class Loadout(
    val speed: Float = 1f,
    val turning: Float = 1f,
    val extraHull: Int = 0,
    val startShield: Boolean = false,
    val hitImmunity: Float = 1.2f,
    val magnetRadius: Float = 0f,
    val fireInterval: Float = Constants.PLAYER_BULLET_FIRE_RATE,
    val gunTime: Float = Constants.BULLET_SHOOT_DURATION,
    val twinShots: Boolean = false
) {
    companion object {
        private const val MAGNET_BASE = 70f
        private const val MAGNET_STEP = 32f

        /** One metre on the HUD is ten world units. */
        fun magnetMetres(level: Int): Int = ((MAGNET_BASE + MAGNET_STEP * level) / 10f).toInt()

        fun of(plane: PlaneConfig, level: (Upgrade) -> Int): Loadout {
            val engine = level(Upgrade.ENGINE); val armour = level(Upgrade.ARMOUR)
            val magnet = level(Upgrade.MAGNET); val guns = level(Upgrade.GUNS)
            val pull = if (magnet > 0) MAGNET_BASE + MAGNET_STEP * magnet else 0f
            val speed = plane.speedModifier * (1f + engine * 0.01f)
            return Loadout(
                speed = speed,
                // Turning rises with speed, so a fast plane needs no more room than a slow one
                turning = speed * (1f + engine * 0.05f),
                extraHull = if (armour >= 4) 1 else 0,
                startShield = armour >= 2,
                hitImmunity = 1.2f + (armour + 1) / 2 * 0.4f,
                magnetRadius = if (plane.ability == PlaneAbility.STAR_MAGNET) Constants.STAR_MAGNET_RADIUS + pull * 0.5f else pull,
                fireInterval = Constants.PLAYER_BULLET_FIRE_RATE * (1f - guns * 0.07f),
                gunTime = Constants.BULLET_SHOOT_DURATION + guns * 2f,
                twinShots = guns >= Upgrade.MAX
            )
        }
    }
}

/** Parts are earned by flying and only pay for upgrades. They are separate from coins and can never be withdrawn. */
object Parts {
    /** For flying itself: missiles beaten, daring passes, bosses and time in the air. */
    fun forFlight(missiles: Int, comboPasses: Int, bosses: Int, seconds: Float): Int =
        (missiles / 2).coerceAtMost(20) + comboPasses.coerceAtMost(20) + bosses * 15 + (seconds / 10f).toInt().coerceAtMost(30)

    /** For clearing a level. Repeating one that was already cleared pays less. */
    fun forLevel(level: Int, firstTime: Boolean): Int = if (firstTime) 15 + (level / 10).coerceAtMost(25) else 5
}
