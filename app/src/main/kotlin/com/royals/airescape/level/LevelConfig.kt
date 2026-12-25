package com.royals.airescape.level

import com.royals.airescape.data.Constants
import com.royals.airescape.entity.MissileType
import kotlin.random.Random

/**
 * Primary gameplay mode for a level.
 */
enum class MissionType(val displayName: String) {
    CANYON_RUN("Canyon Run"),
    CHECKPOINT_RECON("Checkpoint Recon"),
    STEALTH_RADAR("Stealth Radar"),
    LOCKDOWN_SURVIVAL("Lockdown Survival"),
    TARGET_STRIKE("Target Strike")
}

enum class LevelMode {
    CANYON_RUN,
    CHECKPOINT_RECON,
    STEALTH_RADAR,
    TARGET_STRIKE,
    LOCKDOWN_SURVIVAL;

    fun toMissionType(): MissionType = when (this) {
        CANYON_RUN -> MissionType.CANYON_RUN
        CHECKPOINT_RECON -> MissionType.CHECKPOINT_RECON
        STEALTH_RADAR -> MissionType.STEALTH_RADAR
        TARGET_STRIKE -> MissionType.TARGET_STRIKE
        LOCKDOWN_SURVIVAL -> MissionType.LOCKDOWN_SURVIVAL
    }
}

/**
 * Sector identity profile that drives theme, hazard emphasis, and missile mix.
 */
data class SectorProfile(
    val themeId: Int,
    val hasStorms: Boolean = false,
    val windBias: Int = 0,          // 0=none, 1=tailwind, 2=crosswind
    val turretWeight: Float = 0.25f,
    val rotatingLaserWeight: Float = 0.25f,
    val splitBarrierWeight: Float = 0.30f,
    val stealthBias: Boolean = false,
    val preferredMissiles: List<MissileType> = listOf(
        MissileType.HOMING,
        MissileType.STRAIGHT,
        MissileType.BOUNCING,
        MissileType.CLUSTER
    )
)

/**
 * Configuration and metadata for a single game level.
 * Defines the target distance, theme, gameplay mode, difficulty scaling, and hurdles.
 */
data class LevelConfig(
    val levelNumber: Int,
    val title: String,
    val subtitle: String,
    val targetDistance: Float, // in world units (e.g. 6000f = 600 meters)
    val corridorWidth: Float = 2200f,
    val themeId: Int = 0,
    val missileSpawnInterval: Float = 2.0f,
    val maxMissiles: Int = 3,
    val airMinesCount: Int = 0,
    val laserGatesCount: Int = 0,
    val hasStorms: Boolean = false,
    val hasBoss: Boolean = false,
    val targetStars: Int = 10,
    val rewardCoins: Int = 50,
    val mode: LevelMode = LevelMode.CANYON_RUN,
    val windZonesCount: Int = 0,
    val hasTailwind: Boolean = false,
    val hasCrosswind: Boolean = false,
    val rotatingLasersCount: Int = 0,
    val splitBarriersCount: Int = 0,
    val radarConesCount: Int = 0,
    val targetDronesCount: Int = 0,
    val wallTurretsCount: Int = 0,
    val reconRingsCount: Int = 0,
    val lockdownDurationSec: Float = 0f,
    val hasWalls: Boolean = false,
    val corridorSeed: Int = levelNumber,
    val curveAmplitude: Float = 0f,
    val missileTypes: List<MissileType> = listOf(MissileType.HOMING),
    val missileSpeedMultiplier: Float = 1.0f,
    val guidedStarArcs: Boolean = false,
    val missionType: MissionType = mode.toMissionType(),
    val arenaRadius: Float = 900f
) {
    val distanceMeters: Int get() = (targetDistance / 10f).toInt()
    val turretsCount: Int get() = wallTurretsCount
}

/**
 * Manages level generation and configuration up to 500 levels.
 * Generates handcrafted milestone experiences for levels 1-10 and
 * deterministic, sector-themed procedural templates across 50 sectors up to Level 500.
 */
object LevelManager {

    const val TOTAL_LEVELS = 500
    private const val MIN_SOLVABLE_CORRIDOR_MULTIPLIER = 4f
    private const val PROCEDURAL_SEED_PRIME = 7919

