package com.royals.airescape.entity

import android.graphics.Path
import com.royals.airescape.data.Constants
import com.royals.airescape.data.Loadout
import com.royals.airescape.data.PlaneAbility
import com.royals.airescape.engine.HapticHelper
import com.royals.airescape.engine.SoundManager
import com.royals.airescape.level.*
import com.royals.airescape.util.CollisionUtil
import com.royals.airescape.util.Vector2
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sqrt
import kotlin.math.sin
import kotlin.random.Random

/**
 * Central game orchestrator.
 *
 * Owns every game entity, handles spawning, collision detection,
 * scoring, camera tracking, and delegates update / render to each entity.
 */
class EntityManager {

    // ── Core entities ──────────────────────────────────────────────
    lateinit var player: Player
        private set
    val missiles: MutableList<Missile> = mutableListOf()
    val stars: MutableList<Star> = mutableListOf()
    val powerUps: MutableList<PowerUp> = mutableListOf()
    val playerBullets: MutableList<PlayerBullet> = mutableListOf()
    val explosions: MutableList<Explosion> = mutableListOf()
    val bosses: MutableList<BossMissile> = mutableListOf()
    val floatingTexts: MutableList<FloatingText> = mutableListOf()

    // ── Level Campaign Mode ──────────────────────────────────────────
    var isLevelMode: Boolean = true
    var levelConfig: LevelConfig? = null
    var corridorPath: CorridorPath? = null
        private set
    var wallWarningActive: Boolean = false
        private set
    var wallWarningIntensity: Float = 0f
        private set
    private var wallBounceVelocityX: Float = 0f
    private var wallWarningChirpCooldown: Float = 0f
    val airMines: MutableList<AirMine> = mutableListOf()
    val laserGates: MutableList<LaserGate> = mutableListOf()
    val lightningHazards: MutableList<LightningHazard> = mutableListOf()
    val splitBarriers: MutableList<SplitBarrier> = mutableListOf()
    val wallTurrets: MutableList<WallTurret> = mutableListOf()
    val turretProjectiles: MutableList<TurretProjectile> = mutableListOf()
    val rotatingLasers: MutableList<RotatingLaser> = mutableListOf()
    val windZones: MutableList<WindZone> = mutableListOf()
    val checkpointRings: MutableList<CheckpointRing> = mutableListOf()
    val radarCones: MutableList<RadarCone> = mutableListOf()
    val targetDrones: MutableList<TargetDrone> = mutableListOf()
    var checkpointsCleared: Int = 0
        private set
    var targetsDestroyed: Int = 0
        private set
    var totalTargets: Int = 0
        private set
    var stealthSpotted: Boolean = false
        private set
    var lockdownTimer: Float = 0f
        private set
    private var lockedWarnCooldown: Float = 0f

    val missionMode: LevelMode
        get() = levelConfig?.mode ?: LevelMode.CANYON_RUN

    /** Sector boss of a milestone level still has to be beaten before the exit opens. */
    var bossDefeated: Boolean = false
        private set
    private val bossPending: Boolean
        get() = levelConfig?.hasBoss == true && !bossDefeated

    val isExtractionLocked: Boolean
        get() = bossPending || when (missionMode) {
            LevelMode.CHECKPOINT_RECON -> checkpointRings.isNotEmpty() && checkpointsCleared < checkpointRings.size
            LevelMode.TARGET_STRIKE -> totalTargets > 0 && targetsDestroyed < totalTargets
            LevelMode.LOCKDOWN_SURVIVAL -> lockdownTimer > 0f
            else -> false
        }

    /** Hits the plane can still take. Endless mode keeps the classic one-hit rule. */
    var hull: Int = 1
        private set
    var maxHull: Int = 1
        private set

    /** Total star value placed in the current level. */
    var starsAvailable: Int = 0
        private set

    var finishLine: FinishLine? = null
    var levelWon: Boolean = false
    var levelProgress: Float = 0f
    var playerHitTaken: Boolean = false
    var lockdownBeamAngle: Float = 0f
        private set

    // ── Camera (top-left corner of the viewport in world space) ───
    var cameraX: Float = 0f
        private set
    var cameraY: Float = 0f
        private set
    private var currentLeadX: Float = 0f
    private var currentLeadY: Float = 0f

    // ── Spawn timers ───────────────────────────────────────────────
    private var missileSpawnTimer: Float = 0f
    private var starSpawnTimer: Float = 0f
    private var powerUpSpawnTimer: Float = 0f
    private var currentMissileInterval: Float = Constants.MISSILE_SPAWN_INITIAL

    // ── Score / stats ──────────────────────────────────────────────
    var score: Int = 0
        private set
    var starsCollected: Int = 0
        private set
    var survivalTime: Float = 0f
        private set
    var gameOver: Boolean = false
        private set

    // ── Viewport dimensions (screen size) ──────────────────────────
    var screenWidth: Float = 1080f
        private set
    var screenHeight: Float = 1920f
        private set

    // ── Mode ───────────────────────────────────────────────────────
    var hardMode: Boolean = false
        private set

    // Accumulator for survival-time based scoring
    private var scoreTimeAccumulator: Float = 0f

    // ── Combo / streak system ────────────────────────────────────────
    /** Consecutive stars collected without being hit. */
    var starStreak: Int = 0
        private set
    /** Missiles destroyed without player taking a hit. */
    var missileDestroyStreak: Int = 0
        private set
    /** True when star streak bonus is active (visual feedback). */
    var comboActive: Boolean = false
        private set
    /** Total missiles destroyed this game (for daily challenges). */
    var missilesDestroyed: Int = 0
        private set
    /** Shields collected this game (for daily challenges). */
    var shieldsCollected: Int = 0
        private set

    // ── Boss fight ───────────────────────────────────────────────────
    private var bossSpawnTimer: Float = 0f
    private var nextBossTime: Float = Constants.BOSS_SPAWN_INTERVAL_MIN
    /** True while a boss is alive on screen. */
    val bossAlive: Boolean get() = bosses.any { it.alive }

    // ── Spawn counter for logarithmic difficulty ─────────────────────
    private var spawnCount: Int = 0

    // ── Screen shake ─────────────────────────────────────────────────
    var shakeTimer: Float = 0f
        private set
    var shakeIntensity: Float = 0f
        private set
    private var shakeDuration: Float = Constants.SHAKE_DURATION

    /** Current shake offset for camera (read by GameScreen). */
    var shakeOffsetX: Float = 0f
        private set
    var shakeOffsetY: Float = 0f
        private set

    // ── Near-miss micro-feedback ─────────────────────────────────────
    var nearMissFlashTimer: Float = 0f
        private set
    val nearMissFlashDuration: Float = 0.22f
    var nearMissWhooshPos: Vector2 = Vector2.ZERO
        private set

    // ── Close-call combo ─────────────────────────────────────────────
    /** Steps gained by passing close to missiles. A pass at arm's length gives one, a razor-thin one two. */
    private var dareSteps: Int = 0
    /** Seconds until the combo runs out. Every new pass refills it. */
    var dareTimer: Float = 0f
        private set
    /** Current score multiplier from the combo: 1, 2, 3 or 5. */
    val dareMultiplier: Int
        get() = when {
            dareSteps >= 5 -> 5
            dareSteps >= 3 -> 3
            dareSteps >= 1 -> 2
            else -> 1
        }
    /** Close passes made this flight that count toward parts. */
    var comboPasses: Int = 0
        private set
    var bossesDefeated: Int = 0
        private set
    /** Real seconds of slow motion left. The flight screen owns the clock, so it counts this down. */
    var focusTimer: Float = 0f
    private var focusRest: Float = 0f

    // ── Initialisation ─────────────────────────────────────────────

    fun init(
        screenWidth: Float,
        screenHeight: Float,
        planeType: Int = 0,
        planeColor: Int = Constants.PLAYER_DEFAULT_COLOR.toInt(),
        hardMode: Boolean = false,
        levelConfig: LevelConfig? = null,
        loadout: Loadout = Loadout()
    ) {
        this.screenWidth = screenWidth
        this.screenHeight = screenHeight
        this.hardMode = hardMode
        this.levelConfig = levelConfig
        this.isLevelMode = (levelConfig != null)
        this.levelWon = false
        this.playerHitTaken = false
        this.levelProgress = 0f
        this.corridorPath = null
        this.wallWarningActive = false
        this.wallWarningIntensity = 0f
        this.wallBounceVelocityX = 0f
        this.wallWarningChirpCooldown = 0f

        // Clear collections
        missiles.clear()
        stars.clear()
        powerUps.clear()
        playerBullets.clear()
        explosions.clear()
        bosses.clear()
        floatingTexts.clear()
        airMines.clear()
        laserGates.clear()
        lightningHazards.clear()
        splitBarriers.clear()
        wallTurrets.clear()
        turretProjectiles.clear()
        rotatingLasers.clear()
        windZones.clear()
        checkpointRings.clear()
        radarCones.clear()
        targetDrones.clear()
        checkpointsCleared = 0
        targetsDestroyed = 0
        totalTargets = 0
        stealthSpotted = false
        lockdownTimer = 0f
        lockedWarnCooldown = 0f
        finishLine = null
        bossDefeated = false
        maxHull = when {
            levelConfig == null -> 1
            levelConfig.targetDistance > 30000f -> CAMPAIGN_HULL + 1 // Long flights get one more
            else -> CAMPAIGN_HULL
        } + loadout.extraHull
        hull = maxHull
        lockdownBeamAngle = 0f
        starsAvailable = 0

        // Reset score / timers
        score = 0
        starsCollected = 0
        survivalTime = 0f
        gameOver = false
        missileSpawnTimer = 0f
        starSpawnTimer = 0f
        powerUpSpawnTimer = 0f
        currentMissileInterval = Constants.MISSILE_SPAWN_INITIAL
        scoreTimeAccumulator = 0f
        starStreak = 0
        missileDestroyStreak = 0
        comboActive = false
        missilesDestroyed = 0
        shieldsCollected = 0
        bossSpawnTimer = 0f
        nextBossTime = Constants.BOSS_SPAWN_INTERVAL_MIN +
            Random.nextFloat() * (Constants.BOSS_SPAWN_INTERVAL_MAX - Constants.BOSS_SPAWN_INTERVAL_MIN)
        spawnCount = 0
        shakeTimer = 0f
        shakeIntensity = 0f
        shakeDuration = Constants.SHAKE_DURATION
        shakeOffsetX = 0f
        shakeOffsetY = 0f
        nearMissFlashTimer = 0f
        nearMissWhooshPos = Vector2.ZERO
        dareSteps = 0
        dareTimer = 0f
        focusTimer = 0f
        focusRest = 0f
        comboPasses = 0
        bossesDefeated = 0
        currentLeadX = 0f
        currentLeadY = 0f

        // Create player at origin (camera will center on it)
        player = Player().apply {
            position = Vector2(0f, 0f)
            this.planeType = planeType
            this.planeColor = planeColor
            this.hardMode = hardMode
            this.loadout = loadout
            if (loadout.startShield) activateShield()
        }

        // Initialize camera
        cameraX = player.position.x - screenWidth / 2f
        cameraY = player.position.y - screenHeight * VIEW_ANCHOR_Y

        if (levelConfig != null) {
            setupLevelEntities(levelConfig!!)
        }
    }

