package com.royals.airescape.level

/**
 * Distinct gameplay archetypes so every level feels structurally unique
 * instead of repeating the same centered laser pattern.
 */
enum class LevelArchetype(
    val badge: String,
    val accentColor: Int,
    val tip: String
) {
    OPEN_RUN(
        badge = "FIRST FLIGHT",
        accentColor = 0xFF00E5FF.toInt(),
        tip = "Stay inside the flight corridor & follow the stars!"
    ),
    MINEFIELD_MAZE(
        badge = "MINEFIELD MAZE",
        accentColor = 0xFFFF9100.toInt(),
        tip = "Weave through orbiting mine rings & clusters!"
    ),
    SLALOM_GATES(
        badge = "SLALOM RUN",
        accentColor = 0xFF00E676.toInt(),
        tip = "Zig-zag through full-width shifting laser gaps!"
    ),
    LASER_LABYRINTH(
        badge = "LASER LABYRINTH",
        accentColor = 0xFFFF1744.toInt(),
        tip = "Dodge rotating laser turrets & closing doors!"
    ),
    STORM_SURGE(
        badge = "STORM SURGE",
        accentColor = 0xFF40C4FF.toInt(),
        tip = "Fight crosswind gusts & watch for lightning!"
    ),
    SNIPER_CANYON(
        badge = "SNIPER CANYON",
        accentColor = 0xFFD500F9.toInt(),
        tip = "Winding canyon! Watch for wall-mounted plasma turrets!"
    ),
    BOSS_ARENA(
        badge = "TITAN INTERCEPT",
        accentColor = 0xFFFFD600.toInt(),
        tip = "Defeat the Titan Boss to unlock Extraction!"
    )
}

/**
 * Configuration and metadata for a single game level.
 * Defines the target distance, theme, archetype, corridor shape, and unique hurdles.
 */
data class LevelConfig(
    val levelNumber: Int,
    val title: String,
    val subtitle: String,
    val targetDistance: Float, // in world units (e.g. 6000f = 600 meters)
    val corridorWidth: Float = 1350f,
    val themeId: Int = 0,
    val missileSpawnInterval: Float = 2.0f,
    val maxMissiles: Int = 3,
    val airMinesCount: Int = 0,
    val laserGatesCount: Int = 0,
    val hasStorms: Boolean = false,
    val hasBoss: Boolean = false,
    val targetStars: Int = 10,
    val rewardCoins: Int = 50,
    val archetype: LevelArchetype = LevelArchetype.OPEN_RUN,
    val corridorCurveAmplitude: Float = 0f,
    val corridorCurveFreq: Float = 0.0012f,
    val rotatingLasersCount: Int = 0,
    val wallTurretsCount: Int = 0,
    val hasWindZones: Boolean = false,
    val mineFormationsCount: Int = 0,
    val wallStyle: Int = 0,
    val stageInSector: Int = ((levelNumber - 1).coerceAtLeast(0) % 10) + 1
) {
    val distanceMeters: Int get() = (targetDistance / 10f).toInt()
    val sectorNumber: Int get() = ((levelNumber - 1).coerceAtLeast(0) / 10) + 1
    val biome: LevelBiome get() = LevelBiome.forLevel(levelNumber)
}

/**
 * Manages level generation and configuration up to 500 levels.
 * Levels 1-10 are individually handcrafted with unique mechanics & visual feel.
 * Levels 11-500 rotate through varied archetypes, curved canyons, turrets,
 * wind storms, rotating lasers, mine rings, and Boss Arenas across 50 sectors.
 */
object LevelManager {

    const val TOTAL_LEVELS = 500