    /** Name of the ten-level sector that contains [level]. */
    fun sectorName(level: Int): String = SECTOR_NAMES[((level - 1) / 10).coerceIn(0, SECTOR_NAMES.size - 1)]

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

    private fun getSectorProfile(sectorIndex: Int): SectorProfile {
        val name = SECTOR_NAMES[sectorIndex]
        val cycleThemes = intArrayOf(0, 1, 5, 4, 2, 3)
        val defaultTheme = cycleThemes[sectorIndex % cycleThemes.size]

        return when {
            name.contains("Thunder", ignoreCase = true) ||
                name.contains("Storm", ignoreCase = true) ||
                name.contains("Tempest", ignoreCase = true) -> SectorProfile(
                themeId = 4, // Ocean / Stormy sky
                hasStorms = true,
                windBias = 2,
                turretWeight = 0.25f,
                rotatingLaserWeight = 0.30f,
                splitBarrierWeight = 0.35f,
                preferredMissiles = listOf(MissileType.HOMING, MissileType.STRAIGHT, MissileType.BOUNCING)
            )

            name.contains("Citadel", ignoreCase = true) ||
                name.contains("Fortress", ignoreCase = true) ||
                name.contains("Bastion", ignoreCase = true) ||
                name.contains("Redoubt", ignoreCase = true) ||
                name.contains("Bulwark", ignoreCase = true) -> SectorProfile(
                themeId = 2, // Night
                hasStorms = sectorIndex >= 14 && sectorIndex % 2 == 0,
                windBias = 0,
                turretWeight = 0.85f,
                rotatingLaserWeight = 0.75f,
                splitBarrierWeight = 0.50f,
                preferredMissiles = listOf(MissileType.HOMING, MissileType.STRAIGHT, MissileType.CLUSTER)
            )

            name.contains("Phantom", ignoreCase = true) ||
                name.contains("Void", ignoreCase = true) ||
                name.contains("Eclipse", ignoreCase = true) ||
                name.contains("Dark", ignoreCase = true) ||
                name.contains("Obsidian", ignoreCase = true) -> SectorProfile(
                themeId = if (name.contains("Phantom") || name.contains("Void")) 3 else 2,
                hasStorms = false,
                windBias = 1,
                turretWeight = 0.30f,
                rotatingLaserWeight = 0.45f,
                splitBarrierWeight = 0.40f,
                stealthBias = true,
                preferredMissiles = listOf(MissileType.STEALTH, MissileType.HOMING, MissileType.BOUNCING)
            )

            name.contains("Vortex", ignoreCase = true) ||
                name.contains("Horizon", ignoreCase = true) ||
                name.contains("Dunes", ignoreCase = true) -> SectorProfile(
                themeId = if (name.contains("Dunes")) 1 else 4,
                hasStorms = name.contains("Vortex"),
                windBias = 2,
                turretWeight = 0.20f,
                rotatingLaserWeight = 0.40f,
                splitBarrierWeight = 0.55f,
                preferredMissiles = listOf(MissileType.HOMING, MissileType.BOUNCING, MissileType.STRAIGHT)
            )

            name.contains("Nebula", ignoreCase = true) ||
                name.contains("Rift", ignoreCase = true) ||
                name.contains("Orbit", ignoreCase = true) ||
                name.contains("Singularity", ignoreCase = true) ||
                name.contains("Cosmic", ignoreCase = true) -> SectorProfile(
                themeId = 3, // Space
                hasStorms = false,
                windBias = if (sectorIndex % 2 == 0) 1 else 2,
                turretWeight = 0.35f,
                rotatingLaserWeight = 0.65f,
                splitBarrierWeight = 0.60f,
                preferredMissiles = listOf(MissileType.CLUSTER, MissileType.BOUNCING, MissileType.STEALTH, MissileType.HOMING)
            )

            else -> SectorProfile(
                themeId = defaultTheme,
                hasStorms = (sectorIndex % 4 == 3),
                windBias = (sectorIndex % 3),
                turretWeight = 0.40f,
                rotatingLaserWeight = 0.45f,
                splitBarrierWeight = 0.45f,
                stealthBias = (sectorIndex % 5 == 4),
                preferredMissiles = listOf(
                    MissileType.HOMING,
                    MissileType.STRAIGHT,
                    MissileType.BOUNCING,
                    MissileType.CLUSTER,
                    MissileType.STEALTH
                )
            )
        }
    }

