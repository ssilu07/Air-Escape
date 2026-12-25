package com.royals.airescape.screen

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.view.MotionEvent
import com.royals.airescape.ads.AdManager
import com.royals.airescape.data.Constants
import com.royals.airescape.data.DailyChallengeManager
import com.royals.airescape.data.GameData
import com.royals.airescape.data.Parts
import com.royals.airescape.data.PlaneAbility
import com.royals.airescape.data.PlaneConfig
import com.royals.airescape.engine.GameSurfaceView
import com.royals.airescape.engine.HapticHelper
import com.royals.airescape.engine.MusicPlayer
import com.royals.airescape.engine.PlayGamesManager
import com.royals.airescape.engine.RatingManager
import com.royals.airescape.engine.SoundManager
import com.royals.airescape.engine.gl.Frame
import com.royals.airescape.entity.EntityManager
import com.royals.airescape.entity.MissileType
import com.royals.airescape.entity.PowerUpType
import com.royals.airescape.input.ButtonController
import com.royals.airescape.input.InputManager
import com.royals.airescape.input.JoystickController
import com.royals.airescape.input.TouchController
import com.royals.airescape.level.LevelConfig
import com.royals.airescape.level.LevelManager
import com.royals.airescape.level.LevelMode
import com.royals.airescape.ui.Icon
import com.royals.airescape.ui.Ui
import com.royals.airescape.ui.UiScreen
import com.royals.airescape.util.Vector2
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin

/** Gameplay: runs the simulation, shows it in 3D through [GameScene] and draws the HUD on top. */
class GameScreen(view: GameSurfaceView, val levelConfig: LevelConfig? = null) : UiScreen(view) {

    private val level: LevelConfig? =
        levelConfig ?: if (GameData.isLevelMode) LevelManager.getLevel(GameData.selectedLevel) else null

    private lateinit var world: EntityManager
    private lateinit var scene: GameScene
    private lateinit var input: InputManager
    private var started = false

    private val plane = PlaneConfig.PLANES.firstOrNull { it.id == GameData.selectedPlane } ?: PlaneConfig.PLANES[0]
    private val hardMode = GameData.hardMode

    // Flow
    private var paused = false
    private var winDelay = 0f
    private var finished = false
    private var launched = false
    private var launchWait = 0f
    private var showGameOver = false
    private var gameOverDelay = 0f
    private var gameOverTime = 0f
    private var newHighScore = false
    private var adRewardGiven = false

    // Second chance: one rewarded ad per flight
    private var revived = false
    private var offerTime = 0f
    private var waitingForAd = false
    private var adWait = 0f
    private var countdown = 0f

    private var timeScale = 1f
    private var partsEarned = 0

    override val music: MusicPlayer.Track
        get() = if (started && world.bossAlive) MusicPlayer.Track.BOSS else MusicPlayer.Track.FLIGHT

    // Tutorial (first game only)
    private var tutorialStep = 0
    private var tutorialTimer = 0f
    private val tutorial = listOf(
        "Drag anywhere below to steer",
        "Collect stars for score and coins",
        "Lure missiles into each other or into rock",
        "Slip past missiles up close to build a x5 combo",
        "Fly through glowing capsules for power-ups",
        "Blue capsules are shields and block a hit"
    )

    // HUD state
    private var boostGlow = 0f
    private var hitGlow = 0f
    private var lastHull = 0
    private val point = FloatArray(2)
    private val arrow = Path()
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glowPaint = Paint()
    private var glowMask: RadialGradient? = null

    init {
        SoundManager.setSoundEnabled(GameData.soundEnabled)
    }

    // ---- Lifecycle ----

    override fun onEnter() {
        AdManager.hideBanner()
        HapticHelper.init(view.context)
        start()
        if (started && !world.gameOver && !paused && countdown <= 0f) startEngine()
    }

    override fun onExit() {
        // Leaving the app mid-flight must never cost the player a life
        if (started && !world.gameOver && !world.levelWon) { paused = true; MusicPlayer.duck(true) }
        SoundManager.gameActive = false
        SoundManager.stopEngineLoop()
        HapticHelper.cancel()
    }

    override fun onBackPressed(): Boolean {
        if (waitingForAd) return true
        if (offerTime > 0f) endRun()
        else if (started && !paused && !showGameOver && !world.gameOver && !world.levelWon) pause() else leave()
        return true
    }

    private fun leave() = view.setScreen(if (level != null) LevelSelectScreen(view) else MenuScreen(view))

    private fun pause() {
        paused = true
        MusicPlayer.duck(true)
        SoundManager.gameActive = false
        SoundManager.stopEngineLoop()
    }

    private fun resumeFlight() {
        paused = false
        MusicPlayer.duck(false)
        input = newInput()
        startEngine()
    }

    private fun startEngine() {
        SoundManager.gameActive = true
        if (GameData.soundEnabled) SoundManager.startEngine(view.context, isJet = plane.hasGun)
    }