    private fun clampInsideCorridorX(x: Float, y: Float, margin: Float): Float {
        val path = corridorPath ?: return x
        val left = path.getLeftWallX(y) + margin
        val right = path.getRightWallX(y) - margin
        return if (left <= right) x.coerceIn(left, right) else path.centerX(y)
    }

    private fun setupLevelEntities(config: LevelConfig) {
        val dist = config.targetDistance
        val halfW = config.corridorWidth / 2f
        // Everything below draws from one seeded source, so a level is identical on every attempt.
        val rng = Random(config.levelNumber * 48271 + 11)

        val isLockdown = config.mode == LevelMode.LOCKDOWN_SURVIVAL
        corridorPath = if (config.hasWalls && !isLockdown) {
            CorridorPath(
                levelNumber = config.levelNumber,
                targetDistance = dist,
                baseCorridorWidth = config.corridorWidth,
                corridorSeed = config.corridorSeed,
                curveAmplitude = config.curveAmplitude,
                narrowingFactor = (0.10f + config.levelNumber * 0.0006f).coerceAtMost(0.28f)
            )
        } else null

        finishLine = if (isLockdown) {
            FinishLine(yPosition = 0f, corridorWidth = 230f, xPosition = 0f, isPortal = true)
        } else {
            FinishLine(yPosition = -dist, corridorWidth = (corridorPath?.halfWidth(-dist) ?: halfW) * 2f)
        }

        totalTargets = config.targetDronesCount
        lockdownTimer = if (isLockdown) config.lockdownDurationSec.takeIf { it > 0f } ?: 25f else 0f
        if (config.mode == LevelMode.TARGET_STRIKE) player.hasBuiltInGun = true

        if (isLockdown) setupArena(config, rng) else setupEncounters(config, rng, dist, halfW)

        finishLine?.isLocked = isExtractionLocked
        starsAvailable = stars.sumOf { it.value }
    }

    /** Mines and star rings around the centre of the lockdown arena. */
    private fun setupArena(config: LevelConfig, rng: Random) {
        val r = config.arenaRadius
        val mines = config.airMinesCount.coerceAtMost(8)
        val turn = rng.nextFloat() * PI.toFloat()
        for (i in 0 until mines) {
            val a = turn + i * 2f * PI.toFloat() / mines
            airMines.add(AirMine(Vector2(cos(a) * r * 0.72f, sin(a) * r * 0.72f)))
        }
        for (ring in 0..2) {
            val count = 8 + ring * 4
            for (i in 0 until count) {
                val a = turn + (i + 0.5f) * 2f * PI.toFloat() / count
                val d = r * (0.32f + ring * 0.24f)
                val pos = Vector2(cos(a) * d, sin(a) * d)
                if (airMines.none { it.position.distance(pos) < 90f }) stars.add(Star(pos, value = if (ring == 2) 2 else 1))
            }
        }
        powerUps.add(PowerUp(Vector2(0f, -r * 0.45f), PowerUpType.SHIELD))
        powerUps.add(PowerUp(Vector2(0f, r * 0.55f), PowerUpType.BULLET_SHOOT))
    }

    private enum class Encounter { SPLIT, GATE, ROTOR, MINES, TURRETS, STORM, WIND, RING, RADAR, DRONE }

    /**
     * Lays the level out as a chain of separate encounters with breathing room between them,
     * instead of scattering hazards independently on top of each other.
     */
    private fun setupEncounters(config: LevelConfig, rng: Random, dist: Float, halfW: Float) {
        val slots = planEncounters(config, rng, dist)
        val spacing = (dist - FIRST_ENCOUNTER - LAST_ENCOUNTER_GAP) / (slots.size - 1).coerceAtLeast(1)
        val counters = IntArray(Encounter.entries.size)
        for ((slot, kind) in slots.withIndex()) {
            val y = -(FIRST_ENCOUNTER + slot * spacing)
            val i = counters[kind.ordinal]++
            val cx = corridorPath?.centerX(y) ?: 0f
            val hw = corridorPath?.halfWidth(y) ?: halfW
            val side = if (rng.nextBoolean()) 1f else -1f
            when (kind) {
                Encounter.SPLIT -> placeSplit(config, y, cx, hw, i)
                Encounter.GATE -> {
                    // One side stays open; the wait-or-swerve choice alternates
                    val span = hw * (1.10f + 0.25f * (config.levelNumber / 500f))
                    val shift = side * hw * 0.24f
                    laserGates.add(
                        LaserGate(
                            yPosition = y,
                            xStart = clampInsideCorridorX(cx + shift - span / 2f, y, 60f),
                            xEnd = clampInsideCorridorX(cx + shift + span / 2f, y, 60f),
                            cyclePeriod = 3.0f + (i % 3) * 0.5f,
                            activeRatio = 0.55f
                        )
                    )
                }
                Encounter.ROTOR -> {
                    val arm = (hw * 0.50f).coerceIn(170f, 340f)
                    rotatingLasers.add(
                        RotatingLaser(
                            centerPos = Vector2(cx + side * hw * 0.22f, y),
                            armLength = arm,
                            armCount = if (config.levelNumber < 20) 1 else 2,
                            angularSpeed = side * (1.0f + (i % 3) * 0.22f),
                            initialAngle = rng.nextFloat() * 6.28f
                        )
                    )
                }
                Encounter.MINES -> placeMines(rng, y, cx, hw, side, (config.airMinesCount / 12).coerceIn(0, 3))
                Encounter.TURRETS -> {
                    val pair = config.levelNumber >= 40 && i % 2 == 1
                    for (left in if (pair) listOf(true, false) else listOf(side < 0f)) {
                        val ty = if (left) y - 120f else y + 120f
                        val tx = corridorPath?.let { if (left) it.getLeftWallX(ty) + 40f else it.getRightWallX(ty) - 40f }
                            ?: if (left) -halfW * 0.6f else halfW * 0.6f
                        wallTurrets.add(WallTurret(Vector2(tx, ty), isLeftMounted = left))
                    }
                }
                Encounter.STORM -> lightningHazards.add(
                    LightningHazard(
                        xStart = clampInsideCorridorX(cx - side * hw * 0.8f, y + 200f, 40f), yStart = y + 200f,
                        xEnd = clampInsideCorridorX(cx + side * hw * 0.8f, y - 200f, 40f), yEnd = y - 200f,
                        strikeInterval = 3.4f + (i % 2) * 0.9f
                    )
                )
                Encounter.WIND -> {
                    val across = config.hasCrosswind && (!config.hasTailwind || i % 2 == 0)
                    val zoneHalf = hw * 0.9f
                    windZones.add(
                        WindZone(cx - zoneHalf, y - 260f, cx + zoneHalf, y + 260f, if (across) Vector2(side * 210f, 0f) else Vector2(0f, -250f))
                    )
                }
                Encounter.RING -> checkpointRings.add(
                    CheckpointRing(
                        index = i,
                        totalCount = config.reconRingsCount,
                        pos = Vector2(clampInsideCorridorX(cx + sin(i * 1.9f + config.levelNumber) * hw * 0.5f, y, 150f), y)
                    ).apply { isActive = i == 0 }
                )
                Encounter.RADAR -> radarCones.add(
                    RadarCone(
                        pos = Vector2(cx + (if (i % 2 == 0) -1f else 1f) * hw * 0.30f, y),
                        angle = i * 1.3f,
                        sweepSpeed = (if (i % 2 == 0) 1f else -1f) * (0.95f + config.levelNumber * 0.0008f)
                    )
                )
                Encounter.DRONE -> targetDrones.add(
                    TargetDrone(
                        patrolCenter = Vector2(cx + ((i % 3) - 1) * hw * 0.25f, y),
                        patrolRadius = (hw * 0.30f).coerceIn(110f, 230f),
                        shieldProjectionTarget = Vector2(0f, -dist)
                    )
                )
            }
        }

        // Pick-ups sit between encounters
        val types = PowerUpType.entries
        var py = -(FIRST_ENCOUNTER + spacing * 1.5f)
        var n = config.levelNumber
        val step = spacing * (3400f / spacing).toInt().coerceAtLeast(2)
        while (py > -dist + 600f) {
            val cx = corridorPath?.centerX(py) ?: 0f
            val hw = corridorPath?.halfWidth(py) ?: halfW
            val pos = Vector2(cx + (rng.nextFloat() - 0.5f) * hw * 0.8f, py)
            if (isPositionClearOfBarriersAndHazards(pos, Constants.POWERUP_RADIUS + 30f, halfW, dist)) {
                powerUps.add(PowerUp(pos, types[n++ % types.size]))
            }
            py -= step
        }

        spawnGuidedStarArcs(dist, halfW)
    }

    /** Decides which encounters appear and in which order. Objectives are spread evenly. */
    private fun planEncounters(config: LevelConfig, rng: Random, dist: Float): List<Encounter> {
        val objectives = MutableList(config.reconRingsCount) { Encounter.RING }
        repeat(config.radarConesCount) { objectives.add(Encounter.RADAR) }
        repeat(config.targetDronesCount) { objectives.add(Encounter.DRONE) }

        val wanted = linkedMapOf(
            Encounter.SPLIT to if (corridorPath != null) config.splitBarriersCount else 0,
            Encounter.GATE to config.laserGatesCount,
            Encounter.ROTOR to config.rotatingLasersCount,
            Encounter.MINES to (config.airMinesCount + 2) / 3,
            Encounter.TURRETS to config.turretsCount,
            Encounter.STORM to if (config.hasStorms) (dist / 5000f).toInt().coerceIn(2, 7) else 0,
            Encounter.WIND to config.windZonesCount
        )
        val capacity = ((dist - FIRST_ENCOUNTER - LAST_ENCOUNTER_GAP) / minSpacing(config.levelNumber)).toInt() + 1 - objectives.size
        // Trim the most common hazard first so variety survives
        while (wanted.values.sum() > capacity) {
            val most = wanted.maxByOrNull { it.value } ?: break
            if (most.value <= 0) break
            wanted[most.key] = most.value - 1
        }

        val pool = wanted.flatMap { (kind, count) -> List(count) { kind } }.shuffled(rng).toMutableList()
        // No two identical hazards in a row where that can be avoided
        for (i in 1 until pool.size) {
            if (pool[i] == pool[i - 1]) {
                val swap = (i + 1 until pool.size).firstOrNull { pool[it] != pool[i - 1] } ?: continue
                pool[i] = pool[swap].also { pool[swap] = pool[i] }
            }
        }
        val total = pool.size + objectives.size
        val result = ArrayList<Encounter>(total)
        var placed = 0
        for (i in 0 until total) {
            val due = objectives.size * (i + 1f) / total
            if (placed < objectives.size && (placed + 0.5f <= due || pool.isEmpty())) {
                result.add(objectives[placed++])
            } else {
                result.add(if (pool.isNotEmpty()) pool.removeAt(0) else objectives[placed++])
            }
        }
        if (result.isEmpty()) result.add(Encounter.MINES)
        return result
    }