    fun getLevel(levelNumber: Int): LevelConfig {
        val lvl = levelNumber.coerceIn(1, TOTAL_LEVELS)

        return when (lvl) {
            1 -> LevelConfig(
                levelNumber = 1,
                title = "Level 1: Coastal Dawn",
                subtitle = "Follow star arcs through the valley (800m)",
                targetDistance = 8000f,
                corridorWidth = 1180f,
                themeId = 0, // Teal Sky
                missileSpawnInterval = 3.4f,
                maxMissiles = 2,
                airMinesCount = 3,
                laserGatesCount = 0,
                hasStorms = false,
                hasBoss = false,
                targetStars = 8,
                rewardCoins = 30,
                mode = LevelMode.CANYON_RUN,
                hasWalls = true,
                curveAmplitude = 80f,
                missileTypes = listOf(MissileType.HOMING),
                missileSpeedMultiplier = 0.75f,
                guidedStarArcs = true
            )

            2 -> LevelConfig(
                levelNumber = 2,
                title = "Level 2: Tailwind Run",
                subtitle = "Ride tailwinds & dodge air mine clusters (1000m)",
                targetDistance = 10000f,
                corridorWidth = 1160f,
                themeId = 4, // Ocean
                missileSpawnInterval = 2.7f,
                maxMissiles = 2,
                airMinesCount = 7,
                laserGatesCount = 0,
                hasStorms = false,
                hasBoss = false,
                targetStars = 10,
                rewardCoins = 40,
                mode = LevelMode.CANYON_RUN,
                hasWalls = true,
                windZonesCount = 2,
                hasTailwind = true,
                curveAmplitude = 110f,
                missileTypes = listOf(MissileType.HOMING),
                missileSpeedMultiplier = 0.82f,
                guidedStarArcs = true
            )

            3 -> LevelConfig(
                levelNumber = 3,
                title = "Level 3: Sky Ring Recon",
                subtitle = "Fly through 3 Recon Rings (1100m)",
                targetDistance = 11000f,
                corridorWidth = 1500f,
                themeId = 0, // Teal Sky
                missileSpawnInterval = 2.6f,
                maxMissiles = 3,
                airMinesCount = 4,
                laserGatesCount = 0,
                hasStorms = false,
                hasBoss = false,
                targetStars = 12,
                rewardCoins = 50,
                mode = LevelMode.CHECKPOINT_RECON,
                reconRingsCount = 3,
                curveAmplitude = 240f,
                missileTypes = listOf(MissileType.HOMING, MissileType.STRAIGHT),
                missileSpeedMultiplier = 0.88f
            )

            4 -> LevelConfig(
                levelNumber = 4,
                title = "Level 4: Split Canyon",
                subtitle = "Pick Safe or Star lanes past rotating lasers (1250m)",
                targetDistance = 12500f,
                corridorWidth = 1180f,
                themeId = 1, // Sunset
                missileSpawnInterval = 2.4f,
                maxMissiles = 3,
                airMinesCount = 4,
                laserGatesCount = 1,
                hasStorms = false,
                hasBoss = false,
                targetStars = 14,
                rewardCoins = 60,
                mode = LevelMode.CANYON_RUN,
                hasWalls = true,
                rotatingLasersCount = 2,
                splitBarriersCount = 2,
                curveAmplitude = 140f,
                missileTypes = listOf(MissileType.HOMING, MissileType.STRAIGHT),
                missileSpeedMultiplier = 0.92f
            )

            5 -> LevelConfig(
                levelNumber = 5,
                title = "Level 5: Shadow Sweep",
                subtitle = "Avoid 3 Radar Cones & Escape (1300m)",
                targetDistance = 13000f,
                corridorWidth = 1400f,
                themeId = 2, // Night
                missileSpawnInterval = 2.3f,
                maxMissiles = 3,
                airMinesCount = 4,
                laserGatesCount = 1,
                hasStorms = false,
                hasBoss = false,
                targetStars = 15,
                rewardCoins = 80,
                mode = LevelMode.STEALTH_RADAR,
                radarConesCount = 3,
                curveAmplitude = 150f,
                missileTypes = listOf(MissileType.HOMING, MissileType.STEALTH),
                missileSpeedMultiplier = 0.95f
            )

            6 -> LevelConfig(
                levelNumber = 6,
                title = "Level 6: Tempest Gale",
                subtitle = "Brave lightning storms & crosswinds (1400m)",
                targetDistance = 14000f,
                corridorWidth = 1140f,
                themeId = 4, // Ocean
                missileSpawnInterval = 2.15f,
                maxMissiles = 3,
                airMinesCount = 6,
                laserGatesCount = 1,
                hasStorms = true,
                hasBoss = false,
                targetStars = 16,
                rewardCoins = 85,
                mode = LevelMode.CANYON_RUN,
                hasWalls = true,
                windZonesCount = 3,
                hasCrosswind = true,
                curveAmplitude = 170f,
                missileTypes = listOf(MissileType.HOMING, MissileType.BOUNCING),
                missileSpeedMultiplier = 0.96f
            )

            7 -> LevelConfig(
                levelNumber = 7,
                title = "Level 7: Drone Hunt",
                subtitle = "Destroy 3 Target Drones to Unlock Gate (1400m)",
                targetDistance = 14000f,
                corridorWidth = 1500f,
                themeId = 1, // Sunset
                missileSpawnInterval = 2.1f,
                maxMissiles = 4,
                airMinesCount = 6,
                laserGatesCount = 1,
                hasStorms = false,
                hasBoss = false,
                targetStars = 16,
                rewardCoins = 95,
                mode = LevelMode.TARGET_STRIKE,
                targetDronesCount = 3,
                curveAmplitude = 140f,
                missileTypes = listOf(MissileType.HOMING, MissileType.STRAIGHT, MissileType.BOUNCING),
                missileSpeedMultiplier = 0.98f
            )

            8 -> LevelConfig(
                levelNumber = 8,
                title = "Level 8: Turret Gauntlet",
                subtitle = "Evade Wall Turret laser sights (1600m)",
                targetDistance = 16000f,
                corridorWidth = 1100f,
                themeId = 2, // Night
                missileSpawnInterval = 2.0f,
                maxMissiles = 4,
                airMinesCount = 6,
                laserGatesCount = 2,
                hasStorms = false,
                hasBoss = false,
                targetStars = 18,
                rewardCoins = 105,
                mode = LevelMode.CANYON_RUN,
                hasWalls = true,
                wallTurretsCount = 4,
                rotatingLasersCount = 2,
                curveAmplitude = 150f,
                missileTypes = listOf(MissileType.HOMING, MissileType.STRAIGHT, MissileType.CLUSTER),
                missileSpeedMultiplier = 1.0f
            )

            9 -> LevelConfig(
                levelNumber = 9,
                title = "Level 9: Arena Lockdown",
                subtitle = "Survive 30s Lockdown against missile waves",
                targetDistance = 6000f,
                corridorWidth = 2000f,
                themeId = 5, // Sakura / Neon
                missileSpawnInterval = 1.85f,
                maxMissiles = 5,
                airMinesCount = 5,
                laserGatesCount = 0,
                hasStorms = false,
                hasBoss = false,
                targetStars = 18,
                rewardCoins = 120,
                mode = LevelMode.LOCKDOWN_SURVIVAL,
                lockdownDurationSec = 30f,
                missileTypes = listOf(
                    MissileType.HOMING,
                    MissileType.STRAIGHT,
                    MissileType.BOUNCING,
                    MissileType.CLUSTER
                ),
                missileSpeedMultiplier = 1.02f
            )

            10 -> LevelConfig(
                levelNumber = 10,
                title = "Level 10: Fortress Titan",
                subtitle = "Breach fortress canyon & defeat the Sector Boss (1800m)",
                targetDistance = 18000f,
                corridorWidth = 1100f,
                themeId = 2, // Night
                missileSpawnInterval = 1.75f,
                maxMissiles = 4,
                airMinesCount = 6,
                laserGatesCount = 2,
                hasStorms = true,
                hasBoss = true,
                targetStars = 20,
                rewardCoins = 200,
                mode = LevelMode.CANYON_RUN,
                hasWalls = true,
                wallTurretsCount = 3,
                rotatingLasersCount = 2,
                splitBarriersCount = 1,
                curveAmplitude = 120f,
                missileTypes = listOf(
                    MissileType.HOMING,
                    MissileType.STRAIGHT,
                    MissileType.CLUSTER,
                    MissileType.STEALTH
                ),
                missileSpeedMultiplier = 1.05f
            )

            else -> buildProceduralLevel(lvl)
        }
    }

