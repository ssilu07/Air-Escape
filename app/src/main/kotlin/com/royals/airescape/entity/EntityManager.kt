package com.royals.airescape.entity

import android.graphics.Bitmap
import android.graphics.Canvas
import com.royals.airescape.data.Constants
import com.royals.airescape.data.PlaneAbility
import com.royals.airescape.engine.SoundManager
import com.royals.airescape.util.CollisionUtil
import com.royals.airescape.util.Vector2
import kotlin.math.PI
import kotlin.math.atan2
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
    val lottieBlasts: MutableList<LottieBlast> = mutableListOf()
    val bosses: MutableList<BossMissile> = mutableListOf()
    val floatingTexts: MutableList<FloatingText> = mutableListOf()

    // ── Level Campaign Mode ──────────────────────────────────────────
    var isLevelMode: Boolean = true
    var levelConfig: com.royals.airescape.level.LevelConfig? = null
    var corridorWall: com.royals.airescape.level.CorridorWall? = null
    val airMines: MutableList<com.royals.airescape.level.AirMine> = mutableListOf()
    val laserGates: MutableList<com.royals.airescape.level.LaserGate> = mutableListOf()
    val rotatingLasers: MutableList<com.royals.airescape.level.RotatingLaser> = mutableListOf()
    val wallTurrets: MutableList<com.royals.airescape.level.WallTurret> = mutableListOf()
    val turretShots: MutableList<com.royals.airescape.level.TurretShot> = mutableListOf()
    val windZones: MutableList<com.royals.airescape.level.WindZone> = mutableListOf()
    val lightningHazards: MutableList<com.royals.airescape.level.LightningHazard> = mutableListOf()
    var finishLine: com.royals.airescape.level.FinishLine? = null
    var levelWon: Boolean = false
    var levelProgress: Float = 0f
    var playerHitTaken: Boolean = false
    /** Non-zero when player is currently inside a crosswind gust zone. */
    var activeWindForceX: Float = 0f
        private set
    private var wallHitCooldown: Float = 0f
    private var hitInvulnTimer: Float = 0f
    private var levelBossSpawned: Boolean = false
    private var levelBossDefeated: Boolean = false


    /** Bullet bitmap to apply to spawned missiles (homing). */
    var bulletBitmap: Bitmap? = null

    /** Green bullet bitmap for player bullets. */
    var bulletGreenBitmap: Bitmap? = null

    /** Missile-type specific bitmaps. */
    var missileStraightBitmap: Bitmap? = null
    var missileBouncingBitmap: Bitmap? = null
    var missileClusterBitmap: Bitmap? = null
    var missileStealthBitmap: Bitmap? = null

    // ── Camera (top-left corner of the viewport in world space) ───
    var cameraX: Float = 0f
        private set
    var cameraY: Float = 0f
        private set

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

    /** Current shake offset for camera (read by GameScreen). */
    var shakeOffsetX: Float = 0f
        private set
    var shakeOffsetY: Float = 0f
        private set

    // ── Initialisation ─────────────────────────────────────────────

    fun init(
        screenWidth: Float,
        screenHeight: Float,
        planeType: Int = 0,
        planeColor: Int = Constants.PLAYER_DEFAULT_COLOR.toInt(),
        hardMode: Boolean = false,
        levelConfig: com.royals.airescape.level.LevelConfig? = null
    ) {
        this.screenWidth = screenWidth
        this.screenHeight = screenHeight
        this.hardMode = hardMode
        this.levelConfig = levelConfig
        this.isLevelMode = (levelConfig != null)
        this.levelWon = false
        this.playerHitTaken = false
        this.levelProgress = 0f

        // Clear collections
        missiles.clear()
        stars.clear()
        powerUps.clear()
        playerBullets.clear()
        explosions.clear()
        lottieBlasts.clear()
        bosses.clear()
        floatingTexts.clear()
        airMines.clear()
        laserGates.clear()
        rotatingLasers.clear()
        wallTurrets.clear()
        turretShots.clear()
        windZones.clear()
        lightningHazards.clear()
        corridorWall = null
        finishLine = null
        activeWindForceX = 0f
        wallHitCooldown = 0f
        hitInvulnTimer = 0f
        levelBossSpawned = false
        levelBossDefeated = false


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
        shakeOffsetX = 0f
        shakeOffsetY = 0f

        // Create player at origin (camera will center on it)
        player = Player().apply {
            position = Vector2(0f, 0f)
            this.planeType = planeType
            this.planeColor = planeColor
            this.hardMode = hardMode
        }

        // Initialize camera
        cameraX = player.position.x - screenWidth / 2f
        cameraY = player.position.y - screenHeight / 2f

        if (levelConfig != null) {
            setupLevelEntities(levelConfig!!)
        }
    }

    private fun setupLevelEntities(config: com.royals.airescape.level.LevelConfig) {
        val dist = config.targetDistance
        val halfW = config.corridorWidth / 2f
        val archetype = config.archetype
        val biome = config.biome
        val levelRng = Random(config.levelNumber * 7919 + 42)

        // 1. Flight Corridor Walls (unique visual architecture & accent per level 1-100!)
        val wall = com.royals.airescape.level.CorridorWall(
            targetDistance = dist,
            corridorWidth = config.corridorWidth,
            curveAmplitude = config.corridorCurveAmplitude,
            curveFreq = config.corridorCurveFreq,
            accentColor = biome.wallAccentColor,
            zoneColor = biome.wallZoneColor,
            wallPattern = biome.wallPattern
        )
        corridorWall = wall

        // 2. Finish Line / Carrier Deck at destination (locked until boss dies on Boss levels)
        finishLine = com.royals.airescape.level.FinishLine(
            yPosition = -dist,
            corridorWidth = config.corridorWidth,
            centerX = wall.getCenterX(-dist)
        ).apply {
            isLocked = config.hasBoss
        }

        // Track laser Y positions so mines don't stack right on top of a laser gap
        val laserYPositions = mutableListOf<Float>()

        // 3. Full-Width Laser Gates (seeded per-level so gap positions & modes are never predictable!)
        laserGates.clear()
        if (config.laserGatesCount > 0) {
            val usableDist = (dist - 1500f).coerceAtLeast(1000f)
            val gateSpacing = usableDist / config.laserGatesCount
            val baseGapW = (config.corridorWidth * 0.27f).coerceIn(250f, 360f)
            var lastGapFrac = 0.5f

            for (i in 0 until config.laserGatesCount) {
                val jitterY = (levelRng.nextFloat() - 0.5f) * (gateSpacing * 0.16f)
                val gy = -950f - i * gateSpacing + jitterY
                laserYPositions.add(gy)
                val leftX = wall.getLeftX(gy)
                val rightX = wall.getRightX(gy)

                val mode = when (archetype) {
                    com.royals.airescape.level.LevelArchetype.OPEN_RUN ->
                        com.royals.airescape.level.LaserGateMode.STATIC_GAP
                    com.royals.airescape.level.LevelArchetype.SLALOM_GATES ->
                        if (levelRng.nextFloat() < 0.38f) com.royals.airescape.level.LaserGateMode.SLIDING_GAP
                        else com.royals.airescape.level.LaserGateMode.STATIC_GAP
                    com.royals.airescape.level.LevelArchetype.LASER_LABYRINTH ->
                        when (levelRng.nextInt(3)) {
                            0 -> com.royals.airescape.level.LaserGateMode.CLOSING_DOORS
                            1 -> com.royals.airescape.level.LaserGateMode.SLIDING_GAP
                            else -> com.royals.airescape.level.LaserGateMode.PULSING_FULL
                        }
                    com.royals.airescape.level.LevelArchetype.BOSS_ARENA ->
                        if (levelRng.nextBoolean()) com.royals.airescape.level.LaserGateMode.SLIDING_GAP
                        else com.royals.airescape.level.LaserGateMode.CLOSING_DOORS
                    else ->
                        when (levelRng.nextInt(3)) {
                            0 -> com.royals.airescape.level.LaserGateMode.STATIC_GAP
                            1 -> com.royals.airescape.level.LaserGateMode.SLIDING_GAP
                            else -> com.royals.airescape.level.LaserGateMode.CLOSING_DOORS
                        }
                }

                // Pick a gap position meaningfully different from previous gate so it forces steering
                var gapFrac = 0.20f + levelRng.nextFloat() * 0.60f
                if (kotlin.math.abs(gapFrac - lastGapFrac) < 0.22f) {
                    gapFrac = if (lastGapFrac > 0.5f) 0.22f + levelRng.nextFloat() * 0.18f else 0.62f + levelRng.nextFloat() * 0.18f
                }
                lastGapFrac = gapFrac
                val gapW = if (archetype == com.royals.airescape.level.LevelArchetype.OPEN_RUN) 380f else baseGapW

                laserGates.add(
                    com.royals.airescape.level.LaserGate(
                        yPosition = gy,
                        xStart = leftX,
                        xEnd = rightX,
                        mode = mode,
                        cyclePeriod = 3.2f + levelRng.nextFloat() * 1.4f,
                        activeRatio = 0.58f,
                        gapCenterFraction = gapFrac,
                        gapWidth = gapW,
                        slideSpeed = 0.78f + levelRng.nextFloat() * 0.55f,
                        phaseOffset = levelRng.nextFloat() * 4.5f,
                        beamColor = biome.laserColor
                    )
                )
            }
        }

        // 4. Rotating Laser Turrets (2, 3, or 4 sweeping arms — seeded positions & spin)
        rotatingLasers.clear()
        if (config.rotatingLasersCount > 0) {
            val usableDist = (dist - 1800f).coerceAtLeast(1000f)
            val rotSpacing = usableDist / config.rotatingLasersCount
            val armLen = (config.corridorWidth * 0.24f).coerceIn(210f, 320f)
            for (i in 0 until config.rotatingLasersCount) {
                val ry = -1320f - i * rotSpacing + (levelRng.nextFloat() - 0.5f) * 180f
                val cx = wall.getCenterX(ry)
                val offset = (levelRng.nextFloat() - 0.5f) * (halfW * 0.48f)
                val arms = when {
                    config.levelNumber >= 18 && levelRng.nextFloat() < 0.45f -> 4
                    config.levelNumber >= 8 && levelRng.nextFloat() < 0.50f -> 3
                    else -> 2
                }
                val dir = if (levelRng.nextBoolean()) 1f else -1f
                rotatingLasers.add(
                    com.royals.airescape.level.RotatingLaser(
                        centerPos = Vector2(cx + offset, ry),
                        armLength = armLen,
                        armCount = arms,
                        angularSpeed = dir * (0.95f + levelRng.nextFloat() * 0.40f + (config.levelNumber * 0.003f).coerceAtMost(0.45f)),
                        initialAngle = levelRng.nextFloat() * 6.28f,
                        beamColor = biome.laserColor
                    )
                )
            }
        }

        // 5. Wall-Mounted Plasma Defense Turrets (seeded left/right wall ambush placement)
        wallTurrets.clear()
        turretShots.clear()
        if (config.wallTurretsCount > 0) {
            val usableDist = (dist - 1500f).coerceAtLeast(900f)
            val tSpacing = usableDist / config.wallTurretsCount
            for (i in 0 until config.wallTurretsCount) {
                val ty = -1020f - i * tSpacing + (levelRng.nextFloat() - 0.5f) * 140f
                val onLeft = levelRng.nextBoolean()
                val tx = if (onLeft) wall.getLeftX(ty) + 26f else wall.getRightX(ty) - 26f
                wallTurrets.add(
                    com.royals.airescape.level.WallTurret(
                        pos = Vector2(tx, ty),
                        isLeftWall = onLeft,
                        fireInterval = (2.55f - config.levelNumber * 0.005f).coerceIn(1.50f, 2.55f)
                    )
                )
            }
        }

        // 6. Crosswind / Turbulence Zones (Storm Surge levels)
        windZones.clear()
        if (config.hasWindZones) {
            val zoneCount = (dist / 2100f).toInt().coerceIn(2, 8)
            val zSpacing = (dist - 1400f) / zoneCount
            for (i in 0 until zoneCount) {
                val zBottom = -950f - i * zSpacing
                val zTop = zBottom - 680f
                val dir = if (i % 2 == 0) 1f else -1f
                val strength = (210f + (config.levelNumber * 1.5f).coerceAtMost(110f)) * dir
                windZones.add(
                    com.royals.airescape.level.WindZone(
                        yTop = zTop,
                        yBottom = zBottom,
                        corridorWall = wall,
                        forceX = strength
                    )
                )
            }
        }

        // 7. Air Mines: Structured Formations (Orbiting Rings & V-Chevrons) + Loose Mines
        airMines.clear()
        stars.clear()

        if (config.mineFormationsCount > 0) {
            val usableDist = (dist - 1600f).coerceAtLeast(1000f)
            val fSpacing = usableDist / config.mineFormationsCount
            for (i in 0 until config.mineFormationsCount) {
                val fy = -1050f - i * fSpacing
                val cx = wall.getCenterX(fy)
                if (i % 2 == 0) {
                    // Orbiting Mine Ring with a golden bonus star in the center!
                    val ringCenter = Vector2(cx + (if (i % 4 == 0) -halfW * 0.16f else halfW * 0.16f), fy)
                    val ringRadius = 165f
                    val count = 4 + (if (config.levelNumber >= 8) 1 else 0)
                    val orbitSpd = (if (i % 4 == 0) 1.15f else -1.15f)
                    for (k in 0 until count) {
                        val a = (k * 2.0 * PI / count).toFloat()
                        airMines.add(
                            com.royals.airescape.level.AirMine(
                                startPos = ringCenter,
                                orbitCenter = ringCenter,
                                orbitRadius = ringRadius,
                                orbitSpeed = orbitSpd,
                                initialOrbitAngle = a
                            )
                        )
                    }
                    stars.add(Star(ringCenter))
                } else {
                    // V-Chevron Mine Formation with clear left/right escape lanes
                    val spreadX = (halfW * 0.44f).coerceAtMost(290f)
                    val offsets = listOf(
                        Vector2(0f, 0f),
                        Vector2(-spreadX * 0.5f, -95f),
                        Vector2(spreadX * 0.5f, -95f),
                        Vector2(-spreadX, -190f),
                        Vector2(spreadX, -190f)
                    )
                    for (off in offsets) {
                        airMines.add(com.royals.airescape.level.AirMine(Vector2(cx + off.x, fy + off.y)))
                    }
                }
            }
        }

        if (config.airMinesCount > 0) {
            val mineSpacing = (dist - 1200f) / config.airMinesCount
            for (i in 0 until config.airMinesCount) {
                var my = -720f - i * mineSpacing + (Random.nextFloat() - 0.5f) * (mineSpacing * 0.35f)
                // Avoid stacking directly on top of a laser gate
                if (laserYPositions.any { kotlin.math.abs(it - my) < 150f }) {
                    my -= 180f
                }
                val cx = wall.getCenterX(my)
                val mx = cx + (Random.nextFloat() - 0.5f) * (halfW * 1.45f)
                airMines.add(com.royals.airescape.level.AirMine(Vector2(mx, my)))
            }
        }

        // 8. Lightning Storms (aligned cleanly inside corridor)
        lightningHazards.clear()
        if (config.hasStorms) {
            val stormCount = (dist / 1850f).toInt().coerceAtLeast(3)
            val stormSpacing = (dist - 1200f) / stormCount
            for (i in 0 until stormCount) {
                val sy = -950f - i * stormSpacing
                val cx = wall.getCenterX(sy)
                val sx1 = cx + (Random.nextFloat() - 0.5f) * (halfW * 1.3f)
                val sx2 = cx + (Random.nextFloat() - 0.5f) * (halfW * 1.3f)
                lightningHazards.add(
                    com.royals.airescape.level.LightningHazard(
                        xStart = sx1 - 240f,
                        yStart = sy - 300f,
                        xEnd = sx2 + 240f,
                        yEnd = sy + 300f,
                        strikeInterval = 3.9f + (i % 3) * 1.1f
                    )
                )
            }
        }

        // 9. Pre-scatter Stars along the curved corridor path
        val starCount = config.targetStars * 2
        val starSpacing = (dist - 600f) / starCount
        for (i in 0 until starCount) {
            val sy = -320f - i * starSpacing
            val cx = wall.getCenterX(sy)
            val sx = cx + sin(i * 0.72f) * (halfW * 0.52f)
            stars.add(Star(Vector2(sx, sy)))
        }

        // 10. Pre-scatter Power-Ups along the corridor
        powerUps.clear()
        val puCount = (dist / 2200f).toInt().coerceAtLeast(2)
        val types = com.royals.airescape.entity.PowerUpType.values()
        for (i in 0 until puCount) {
            val py = -1350f - i * 2200f
            val cx = wall.getCenterX(py)
            val px = cx + (Random.nextFloat() - 0.5f) * (halfW * 0.6f)
            val type = types[(i + config.levelNumber) % types.size]
            powerUps.add(PowerUp(Vector2(px, py), type))
        }
    }

    // ── Update ─────────────────────────────────────────────────────

    fun update(dt: Float) {
        if (gameOver) {
            // Keep visual effects alive after death
            for (explosion in explosions) explosion.update(dt)
            for (blast in lottieBlasts) blast.update(dt)
            explosions.removeAll { !it.alive }
            lottieBlasts.removeAll { !it.alive }
            return
        }

        survivalTime += dt

        // ---- Spawning ------------------------------------------------

        // Missiles — logarithmic difficulty curve with missile cap or level config
        missileSpawnTimer += dt
        val effectiveInterval: Float
        val maxMissiles: Int
        if (isLevelMode && levelConfig != null) {
            effectiveInterval = levelConfig!!.missileSpawnInterval
            maxMissiles = levelConfig!!.maxMissiles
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
        if ((player.bulletShootActive || player.hasBuiltInGun) && player.bulletFireAccumulator >= Constants.PLAYER_BULLET_FIRE_RATE) {
            player.bulletFireAccumulator -= Constants.PLAYER_BULLET_FIRE_RATE
            val bullet = PlayerBullet(player.position, player.angle)
            bullet.bulletBitmap = bulletGreenBitmap
            playerBullets.add(bullet)
            SoundManager.playBulletFire()
        }

        // ---- Entity updates ------------------------------------------

        if (wallHitCooldown > 0f) wallHitCooldown = (wallHitCooldown - dt).coerceAtLeast(0f)
        if (hitInvulnTimer > 0f) hitInvulnTimer = (hitInvulnTimer - dt).coerceAtLeast(0f)

        player.update(dt)

        // Enforce Level Mode flight corridor walls & crosswinds (prevents side-cheating!)
        activeWindForceX = 0f
        if (isLevelMode && corridorWall != null) {
            val wall = corridorWall!!
            wall.update(dt)

            // Apply crosswind push if player is inside any WindZone
            for (wz in windZones) {
                wz.update(dt)
                if (wz.containsY(player.position.y)) {
                    activeWindForceX = wz.forceX
                    player.position = Vector2(player.position.x + wz.forceX * dt, player.position.y)
                }
            }

            // Clamp player strictly inside Left/Right corridor energy walls
            val minX = wall.getLeftX(player.position.y) + player.radius + 10f
            val maxX = wall.getRightX(player.position.y) - player.radius - 10f
            if (player.position.x < minX) {
                player.position = Vector2(minX, player.position.y)
                // Gently deflect heading upward/inward so the plane glides cleanly along the wall
                if (kotlin.math.cos(player.angle) < 0f) {
                    player.angle = (-PI / 2.0).toFloat() + 0.25f
                }
                if (wallHitCooldown <= 0f) {
                    wallHitCooldown = 0.55f
                    explosions.add(Explosion(Vector2(minX - player.radius, player.position.y), wall.accentColor))
                    triggerShake(Constants.SHAKE_INTENSITY * 0.45f)
                    floatingTexts.add(FloatingText(player.position, "CORRIDOR WALL!", wall.accentColor))
                }
            } else if (player.position.x > maxX) {
                player.position = Vector2(maxX, player.position.y)
                if (kotlin.math.cos(player.angle) > 0f) {
                    player.angle = (-PI / 2.0).toFloat() - 0.25f
                }
                if (wallHitCooldown <= 0f) {
                    wallHitCooldown = 0.55f
                    explosions.add(Explosion(Vector2(maxX + player.radius, player.position.y), wall.accentColor))
                    triggerShake(Constants.SHAKE_INTENSITY * 0.45f)
                    floatingTexts.add(FloatingText(player.position, "CORRIDOR WALL!", wall.accentColor))
                }
            }

            // Prevent flying past a boss-locked Finish Line until the Titan Boss is defeated
            val fl = finishLine
            if (fl != null && fl.isLocked && player.position.y < fl.yPosition + 130f) {
                player.position = Vector2(player.position.x, fl.yPosition + 130f)
                if (wallHitCooldown <= 0f) {
                    wallHitCooldown = 1.2f
                    floatingTexts.add(FloatingText(player.position, "DEFEAT TITAN BOSS FIRST!", 0xFFFF5252.toInt()))
                }
            }
        }

        // Camera follows the player (player stays centered)
        cameraX = player.position.x - screenWidth / 2f
        cameraY = player.position.y - screenHeight / 2f

        for (missile in missiles) {
            missile.targetPosition = player.position
            // Supply viewport bounds for bouncing missiles
            if (missile.missileType == MissileType.BOUNCING) {
                missile.viewLeft = cameraX
                missile.viewTop = cameraY
                missile.viewRight = cameraX + screenWidth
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
        for (powerUp in powerUps) powerUp.update(dt)
        for (boss in bosses) {
            boss.targetPosition = player.position
            boss.update(dt)
        }
        for (explosion in explosions) explosion.update(dt)
        for (blast in lottieBlasts) blast.update(dt)

        // ---- Star magnet ability ------------------------------------
        if (player.ability == PlaneAbility.STAR_MAGNET) {
            val magnetRadius = Constants.STAR_MAGNET_RADIUS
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
        if (isLevelMode) {
            // In level mode, stars and power-ups are pre-placed ahead along the corridor;
            // only remove collected ones or ones far behind the player.
            stars.removeAll { s -> !s.alive || s.position.y > cameraY + screenHeight + entityMargin }
            powerUps.removeAll { p -> !p.alive || p.position.y > cameraY + screenHeight + entityMargin }
        } else {
            stars.removeAll { s ->
                !s.alive || (
                    s.position.x < cameraX - entityMargin ||
                    s.position.x > cameraX + screenWidth + entityMargin ||
                    s.position.y < cameraY - entityMargin ||
                    s.position.y > cameraY + screenHeight + entityMargin
                )
            }

            powerUps.removeAll { p ->
                !p.alive || (
                    p.position.x < cameraX - entityMargin ||
                    p.position.x > cameraX + screenWidth + entityMargin ||
                    p.position.y < cameraY - entityMargin ||
                    p.position.y > cameraY + screenHeight + entityMargin
                )
            }
        }

        bosses.removeAll { !it.alive }
        explosions.removeAll { !it.alive }
        lottieBlasts.removeAll { !it.alive }

        // ---- Floating texts update ----------------------------------
        val ftIter = floatingTexts.iterator()
        while (ftIter.hasNext()) {
            val ft = ftIter.next()
            ft.update(dt)
            if (!ft.alive) ftIter.remove()
        }

        // ---- Trauma-based quadratic screen shake (smooth summed sines, zero buzz) ----

        if (shakeTimer > 0f) {
            shakeTimer = (shakeTimer - dt * 2.2f).coerceAtLeast(0f) // trauma decays smoothly 1 -> 0
            val traumaSq = shakeTimer * shakeTimer
            val phase = survivalTime * 34f
            shakeOffsetX = shakeIntensity * traumaSq * (sin(phase * 1.7f) + 0.4f * sin(phase * 3.1f))
            shakeOffsetY = shakeIntensity * traumaSq * (sin(phase * 2.3f) + 0.4f * sin(phase * 2.9f))
        } else {
            shakeOffsetX = 0f
            shakeOffsetY = 0f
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

    fun render(canvas: Canvas) {
        // In level mode, render corridor walls, wind zones, finish line, and all level hazards first
        if (isLevelMode) {
            corridorWall?.render(canvas, cameraX, cameraY, screenWidth, screenHeight)
            for (wz in windZones) wz.render(canvas)
            finishLine?.render(canvas)
            for (gate in laserGates) gate.render(canvas)
            for (rot in rotatingLasers) rot.render(canvas)
            for (hz in lightningHazards) hz.render(canvas)
            for (turret in wallTurrets) turret.render(canvas)
            for (shot in turretShots) shot.render(canvas)
            for (mine in airMines) mine.render(canvas)
        }

        // Render order: stars -> power-ups -> player bullets -> missiles -> player -> explosions
        for (star in stars) star.render(canvas)
        for (powerUp in powerUps) powerUp.render(canvas)
        for (playerBullet in playerBullets) playerBullet.render(canvas)
        for (missile in missiles) missile.render(canvas)
        for (boss in bosses) boss.render(canvas)
        player.render(canvas)
        for (explosion in explosions) explosion.render(canvas)
        for (blast in lottieBlasts) LottieBlast.renderBlast(canvas, blast)
        for (ft in floatingTexts) ft.render(canvas)
    }

    private fun updateAndCheckLevelHurdles(dt: Float) {
        val cfg = levelConfig ?: return
        levelProgress = ((-player.position.y) / cfg.targetDistance).coerceIn(0f, 1f)

        // Finish line victory check
        if (!levelWon && !gameOver && finishLine?.hasPlayerReached(player.position) == true) {
            levelWon = true
            SoundManager.playPowerUp()
            // Detonate remaining missiles into victory fireworks
            for (m in missiles) {
                if (m.alive) {
                    m.alive = false
                    explosions.add(Explosion(m.position, Constants.MISSILE_COLOR.toInt()))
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

        // 3. Rotating Laser Turrets
        for (rot in rotatingLasers) {
            rot.update(dt)
            if (rot.checkCollision(player.position, player.radius)) {
                damagePlayer()
            }
        }

        // 4. Wall Turrets & Plasma Shots
        val turretIter = wallTurrets.iterator()
        while (turretIter.hasNext()) {
            val turret = turretIter.next()
            if (!turret.alive) {
                turretIter.remove()
                continue
            }
            val newShot = turret.updateWithPlayer(dt, player.position)
            if (newShot != null && !levelWon && !gameOver) {
                turretShots.add(newShot)
                SoundManager.playBulletFire()
            }
            // Player bullets can destroy wall turrets for +150 score!
            for (b in playerBullets) {
                if (b.alive && CollisionUtil.circleCircle(b.position, b.radius, turret.position, turret.radius)) {
                    b.alive = false
                    turret.alive = false
                    explosions.add(Explosion(turret.position, 0xFFD500F9.toInt()))
                    SoundManager.playExplosion()
                    score += 150
                    floatingTexts.add(FloatingText(turret.position, "+150 TURRET!", 0xFFD500F9.toInt()))
                    break
                }
            }
        }

        val shotIter = turretShots.iterator()
        while (shotIter.hasNext()) {
            val shot = shotIter.next()
            shot.update(dt)
            if (!shot.alive) {
                shotIter.remove()
                continue
            }
            if (CollisionUtil.circleCircle(player.position, player.radius, shot.position, shot.radius)) {
                shot.alive = false
                explosions.add(Explosion(shot.position, 0xFFD500F9.toInt()))
                damagePlayer()
                shotIter.remove()
            }
        }

        // 5. Lightning Hazards
        for (hz in lightningHazards) {
            hz.update(dt)
            if (hz.checkCollision(player.position, player.radius)) {
                damagePlayer()
            }
        }

        // 6. Milestone Boss spawn at 72% progress (only once per level!)
        if (cfg.hasBoss && !levelBossSpawned && levelProgress >= 0.72f && !levelWon && !gameOver) {
            levelBossSpawned = true
            spawnBoss()
            floatingTexts.add(FloatingText(player.position, "TITAN BOSS INCOMING!", 0xFFFF1744.toInt()))
        }
    }

    fun damagePlayer() {
        if (gameOver || levelWon || hitInvulnTimer > 0f) return
        playerHitTaken = true
        if (player.shieldActive) {
            player.deactivateShield()
            hitInvulnTimer = 0.9f
            SoundManager.playShieldHit()
            triggerShake(Constants.SHAKE_INTENSITY)
            floatingTexts.add(FloatingText(player.position, "SHIELD BROKEN!", Constants.SHIELD_COLOR.toInt()))
        } else if (player.extraLifeAvailable) {
            player.extraLifeAvailable = false
            hitInvulnTimer = 1.1f
            SoundManager.playShieldHit()
            triggerShake(Constants.SHAKE_INTENSITY)
            floatingTexts.add(FloatingText(player.position, "EXTRA LIFE USED!", 0xFF00E676.toInt()))
        } else {
            gameOver = true
            explosions.add(Explosion(player.position, Constants.MISSILE_COLOR.toInt()))
            explosions.add(Explosion(player.position, Constants.PLAYER_DEFAULT_COLOR.toInt()))
            lottieBlasts.add(LottieBlast(player.position, size = 500f))
            SoundManager.playExplosion()
            triggerShake(Constants.SHAKE_INTENSITY_STRONG)
        }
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
                if (player.shieldActive) {
                    missile.alive = false
                    explosions.add(Explosion(missile.position, Constants.SHIELD_COLOR.toInt()))
                    lottieBlasts.add(LottieBlast(missile.position, size = 300f))
                    spawnShieldShatter(player.position)
                    player.deactivateShield()
                    SoundManager.playShieldHit()
                    triggerShake(Constants.SHAKE_INTENSITY)
                    spawnClusterMinis(missile)
                    // Reset streaks on taking a hit (even with shield)
                    starStreak = 0
                    missileDestroyStreak = 0
                    comboActive = false
                } else if (player.extraLifeAvailable) {
                    // Extra life: survive one fatal hit
                    player.extraLifeAvailable = false
                    missile.alive = false
                    explosions.add(Explosion(missile.position, Constants.MISSILE_COLOR.toInt()))
                    lottieBlasts.add(LottieBlast(missile.position, size = 400f))
                    SoundManager.playShieldHit()
                    triggerShake(Constants.SHAKE_INTENSITY_STRONG)
                    spawnClusterMinis(missile)
                    starStreak = 0
                    missileDestroyStreak = 0
                    comboActive = false
                } else {
                    gameOver = true
                    explosions.add(Explosion(player.position, Constants.MISSILE_COLOR.toInt()))
                    explosions.add(Explosion(player.position, Constants.PLAYER_DEFAULT_COLOR.toInt()))
                    lottieBlasts.add(LottieBlast(player.position, size = 500f))
                    SoundManager.playExplosion()
                    triggerShake(Constants.SHAKE_INTENSITY_STRONG)
                    return
                }
            } else if (!missile.nearMissTriggered) {
                // Near miss detection (close-call dodge)
                val dist = player.position.distance(missile.position)
                val threshold = (player.radius + missile.radius) * 2.2f
                if (dist <= threshold) {
                    missile.nearMissTriggered = true
                    val bonus = if (player.doubleScoreActive) 30 else 15
                    score += bonus
                    floatingTexts.add(
                        FloatingText(
                            position = player.position,
                            text = "CLOSE CALL! +$bonus",
                            color = 0xFF00E5FF.toInt(),
                            size = 28f
                        )
                    )
                }
            }
        }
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
        lottieBlasts.add(LottieBlast(mid, size = 350f))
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
                            lottieBlasts.add(LottieBlast(missile.position, size = 300f))
                            score += if (player.doubleScoreActive) 50 else 25
                            missilesDestroyed++
                            SoundManager.playMissileCollide()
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
                starsCollected++
                starStreak++
                floatingTexts.add(FloatingText(star.position, "+1 \uD83E\uDE99", color = 0xFFFFD700.toInt()))

                // Combo: 5 stars in a row = 1.5x score bonus
                comboActive = starStreak >= Constants.STAR_STREAK_THRESHOLD
                var starScore = if (player.doubleScoreActive) 20 else 10
                if (comboActive) {
                    starScore = (starScore * Constants.STAR_STREAK_MULTIPLIER).toInt()
                }
                if (player.ability == PlaneAbility.SCORE_BONUS) {
                    starScore = (starScore * Constants.SCORE_BONUS_MULTIPLIER).toInt()
                }
                score += starScore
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
     * Special types only appear after 15 seconds of survival.
     */
    private fun randomMissileType(): MissileType {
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
    fun spawnMissile() {
        val viewLeft = cameraX
        val viewTop = cameraY
        val viewRight = cameraX + screenWidth
        val viewBottom = cameraY + screenHeight

        val edge = Random.nextInt(4)
        val margin = Constants.MISSILE_RADIUS * 2
        val spawnPos: Vector2 = when (edge) {
            0 -> Vector2(viewLeft + Random.nextFloat() * screenWidth, viewTop - margin)
            1 -> Vector2(viewLeft + Random.nextFloat() * screenWidth, viewBottom + margin)
            2 -> Vector2(viewLeft - margin, viewTop + Random.nextFloat() * screenHeight)
            else -> Vector2(viewRight + margin, viewTop + Random.nextFloat() * screenHeight)
        }

        val dx = player.position.x - spawnPos.x
        val dy = player.position.y - spawnPos.y
        val initialAngle = atan2(dy, dx)

        val type = randomMissileType()
        val missile = Missile(
            startPosition = spawnPos,
            initialAngle = initialAngle,
            targetPosition = player.position,
            missileType = type
        )
        // Assign the correct bitmap per missile type
        missile.bulletBitmap = when (type) {
            MissileType.HOMING -> bulletBitmap
            MissileType.STRAIGHT -> missileStraightBitmap
            MissileType.BOUNCING -> missileBouncingBitmap
            MissileType.CLUSTER -> missileClusterBitmap
            MissileType.STEALTH -> missileStealthBitmap
        }
        if (hardMode) {
            missile.speed *= Constants.HARD_MODE_MISSILE_SPEED_MULT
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
        val viewLeft = cameraX
        val viewTop = cameraY
        val viewRight = cameraX + screenWidth
        val viewBottom = cameraY + screenHeight

        val edge = Random.nextInt(4)
        val margin = Constants.BOSS_RADIUS * 2
        val spawnPos: Vector2 = when (edge) {
            0 -> Vector2(viewLeft + Random.nextFloat() * screenWidth, viewTop - margin)
            1 -> Vector2(viewLeft + Random.nextFloat() * screenWidth, viewBottom + margin)
            2 -> Vector2(viewLeft - margin, viewTop + Random.nextFloat() * screenHeight)
            else -> Vector2(viewRight + margin, viewTop + Random.nextFloat() * screenHeight)
        }

        val dx = player.position.x - spawnPos.x
        val dy = player.position.y - spawnPos.y
        val initialAngle = atan2(dy, dx)

        bosses.add(BossMissile(spawnPos, initialAngle, player.position))
    }

    // ── Boss collision helpers ──────────────────────────────────────

    private fun checkBossPlayerCollisions() {
        for (boss in bosses) {
            if (!boss.alive) continue
            if (CollisionUtil.circleCircle(player.position, player.radius, boss.position, boss.radius)) {
                if (player.shieldActive) {
                    spawnShieldShatter(player.position)
                    player.deactivateShield()
                    SoundManager.playShieldHit()
                    triggerShake(Constants.SHAKE_INTENSITY)
                    // Boss takes a hit from shield impact
                    if (boss.takeHit()) {
                        onBossKilled(boss)
                    } else {
                        explosions.add(Explosion(boss.position, Constants.SHIELD_COLOR.toInt()))
                    }
                    starStreak = 0
                    missileDestroyStreak = 0
                    comboActive = false
                } else if (player.extraLifeAvailable) {
                    player.extraLifeAvailable = false
                    explosions.add(Explosion(boss.position, Constants.BOSS_COLOR.toInt()))
                    lottieBlasts.add(LottieBlast(boss.position, size = 400f))
                    SoundManager.playShieldHit()
                    triggerShake(Constants.SHAKE_INTENSITY_STRONG)
                    starStreak = 0
                    missileDestroyStreak = 0
                    comboActive = false
                } else {
                    gameOver = true
                    explosions.add(Explosion(player.position, Constants.MISSILE_COLOR.toInt()))
                    explosions.add(Explosion(player.position, Constants.PLAYER_DEFAULT_COLOR.toInt()))
                    lottieBlasts.add(LottieBlast(player.position, size = 500f))
                    SoundManager.playExplosion()
                    triggerShake(Constants.SHAKE_INTENSITY_STRONG)
                    return
                }
            }
        }
    }

    private fun checkPlayerBulletBossCollisions() {
        for (bullet in playerBullets) {
            if (!bullet.alive) continue
            for (boss in bosses) {
                if (!boss.alive) continue
                if (CollisionUtil.circleCircle(bullet.position, bullet.radius, boss.position, boss.radius)) {
                    bullet.alive = false
                    explosions.add(Explosion(bullet.position, Constants.BULLET_SHOOT_COLOR.toInt()))
                    SoundManager.playShieldHit()
                    if (boss.takeHit()) {
                        onBossKilled(boss)
                    }
                    break
                }
            }
        }
    }

    private fun onBossKilled(boss: BossMissile) {
        // Big explosion
        explosions.add(Explosion(boss.position, Constants.BOSS_COLOR.toInt()))
        explosions.add(Explosion(boss.position, 0xFFFF5252.toInt()))
        lottieBlasts.add(LottieBlast(boss.position, size = 600f))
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

        // Unlock Boss-locked Extraction Deck in Level Mode!
        if (isLevelMode && !levelBossDefeated) {
            levelBossDefeated = true
            finishLine?.isLocked = false
            floatingTexts.add(FloatingText(player.position, "EXTRACTION UNLOCKED!", 0xFF00E676.toInt()))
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

    // ── Trauma-based Screen Shake (hits accumulate trauma up to 1.0) ─

    fun triggerShake(intensity: Float = Constants.SHAKE_INTENSITY) {
        val addTrauma = (intensity / Constants.SHAKE_INTENSITY_STRONG).coerceIn(0.35f, 1.0f)
        shakeTimer = (shakeTimer + addTrauma).coerceAtMost(1.0f)
        shakeIntensity = maxOf(shakeIntensity, intensity)
    }

    // ── Sparkle burst (star collect) ────────────────────────────────

    private fun spawnStarSparkle(pos: Vector2) {
        // Gold sparkle explosion - smaller and faster than regular explosion
        val sparkle = Explosion(pos, Constants.STAR_COLOR.toInt())
        // Make particles smaller and faster-fading for a sparkle feel
        for (p in sparkle.particles) {
            p.radius *= 0.5f
            p.lifetime = Constants.SPARKLE_LIFETIME * (0.5f + Random.nextFloat() * 0.5f)
            p.velocity = p.velocity * 0.6f
        }
        explosions.add(sparkle)
    }

    // ── Shield shatter effect ───────────────────────────────────────

    private fun spawnShieldShatter(pos: Vector2) {
        // Blue shards flying outward
        val shatter = Explosion(pos, Constants.SHIELD_COLOR.toInt())
        for (p in shatter.particles) {
            p.radius = 2f + Random.nextFloat() * 4f
            p.lifetime = Constants.SHIELD_SHATTER_LIFETIME * (0.6f + Random.nextFloat() * 0.4f)
            p.velocity = p.velocity * 1.5f  // faster spread
        }
        explosions.add(shatter)
    }
}