    private fun placeSplit(config: LevelConfig, y: Float, cx: Float, hw: Float, i: Int) {
        val barrier = SplitBarrier(
            yCenter = y,
            corridorWidth = hw * 2f,
            height = 400f,
            dangerOnRight = i % 2 == 0,
            corridorCenterX = cx,
            themeId = config.themeId
        )
        splitBarriers.add(barrier)
        // The narrow lane is guarded, and pays with a power-up plus high-value stars
        val offset = barrier.dangerLaneWidth * 0.24f
        airMines.add(AirMine(Vector2(barrier.dangerLaneCenterX - offset, y + 120f)))
        airMines.add(AirMine(Vector2(barrier.dangerLaneCenterX + offset, y - 90f)))
        val reward = arrayOf(PowerUpType.SHIELD, PowerUpType.BULLET_SHOOT, PowerUpType.DOUBLE_SCORE)[i % 3]
        powerUps.add(PowerUp(Vector2(barrier.dangerLaneCenterX, y - 250f), reward))
    }

    /** Readable mine formations that always leave a clear way through. */
    private fun placeMines(rng: Random, y: Float, cx: Float, hw: Float, side: Float, extra: Int) {
        val usable = hw - 90f
        val points = when (rng.nextInt(4)) {
            0 -> { // Wall with one gap
                val gap = side * usable * 0.5f
                (-3..3).map { it * usable / 3f }.filter { abs(it - gap) > usable * 0.42f }.map { it to 0f }
            }
            1 -> (0..2 + extra).map { side * (-usable * 0.75f + it * usable * 0.42f) to -it * 95f + 120f } // Diagonal
            2 -> listOf(0f to 90f, -usable * 0.42f to -60f, usable * 0.42f to -60f) // Arrowhead
            else -> listOf(-usable * 0.55f to 130f, usable * 0.1f to 0f, -usable * 0.3f to -140f, usable * 0.65f to -110f).take(3 + extra.coerceAtMost(1))
        }
        for ((dx, dy) in points) {
            airMines.add(AirMine(Vector2(clampInsideCorridorX(cx + dx.coerceIn(-usable, usable), y + dy, 70f), y + dy)))
        }
    }

    /**
     * Places path-aware guided star arcs in Level Mode:
     * - SplitBarrier Safe Lane: 2–3 normal stars.
     * - SplitBarrier Danger Lane: 6–8 high-value stars weaving past the AirMine pair.
     * - LaserGate safe gap: 3–5 stars along a smooth quadratic curve through the opening.
     * - RotatingLaser safe quadrant: 3–5 stars arcing around the hub outside its sweep.
     * - CorridorPath bends: 3–5 stars along smooth sine/quadratic racing lines.
     */
    private fun spawnGuidedStarArcs(dist: Float, halfW: Float) {
        // A) SplitBarrier lanes
        for (barrier in splitBarriers) {
            // Safe Lane: 3 normal stars
            val safeCount = 3
            for (k in 0 until safeCount) {
                val t = (k + 0.5f) / safeCount
                val sy = barrier.bottomY - 70f - t * (barrier.height - 140f)
                val sx = barrier.safeLaneCenterX + sin(t * PI.toFloat()) * (barrier.safeLaneWidth * 0.14f)
                val pos = Vector2(sx, sy)
                if (isPositionClearOfBarriersAndHazards(pos, Constants.STAR_RADIUS + 20f, halfW, dist)) {
                    stars.add(Star(pos, value = 1))
                }
            }

            // Danger / Reward Lane: 7 high-value stars weaving past the AirMine pair
            val dangerCount = 7
            val weaveAmp = (barrier.dangerLaneWidth * 0.22f).coerceIn(40f, 100f)
            for (k in 0 until dangerCount) {
                val t = k.toFloat() / (dangerCount - 1)
                val sy = barrier.bottomY - 50f - t * (barrier.height - 150f)
                val sx = barrier.dangerLaneCenterX + sin(t * 2f * PI.toFloat()) * weaveAmp
                val pos = Vector2(sx, sy)
                if (isPositionClearOfBarriersAndHazards(pos, Constants.STAR_RADIUS + 16f, halfW, dist)) {
                    stars.add(Star(pos, value = 3))
                }
            }
        }

        // B) LaserGate safe-gap quadratic arcs (3–5 stars per gate)
        for ((idx, gate) in laserGates.withIndex()) {
            val leftWall = corridorPath?.getLeftWallX(gate.yPosition) ?: -halfW
            val rightWall = corridorPath?.getRightWallX(gate.yPosition) ?: halfW
            val cx = corridorPath?.centerX(gate.yPosition) ?: 0f
            val rightGap = rightWall - gate.xEnd
            val leftGap = gate.xStart - leftWall
            val preferRight = (idx % 2 == 0)
            val gapX = when {
                preferRight && rightGap >= 95f -> (gate.xEnd + rightWall) * 0.5f
                !preferRight && leftGap >= 95f -> (leftWall + gate.xStart) * 0.5f
                rightGap >= 95f -> (gate.xEnd + rightWall) * 0.5f
                leftGap >= 95f -> (leftWall + gate.xStart) * 0.5f
                else -> cx
            }
            val p0 = Vector2(cx + (gapX - cx) * 0.35f, gate.yPosition + 200f)
            val p1 = Vector2(gapX, gate.yPosition)
            val p2 = Vector2(cx + (gapX - cx) * 0.35f, gate.yPosition - 200f)

            val arcCount = 4
            for (k in 0 until arcCount) {
                val t = (k + 0.5f) / arcCount
                val pos = evalQuadraticBezier(p0, p1, p2, t)
                if (isPositionClearOfBarriersAndHazards(pos, Constants.STAR_RADIUS + 20f, halfW, dist)) {
                    stars.add(Star(pos, value = 1))
                }
            }
        }

        // C) RotatingLaser safe-quadrant arcs (3–5 stars curving around the safe side)
        for (rot in rotatingLasers) {
            val ry = rot.position.y
            val leftWall = corridorPath?.getLeftWallX(ry) ?: -halfW
            val rightWall = corridorPath?.getRightWallX(ry) ?: halfW
            val cx = corridorPath?.centerX(ry) ?: 0f
            val leftRoom = rot.position.x - leftWall
            val rightRoom = rightWall - rot.position.x
            val goRight = rightRoom >= leftRoom
            val safeSideX = if (goRight) {
                (rot.position.x + rot.armLength + 70f).coerceAtMost(rightWall - 70f)
            } else {
                (rot.position.x - rot.armLength - 70f).coerceAtLeast(leftWall + 70f)
            }
            val p0 = Vector2(cx, ry + 220f)
            val p1 = Vector2(safeSideX, ry)
            val p2 = Vector2(cx, ry - 220f)

            val arcCount = 4
            for (k in 0 until arcCount) {
                val t = (k + 0.5f) / arcCount
                val pos = evalQuadraticBezier(p0, p1, p2, t)
                if (isPositionClearOfBarriersAndHazards(pos, Constants.STAR_RADIUS + 20f, halfW, dist)) {
                    stars.add(Star(pos, value = 1))
                }
            }
        }

        // D) CorridorPath bend arcs along remaining open stretches (3–5 stars per bend)
        val segmentLength = 1000f
        var segIndex = 0
        var curY = -340f
        while (curY > -dist + 420f) {
            val segTopY = (curY - segmentLength * 0.72f).coerceAtLeast(-dist + 260f)
            val midY = (curY + segTopY) * 0.5f

            val nearBarrier = splitBarriers.any { midY in (it.topY - 120f)..(it.bottomY + 120f) }
            val nearGate = laserGates.any { abs(midY - it.yPosition) < 220f }
            val nearRot = rotatingLasers.any { abs(midY - it.position.y) < 230f }

            if (!nearBarrier && !nearGate && !nearRot) {
                val startCx = corridorPath?.centerX(curY) ?: 0f
                val midCx = corridorPath?.centerX(midY) ?: 0f
                val endCx = corridorPath?.centerX(segTopY) ?: 0f
                val hwMid = corridorPath?.halfWidth(midY) ?: halfW
                val bendSign = if (segIndex % 2 == 0) 1f else -1f
                val p0 = Vector2(startCx, curY)
                val p1 = Vector2(midCx + bendSign * (hwMid * 0.35f), midY)
                val p2 = Vector2(endCx, segTopY)

                val arcCount = 4
                for (k in 0 until arcCount) {
                    val t = (k + 0.5f) / arcCount
                    val pos = evalQuadraticBezier(p0, p1, p2, t)
                    if (isPositionClearOfBarriersAndHazards(pos, Constants.STAR_RADIUS + 24f, halfW, dist)) {
                        stars.add(Star(pos, value = 1))
                    }
                }
            }

            curY -= segmentLength
            segIndex++
        }
    }

    private fun evalQuadraticBezier(p0: Vector2, p1: Vector2, p2: Vector2, t: Float): Vector2 {
        val u = 1f - t
        return Vector2(
            u * u * p0.x + 2f * u * t * p1.x + t * t * p2.x,
            u * u * p0.y + 2f * u * t * p1.y + t * t * p2.y
        )
    }

    private fun isPositionClearOfBarriersAndHazards(
        pos: Vector2,
        clearance: Float,
        halfW: Float,
        dist: Float
    ): Boolean {
        if (pos.y > -180f || pos.y < -dist + 180f) return false
        val path = corridorPath
        if (path != null) {
            if (!path.isInsideCorridor(pos, clearance + 28f)) return false
        } else {
            if (pos.x < -halfW + clearance + 28f || pos.x > halfW - clearance - 28f) return false
        }

        for (barrier in splitBarriers) {
            if (barrier.containsPoint(pos, clearance + 14f)) return false
        }
        for (mine in airMines) {
            if (pos.distance(mine.position) < mine.radius + clearance + 22f) return false
        }
        for (gate in laserGates) {
            if (abs(pos.y - gate.yPosition) < clearance + 30f &&
                pos.x in (gate.xStart - clearance - 20f)..(gate.xEnd + clearance + 20f)
            ) {
                return false
            }
        }
        for (rot in rotatingLasers) {
            if (pos.distance(rot.position) < rot.armLength + clearance + 18f) return false
        }
        for (hz in lightningHazards) {
            val minDistSq = (clearance + 25f) * (clearance + 25f)
            if (CollisionUtil.distanceSqPointToSegment(
                    pos,
                    Vector2(hz.xStart, hz.yStart),
                    Vector2(hz.xEnd, hz.yEnd)
                ) < minDistSq
            ) {
                return false
            }
        }
        for (pu in powerUps) {
            if (pos.distance(pu.position) < pu.radius + clearance + 12f) return false
        }
        return true
    }