    private fun buildProceduralLevel(lvl: Int): LevelConfig {
        val rng = Random(lvl * PROCEDURAL_SEED_PRIME)
        val sectorIndex = ((lvl - 1) / 10).coerceIn(0, SECTOR_NAMES.size - 1)
        val sectorName = SECTOR_NAMES[sectorIndex]
        val posInSector = (lvl - 1) % 10 // 0..9
        val stageInSector = posInSector + 1
        val profile = getSectorProfile(sectorIndex)

        val isBossLevel = (lvl % 10 == 0)
        val isMajorBoss = (lvl % 50 == 0)

        // Determine gameplay mode so no two consecutive levels play the same way:
        // pos 0,2,6,8 -> CHECKPOINT_RECON
        // pos 1,3,5,7 -> CANYON_RUN
        // pos 4 (lvl % 10 == 5) -> STEALTH_RADAR or TARGET_STRIKE
        // pos 9 (lvl % 10 == 0) -> Boss Fortress CANYON_RUN or LOCKDOWN_SURVIVAL
        val mode = when {
            isBossLevel -> {
                if (sectorIndex % 2 == 1) LevelMode.LOCKDOWN_SURVIVAL else LevelMode.CANYON_RUN
            }
            posInSector == 4 -> {
                when {
                    profile.stealthBias -> LevelMode.STEALTH_RADAR
                    profile.turretWeight >= 0.75f -> LevelMode.TARGET_STRIKE
                    rng.nextBoolean() -> LevelMode.STEALTH_RADAR
                    else -> LevelMode.TARGET_STRIKE
                }
            }
            posInSector % 2 == 0 -> LevelMode.CHECKPOINT_RECON
            else -> LevelMode.CANYON_RUN
        }

        // Flight time grows from about 35 seconds at level 11 to under two minutes at level 500
        val baseDistanceMeters = (1400 + (lvl - 1) * 6.0f).toInt()
        val distanceMeters = when (mode) {
            LevelMode.LOCKDOWN_SURVIVAL -> (baseDistanceMeters * 0.65f).toInt().coerceAtLeast(600)
            LevelMode.CHECKPOINT_RECON -> (baseDistanceMeters * 0.90f).toInt()
            else -> baseDistanceMeters
        }
        val targetDist = distanceMeters * 10f

        // Canyons are narrow enough to keep both rock faces in view; open levels get more room
        val corridorWidth = when {
            mode == LevelMode.CANYON_RUN && isBossLevel -> 1100f
            mode == LevelMode.CANYON_RUN -> 1160f - lvl * 0.28f
            else -> 1500f
        }.coerceAtLeast(Constants.PLAYER_RADIUS * MIN_SOLVABLE_CORRIDOR_MULTIPLIER + 200f)

        // Missile pacing and caps
        val interval = (2.35f - (lvl - 1) * 0.0022f).coerceIn(1.25f, 2.35f)
        val maxM = (3 + (lvl / 160)).coerceIn(3, 6)
        val speedMult = (1.0f + (lvl - 10) * 0.0007f).coerceIn(1.0f, 1.35f)

        // Hazard counts driven by sector profile + progression
        val progressFactor = lvl / 500f
        val mines = (4 + (lvl * 0.16f).toInt() + rng.nextInt(0, 3)).coerceIn(4, 95)
        val lasers = (2 + (lvl * 0.09f).toInt() + if (profile.rotatingLaserWeight > 0.6f) 2 else 0).coerceIn(2, 48)

        val storm = profile.hasStorms || isMajorBoss || (lvl % 12 == 0)

        val windZones = when {
            mode == LevelMode.LOCKDOWN_SURVIVAL -> 0
            profile.windBias > 0 || (mode == LevelMode.CANYON_RUN && rng.nextFloat() < 0.45f) ->
                (2 + (progressFactor * 4).toInt() + rng.nextInt(0, 2)).coerceIn(2, 7)
            else -> 0
        }
        val hasTailwind = windZones > 0 && (profile.windBias == 1 || (profile.windBias == 0 && rng.nextBoolean()))
        val hasCrosswind = windZones > 0 && (profile.windBias == 2 || !hasTailwind)

        val rotatingLasers = if (mode == LevelMode.CANYON_RUN || isBossLevel) {
            if (rng.nextFloat() < profile.rotatingLaserWeight + 0.2f) {
                (1 + (progressFactor * 5).toInt() + rng.nextInt(0, 2)).coerceIn(1, 8)
            } else 0
        } else 0

        val splitBarriers = if (mode == LevelMode.CANYON_RUN && !isBossLevel) {
            if (rng.nextFloat() < profile.splitBarrierWeight + 0.15f) {
                (1 + (progressFactor * 4).toInt() + rng.nextInt(0, 2)).coerceIn(1, 6)
            } else 0
        } else 0

        val wallTurrets = if (mode == LevelMode.CANYON_RUN || isBossLevel) {
            if (rng.nextFloat() < profile.turretWeight + if (isBossLevel) 0.4f else 0f) {
                (2 + (progressFactor * 6).toInt() + rng.nextInt(0, 2)).coerceIn(2, 10)
            } else 0
        } else 0

        val radarCones = if (mode == LevelMode.STEALTH_RADAR) {
            (3 + (sectorIndex / 8) + rng.nextInt(0, 2)).coerceIn(3, 10)
        } else 0

        val targetDrones = if (mode == LevelMode.TARGET_STRIKE) {
            (3 + (sectorIndex / 10) + rng.nextInt(0, 2)).coerceIn(3, 9)
        } else 0

        val reconRings = if (mode == LevelMode.CHECKPOINT_RECON) {
            (4 + (sectorIndex / 12) + rng.nextInt(0, 2)).coerceIn(4, 10)
        } else 0

        val lockdownDuration = if (mode == LevelMode.LOCKDOWN_SURVIVAL) {
            (30f + (sectorIndex / 5) * 5f).coerceIn(30f, 60f)
        } else 0f

        val curveAmp = when (mode) {
            LevelMode.CHECKPOINT_RECON -> (220f + rng.nextFloat() * 140f).coerceAtMost(380f)
            LevelMode.CANYON_RUN -> 100f + rng.nextFloat() * 70f + progressFactor * 40f
            LevelMode.STEALTH_RADAR -> (100f + rng.nextFloat() * 100f)
            else -> 0f
        }

        val missileTypes = when (mode) {
            LevelMode.STEALTH_RADAR -> listOf(MissileType.STEALTH, MissileType.HOMING)
            LevelMode.LOCKDOWN_SURVIVAL -> listOf(
                MissileType.HOMING,
                MissileType.STRAIGHT,
                MissileType.BOUNCING,
                MissileType.CLUSTER,
                MissileType.STEALTH
            )
            else -> profile.preferredMissiles
        }

        val title = when {
            isMajorBoss -> "Level $lvl: Apex Titan - $sectorName"
            isBossLevel && mode == LevelMode.LOCKDOWN_SURVIVAL -> "Level $lvl: Lockdown Boss - $sectorName"
            isBossLevel -> "Level $lvl: Titan Nemesis - $sectorName"
            mode == LevelMode.CHECKPOINT_RECON -> "Level $lvl: $sectorName - Recon $stageInSector"
            mode == LevelMode.STEALTH_RADAR -> "Level $lvl: $sectorName - Stealth Ops"
            mode == LevelMode.TARGET_STRIKE -> "Level $lvl: $sectorName - Drone Strike"
            else -> "Level $lvl: $sectorName - Stage $stageInSector"
        }

        val subtitle = buildDynamicSubtitle(
            mode = mode,
            isBossLevel = isBossLevel,
            isMajorBoss = isMajorBoss,
            distanceMeters = distanceMeters,
            reconRings = reconRings,
            radarCones = radarCones,
            targetDrones = targetDrones,
            lockdownDurationSec = lockdownDuration,
            hasStorms = storm,
            windZones = windZones,
            wallTurrets = wallTurrets,
            splitBarriers = splitBarriers
        )

        return LevelConfig(
            levelNumber = lvl,
            title = title,
            subtitle = subtitle,
            targetDistance = targetDist,
            corridorWidth = corridorWidth,
            themeId = profile.themeId,
            missileSpawnInterval = interval,
            maxMissiles = maxM,
            airMinesCount = mines,
            laserGatesCount = lasers,
            hasStorms = storm,
            hasBoss = isBossLevel,
            targetStars = (10 + (lvl * 0.13f)).toInt().coerceIn(10, 75),
            rewardCoins = if (isMajorBoss) 350 + lvl * 3 else if (isBossLevel) 180 + lvl * 2 else 45 + (lvl * 0.85f).toInt(),
            mode = mode,
            hasWalls = mode == LevelMode.CANYON_RUN,
            windZonesCount = windZones,
            hasTailwind = hasTailwind,
            hasCrosswind = hasCrosswind,
            rotatingLasersCount = rotatingLasers,
            splitBarriersCount = splitBarriers,
            radarConesCount = radarCones,
            targetDronesCount = targetDrones,
            wallTurretsCount = wallTurrets,
            reconRingsCount = reconRings,
            lockdownDurationSec = lockdownDuration,
            curveAmplitude = curveAmp,
            missileTypes = missileTypes,
            missileSpeedMultiplier = speedMult,
            guidedStarArcs = (mode == LevelMode.CHECKPOINT_RECON || splitBarriers > 0)
        )
    }