    override fun onSizeChanged(width: Float, height: Float) {
        super.onSizeChanged(width, height)
        glowMask = null
        if (started) input.setScreenSize(width, height)
    }

    private fun start() {
        if (started || w <= 0f) return
        world = EntityManager()
        // The simulated area is fixed, so difficulty does not depend on the phone's resolution
        world.init(
            screenWidth = VIEW_W, screenHeight = VIEW_H,
            planeType = plane.id % 3, planeColor = plane.colorPrimary.toInt(),
            hardMode = hardMode, levelConfig = level, loadout = GameData.loadout(plane)
        )
        world.player.hasBuiltInGun = plane.hasGun || level?.mode == LevelMode.TARGET_STRIKE
        world.player.ability = plane.ability
        if (plane.ability == PlaneAbility.EXTRA_LIFE) world.player.extraLifeAvailable = true
        lastHull = world.hull

        scene = GameScene(world, level?.themeId ?: GameData.selectedTheme, plane.id, level?.levelNumber ?: (System.nanoTime().toInt() and 0xFFFF))
        input = newInput()
        started = true
    }

    /** Fresh controls, with no finger still counted as down. */
    private fun newInput(): InputManager = when (GameData.controlType) {
        1 -> TouchController()
        2 -> ButtonController()
        else -> JoystickController()
    }.also { it.setScreenSize(w, h) }

    // ---- Simulation ----

    override fun update(dt: Float) {
        super.update(dt)
        if (!started) start()
        if (!started || paused || finished) return
        MusicPlayer.play(music)
        if (waitingForAd) {
            // The flight must not hang if the ad never opens
            adWait += dt
            if (adWait > MAX_AD_WAIT) endRun()
            return
        }
        if (countdown > 0f) {
            countdown -= dt
            if (countdown <= 0f) startEngine()
            return
        }

        // On slow phones the flight waits a moment, so nobody has to fly over unfinished ground
        if (!launched) {
            launchWait += dt
            launched = launchWait > MAX_LAUNCH_WAIT || view.isLandscapeReady(scene.terrain)
            if (!launched) return
        }

        val player = world.player
        (input as? TouchController)?.let {
            if (scene.camera.project(player.position.x, 0f, player.position.y, point)) it.planePosition = Vector2(point[0], point[1])
        }
        player.inputDirection = input.getDirection()
        // Daring passes slow the whole world for a moment, which also gives time to steer
        val slow = world.focusTimer > 0f && !world.gameOver
        if (slow) world.focusTimer -= dt
        timeScale += ((if (slow) FOCUS_SPEED else 1f) - timeScale) * (1f - exp(-(if (slow) 22f else 7f) * dt))
        if (!slow && timeScale > 0.985f) timeScale = 1f
        world.update(dt * timeScale)
        scene.update(dt * timeScale)
        MusicPlayer.setDanger(threatLevel())

        boostGlow += ((if (player.speedBoostActive) 1f else 0f) - boostGlow) * (1f - exp(-6f * dt))
        hitGlow = (hitGlow - dt * 1.6f).coerceAtLeast(0f)
        if (world.hull < lastHull) hitGlow = 1f
        lastHull = world.hull

        if (!world.gameOver && !world.levelWon) {
            SoundManager.setEngineIntensity((player.getSpeed() / Constants.PLAYER_SPEED).coerceIn(0.6f, 2f), player.speedBoostActive)
        }
        if (!GameData.tutorialShown && tutorialStep < tutorial.size) {
            tutorialTimer += dt
            if (tutorialTimer >= 4f) {
                tutorialTimer = 0f
                if (++tutorialStep >= tutorial.size) GameData.tutorialShown = true
            }
        }
        if (world.levelWon && level != null) {
            winDelay += dt
            if (winDelay >= 1.35f) {
                finished = true
                view.setScreen(
                    LevelCompleteScreen(view, level, world.starsCollected, world.score, !world.playerHitTaken, world.survivalTime, world.starsAvailable, flightParts())
                )
                return
            }
        }
        if (world.gameOver && !showGameOver) {
            if (offerTime > 0f) {
                offerTime -= dt
                if (offerTime <= 0f) endRun()
            } else {
                gameOverDelay += dt
                if (gameOverDelay >= 1.1f) {
                    SoundManager.gameActive = false
                    SoundManager.stopEngineLoop()
                    if (!revived && world.survivalTime > 5f && AdManager.isRewardedReady()) {
                        offerTime = OFFER_SECONDS
                        MusicPlayer.duck(true)
                    } else endRun()
                }
            }
        }
        if (showGameOver) gameOverTime += dt
    }

    private fun flightParts(): Int =
        Parts.forFlight(world.missilesDestroyed, world.comboPasses, world.bossesDefeated, world.survivalTime)