    // ── Update ─────────────────────────────────────────────────────

    fun update(dt: Float) {
        if (gameOver) {
            // Keep visual effects alive after death
            for (explosion in explosions) explosion.update(dt)
            explosions.removeAll { !it.alive }
            return
        }

        survivalTime += dt

        // ---- Spawning ------------------------------------------------

        // Missiles — logarithmic difficulty curve with missile cap or level config
        missileSpawnTimer += dt
        val effectiveInterval: Float
        val maxMissiles: Int
        if (isLevelMode && levelConfig != null) {
            val cfg = levelConfig!!
            effectiveInterval = if (cfg.missionType == MissionType.LOCKDOWN_SURVIVAL) {
                (cfg.missileSpawnInterval * (1f - 0.35f * levelProgress)).coerceAtLeast(0.65f)
            } else {
                cfg.missileSpawnInterval
            }
            maxMissiles = if (survivalTime < 2.5f) {
                0 // Quiet start so the player can read the level first
            } else if (cfg.missionType == MissionType.LOCKDOWN_SURVIVAL && levelProgress > 0.5f) {
                cfg.maxMissiles + 1
            } else {
                cfg.maxMissiles
            }.coerceAtMost(if (bossAlive) 2 else 12)
        } else {
            // Slower ramp: ln(2) / ln(spawnCount + 3) — +3 instead of +2 for gentler curve
            currentMissileInterval = (Constants.MISSILE_SPAWN_INITIAL * ln(2.0) / ln(spawnCount.toDouble() + 3.0))
                .toFloat().coerceAtLeast(Constants.MISSILE_SPAWN_MIN)
            effectiveInterval = if (hardMode) {
                currentMissileInterval / Constants.HARD_MODE_SPAWN_MULTIPLIER
            } else {
                currentMissileInterval
            }
            maxMissiles = if (hardMode) Constants.MAX_MISSILES_HARD else Constants.MAX_MISSILES_NORMAL
        }

        if (!levelWon && missileSpawnTimer >= effectiveInterval && missiles.size < maxMissiles) {
            missileSpawnTimer = 0f
            spawnMissile()
            spawnCount++
        }

        // Stars (only continuously spawn in endless mode, level mode has pre-placed stars)
        if (!isLevelMode) {
            starSpawnTimer += dt
            if (starSpawnTimer >= Constants.STAR_SPAWN_INTERVAL) {
                starSpawnTimer = 0f
                spawnStar()
            }

            // Power-ups
            powerUpSpawnTimer += dt
            if (powerUpSpawnTimer >= Constants.POWERUP_SPAWN_INTERVAL) {
                powerUpSpawnTimer = 0f
                spawnPowerUp()
            }

            // Boss spawn in endless mode
            bossSpawnTimer += dt
            if (bossSpawnTimer >= nextBossTime && !bossAlive) {
                bossSpawnTimer = 0f
                spawnBoss()
                nextBossTime = Constants.BOSS_SPAWN_INTERVAL_MIN +
                    Random.nextFloat() * (Constants.BOSS_SPAWN_INTERVAL_MAX - Constants.BOSS_SPAWN_INTERVAL_MIN)
            }
        }

        // ---- Player bullet auto-fire -----------------------------------
        if ((player.bulletShootActive || player.hasBuiltInGun || player.bossGun) && player.bulletFireAccumulator >= player.loadout.fireInterval) {
            player.bulletFireAccumulator -= player.loadout.fireInterval
            val aim = aimAssistAngle()
            if (player.loadout.twinShots) {
                val side = Vector2.fromAngle(aim + PI.toFloat() / 2f) * 13f
                playerBullets.add(PlayerBullet(player.position + side, aim))
                playerBullets.add(PlayerBullet(player.position - side, aim))
            } else playerBullets.add(PlayerBullet(player.position, aim))
            SoundManager.playBulletFire()
        }

        // ---- Entity updates ------------------------------------------

        player.update(dt)

        // Confine player inside circular/hexagonal energy arena for LOCKDOWN_SURVIVAL
        if (isLevelMode && levelConfig?.missionType == MissionType.LOCKDOWN_SURVIVAL && !levelWon) {
            val maxR = (levelConfig!!.arenaRadius - player.radius).coerceAtLeast(100f)
            val dist = player.position.magnitude()
            if (dist > maxR && dist > 0.001f) {
                val nx = player.position.x / dist
                val ny = player.position.y / dist
                player.position = Vector2(nx * maxR, ny * maxR)
                val vx = cos(player.angle)
                val vy = sin(player.angle)
                val dot = vx * nx + vy * ny
                if (dot > 0f) {
                    player.angle = atan2(vy - 2f * dot * ny, vx - 2f * dot * nx)
                }
            }
        }

        if (wallBounceVelocityX != 0f) {
            player.position = Vector2(
                player.position.x + wallBounceVelocityX * dt,
                player.position.y
            )
            wallBounceVelocityX *= exp(-8f * dt)
            if (kotlin.math.abs(wallBounceVelocityX) < 5f) {
                wallBounceVelocityX = 0f
            }
        }

        // Apply atmospheric WindZone forces to player position
        if (isLevelMode && windZones.isNotEmpty()) {
            for (zone in windZones) {
                if (!zone.alive) continue
                if (zone.contains(player.position)) {
                    player.position = Vector2(
                        player.position.x + zone.windForce.x * dt,
                        player.position.y + zone.windForce.y * dt
                    )
                }
            }
        }

        // Predictive lead camera: smoothly look ahead in the player's facing direction
        val targetLeadDistance = if (player.speedBoostActive) screenWidth * 0.22f else screenWidth * 0.14f
        val facing = Vector2.fromAngle(player.angle)
        val targetLeadX = facing.x * targetLeadDistance
        val targetLeadY = facing.y * targetLeadDistance
        val leadLerp = 1f - exp(-5f * dt)
        currentLeadX += (targetLeadX - currentLeadX) * leadLerp
        currentLeadY += (targetLeadY - currentLeadY) * leadLerp

        // In a canyon the view leans toward the centre line so both rock faces stay visible
        val path = corridorPath
        val focusX = if (path != null) player.position.x * 0.62f + path.centerX(player.position.y - 250f) * 0.38f
        else player.position.x + currentLeadX
        cameraX = focusX - screenWidth / 2f
        cameraY = player.position.y + currentLeadY - screenHeight * VIEW_ANCHOR_Y

        for (missile in missiles) {
            missile.targetPosition = player.position
            // Supply viewport bounds for bouncing missiles
            if (missile.missileType == MissileType.BOUNCING) {
                missile.viewLeft = corridorPath?.getLeftWallX(missile.position.y) ?: cameraX
                missile.viewTop = cameraY
                missile.viewRight = corridorPath?.getRightWallX(missile.position.y) ?: (cameraX + screenWidth)
                missile.viewBottom = cameraY + screenHeight
            }
            if (player.missileJammerActive) {
                // Jammed: missiles completely frozen, skip update
            } else if (player.slowMotionActive) {
                // Slow motion: missiles update at reduced speed
                missile.update(dt * Constants.SLOW_MOTION_MULTIPLIER)
            } else {
                missile.update(dt)
            }
        }
        for (playerBullet in playerBullets) playerBullet.update(dt)
        for (star in stars) star.update(dt)
        for (powerUp in powerUps) {
            if (!isLevelMode || (powerUp.position.y > cameraY - screenHeight && powerUp.position.y < cameraY + screenHeight * 1.5f)) {
                powerUp.update(dt)
            }
        }
        for (boss in bosses) {
            boss.targetPosition = player.position
            if (boss.guard) {
                val path = corridorPath
                val y = maxOf(player.position.y - 780f, -(levelConfig?.targetDistance ?: 0f) + 160f)
                val sway = sin(survivalTime * 0.9f) * (path?.halfWidth(y) ?: 420f) * 0.5f
                boss.station = Vector2((path?.centerX(y) ?: player.position.x) + sway, y)
            }
            boss.update(dt)
        }
        for (explosion in explosions) explosion.update(dt)

        // ---- Star magnet ability ------------------------------------
        val magnetRadius = maxOf(player.loadout.magnetRadius, if (player.ability == PlaneAbility.STAR_MAGNET) Constants.STAR_MAGNET_RADIUS else 0f)
        if (magnetRadius > 0f) {
            val magnetForce = Constants.STAR_MAGNET_FORCE
            for (star in stars) {
                if (!star.alive) continue
                val dx = player.position.x - star.position.x
                val dy = player.position.y - star.position.y
                val dist = sqrt(dx * dx + dy * dy)
                if (dist < magnetRadius && dist > 1f) {
                    val pull = magnetForce * dt / dist
                    star.position = Vector2(
                        star.position.x + dx * pull,
                        star.position.y + dy * pull
                    )
                }
            }
        }

        // ---- Collision detection -------------------------------------

        checkMissilePlayerCollisions()
        checkMissileMissileCollisions()
        checkPlayerBulletMissileCollisions()
        checkBossPlayerCollisions()
        checkPlayerBulletBossCollisions()
        checkPlayerStarCollisions()
        checkPlayerPowerUpCollisions()

        if (isLevelMode && levelConfig != null) {
            updateAndCheckLevelHurdles(dt)
        }

        // ---- Cleanup dead / off-camera entities ----------------------

        val missileMargin = 600f
        missiles.removeAll { m ->
            !m.alive || (
                m.position.x < cameraX - missileMargin ||
                m.position.x > cameraX + screenWidth + missileMargin ||
                m.position.y < cameraY - missileMargin ||
                m.position.y > cameraY + screenHeight + missileMargin
            )
        }

        playerBullets.removeAll { b ->
            !b.alive || (
                b.position.x < cameraX - missileMargin ||
                b.position.x > cameraX + screenWidth + missileMargin ||
                b.position.y < cameraY - missileMargin ||
                b.position.y > cameraY + screenHeight + missileMargin
            )
        }

        val entityMargin = screenWidth
        stars.removeAll { s ->
            !s.alive || if (isLevelMode) {
                s.position.y > cameraY + screenHeight + entityMargin
            } else {
                s.position.x < cameraX - entityMargin ||
                s.position.x > cameraX + screenWidth + entityMargin ||
                s.position.y < cameraY - entityMargin ||
                s.position.y > cameraY + screenHeight + entityMargin
            }
        }

        powerUps.removeAll { p ->
            !p.alive || if (isLevelMode) {
                p.position.y > cameraY + screenHeight + entityMargin
            } else {
                p.position.x < cameraX - entityMargin ||
                p.position.x > cameraX + screenWidth + entityMargin ||
                p.position.y < cameraY - entityMargin ||
                p.position.y > cameraY + screenHeight + entityMargin
            }
        }

        bosses.removeAll { !it.alive }
        explosions.removeAll { !it.alive }

        // ---- Floating texts update ----------------------------------
        val ftIter = floatingTexts.iterator()
        while (ftIter.hasNext()) {
            val ft = ftIter.next()
            ft.update(dt)
            if (!ft.alive) ftIter.remove()
        }

        // ---- Screen shake update ------------------------------------

        if (shakeTimer > 0f) {
            shakeTimer -= dt
            val t = (shakeTimer / shakeDuration.coerceAtLeast(0.01f)).coerceIn(0f, 1f)
            shakeOffsetX = (Random.nextFloat() * 2f - 1f) * shakeIntensity * t
            shakeOffsetY = (Random.nextFloat() * 2f - 1f) * shakeIntensity * t
        } else {
            shakeOffsetX = 0f
            shakeOffsetY = 0f
        }

        if (dareTimer > 0f) {
            dareTimer -= dt
            if (dareTimer <= 0f) endDare()
        }
        focusRest = (focusRest - dt).coerceAtLeast(0f)

        if (nearMissFlashTimer > 0f) {
            nearMissFlashTimer = (nearMissFlashTimer - dt).coerceAtLeast(0f)
        }

        // ---- Survival score ------------------------------------------

        scoreTimeAccumulator += dt
        if (scoreTimeAccumulator >= 1f) {
            var pts = if (player.doubleScoreActive) 2 else 1
            if (player.ability == PlaneAbility.SCORE_BONUS) {
                pts = (pts * Constants.SCORE_BONUS_MULTIPLIER).toInt().coerceAtLeast(pts)
            }
            score += pts
            scoreTimeAccumulator -= 1f
        }
    }