    private val SECTOR_NAMES = arrayOf(
        "Coastal Dawn",      // 1-10
        "Crimson Ridge",     // 11-20
        "Neon Skyway",       // 21-30
        "Abyssal Trench",    // 31-40
        "Iron Citadel",      // 41-50
        "Vortex Canyon",     // 51-60
        "Solar Flare",       // 61-70
        "Frostfang Peak",    // 71-80
        "Plasma Nebula",     // 81-90
        "Titan Fortress",    // 91-100
        "Obsidian Valley",   // 101-110
        "Thunder Horizon",   // 111-120
        "Quantum Rift",      // 121-130
        "Mirage Dunes",      // 131-140
        "Overlord Bastion",  // 141-150
        "Celestial Orbit",   // 151-160
        "Cyber Spire",       // 161-170
        "Magma Core",        // 171-180
        "Aurora Borealis",   // 181-190
        "Dreadnought Fleet", // 191-200
        "Phantom Void",      // 201-210
        "Supernova Sector",  // 211-220
        "Aegis Perimeter",   // 221-230
        "Glacial Abyss",     // 231-240
        "Apocalypse Prime",  // 241-250
        "Dark Matter Reach", // 251-260
        "Electrostorm Axis", // 261-270
        "Hyperion Bastion",  // 271-280
        "Inferno Rift",      // 281-290
        "Colossus Keep",     // 291-300
        "Zero Gravity Zone", // 301-310
        "Starlight Passage", // 311-320
        "Ironclad Redoubt",  // 321-330
        "Plasma Vortex",     // 331-340
        "Gargantua Gate",    // 341-350
        "Eclipse Corridor",  // 351-360
        "Tempest Citadel",   // 361-370
        "Valkyrie Haven",    // 371-380
        "Singularity Point", // 381-390
        "Omega Horizon",     // 391-400
        "Cosmic Abyss",      // 401-410
        "Hyperstorm Core",   // 411-420
        "Titan Graveyard",   // 421-430
        "Starfall Expanse",  // 431-440
        "Vanguard Prime",    // 441-450
        "Chronos Rift",      // 451-460
        "Void Sovereign",    // 461-470
        "Galactic Bulwark",  // 471-480
        "Infinity Expanse",  // 481-490
        "Ultimate Apex"      // 491-500
    )