    private fun buildDynamicSubtitle(
        mode: LevelMode,
        isBossLevel: Boolean,
        isMajorBoss: Boolean,
        distanceMeters: Int,
        reconRings: Int,
        radarCones: Int,
        targetDrones: Int,
        lockdownDurationSec: Float,
        hasStorms: Boolean,
        windZones: Int,
        wallTurrets: Int,
        splitBarriers: Int
    ): String {
        return when (mode) {
            LevelMode.CHECKPOINT_RECON ->
                "Fly through $reconRings Recon Rings (${distanceMeters}m)"
            LevelMode.STEALTH_RADAR ->
                "Avoid $radarCones Radar Cones & Escape (${distanceMeters}m)"
            LevelMode.TARGET_STRIKE ->
                "Destroy $targetDrones Jammers to Unlock Gate (${distanceMeters}m)"
            LevelMode.LOCKDOWN_SURVIVAL -> {
                val secs = lockdownDurationSec.toInt()
                if (isMajorBoss) "Survive ${secs}s Lockdown & Defeat Apex Boss"
                else if (isBossLevel) "Survive ${secs}s Lockdown & Defeat Sector Boss"
                else "Survive ${secs}s Arena Lockdown"
            }
            LevelMode.CANYON_RUN -> when {
                isMajorBoss -> "DEFEAT APEX BOSS & REACH CARRIER (${distanceMeters}m)"
                isBossLevel -> "Breach Fortress & Defeat Sector Titan (${distanceMeters}m)"
                hasStorms && windZones > 0 -> "Brave Lightning Storms & Winds (${distanceMeters}m)"
                wallTurrets > 0 -> "Evade Wall Turrets & Reach Carrier (${distanceMeters}m)"
                splitBarriers > 0 -> "Choose Safe or Star Lanes to Carrier (${distanceMeters}m)"
                windZones > 0 -> "Ride Wind Currents to Carrier (${distanceMeters}m)"
                else -> "Reach the extraction carrier at ${distanceMeters}m"
            }
        }
    }
}