    // ── Render ─────────────────────────────────────────────────────

    private fun updateAndCheckLevelHurdles(dt: Float) {
        val cfg = levelConfig ?: return
        levelProgress = when (cfg.missionType) {
            MissionType.CHECKPOINT_RECON -> {
                if (checkpointRings.isNotEmpty()) {
                    (checkpointsCleared.toFloat() / checkpointRings.size.toFloat()).coerceIn(0f, 1f)
                } else 1f
            }
            MissionType.LOCKDOWN_SURVIVAL -> {
                val target = (if (cfg.lockdownDurationSec > 0f) cfg.lockdownDurationSec else 25f).coerceAtLeast(1f)
                ((target - lockdownTimer) / target).coerceIn(0f, 1f)
            }
            MissionType.TARGET_STRIKE -> {
                if (totalTargets > 0) {
                    (targetsDestroyed.toFloat() / totalTargets.toFloat()).coerceIn(0f, 1f)
                } else 1f
            }
            MissionType.CANYON_RUN, MissionType.STEALTH_RADAR -> {
                ((-player.position.y) / cfg.targetDistance).coerceIn(0f, 1f)
            }
        }
        if (lockedWarnCooldown > 0f) {
            lockedWarnCooldown = (lockedWarnCooldown - dt).coerceAtLeast(0f)
        }

        // Lockdown Survival countdown & rotating arena beams
        if (cfg.missionType == MissionType.LOCKDOWN_SURVIVAL && !levelWon && !gameOver) {
            lockdownBeamAngle += dt * 0.52f
            if (lockdownTimer > 0f) {
                val prev = lockdownTimer
                lockdownTimer = (lockdownTimer - dt).coerceAtLeast(0f)
                if (prev > 0f && lockdownTimer <= 0f) {
                    SoundManager.playPowerUp()
                    floatingTexts.add(FloatingText(player.position, if (bossPending) "NOW FINISH THE BOSS!" else "PORTAL OPEN!", 0xFF00E676.toInt()))
                }
            }
            val beamDistFromCenter = player.position.magnitude()
            // The beams switch off together with the lockdown
            if (lockdownTimer > 0f && beamDistFromCenter > 140f && beamDistFromCenter < cfg.arenaRadius) {
                for (b in 0 until 2) {
                    val a = lockdownBeamAngle + b * (PI.toFloat() / 2f)
                    val bx1 = -cos(a) * cfg.arenaRadius
                    val by1 = -sin(a) * cfg.arenaRadius
                    val bx2 = cos(a) * cfg.arenaRadius
                    val by2 = sin(a) * cfg.arenaRadius
                    if (CollisionUtil.segmentCircle(Vector2(bx1, by1), Vector2(bx2, by2), player.position, player.radius + 6f)) {
                        damagePlayer()
                    }
                }
            }
        }

        // Checkpoint Rings (CHECKPOINT_RECON)
        for (ring in checkpointRings) {
            ring.update(dt)
            if (ring.checkPlayerPass(player.position, player.radius)) {
                ring.cleared = true
                ring.isActive = false
                checkpointsCleared++
                score += if (player.doubleScoreActive) 300 else 150
                SoundManager.playPowerUp()
                HapticHelper.vibrateLight()
                floatingTexts.add(FloatingText(ring.position, "CHECKPOINT ${ring.index + 1}/${ring.totalCount}", 0xFF00E5FF.toInt()))
                checkpointRings.firstOrNull { !it.cleared }?.isActive = true
            }
        }

        // Stealth Radar Cones (STEALTH_RADAR)
        var anySpotted = false
        for (cone in radarCones) {
            cone.update(dt)
            val inside = !levelWon && !gameOver && cone.isPointInCone(player.position)
            cone.isPlayerInside = inside
            if (inside) {
                cone.alertTimer = (cone.alertTimer + dt).coerceAtMost(0.5f)
                if (cone.alertTimer > 0.35f && cone.detectedCooldown <= 0f) {
                    cone.detectedCooldown = 3.5f
                    launchStealthInterceptors(cone.position)
                    SoundManager.playMissileWarning()
                    HapticHelper.vibrateMedium()
                    floatingTexts.add(FloatingText(player.position, "DETECTED!", 0xFFFF1744.toInt()))
                }
            } else {
                cone.alertTimer = (cone.alertTimer - dt * 1.5f).coerceAtLeast(0f)
            }
            if (cone.isPlayerInside || cone.detectedCooldown > 0f) {
                anySpotted = true
            }
        }
        stealthSpotted = anySpotted

        // Target Drones (TARGET_STRIKE)
        for (drone in targetDrones) {
            if (!drone.alive) continue
            drone.update(dt)
            for (b in playerBullets) {
                if (b.alive && CollisionUtil.circleCircle(b.position, b.radius, drone.position, drone.radius)) {
                    b.alive = false
                    if (drone.takeHit()) {
                        targetsDestroyed++
                        score += 250
                        explosions.add(Explosion(drone.position, 0xFFFF9100.toInt()))
                        SoundManager.playExplosion()
                        HapticHelper.vibrateMedium()
                        floatingTexts.add(FloatingText(drone.position, "TARGET DOWN!", 0xFF00E676.toInt()))
                    } else {
                        SoundManager.playShieldHit()
                    }
                    break
                }
            }
        }

        finishLine?.isLocked = isExtractionLocked

        // Finish line victory check
        if (!levelWon && !gameOver && finishLine?.hasPlayerReached(player.position) == true) {
            if (isExtractionLocked) {
                // The sealed gate turns the plane around instead of letting it drift out of the level
                if (finishLine?.isPortal == false) {
                    player.position = Vector2(player.position.x, (finishLine?.yPosition ?: 0f) + 34f)
                    if (sin(player.angle) < 0f) player.angle = -player.angle
                }
                if (lockedWarnCooldown <= 0f) {
                    lockedWarnCooldown = 1.6f
                    val why = when {
                        bossPending -> "DEFEAT THE BOSS FIRST!"
                        missionMode == LevelMode.CHECKPOINT_RECON -> "RINGS LEFT: ${checkpointRings.size - checkpointsCleared}"
                        else -> "TARGETS LEFT: ${totalTargets - targetsDestroyed}"
                    }
                    floatingTexts.add(FloatingText(player.position, why, 0xFFFF5252.toInt()))
                    HapticHelper.vibrateLight()
                }
            } else {
                levelWon = true
                player.extractionSlowdown = true
                finishLine?.triggerExtraction(player.position.x)
                SoundManager.playPowerUp()
                HapticHelper.vibrateMedium()
                floatingTexts.add(FloatingText(player.position, "EXTRACTION COMPLETE!", 0xFF00E676.toInt()))
                // Celebratory flare/confetti bursts around player & carrier deck
                val flareColors = intArrayOf(0xFF00E676.toInt(), 0xFF00E5FF.toInt(), 0xFFFFD700.toInt(), 0xFFFF4081.toInt())
                for (i in flareColors.indices) {
                    val fx = player.position.x + (i - 1.5f) * 110f
                    val fy = (finishLine?.yPosition ?: player.position.y) + (if (i % 2 == 0) -30f else 30f)
                    explosions.add(Explosion(Vector2(fx, fy), flareColors[i]))
                }
                // Detonate remaining missiles into victory fireworks
                for (m in missiles) {
                    if (m.alive) {
                        m.alive = false
                        explosions.add(Explosion(m.position, Constants.MISSILE_COLOR.toInt()))
                    }
                }
            }
        }

        finishLine?.update(dt)

        // 1. Air Mines
        val mineIter = airMines.iterator()
        while (mineIter.hasNext()) {
            val mine = mineIter.next()
            if (!mine.alive) {
                mineIter.remove()
                continue
            }
            mine.updateWithPlayer(dt, player.position)

            // Player collision
            if (CollisionUtil.circleCircle(player.position, player.radius, mine.position, mine.radius)) {
                mine.alive = false
                explosions.add(Explosion(mine.position, 0xFFFF1744.toInt()))
                SoundManager.playExplosion()
                damagePlayer()
                mineIter.remove()
                continue
            }

            // Bullet collision
            for (b in playerBullets) {
                if (b.alive && CollisionUtil.circleCircle(b.position, b.radius, mine.position, mine.radius)) {
                    b.alive = false
                    mine.alive = false
                    explosions.add(Explosion(mine.position, 0xFFFF1744.toInt()))
                    SoundManager.playExplosion()
                    HapticHelper.vibrateLight()
                    score += 50
                    break
                }
            }

            // Missile collision with mine
            for (m in missiles) {
                if (m.alive && CollisionUtil.circleCircle(m.position, m.radius, mine.position, mine.radius)) {
                    m.alive = false
                    mine.alive = false
                    explosions.add(Explosion(mine.position, 0xFFFF1744.toInt()))
                    explosions.add(Explosion(m.position, Constants.MISSILE_COLOR.toInt()))
                    SoundManager.playExplosion()
                    score += 100
                    missilesDestroyed++
                    break
                }
            }
        }

        // 2. Laser Gates
        for (gate in laserGates) {
            gate.update(dt)
            if (gate.checkCollision(player.position, player.radius)) {
                damagePlayer()
            }
        }

        // 3. Lightning Hazards
        for (hz in lightningHazards) {
            hz.update(dt)
            if (hz.checkCollision(player.position, player.radius)) {
                damagePlayer()
            }
        }

        // 4. Wall Turrets & Projectiles
        for (turret in wallTurrets) {
            if (!turret.alive) continue
            val spawned = turret.updateWithPlayer(dt, player.position)
            if (spawned != null) {
                turretProjectiles.add(spawned)
            }
        }
        val projIter = turretProjectiles.iterator()
        while (projIter.hasNext()) {
            val proj = projIter.next()
            if (!proj.alive) {
                projIter.remove()
                continue
            }
            proj.update(dt)
            if (!proj.alive) {
                projIter.remove()
                continue
            }
            if (CollisionUtil.circleCircle(player.position, player.radius, proj.position, proj.radius)) {
                proj.alive = false
                explosions.add(Explosion(proj.position, 0xFFFF1744.toInt()))
                damagePlayer()
                projIter.remove()
            }
        }

        // 5. Rotating Lasers
        for (laser in rotatingLasers) {
            laser.update(dt)
            if (laser.checkCollision(player.position, player.radius)) {
                damagePlayer()
            }
        }

        // Missiles that clip rock are destroyed, so walls and islands can be used against them
        for (m in missiles) {
            if (!m.alive) continue
            val hitsWall = m.missileType != MissileType.BOUNCING && corridorPath?.isInsideCorridor(m.position) == false
            if (hitsWall || splitBarriers.any { it.containsPoint(m.position, 0f) }) {
                m.alive = false
                explosions.add(Explosion(m.position, Constants.MISSILE_COLOR.toInt()))
                score += 15
                missilesDestroyed++
                SoundManager.playMissileCollide()
            }
        }

        // Open levels have no rock faces; a firm headwind keeps the plane near the objective
        if (corridorPath == null && cfg.missionType != MissionType.LOCKDOWN_SURVIVAL && !levelWon) {
            val limit = cfg.corridorWidth / 2f + 200f
            player.position = Vector2(player.position.x.coerceIn(-limit, limit), player.position.y.coerceAtMost(700f))
        }

        // 6. Corridor boundary enforcement
        if (cfg.hasWalls && corridorPath != null && !levelWon && !gameOver) {
            checkCorridorBoundaries(dt, corridorPath!!)
        } else {
            wallWarningActive = false
            wallWarningIntensity = 0f
        }

        // 7. Split Barriers (solid fortress islands — same shield/crash rule as corridor walls)
        for (barrier in splitBarriers) {
            barrier.update(dt)
            if (barrier.checkCollision(player.position, player.radius)) {
                damagePlayer("CRASH!")
                if (!gameOver) {
                    player.position = barrier.pushOutPlayer(player.position, player.radius)
                }
            }
        }

        if (cfg.hasBoss && !bossDefeated && levelProgress >= 0.55f && bosses.isEmpty() && !levelWon && !gameOver) {
            spawnBoss()
        }
    }