    fun getLevel(levelNumber: Int): LevelConfig {
        val lvl = levelNumber.coerceIn(1, TOTAL_LEVELS)

        // Individually handcrafted milestone levels 1-10 so every single early level feels fresh
        return when (lvl) {
            1 -> LevelConfig(
                levelNumber = 1,
                title = "Level 1: First Flight",
                subtitle = "Fly 400m inside the corridor to the Carrier",
                targetDistance = 4000f,
                corridorWidth = 1450f,
                themeId = 0, // Teal Sky
                missileSpawnInterval = 2.9f,
                maxMissiles = 2,
                airMinesCount = 2,
                laserGatesCount = 2, // Gentle static-gap intro gates
                hasStorms = false,
                hasBoss = false,
                targetStars = 8,
                rewardCoins = 30,
                archetype = LevelArchetype.OPEN_RUN,
                wallStyle = 0
            )
            2 -> LevelConfig(
                levelNumber = 2,
                title = "Level 2: Minefield Maze",
                subtitle = "Weave through orbiting magnetic mine rings",
                targetDistance = 5400f,
                corridorWidth = 1450f,
                themeId = 4, // Ocean Blue
                missileSpawnInterval = 2.5f,
                maxMissiles = 3,
                airMinesCount = 5,
                laserGatesCount = 0, // Pure minefield feel!
                mineFormationsCount = 3, // Orbiting rings + V-clusters
                hasStorms = false,
                hasBoss = false,
                targetStars = 10,
                rewardCoins = 40,
                archetype = LevelArchetype.MINEFIELD_MAZE,
                wallStyle = 4
            )
            3 -> LevelConfig(
                levelNumber = 3,
                title = "Level 3: Slalom Run",
                subtitle = "Zig-zag through full-width shifting laser gates",
                targetDistance = 6800f,
                corridorWidth = 1280f,
                themeId = 1, // Sunset
                missileSpawnInterval = 2.3f,
                maxMissiles = 3,
                airMinesCount = 2,
                laserGatesCount = 6, // Alternating Left/Center/Right & Sliding gaps
                hasStorms = false,
                hasBoss = false,
                targetStars = 12,
                rewardCoins = 50,
                archetype = LevelArchetype.SLALOM_GATES,
                wallStyle = 1
            )
            4 -> LevelConfig(
                levelNumber = 4,
                title = "Level 4: Storm Surge",
                subtitle = "Fight crosswind gusts & dodge lightning strikes",
                targetDistance = 7600f,
                corridorWidth = 1380f,
                themeId = 2, // Night
                missileSpawnInterval = 2.1f,
                maxMissiles = 3,
                airMinesCount = 4,
                laserGatesCount = 2,
                hasStorms = true,
                hasWindZones = true,
                hasBoss = false,
                targetStars = 14,
                rewardCoins = 60,
                archetype = LevelArchetype.STORM_SURGE,
                wallStyle = 0
            )
            5 -> LevelConfig(
                levelNumber = 5,
                title = "Level 5: Titan Intercept",
                subtitle = "Defeat the Titan Boss to unlock the Carrier!",
                targetDistance = 8800f,
                corridorWidth = 1520f,
                themeId = 3, // Cosmic Space
                missileSpawnInterval = 1.9f,
                maxMissiles = 4,
                airMinesCount = 4,
                laserGatesCount = 3,
                rotatingLasersCount = 2,
                hasStorms = false,
                hasBoss = true,
                targetStars = 18,
                rewardCoins = 150,
                archetype = LevelArchetype.BOSS_ARENA,
                wallStyle = 3
            )
            6 -> LevelConfig(
                levelNumber = 6,
                title = "Level 6: Sniper Canyon",
                subtitle = "Winding canyon lined with plasma wall turrets",
                targetDistance = 7800f,
                corridorWidth = 1140f,
                themeId = 1, // Sunset
                missileSpawnInterval = 2.2f,
                maxMissiles = 3,
                airMinesCount = 3,
                laserGatesCount = 2,
                wallTurretsCount = 6,
                corridorCurveAmplitude = 340f,
                corridorCurveFreq = 0.0014f,
                targetStars = 14,
                rewardCoins = 70,
                archetype = LevelArchetype.SNIPER_CANYON,
                wallStyle = 1
            )
            7 -> LevelConfig(
                levelNumber = 7,
                title = "Level 7: Laser Labyrinth",
                subtitle = "Survive rotating laser spinners & closing doors",
                targetDistance = 8400f,
                corridorWidth = 1320f,
                themeId = 5, // Sakura / Neon
                missileSpawnInterval = 2.0f,
                maxMissiles = 3,
                airMinesCount = 2,
                laserGatesCount = 4, // Closing doors + sliding gaps
                rotatingLasersCount = 4,
                targetStars = 16,
                rewardCoins = 80,
                archetype = LevelArchetype.LASER_LABYRINTH,
                wallStyle = 2
            )
            8 -> LevelConfig(
                levelNumber = 8,
                title = "Level 8: Abyssal Rings",
                subtitle = "Curved trench packed with orbiting mine rings",
                targetDistance = 8800f,
                corridorWidth = 1360f,
                themeId = 4, // Ocean
                missileSpawnInterval = 1.9f,
                maxMissiles = 4,
                airMinesCount = 6,
                mineFormationsCount = 5,
                corridorCurveAmplitude = 290f,
                corridorCurveFreq = 0.0012f,
                targetStars = 16,
                rewardCoins = 85,
                archetype = LevelArchetype.MINEFIELD_MAZE,
                wallStyle = 4
            )
            9 -> LevelConfig(
                levelNumber = 9,
                title = "Level 9: Tempest Gauntlet",
                subtitle = "Crosswinds, lightning & wall turrets in the dark",
                targetDistance = 9400f,
                corridorWidth = 1280f,
                themeId = 2, // Night
                missileSpawnInterval = 1.85f,
                maxMissiles = 4,
                airMinesCount = 3,
                laserGatesCount = 3,
                wallTurretsCount = 4,
                hasStorms = true,
                hasWindZones = true,
                corridorCurveAmplitude = 260f,
                corridorCurveFreq = 0.0013f,
                targetStars = 18,
                rewardCoins = 95,
                archetype = LevelArchetype.STORM_SURGE,
                wallStyle = 0
            )
            10 -> LevelConfig(
                levelNumber = 10,
                title = "Level 10: ★ Coastal Dawn Titan ★",
                subtitle = "Destroy the Sector Boss & reach the Extraction Deck",
                targetDistance = 10200f,
                corridorWidth = 1520f,
                themeId = 3, // Space
                missileSpawnInterval = 1.75f,
                maxMissiles = 4,
                airMinesCount = 4,
                laserGatesCount = 3,
                rotatingLasersCount = 3,
                wallTurretsCount = 4,
                hasStorms = true,
                hasBoss = true,
                targetStars = 20,
                rewardCoins = 180,
                archetype = LevelArchetype.BOSS_ARENA,
                wallStyle = 3
            )
            else -> buildProceduralLevel(lvl)
        }
    }