    /** How close the nearest missile is, from 0 to 1. */
    private fun threatLevel(): Float {
        if (world.gameOver || world.levelWon) return 0f
        val p = world.player.position
        val d = world.missiles.minOfOrNull { if (it.alive) it.position.distance(p) else Float.MAX_VALUE } ?: return 0f
        return ((850f - d) / 550f).coerceIn(0f, 1f)
    }

    private fun watchAdToRevive() {
        offerTime = 0f
        waitingForAd = true
        adWait = 0f
        var earned = false
        AdManager.showRewarded(onRewarded = { earned = true }, onDismissed = {
            if (waitingForAd) { if (earned) revive() else endRun() }
        })
    }

    private fun revive() {
        waitingForAd = false
        revived = true
        gameOverDelay = 0f
        world.revive()
        lastHull = world.hull
        input = newInput()
        countdown = 3f
        MusicPlayer.duck(false)
    }

    /** Runs once per lost flight: saves results, then ads and rating prompts. */
    private fun endRun() {
        if (showGameOver) return
        showGameOver = true
        waitingForAd = false
        offerTime = 0f
        MusicPlayer.duck(true)
        partsEarned = flightParts()
        GameData.parts += partsEarned
        SoundManager.gameActive = false
        SoundManager.stopEngineLoop()
        newHighScore = world.score > GameData.highScore
        GameData.submitScore(world.score, world.starsCollected)
        PlayGamesManager.submitScore(world.score)
        DailyChallengeManager.submitGameResult(
            starsCollected = world.starsCollected,
            survivalSeconds = world.survivalTime.toInt(),
            missilesDestroyed = world.missilesDestroyed,
            shieldsCollected = world.shieldsCollected
        )
        // Interstitial after every third lost flight
        AdManager.gameOverCount++
        // Somebody who has just watched an ad to fly on is not shown another one
        if (AdManager.gameOverCount % 3 == 0 && !revived) view.post { AdManager.showInterstitial() }
        view.post { RatingManager.onGameOver(world.score) }
    }

    override fun buildScene(frame: Frame) {
        if (started) scene.build(frame, w, h) else super.buildScene(frame)
    }