    private fun launchStealthInterceptors(origin: Vector2) {
        val baseDx = player.position.x - origin.x
        val baseDy = player.position.y - origin.y
        val baseAngle = atan2(baseDy, baseDx)
        for (offset in floatArrayOf(-0.18f, 0.18f)) {
            val m = Missile(
                startPosition = origin,
                initialAngle = baseAngle + offset,
                targetPosition = player.position,
                missileType = MissileType.STRAIGHT
            ).apply {
                speed = Constants.STRAIGHT_MISSILE_SPEED * 1.25f
            }
            missiles.add(m)
        }
    }

    private fun checkCorridorBoundaries(dt: Float, path: CorridorPath) {
        val leftX = path.getLeftWallX(player.position.y)
        val rightX = path.getRightWallX(player.position.y)
        val hitLeft = (player.position.x - player.radius) < leftX
        val hitRight = (player.position.x + player.radius) > rightX

        if (hitLeft || hitRight) {
            wallWarningActive = true
            wallWarningIntensity = 1f
            val inwardDir = if (hitLeft) 1f else -1f
            damagePlayer("WALL HIT!")
            if (!gameOver) {
                val clampedX = if (hitLeft) leftX + player.radius + 12f else rightX - player.radius - 12f
                player.position = Vector2(clampedX, player.position.y)
                wallBounceVelocityX = inwardDir * 420f
                if (cos(player.angle) * inwardDir < 0f) {
                    player.angle = atan2(sin(player.angle), -cos(player.angle))
                }
            }
            return
        }

        val clearance = path.getWallDistance(player.position) - player.radius
        if (clearance < 80f) {
            wallWarningActive = true
            wallWarningIntensity = (1f - (clearance / 80f).coerceIn(0f, 1f))
            wallWarningChirpCooldown -= dt
            if (wallWarningChirpCooldown <= 0f) {
                SoundManager.playMissileWarning()
                wallWarningChirpCooldown = 0.35f
            }
        } else {
            wallWarningActive = false
            wallWarningIntensity = 0f
            wallWarningChirpCooldown = 0f
        }
    }

    /**
     * Single place where the player loses protection. Order: shield, extra life, hull, destroyed.
     * A short immunity follows every survived hit, so one contact costs exactly one hit.
     */
    fun damagePlayer(reason: String = "HIT!") {
        if (gameOver || levelWon || player.invulnerableTimer > 0f) return
        playerHitTaken = true
        starStreak = 0
        endDare()
        missileDestroyStreak = 0
        comboActive = false
        val message: String
        val color: Int
        when {
            player.shieldActive -> {
                player.deactivateShield()
                spawnShieldShatter(player.position)
                message = "SHIELD BROKEN!"
                color = Constants.SHIELD_COLOR.toInt()
            }
            player.extraLifeAvailable -> {
                player.extraLifeAvailable = false
                message = "EXTRA LIFE USED!"
                color = 0xFF00E676.toInt()
            }
            hull > 1 -> {
                hull--
                explosions.add(Explosion(player.position, 0xFFFF7043.toInt(), ExplosionStyle.SPARKLE, 1.6f))
                message = reason
                color = 0xFFFF5252.toInt()
            }
            else -> {
                hull = 0
                gameOver = true
                explosions.add(Explosion(player.position, Constants.MISSILE_COLOR.toInt(), scale = 1.9f))
                explosions.add(Explosion(player.position, 0xFFFFC04D.toInt(), scale = 1.2f))
                SoundManager.playExplosion()
                HapticHelper.vibrateHeavyDouble()
                triggerShake(Constants.SHAKE_INTENSITY_STRONG)
                return
            }
        }
        player.invulnerableTimer = player.loadout.hitImmunity
        SoundManager.playShieldHit()
        HapticHelper.vibrateMedium()
        triggerShake(Constants.SHAKE_INTENSITY)
        floatingTexts.add(FloatingText(player.position, message, color))
    }

    // ── Collision helpers ──────────────────────────────────────────

    private fun checkMissilePlayerCollisions() {
        // Index-based loop (not an Iterator) because spawnClusterMinis() below
        // can append new missiles to this same list mid-loop.
        val count = missiles.size
        for (i in 0 until count) {
            val missile = missiles[i]
            if (!missile.alive) continue

            if (CollisionUtil.circleCircle(
                    player.position, player.radius,
                    missile.position, missile.radius
                )
            ) {
                missile.alive = false
                explosions.add(Explosion(missile.position, Constants.MISSILE_COLOR.toInt()))
                damagePlayer()
                if (gameOver) return
                spawnClusterMinis(missile)
            } else {
                val dist = player.position.distance(missile.position)
                val touch = player.radius + missile.radius
                if (missile.nearMissTriggered) {
                    // A missile that flew well clear can be dodged again
                    if (dist > touch * 9f) { missile.nearMissTriggered = false; missile.passGap = Float.MAX_VALUE }
                } else if (dist <= touch * CLOSE_PASS) {
                    // Judged once the missile starts to move away, so the closest point counts
                    if (dist < missile.passGap) missile.passGap = dist
                    else if (dist > missile.passGap + 2f) closeCall(missile, touch)
                } else if (missile.passGap < Float.MAX_VALUE) {
                    closeCall(missile, touch)
                } else if (dist <= touch * 5.2f) {
                    SoundManager.playMissileWarning()
                }
            }
        }
    }

    /** Scores a survived pass, raises the combo and slows time for a moment on the daring ones. */
    private fun closeCall(missile: Missile, touch: Float) {
        val razor = missile.passGap <= touch * RAZOR_PASS
        missile.nearMissTriggered = true
        missile.passGap = Float.MAX_VALUE
        // Contact during the safety time after a hit is no achievement
        if (player.invulnerableTimer > 0f) return
        val before = dareMultiplier
        dareSteps = (dareSteps + if (razor) 2 else 1).coerceAtMost(5)
        dareTimer = DARE_TIME
        comboPasses++
        val bonus = 15 * dareMultiplier * (if (razor) 2 else 1) * if (player.doubleScoreActive) 2 else 1
        score += bonus
        triggerShake(intensity = 5f, duration = 0.12f)
        nearMissFlashTimer = nearMissFlashDuration
        nearMissWhooshPos = player.position
        if (focusRest <= 0f && (razor || dareMultiplier > before)) {
            focusTimer = FOCUS_TIME
            focusRest = FOCUS_REST
        }
        SoundManager.playNearMiss()
        HapticHelper.vibrateLight()
        floatingTexts.add(
            FloatingText(player.position, (if (razor) "RAZOR CLOSE! +" else "CLOSE CALL! +") + bonus, if (razor) 0xFFFFC93C.toInt() else 0xFF00E5FF.toInt(), size = 28f)
        )
    }

    private fun endDare() {
        dareSteps = 0
        dareTimer = 0f
    }

    // ── Revive ─────────────────────────────────────────────────────