    private fun pickArchetypeForLevel(lvl: Int): LevelArchetype {
        if (lvl % 10 == 0) return LevelArchetype.BOSS_ARENA
        val pool = arrayOf(
            LevelArchetype.SLALOM_GATES,
            LevelArchetype.MINEFIELD_MAZE,
            LevelArchetype.SNIPER_CANYON,
            LevelArchetype.LASER_LABYRINTH,
            LevelArchetype.STORM_SURGE
        )
        // Deterministic per-level index that avoids predictable 1..5 loops and never repeats previous level
        val idx = ((lvl * 7 + (lvl / 3) * 2 + (lvl / 11)) % pool.size)
        val prevLvl = lvl - 1
        val prevIdx = if (prevLvl % 10 == 0) -1 else ((prevLvl * 7 + (prevLvl / 3) * 2 + (prevLvl / 11)) % pool.size)
        val finalIdx = if (idx == prevIdx) (idx + 1) % pool.size else idx
        return pool[finalIdx]
    }

    private fun buildProceduralLevel(lvl: Int): LevelConfig {
        val isBossLevel = (lvl % 10 == 0)
        val isMajorBoss = (lvl % 50 == 0)
        val rng = kotlin.random.Random(lvl * 31337 + 997)

        val sectorIndex = ((lvl - 1) / 10).coerceIn(0, SECTOR_NAMES.size - 1)
        val sectorName = SECTOR_NAMES[sectorIndex]
        val stageInSector = ((lvl - 1) % 10) + 1
        val archetype = pickArchetypeForLevel(lvl)
        val biome = LevelBiome.forLevel(lvl)

        // Organic distance pacing: alternates brisk sprints and epic gauntlets while scaling up
        val pacingWave = when (rng.nextInt(3)) {
            0 -> -90  // Fast intense sprint
            1 -> 0    // Standard run
            else -> 130 // Longer endurance run
        }
        val baseMeters = (660 + (lvl - 10) * 3.8f).toInt().coerceAtMost(2450)
        val distanceMeters = (baseMeters + pacingWave).coerceIn(540, 2600)
        val targetDist = distanceMeters * 10f

        // Corridor width & S-curve unpredictability (each level feels physically shaped differently!)
        val baseCorridor = when (archetype) {
            LevelArchetype.SNIPER_CANYON -> 1080f + rng.nextInt(140)
            LevelArchetype.SLALOM_GATES -> 1180f + rng.nextInt(160)
            LevelArchetype.LASER_LABYRINTH -> 1240f + rng.nextInt(160)
            LevelArchetype.STORM_SURGE -> 1280f + rng.nextInt(180)
            LevelArchetype.MINEFIELD_MAZE -> 1360f + rng.nextInt(180)
            LevelArchetype.BOSS_ARENA -> 1480f + rng.nextInt(120)
            LevelArchetype.OPEN_RUN -> 1440f
        }
        val corridorWidth = (baseCorridor - (lvl * 0.20f)).coerceAtLeast(1000f)

        val hasCurve = (archetype == LevelArchetype.SNIPER_CANYON) || (rng.nextFloat() < 0.48f)
        val curveAmp = if (hasCurve) (230f + rng.nextFloat() * 210f) else 0f
        val curveFreq = 0.0010f + rng.nextFloat() * 0.0007f

        // Missile intensity varies per level so difficulty spikes and breathes naturally
        val baseInterval = (2.15f - (lvl - 10) * 0.0026f).coerceIn(0.90f, 2.15f)
        val interval = (baseInterval + (rng.nextFloat() - 0.5f) * 0.25f).coerceIn(0.85f, 2.3f)
        val maxM = (3 + (lvl / 85) + if (rng.nextFloat() < 0.25f) 1 else 0).coerceIn(3, 7)

        // Primary archetype hurdles + surprise secondary twist so players can NEVER predict the layout!
        val tier = (lvl / 22).coerceAtMost(12)
        val surpriseTwist = rng.nextInt(4) // 0=extra turrets, 1=rotating lasers, 2=mine rings, 3=wind/storm

        val laserGates = when (archetype) {
            LevelArchetype.SLALOM_GATES -> 6 + tier + rng.nextInt(2)
            LevelArchetype.LASER_LABYRINTH -> 4 + (tier / 2) + rng.nextInt(2)
            LevelArchetype.MINEFIELD_MAZE -> rng.nextInt(3) // 0..2 surprise gates
            LevelArchetype.SNIPER_CANYON -> 2 + (tier / 3) + rng.nextInt(2)
            LevelArchetype.STORM_SURGE -> 2 + (tier / 3) + rng.nextInt(2)
            LevelArchetype.BOSS_ARENA -> 3 + (tier / 2)
            LevelArchetype.OPEN_RUN -> 2
        }
        val rotatingLasers = when (archetype) {
            LevelArchetype.LASER_LABYRINTH -> 4 + (tier / 2) + rng.nextInt(2)
            LevelArchetype.BOSS_ARENA -> 3 + (tier / 3)
            else -> if (surpriseTwist == 1) 2 + (tier / 4) else 0
        }
        val wallTurrets = when (archetype) {
            LevelArchetype.SNIPER_CANYON -> 6 + tier + rng.nextInt(2)
            LevelArchetype.BOSS_ARENA -> 4 + (tier / 2)
            else -> if (surpriseTwist == 0) 3 + (tier / 3) else 0
        }
        val mineFormations = when (archetype) {
            LevelArchetype.MINEFIELD_MAZE -> 4 + (tier / 2) + rng.nextInt(2)
            LevelArchetype.BOSS_ARENA -> 2
            else -> if (surpriseTwist == 2) 2 + (tier / 4) else 0
        }
        val looseMines = when (archetype) {
            LevelArchetype.MINEFIELD_MAZE -> 6 + tier
            else -> 1 + rng.nextInt(3) + (tier / 3)
        }
        val hasStorms = (archetype == LevelArchetype.STORM_SURGE || isMajorBoss || (surpriseTwist == 3 && lvl >= 14))
        val hasWindZones = (archetype == LevelArchetype.STORM_SURGE || (surpriseTwist == 3 && rng.nextBoolean()))

        val title = when {
            isMajorBoss -> "Level $lvl: ★ APEX TITAN: ${biome.name} ★"
            isBossLevel -> "Level $lvl: Titan Nemesis - ${biome.name}"
            else -> "Level $lvl: ${biome.name} - ${archetype.badge}"
        }

        val subtitle = when {
            isMajorBoss -> "DEFEAT APEX BOSS & REACH CARRIER (${distanceMeters}m)"
            isBossLevel -> "Destroy the Sector Titan to unlock Carrier (${distanceMeters}m)"
            else -> "${archetype.tip} (${distanceMeters}m)"
        }

        return LevelConfig(
            levelNumber = lvl,
            title = title,
            subtitle = subtitle,
            targetDistance = targetDist,
            corridorWidth = corridorWidth,
            themeId = lvl % 6,
            missileSpawnInterval = interval,
            maxMissiles = maxM,
            airMinesCount = looseMines,
            laserGatesCount = laserGates,
            hasStorms = hasStorms,
            hasBoss = isBossLevel,
            targetStars = (10 + (lvl * 0.08f)).toInt().coerceIn(10, 45),
            rewardCoins = if (isMajorBoss) 300 + lvl * 3 else if (isBossLevel) 150 + lvl * 2 else 45 + (lvl * 0.7f).toInt(),
            archetype = archetype,
            corridorCurveAmplitude = curveAmp,
            corridorCurveFreq = curveFreq,
            rotatingLasersCount = rotatingLasers,
            wallTurretsCount = wallTurrets,
            hasWindZones = hasWindZones,
            mineFormationsCount = mineFormations,
            wallStyle = biome.wallPattern.ordinal,
            stageInSector = stageInSector
        )
    }
}