    // ---- Touch ----

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!started) return true
        if (waitingForAd) return true
        if (paused || showGameOver || offerTime > 0f) return super.onTouchEvent(event)
        if (event.actionMasked == MotionEvent.ACTION_DOWN && event.x < u * 19f && event.y < top + u * 17f) {
            pause()
            return true
        }
        return input.onTouchEvent(event)
    }

    // ---- HUD ----

    override fun draw(c: Canvas) {
        if (!started) return
        val fade = if (showGameOver || offerTime > 0f || waitingForAd || world.levelWon) 0f else 1f
        edgeGlow(c, Ui.GOLD, (1f - timeScale) * 0.55f)
        edgeGlow(c, 0xFFFF8A2B.toInt(), boostGlow * 0.4f)
        if (world.wallWarningActive) edgeGlow(c, Ui.RED, world.wallWarningIntensity * (0.45f + 0.2f * sin(time * 14f)))
        edgeGlow(c, 0xFFFF2038.toInt(), hitGlow * 0.8f)
        if (world.nearMissFlashTimer > 0f) edgeGlow(c, Ui.SKY, 0.35f * world.nearMissFlashTimer / world.nearMissFlashDuration)

        if (fade > 0f) {
            worldLabels(c)
            pointers(c)
            if (!paused && !world.gameOver) input.render(c)
            topBar(c)
            powerUps(c)
            intro(c)
            tip(c)
        } else if (world.levelWon) {
            Ui.text(c, "ESCAPED!", w / 2f, h * 0.32f, u * 13f, Ui.TEXT, CENTER, shadow = true)
        }
        if (countdown > 0f) Ui.text(c, "${ceil(countdown).toInt()}", w / 2f, h * 0.36f, u * 24f * (0.8f + 0.2f * (countdown % 1f)), Ui.TEXT, CENTER, shadow = true)
        if (paused) pauseSheet(c) else if (offerTime > 0f) reviveSheet(c) else if (showGameOver) gameOverSheet(c)
    }

    private fun edgeGlow(c: Canvas, color: Int, strength: Float) {
        if (strength < 0.02f) return
        val mask = glowMask ?: RadialGradient(
            w / 2f, h / 2f, maxOf(w, h) * 0.62f, intArrayOf(0, 0, 0xFFFFFFFF.toInt()), floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP
        ).also { glowMask = it; glowPaint.shader = it }
        glowPaint.shader = mask
        glowPaint.colorFilter = android.graphics.PorterDuffColorFilter(color, android.graphics.PorterDuff.Mode.SRC_IN)
        glowPaint.alpha = (strength.coerceIn(0f, 1f) * 255).toInt()
        c.drawRect(0f, 0f, w, h, glowPaint)
    }

    private fun onScreen(x: Float, z: Float, y: Float = 0f): Boolean =
        scene.camera.project(x, y, z, point) && point[0] in 0f..w && point[1] in 0f..h

    private fun topBar(c: Canvas) {
        Ui.scrim(c, w, 0f, top + u * 34f, 130, 0)
        val cy = top + u * 7.5f
        // Pause; its touch area is handled in onTouchEvent so it never blocks steering
        Ui.orb(c, u * 10f, cy, u * 6f, Ui.CARD, u)
        Icon.PAUSE.draw(c, u * 10f, cy, u * 6.4f, Ui.TEXT)

        Ui.text(c, Ui.number(world.score), w / 2f, cy, u * 8f, Ui.TEXT, CENTER, shadow = true)
        pill(c, w - u * 4f, cy, Icon.STAR, "${world.starsCollected}", Ui.GOLD)

        var y = cy + u * 11f
        val cfg = level
        if (cfg != null) {
            val bar = RectF(u * 5f, y - u * 0.9f, w - u * 5f, y + u * 0.9f)
            Ui.bar(c, bar, world.levelProgress, Ui.GREEN, 0x66FFFFFF)
            val px = bar.left + bar.width() * world.levelProgress.coerceIn(0f, 1f)
            Ui.circle(c, px, y, u * 2.2f, Ui.TEXT)
            y += u * 7f
            val (label, color) = objective(cfg)
            Ui.text(c, label, u * 5f, y, u * 4.2f, color, shadow = true, maxWidth = w - u * 38f)
            for (i in 0 until world.maxHull) {
                Icon.SHIELD.draw(c, w - u * 7f - (world.maxHull - 1 - i) * u * 6.4f, y, u * 6f, if (i < world.hull) Ui.GREEN else 0x59FFFFFF)
            }
        } else {
            Ui.text(c, Ui.clock(world.survivalTime.toInt()), u * 5f, y, u * 4.2f, Ui.TEXT, shadow = true)
            if (world.maxHull > 1) for (i in 0 until world.maxHull) {
                Icon.SHIELD.draw(c, w - u * 7f - (world.maxHull - 1 - i) * u * 6.4f, y, u * 6f, if (i < world.hull) Ui.GREEN else 0x59FFFFFF)
            }
            Ui.text(c, "Best ${Ui.number(maxOf(GameData.highScore, world.score))}", w / 2f, y - u * 2.4f, u * 3.8f, Ui.TEXT, CENTER, bold = false, shadow = true)
        }

        val boss = world.bosses.firstOrNull { it.alive }
        if (boss != null) {
            y += u * 9f
            Ui.text(c, "TITAN", u * 5f, y, u * 4.2f, Ui.RED, shadow = true)
            Ui.bar(c, RectF(u * 20f, y - u * 1.3f, w - u * 5f, y + u * 1.3f), boss.hp / boss.maxHp.toFloat(), Ui.RED, 0x66FFFFFF)
        }
        if (world.dareMultiplier > 1) {
            y += u * 10f
            val color = if (world.dareMultiplier >= 5) Ui.RED else if (world.dareMultiplier >= 3) Ui.ORANGE else Ui.SKY
            // Jumps a little with every new pass
            val pop = 1f + 0.35f * ((world.dareTimer / EntityManager.DARE_TIME - 0.94f) / 0.06f).coerceIn(0f, 1f)
            Ui.text(c, "x${world.dareMultiplier}", w / 2f, y, u * 10f * pop, color, CENTER, shadow = true)
            Ui.bar(c, centred(w / 2f, y + u * 7f, u * 24f, u * 1.3f), world.dareTimer / EntityManager.DARE_TIME, color, 0x66FFFFFF)
            y += u * 5f
        }
        if (world.comboActive) {
            Ui.text(c, "STAR COMBO x${world.starStreak}", w / 2f, y + u * 8f, u * 4.6f, Ui.GOLD, CENTER, shadow = true)
        }
    }

    private fun objective(cfg: LevelConfig): Pair<String, Int> {
        val left = world.finishLine?.let { ((world.player.position.y - it.yPosition) / 10f).toInt().coerceAtLeast(0) } ?: 0
        val exit = "Exit in $left m"
        return when (cfg.mode) {
            LevelMode.CHECKPOINT_RECON ->
                if (world.checkpointsCleared < world.checkpointRings.size) "Rings ${world.checkpointsCleared} / ${world.checkpointRings.size}" to Ui.GOLD else exit to Ui.GREEN
            LevelMode.STEALTH_RADAR ->
                if (world.stealthSpotted) "SPOTTED! Missiles incoming" to Ui.RED else "Unseen. $exit" to Ui.TEXT
            LevelMode.TARGET_STRIKE ->
                if (world.targetsDestroyed < world.totalTargets) "Drones ${world.targetsDestroyed} / ${world.totalTargets}" to Ui.GOLD else exit to Ui.GREEN
            LevelMode.LOCKDOWN_SURVIVAL -> when {
                world.lockdownTimer > 0f -> "Survive ${ceil(world.lockdownTimer).toInt()} s" to Ui.GOLD
                world.isExtractionLocked -> "Defeat the Titan" to Ui.RED
                else -> "Portal open! Fly to the centre" to Ui.GREEN
            }
            LevelMode.CANYON_RUN -> if (world.bossAlive) "Defeat the Titan" to Ui.RED else exit to Ui.TEXT
        }
    }

    private fun powerUps(c: Canvas) {
        val p = world.player
        var y = top + u * 40f
        val x = w - u * 11f
        fun chip(active: Boolean, type: PowerUpType, timer: Float, duration: Float) {
            if (!active) return
            val color = GameScene.powerColour(type)
            val ending = duration > 0f && timer < Constants.POWERUP_WARN_TIME && sin(time * 16f) < 0f
            Ui.circle(c, x, y, u * 6f, Ui.CARD)
            Ui.ring(c, x, y, u * 6f, 0x33FFFFFF, u * 0.9f)
            Ui.arc(c, x, y, u * 6f, -90f, if (duration > 0f) 360f * (timer / duration).coerceIn(0f, 1f) else 360f, color, u * 0.9f)
            powerIcon(c, type, x, y, u * 6.4f, if (ending) 0x66FFFFFF else color)
            y += u * 15f
        }
        chip(p.shieldActive, PowerUpType.SHIELD, 1f, 0f)
        chip(p.speedBoostActive, PowerUpType.SPEED_BOOST, p.speedBoostTimer, Constants.SPEED_BOOST_DURATION)
        chip(p.slowMotionActive, PowerUpType.SLOW_MOTION, p.slowMotionTimer, Constants.SLOW_MOTION_DURATION)
        chip(p.missileJammerActive, PowerUpType.MISSILE_JAMMER, p.missileJammerTimer, Constants.MISSILE_JAMMER_DURATION)
        chip(p.doubleScoreActive, PowerUpType.DOUBLE_SCORE, p.doubleScoreTimer, Constants.DOUBLE_SCORE_DURATION)
        chip(p.bulletShootActive, PowerUpType.BULLET_SHOOT, p.bulletShootTimer, p.loadout.gunTime)
    }

    private fun powerIcon(c: Canvas, type: PowerUpType, x: Float, y: Float, size: Float, color: Int) {
        val icon = when (type) {
            PowerUpType.SHIELD -> Icon.SHIELD
            PowerUpType.SPEED_BOOST -> Icon.BOLT
            PowerUpType.SLOW_MOTION -> Icon.HOURGLASS
            PowerUpType.MISSILE_JAMMER -> Icon.SIGNAL
            PowerUpType.BULLET_SHOOT -> Icon.TARGET
            PowerUpType.DOUBLE_SCORE -> null
        }
        if (icon != null) icon.draw(c, x, y, size, color) else Ui.text(c, "2X", x, y, size * 0.66f, color, CENTER)
    }

    /** Text and icons attached to things in the 3D world. */
    private fun worldLabels(c: Canvas) {
        for (p in world.powerUps) if (p.alive && onScreen(p.position.x, p.position.y)) {
            powerIcon(c, p.type, point[0], point[1], u * 5f, Ui.TEXT)
        }
        for (d in world.targetDrones) if (d.alive && onScreen(d.position.x, d.position.y, 50f) && d.hp < d.maxHp) {
            Ui.bar(c, centred(point[0], point[1], u * 14f, u * 1.6f), d.hp / d.maxHp.toFloat(), Ui.ORANGE, 0x99000814.toInt())
        }
        if (GameData.colorblindMode) for (m in world.missiles) if (m.alive && m.stealthVisible && onScreen(m.position.x, m.position.y)) {
            val letter = when (m.missileType) {
                MissileType.HOMING -> "H"
                MissileType.STRAIGHT -> "S"
                MissileType.BOUNCING -> "B"
                MissileType.CLUSTER -> "C"
                MissileType.STEALTH -> "T"
            }
            Ui.circle(c, point[0] + u * 5f, point[1] - u * 5f, u * 3f, Ui.CARD)
            Ui.text(c, letter, point[0] + u * 5f, point[1] - u * 5f, u * 4f, Ui.TEXT, CENTER)
        }
        for (t in world.floatingTexts) if (t.alive && scene.camera.project(t.position.x, 30f, t.position.y, point)) {
            val a = (t.lifetime / t.maxLifetime * 2f).coerceIn(0f, 1f)
            val half = Ui.measure(t.text, u * 4.8f) / 2f
            val x = point[0].coerceIn(half + u * 2f, (w - half - u * 2f).coerceAtLeast(half + u * 2f))
            Ui.text(c, t.text, x, point[1] - u * 7f, u * 4.8f, Ui.alpha(t.color or (0xFF shl 24), a), CENTER, shadow = true)
        }
    }

    // ---- Off-screen pointers ----

    private fun pointers(c: Canvas) {
        for (m in world.missiles) if (m.alive && m.stealthVisible) threat(c, m.position, false)
        for (b in world.bosses) if (b.alive) threat(c, b.position, true)
        val goal = goalPosition()
        if (goal != null && !onScreen(goal.x, goal.y)) {
            val e = edge(goal)
            triangle(c, e[0], e[1], e[2], u * 5f, Ui.GOLD)
            val meters = (goal.distance(world.player.position) / 10f).toInt()
            Ui.text(c, "$meters m", (e[0] - cos(e[2]) * u * 10f).coerceIn(u * 9f, w - u * 9f), e[1] - sin(e[2]) * u * 8f, u * 4f, Ui.GOLD, CENTER, shadow = true)
        }
    }

    private fun goalPosition(): Vector2? {
        if (level == null || world.levelWon || world.gameOver) return null
        val next = when (world.missionMode) {
            LevelMode.CHECKPOINT_RECON -> world.checkpointRings.firstOrNull { !it.cleared }?.position
            LevelMode.TARGET_STRIKE -> world.targetDrones.filter { it.alive }.minByOrNull { it.position.distance(world.player.position) }?.position
            else -> null
        }
        if (next != null) return next
        if (world.isExtractionLocked || world.missionMode == LevelMode.CANYON_RUN) return null
        return world.finishLine?.let { Vector2(if (it.isPortal) it.xPosition else world.player.position.x.coerceIn(-300f, 300f), it.yPosition) }
    }

    private val edgeOut = FloatArray(3)

    /** Point on the safe screen border in the direction of a world position, plus the angle. */
    private fun edge(target: Vector2): FloatArray {
        val p = world.player.position
        scene.camera.project(p.x, 0f, p.y, point)
        val cx = point[0]; val cy = point[1]
        val a = atan2(target.y - p.y, target.x - p.x)
        val left = u * 7f; val right = w - u * 7f; val up = top + u * 38f; val down = h - u * 12f
        val dx = cos(a); val dy = sin(a)
        val sx = if (dx > 0.001f) (right - cx) / dx else if (dx < -0.001f) (left - cx) / dx else Float.MAX_VALUE
        val sy = if (dy > 0.001f) (down - cy) / dy else if (dy < -0.001f) (up - cy) / dy else Float.MAX_VALUE
        val s = min(sx, sy).coerceAtLeast(0f)
        edgeOut[0] = cx + dx * s; edgeOut[1] = cy + dy * s; edgeOut[2] = a
        return edgeOut
    }

    private fun threat(c: Canvas, target: Vector2, boss: Boolean) {
        if (onScreen(target.x, target.y)) return
        val d = target.distance(world.player.position)
        if (d > 1900f) return
        val near = (1f - d / 1900f).coerceIn(0f, 1f)
        val pulse = 0.7f + 0.3f * sin(time * (8f + 12f * near))
        val e = edge(target)
        triangle(c, e[0], e[1], e[2], u * (3.4f + 2.2f * near) * if (boss) 1.5f else 1f, Ui.alpha(if (near > 0.5f || boss) Ui.RED else Ui.ORANGE, pulse))
    }

    private fun triangle(c: Canvas, x: Float, y: Float, a: Float, s: Float, color: Int) {
        val ca = cos(a); val sa = sin(a)
        arrow.rewind()
        arrow.moveTo(x + ca * s, y + sa * s)
        arrow.lineTo(x - ca * s * 0.7f - sa * s * 0.85f, y - sa * s * 0.7f + ca * s * 0.85f)
        arrow.lineTo(x - ca * s * 0.25f, y - sa * s * 0.25f)
        arrow.lineTo(x - ca * s * 0.7f + sa * s * 0.85f, y - sa * s * 0.7f - ca * s * 0.85f)
        arrow.close()
        fillPaint.color = color
        c.drawPath(arrow, fillPaint)
    }

    // ---- Messages ----

    private fun intro(c: Canvas) {
        if (!launched && launchWait > 0.4f) Ui.text(c, "GET READY", w / 2f, h * 0.34f, u * 8f, Ui.TEXT, CENTER, shadow = true)
        val cfg = level ?: return
        val t = world.survivalTime
        if (t > 3.2f) return
        val a = min(t / 0.3f, (3.2f - t) / 0.5f).coerceIn(0f, 1f)
        val y = h * 0.34f
        Ui.box(c, RectF(0f, y - u * 12f, w, y + u * 12f), Ui.alpha(0xB3081120.toInt(), a), 0f)
        Ui.text(c, "LEVEL ${cfg.levelNumber}", w / 2f, y - u * 5f, u * 8f, Ui.alpha(Ui.TEXT, a), CENTER)
        Ui.text(c, LevelSelectScreen.goal(cfg), w / 2f, y + u * 5f, u * 4.2f, Ui.alpha(Ui.GOLD, a), CENTER, bold = false, maxWidth = w - u * 10f)
    }

    private fun tip(c: Canvas) {
        if (GameData.tutorialShown || tutorialStep >= tutorial.size || (level != null && world.survivalTime < 3.2f)) return
        val a = min(tutorialTimer / 0.4f, (4f - tutorialTimer) / 0.4f).coerceIn(0f, 1f)
        val msg = tutorial[tutorialStep]
        val width = (Ui.measure(msg, u * 4.2f, false) + u * 12f).coerceAtMost(w - u * 8f)
        val r = centred(w / 2f, h * 0.335f, width, u * 11f)
        Ui.surface(c, r, Ui.alpha(Ui.CARD, a), u * 5.5f, u)
        Ui.text(c, msg, w / 2f, r.centerY(), u * 4.2f, Ui.alpha(Ui.TEXT, a), CENTER, bold = false, maxWidth = width - u * 8f)
    }

    private fun pauseSheet(c: Canvas) {
        c.drawColor(0xA0050B16.toInt())
        modal()
        val card = centred(w / 2f, h * 0.48f, w - u * 14f, u * 84f)
        Ui.card(c, card, u, 0xF7101C30.toInt())
        Ui.text(c, "Paused", w / 2f, card.top + u * 11f, u * 9f, Ui.TEXT, CENTER)
        val note = level?.let { "Level ${it.levelNumber}" } ?: "Endless"
        Ui.text(c, note, w / 2f, card.top + u * 20f, u * 4.2f, Ui.MUTED, CENTER, bold = false)
        val l = card.left + u * 7f; val r = card.right - u * 7f
        button(c, RectF(l, card.top + u * 28f, r, card.top + u * 43f), "RESUME", Icon.PLAY, Ui.GREEN) { resumeFlight() }
        ghost(c, RectF(l, card.top + u * 47f, r, card.top + u * 60f), "RESTART", Icon.RETRY) { view.setScreen(GameScreen(view, level)) }
        ghost(c, RectF(l, card.top + u * 64f, r, card.top + u * 77f), if (level != null) "CAMPAIGN MAP" else "MAIN MENU", Icon.HOME) { leave() }
    }

    private fun reviveSheet(c: Canvas) {
        c.drawColor(0xB3050B16.toInt())
        modal()
        val card = centred(w / 2f, h * 0.48f, w - u * 12f, u * 96f)
        Ui.card(c, card, u, 0xF7101C30.toInt())
        Ui.text(c, "Keep flying?", w / 2f, card.top + u * 11f, u * 8f, Ui.TEXT, CENTER)
        Ui.text(c, failNote(), w / 2f, card.top + u * 19.5f, u * 4f, Ui.MUTED, CENTER, bold = false, maxWidth = card.width() - u * 12f)
        val cy = card.top + u * 38f
        Ui.ring(c, w / 2f, cy, u * 11f, 0x33FFFFFF, u * 1.4f)
        Ui.arc(c, w / 2f, cy, u * 11f, -90f, 360f * (offerTime / OFFER_SECONDS).coerceIn(0f, 1f), Ui.GOLD, u * 1.4f)
        Ui.text(c, "${ceil(offerTime).toInt()}", w / 2f, cy, u * 10f, Ui.TEXT, CENTER)
        Ui.text(c, "You return with a shield. Once per flight.", w / 2f, card.top + u * 56f, u * 3.8f, Ui.MUTED, CENTER, bold = false, maxWidth = card.width() - u * 12f)
        val l = card.left + u * 7f; val r = card.right - u * 7f
        button(c, RectF(l, card.top + u * 62f, r, card.top + u * 77f), "WATCH AD, FLY ON", Icon.VIDEO, Ui.GREEN) { watchAdToRevive() }
        ghost(c, RectF(l, card.top + u * 80f, r, card.top + u * 91f), "NO THANKS") { endRun() }
    }

    private fun gameOverSheet(c: Canvas) {
        val ease = 1f - (1f - (gameOverTime / 0.4f).coerceIn(0f, 1f)).let { it * it }
        c.drawColor(Ui.alpha(0xB3050B16.toInt(), ease))
        modal()
        val challenges = DailyChallengeManager.getTodayChallenges()
        val ad = AdManager.isRewardedReady() && !adRewardGiven
        val bodyH = 74f + challenges.size * 9f + (if (challenges.isEmpty()) 0f else 10f)
        val buttonsH = 36f + if (ad) 17f else 0f
        val total = u * (bodyH + buttonsH)
        val topY = ((top + bottom - total) / 2f).coerceAtLeast(top + u * 2f) + (1f - ease) * u * 14f
        val card = RectF(u * 6f, topY, w - u * 6f, topY + u * bodyH)
        Ui.card(c, card, u, 0xF2101C30.toInt())
        val l = card.left + u * 6f; val r = card.right - u * 6f

        Ui.text(c, if (level != null) "Level ${level.levelNumber} failed" else "Flight over", w / 2f, card.top + u * 9f, u * 6.4f, Ui.TEXT, CENTER)
        Ui.text(c, failNote(), w / 2f, card.top + u * 16.5f, u * 4f, Ui.MUTED, CENTER, bold = false, maxWidth = r - l)
        Ui.text(c, Ui.number((world.score * ease).toInt()), w / 2f, card.top + u * 31f, u * 16f, Ui.TEXT, CENTER)
        Ui.text(c, if (newHighScore) "New high score!" else "Best ${Ui.number(GameData.highScore)}", w / 2f, card.top + u * 43f, u * 4.4f, Ui.GOLD, CENTER)

        val tiles = listOf("Stars" to "${world.starsCollected}", "Coins" to "+${world.starsCollected}", "Parts" to "+$partsEarned", "Time" to Ui.clock(world.survivalTime.toInt()))
        val gap = u * 2.5f
        val cell = (r - l - 3 * gap) / 4f
        tiles.forEachIndexed { i, (label, value) ->
            val t = RectF(l + i * (cell + gap), card.top + u * 50f, l + i * (cell + gap) + cell, card.top + u * 67f)
            Ui.box(c, t, 0x1FFFFFFF, u * 3f)
            Ui.text(c, value, t.centerX(), t.top + u * 6.5f, u * 5.6f, if (i == 2) Ui.SKY else Ui.TEXT, CENTER, maxWidth = cell - u * 2f)
            Ui.text(c, label, t.centerX(), t.top + u * 12.8f, u * 3.6f, Ui.MUTED, CENTER, bold = false)
        }
        if (challenges.isNotEmpty()) {
            Ui.text(c, "Today's challenges", l, card.top + u * 75f, u * 4.2f)
            challenges.forEachIndexed { i, ch ->
                val y = card.top + u * (83f + i * 9f)
                Ui.text(c, ch.description, l, y, u * 3.7f, if (ch.isCompleted) Ui.GREEN else Ui.MUTED, bold = false, maxWidth = (r - l) * 0.56f)
                Ui.bar(c, RectF(l + (r - l) * 0.60f, y - u, l + (r - l) * 0.80f, y + u), ch.progress / ch.target.coerceAtLeast(1).toFloat(), if (ch.isCompleted) Ui.GREEN else Ui.SKY)
                Ui.text(c, if (ch.isCompleted) "+${ch.rewardStars}" else "${ch.progress}/${ch.target}", r, y, u * 3.7f, if (ch.isCompleted) Ui.GOLD else Ui.TEXT, RIGHT, maxWidth = (r - l) * 0.18f)
            }
        }

        var y = card.bottom + u * 4f
        val bl = card.left; val br = card.right
        if (ad) {
            button(c, RectF(bl, y, br, y + u * 14f), "WATCH AD: +${Constants.REWARD_AD_COINS} STARS AND COINS", Icon.VIDEO, Ui.SKY) {
                AdManager.showRewarded(onRewarded = {
                    adRewardGiven = true
                    GameData.totalStars += Constants.REWARD_AD_COINS
                    GameData.addCoins(Constants.REWARD_AD_COINS)
                })
            }
            y += u * 17f
        }
        button(c, RectF(bl, y, br, y + u * 15f), "TRY AGAIN", Icon.RETRY, Ui.GOLD) { view.setScreen(GameScreen(view, level)) }
        y += u * 18f
        val half = (br - bl - gap) / 2f
        ghost(c, RectF(bl, y, bl + half, y + u * 13f), if (level != null) "MAP" else "MENU", if (level != null) Icon.WORLD else Icon.HOME) { leave() }
        ghost(c, RectF(br - half, y, br, y + u * 13f), "RATE US", Icon.STAR) { RatingManager.showReview() }
    }

    private fun failNote(): String {
        val cfg = level ?: return "The missiles got you this time"
        return when (cfg.mode) {
            LevelMode.CHECKPOINT_RECON -> "Rings cleared: ${world.checkpointsCleared} of ${world.checkpointRings.size}"
            LevelMode.TARGET_STRIKE -> "Drones destroyed: ${world.targetsDestroyed} of ${world.totalTargets}"
            LevelMode.LOCKDOWN_SURVIVAL -> "${ceil(world.lockdownTimer).toInt()} seconds were left"
            else -> "Reached ${(cfg.distanceMeters * world.levelProgress).toInt()} of ${cfg.distanceMeters} m"
        }
    }

    private companion object {
        const val VIEW_W = 1200f
        const val VIEW_H = 2800f
        private const val MAX_LAUNCH_WAIT = 6f
        private const val OFFER_SECONDS = 7f
        private const val MAX_AD_WAIT = 10f
        private const val FOCUS_SPEED = 0.35f
    }
}