    /** Puts a destroyed plane back in the air near where it fell, with clear sky around it. */
    fun revive() {
        if (!gameOver) return
        gameOver = false
        hull = minOf(2, maxHull)
        player.activateShield()
        player.invulnerableTimer = REVIVE_IMMUNITY
        player.inputDirection = Vector2.ZERO
        wallBounceVelocityX = 0f
        wallWarningActive = false
        wallWarningIntensity = 0f

        val arena = levelConfig?.missionType == MissionType.LOCKDOWN_SURVIVAL
        val from = player.position
        if (arena) {
            val d = from.magnitude()
            val r = levelConfig!!.arenaRadius * 0.6f
            if (d > r) player.position = from * (r / d)
            player.angle = atan2(-player.position.y, -player.position.x)
        } else if (levelConfig != null) {
            player.position = reviveSpot(from)
            player.angle = -PI.toFloat() / 2f
        }
        val here = player.position
        missiles.clear()
        turretProjectiles.clear()
        for (mine in airMines) if (mine.alive && mine.position.distance(here) < REVIVE_CLEARING) mine.alive = false
        for (boss in bosses) if (!boss.guard && boss.position.distance(here) < 900f) {
            boss.position = Vector2(here.x, here.y - 1100f)
        }
        missileSpawnTimer = 0f
        explosions.add(Explosion(here, Constants.SHIELD_COLOR.toInt(), ExplosionStyle.SPARKLE, 2f))
    }

    /** Free spot closest to [from]: tries across the corridor first, then further back. */
    private fun reviveSpot(from: Vector2): Vector2 {
        val half = (levelConfig?.corridorWidth ?: 800f) / 2f
        for (back in 0..12) {
            val y = (from.y + back * 90f).coerceAtMost(0f)
            var best: Vector2? = null
            for (i in -8..8) {
                val cx = corridorPath?.centerX(y) ?: from.x.coerceIn(-half, half)
                val hw = corridorPath?.halfWidth(y) ?: half
                val p = Vector2(cx + hw * 0.8f * i / 8f, y)
                if (corridorPath?.isInsideCorridor(p, player.radius + 45f) == false) continue
                // Look ahead too, so the flight does not resume right in front of a rock
                if (splitBarriers.any { b -> (0..4).any { b.containsPoint(Vector2(p.x, p.y - it * 70f), player.radius + 30f) } }) continue
                if (best == null || p.distance(from) < best.distance(from)) best = p
            }
            if (best != null) return best
        }
        return Vector2(corridorPath?.centerX(from.y) ?: from.x, from.y)
    }

    private fun checkMissileMissileCollisions() {
        if (missiles.size < 2) return

        // Grid-based spatial partitioning to avoid O(n²)
        val cellSize = (Constants.MISSILE_RADIUS * 4f).coerceAtLeast(50f)
        val grid = HashMap<Long, MutableList<Int>>(missiles.size)

        for (i in missiles.indices) {
            val m = missiles[i]
            if (!m.alive) continue
            val cx = (m.position.x / cellSize).toInt()
            val cy = (m.position.y / cellSize).toInt()
            // Insert into this cell and all 8 neighbors isn't needed —
            // just check neighboring cells during collision phase
            val key = cx.toLong() shl 32 or (cy.toLong() and 0xFFFFFFFFL)
            grid.getOrPut(key) { mutableListOf() }.add(i)
        }

        for ((key, indices) in grid) {
            val cx = (key shr 32).toInt()
            val cy = key.toInt()

            // Check within same cell
            for (ii in indices.indices) {
                val a = missiles[indices[ii]]
                if (!a.alive) continue
                for (jj in ii + 1 until indices.size) {
                    val b = missiles[indices[jj]]
                    if (!b.alive) continue
                    if (CollisionUtil.circleCircle(a.position, a.radius, b.position, b.radius)) {
                        resolveMissileCollision(a, b)
                    }
                }
            }

            // Check with 3 neighbor cells (right, bottom, bottom-right) to avoid duplicate pairs
            val neighborOffsets = intArrayOf(1, 0, 0, 1, 1, 1)
            for (n in 0 until 3) {
                val nx = cx + neighborOffsets[n * 2]
                val ny = cy + neighborOffsets[n * 2 + 1]
                val nKey = nx.toLong() shl 32 or (ny.toLong() and 0xFFFFFFFFL)
                val neighborIndices = grid[nKey] ?: continue
                for (ai in indices) {
                    val a = missiles[ai]
                    if (!a.alive) continue
                    for (bi in neighborIndices) {
                        val b = missiles[bi]
                        if (!b.alive) continue
                        if (CollisionUtil.circleCircle(a.position, a.radius, b.position, b.radius)) {
                            resolveMissileCollision(a, b)
                        }
                    }
                }
            }
        }
    }

    private fun resolveMissileCollision(a: Missile, b: Missile) {
        a.alive = false
        b.alive = false
        val mid = (a.position + b.position) * 0.5f
        explosions.add(Explosion(mid, Constants.MISSILE_COLOR.toInt()))
        score += if (player.doubleScoreActive) 50 else 25
        missilesDestroyed += 2
        SoundManager.playMissileCollide()
        // Cluster missiles spawn mini missiles on death
        spawnClusterMinis(a)
        spawnClusterMinis(b)
        // Missile destroy streak
        missileDestroyStreak += 2
        checkMissileDestroyStreak()
    }

    private fun checkPlayerBulletMissileCollisions() {
        if (playerBullets.isEmpty() || missiles.isEmpty()) return

        // Grid-based spatial partitioning for bullet-missile collisions
        val cellSize = (Constants.MISSILE_RADIUS * 4f).coerceAtLeast(50f)
        val missileGrid = HashMap<Long, MutableList<Int>>(missiles.size)

        for (i in missiles.indices) {
            val m = missiles[i]
            if (!m.alive) continue
            val cx = (m.position.x / cellSize).toInt()
            val cy = (m.position.y / cellSize).toInt()
            val key = cx.toLong() shl 32 or (cy.toLong() and 0xFFFFFFFFL)
            missileGrid.getOrPut(key) { mutableListOf() }.add(i)
        }

        for (bullet in playerBullets) {
            if (!bullet.alive) continue
            val bcx = (bullet.position.x / cellSize).toInt()
            val bcy = (bullet.position.y / cellSize).toInt()

            // Check the bullet's cell and all 8 neighbors
            var hit = false
            for (dx in -1..1) {
                if (hit) break
                for (dy in -1..1) {
                    if (hit) break
                    val key = (bcx + dx).toLong() shl 32 or ((bcy + dy).toLong() and 0xFFFFFFFFL)
                    val indices = missileGrid[key] ?: continue
                    for (mi in indices) {
                        val missile = missiles[mi]
                        if (!missile.alive) continue
                        if (CollisionUtil.circleCircle(
                                bullet.position, bullet.radius,
                                missile.position, missile.radius
                            )
                        ) {
                            bullet.alive = false
                            missile.alive = false
                            explosions.add(Explosion(missile.position, missile.missileColor.toInt()))
                            score += if (player.doubleScoreActive) 50 else 25
                            missilesDestroyed++
                            SoundManager.playMissileCollide()
                            HapticHelper.vibrateLight()
                            spawnClusterMinis(missile)
                            missileDestroyStreak++
                            checkMissileDestroyStreak()
                            hit = true
                            break
                        }
                    }
                }
            }
        }
    }

    private fun checkPlayerStarCollisions() {
        val iter = stars.iterator()
        while (iter.hasNext()) {
            val star = iter.next()
            if (!star.alive) continue

            if (CollisionUtil.circleCircle(
                    player.position, player.radius,
                    star.position, star.radius
                )
            ) {
                star.alive = false
                starsCollected += star.value
                starStreak++
                val starLabel = if (star.isHighValue) "+${star.value} ★" else "+1 COIN"
                val starTextColor = if (star.isHighValue) 0xFFFFEA00.toInt() else 0xFFFFD700.toInt()
                floatingTexts.add(FloatingText(star.position, starLabel, color = starTextColor))

                // Combo: 5 stars in a row = 1.5x score bonus
                comboActive = starStreak >= Constants.STAR_STREAK_THRESHOLD
                var starScore = (if (player.doubleScoreActive) 20 else 10) * star.value
                if (comboActive) {
                    starScore = (starScore * Constants.STAR_STREAK_MULTIPLIER).toInt()
                }
                if (player.ability == PlaneAbility.SCORE_BONUS) {
                    starScore = (starScore * Constants.SCORE_BONUS_MULTIPLIER).toInt()
                }
                score += starScore * dareMultiplier
                spawnStarSparkle(star.position)
                SoundManager.playStarCollect()
            }
        }
    }

    private fun checkPlayerPowerUpCollisions() {
        val iter = powerUps.iterator()
        while (iter.hasNext()) {
            val pu = iter.next()
            if (!pu.alive) continue

            if (CollisionUtil.circleCircle(
                    player.position, player.radius,
                    pu.position, pu.radius
                )
            ) {
                pu.alive = false
                when (pu.type) {
                    PowerUpType.SHIELD -> {
                        player.activateShield()
                        shieldsCollected++
                    }
                    PowerUpType.SPEED_BOOST -> player.activateSpeedBoost()
                    PowerUpType.SLOW_MOTION -> player.activateSlowMotion()
                    PowerUpType.MISSILE_JAMMER -> player.activateMissileJammer()
                    PowerUpType.DOUBLE_SCORE -> player.activateDoubleScore()
                    PowerUpType.BULLET_SHOOT -> player.activateBulletShoot()
                }
                SoundManager.playPowerUp()
            }
        }
    }

    // ── Spawners ───────────────────────────────────────────────────

    /**
     * Pick a random missile type based on weighted probabilities.
     * Campaign levels use exactly the types their configuration lists.
     */
    private fun randomMissileType(): MissileType {
        levelConfig?.missileTypes?.takeIf { it.isNotEmpty() }?.let { return it[Random.nextInt(it.size)] }

        // Early game: only homing for the first few seconds
        if (survivalTime < 5f) return MissileType.HOMING

        // Weighted distribution: Homing 40%, Straight 20%, Bouncing 15%, Cluster 10%, Stealth 15%
        val roll = Random.nextFloat()
        return when {
            roll < 0.40f -> MissileType.HOMING
            roll < 0.60f -> MissileType.STRAIGHT
            roll < 0.75f -> MissileType.BOUNCING
            roll < 0.85f -> MissileType.CLUSTER
            else -> MissileType.STEALTH
        }
    }

    /**
     * Spawn a missile from a random edge of the camera view.
     */
    /**
     * Direction for the automatic gun: toward the target closest to the nose within a forward cone,
     * leading its movement. Without this, shots at a swaying boss or a patrolling drone rarely land.
     */
    private fun aimAssistAngle(): Float {
        var bestAngle = player.angle
        var bestScore = AIM_CONE
        fun consider(target: Vector2, vel: Vector2, range: Float, bias: Float, cone: Float = AIM_CONE) {
            val t = player.position.distance(target) / Constants.PLAYER_BULLET_SPEED
            if (t * Constants.PLAYER_BULLET_SPEED > range) return
            val a = atan2(target.y + vel.y * t - player.position.y, target.x + vel.x * t - player.position.x)
            var off = a - player.angle
            while (off > PI) off -= 2f * PI.toFloat()
            while (off < -PI) off += 2f * PI.toFloat()
            val score = abs(off) * AIM_CONE / cone + bias
            if (abs(off) < cone && score < bestScore) {
                bestScore = score
                bestAngle = a
            }
        }
        for (m in missiles) if (m.alive) consider(m.position, Vector2.fromAngle(m.angle) * (m.speed * m.speedScale), 420f, -0.15f)
        for (b in bosses) if (b.alive) {
            // A hunting boss sticks to the player's tail, so the gun may turn all the way round for it
            consider(b.position, b.drift, 1100f, 0f, if (b.guard) AIM_CONE else PI.toFloat() + 0.01f)
        }
        for (d in targetDrones) if (d.alive) consider(d.position, Vector2.ZERO, 900f, 0f)
        return bestAngle
    }

    fun spawnMissile() {
        val viewLeft = cameraX
        val viewTop = cameraY
        val viewRight = cameraX + screenWidth
        val viewBottom = cameraY + screenHeight

        val margin = Constants.MISSILE_RADIUS * 2
        val path = corridorPath
        val boss = bosses.firstOrNull { it.alive && it.guard }
        val spawnPos: Vector2 = if (boss != null) {
            boss.position
        } else if (path != null) {
            // In a canyon missiles come up the valley, mostly from ahead
            val y = if (Random.nextFloat() < 0.72f) viewTop + 200f else viewBottom - 100f
            Vector2(path.centerX(y) + (Random.nextFloat() - 0.5f) * path.halfWidth(y) * 1.3f, y)
        } else {
            when (Random.nextInt(4)) {
                0 -> Vector2(viewLeft + Random.nextFloat() * screenWidth, viewTop - margin)
                1 -> Vector2(viewLeft + Random.nextFloat() * screenWidth, viewBottom + margin)
                2 -> Vector2(viewLeft - margin, viewTop + (0.3f + Random.nextFloat() * 0.7f) * screenHeight)
                else -> Vector2(viewRight + margin, viewTop + (0.3f + Random.nextFloat() * 0.7f) * screenHeight)
            }
        }

        val dx = player.position.x - spawnPos.x
        val dy = player.position.y - spawnPos.y
        // Boss missiles launch sideways and curve in, which leaves time to react
        val initialAngle = atan2(dy, dx) + if (boss != null) (if (Random.nextBoolean()) 1f else -1f) * (0.9f + Random.nextFloat() * 0.5f) else 0f

        val type = randomMissileType()
        val missile = Missile(
            startPosition = spawnPos,
            initialAngle = initialAngle,
            targetPosition = player.position,
            missileType = type
        )
        missile.speedScale = levelConfig?.missileSpeedMultiplier ?: 1f
        if (hardMode) {
            missile.speedScale *= Constants.HARD_MODE_MISSILE_SPEED_MULT
            missile.turnRate *= Constants.HARD_MODE_TURN_RATE_MULT
        }
        missiles.add(missile)
    }

    /**
     * If [missile] is a CLUSTER type, spawn mini homing missiles spreading outward.
     */
    private fun spawnClusterMinis(missile: Missile) {
        if (missile.missileType != MissileType.CLUSTER) return
        if (missile.isClusterMini) return  // minis don't spawn more minis

        val count = Constants.CLUSTER_MINI_COUNT
        for (i in 0 until count) {
            val spreadAngle = missile.angle + (i - count / 2) * (2f * PI.toFloat() / count)
            val mini = Missile(
                startPosition = missile.position,
                initialAngle = spreadAngle,
                targetPosition = player.position,
                missileType = MissileType.HOMING
            )
            mini.isClusterMini = true
            mini.remainingLifetime = Constants.CLUSTER_MINI_LIFETIME
            mini.speed = Constants.CLUSTER_MINI_SPEED
            mini.radius = Constants.CLUSTER_MINI_RADIUS
            missiles.add(mini)
        }
    }

    /**
     * Spawn a star at a random position within the camera view.
     */
    fun spawnStar() {
        val margin = 40f
        val x = cameraX + margin + Random.nextFloat() * (screenWidth - margin * 2)
        val y = cameraY + margin + Random.nextFloat() * (screenHeight - margin * 2)
        stars.add(Star(Vector2(x, y)))
    }

    /**
     * Spawn a power-up at a random position within the camera view.
     */
    fun spawnPowerUp() {
        val margin = 50f
        val x = cameraX + margin + Random.nextFloat() * (screenWidth - margin * 2)
        val y = cameraY + margin + Random.nextFloat() * (screenHeight - margin * 2)
        val allTypes = PowerUpType.entries
        val type = allTypes[Random.nextInt(allTypes.size)]
        powerUps.add(PowerUp(Vector2(x, y), type))
    }

    // ── Boss spawning ───────────────────────────────────────────────

    private fun spawnBoss() {
        val cfg = levelConfig
        // Campaign bosses hold a position ahead of the player; elsewhere they hunt the player down
        val guard = cfg != null && cfg.mode != LevelMode.LOCKDOWN_SURVIVAL
        val spawnPos = if (guard) {
            Vector2(corridorPath?.centerX(cameraY) ?: 0f, cameraY - 100f)
        } else {
            val a = Random.nextFloat() * 2f * PI.toFloat()
            Vector2(player.position.x + cos(a) * 1100f, player.position.y + sin(a) * 1100f)
        }
        val hp = if (cfg == null) Constants.BOSS_HP else 8 + cfg.levelNumber / 80
        val angle = atan2(player.position.y - spawnPos.y, player.position.x - spawnPos.x)
        bosses.add(BossMissile(spawnPos, angle, player.position, hp, guard))
        // Give every plane a way to fight back
        player.bossGun = true
        floatingTexts.add(FloatingText(player.position, "WEAPONS ONLINE!", 0xFF69F0AE.toInt(), maxLifetime = 1.6f))
        SoundManager.playMissileWarning()
    }

    // ── Boss collision helpers ──────────────────────────────────────

    private fun checkBossPlayerCollisions() {
        for (boss in bosses) {
            if (!boss.alive) continue
            if (CollisionUtil.circleCircle(player.position, player.radius, boss.position, boss.radius)) {
                if (player.invulnerableTimer > 0f) continue
                val shielded = player.shieldActive
                damagePlayer("BOSS IMPACT!")
                if (gameOver) return
                if (shielded && boss.takeHit()) onBossKilled(boss)
            }
        }
    }

    private fun checkPlayerBulletBossCollisions() {
        for (bullet in playerBullets) {
            if (!bullet.alive) continue
            for (boss in bosses) {
                if (!boss.alive) continue
                if (CollisionUtil.circleCircle(bullet.position, bullet.radius, boss.position, boss.radius + 16f)) {
                    bullet.alive = false
                    explosions.add(Explosion(bullet.position, Constants.BULLET_SHOOT_COLOR.toInt()))
                    SoundManager.playShieldHit()
                    HapticHelper.vibrateLight()
                    if (boss.takeHit()) {
                        onBossKilled(boss)
                    }
                    break
                }
            }
        }
    }

    private fun onBossKilled(boss: BossMissile) {
        bossDefeated = true
        bossesDefeated++
        player.bossGun = false
        // Big explosion
        explosions.add(Explosion(boss.position, Constants.BOSS_COLOR.toInt()))
        explosions.add(Explosion(boss.position, 0xFFFFC04D.toInt(), scale = 2.4f))
        SoundManager.playExplosion()
        triggerShake(Constants.SHAKE_INTENSITY_STRONG)

        // Bonus score
        score += if (player.doubleScoreActive) Constants.BOSS_SCORE_REWARD * 2 else Constants.BOSS_SCORE_REWARD
        missilesDestroyed++

        // Clear all normal missiles as a reward
        for (m in missiles) {
            if (m.alive) {
                m.alive = false
                explosions.add(Explosion(m.position, Constants.MISSILE_COLOR.toInt()))
            }
        }
    }

    // ── Streak helpers ──────────────────────────────────────────────

    private fun checkMissileDestroyStreak() {
        if (missileDestroyStreak >= Constants.MISSILE_DESTROY_STREAK_FOR_SHIELD) {
            // Give score combo bonus instead of free auto-shield.
            // Shields should ONLY be acquired by collecting the Shield Power-Up pickup crate!
            val bonus = missileDestroyStreak * 100
            score += bonus
            floatingTexts.add(FloatingText(player.position, "+$bonus STREAK!", Constants.STAR_COLOR.toInt()))
            missileDestroyStreak = 0
            SoundManager.playStarCollect()
        }
    }

    // ── Screen shake ────────────────────────────────────────────────

    fun triggerShake(
        intensity: Float = Constants.SHAKE_INTENSITY,
        duration: Float = Constants.SHAKE_DURATION
    ) {
        if (shakeTimer <= 0f || intensity >= shakeIntensity) {
            shakeTimer = duration
            shakeDuration = duration
            shakeIntensity = intensity
        }
    }

    // ── Sparkle burst (star collect) ────────────────────────────────

    private fun spawnStarSparkle(pos: Vector2) {
        explosions.add(Explosion(pos, Constants.STAR_COLOR.toInt(), ExplosionStyle.SPARKLE))
    }

    // ── Shield shatter effect ───────────────────────────────────────

    private fun spawnShieldShatter(pos: Vector2) {
        explosions.add(Explosion(pos, Constants.SHIELD_COLOR.toInt(), ExplosionStyle.SHATTER))
    }

    companion object {
        /** Vertical position of the camera focus inside the simulated view rectangle. */
        const val VIEW_ANCHOR_Y = 0.68f
        const val CAMPAIGN_HULL = 3
        private const val AIM_CONE = 0.62f
        /** Seconds a close-call combo lasts without a new pass. */
        const val DARE_TIME = 6f
        /** Pass distances as multiples of the distance at which plane and missile touch. */
        private const val CLOSE_PASS = 2.2f
        private const val RAZOR_PASS = 1.5f
        private const val REVIVE_IMMUNITY = 3f
        private const val REVIVE_CLEARING = 420f
        const val FOCUS_TIME = 0.45f
        private const val FOCUS_REST = 2.5f
        private const val FIRST_ENCOUNTER = 1300f
        private const val LAST_ENCOUNTER_GAP = 900f

        /** Distance between encounters: about 2.4 seconds of flight early on, 1.8 late in the game. */
        private fun minSpacing(level: Int): Float = 960f - (level * 0.5f).coerceAtMost(240f)
    }
}
