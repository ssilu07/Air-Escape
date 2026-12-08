package com.royals.airescape.screen

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.view.MotionEvent
import androidx.core.content.ContextCompat
import com.airbnb.lottie.LottieCompositionFactory
import com.royals.airescape.R
import com.royals.airescape.data.Constants
import com.royals.airescape.data.GameData
import com.royals.airescape.data.PlaneConfig
import com.royals.airescape.engine.GameSurfaceView
import com.royals.airescape.engine.PlayGamesManager
import com.royals.airescape.engine.RatingManager
import com.royals.airescape.engine.Renderer
import com.royals.airescape.engine.SoundManager
import com.royals.airescape.data.DailyChallengeManager
import com.royals.airescape.entity.EntityManager
import com.royals.airescape.entity.LottieBlast
import com.royals.airescape.input.ButtonController
import com.royals.airescape.input.InputManager
import com.royals.airescape.input.JoystickController
import com.royals.airescape.input.TouchController
import com.royals.airescape.ads.AdManager
import com.royals.airescape.util.Vector2
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * Core gameplay screen.
 *
 * Sky-blue background with scrolling clouds. Plane icon from drawable.
 * Helicopter sound loops during gameplay.
 */
class GameScreen(
    private val surfaceView: GameSurfaceView,
    val levelConfig: com.royals.airescape.level.LevelConfig? = null
) : Screen {

    val effectiveLevelConfig: com.royals.airescape.level.LevelConfig? =
        levelConfig ?: if (GameData.isLevelMode) com.royals.airescape.level.LevelManager.getLevel(GameData.selectedLevel) else null

    private var winDelay = 0f

    // ── Engine pieces ────────────────────────────────────────────────
    private lateinit var entityManager: EntityManager
    private lateinit var inputManager: InputManager

    // ── Screen dimensions ────────────────────────────────────────────
    private var screenWidth = 0f
    private var screenHeight = 0f
    @Volatile
    private var layoutDone = false

    // ── Plane config ─────────────────────────────────────────────────
    private val planeConfig: PlaneConfig
    private val hardMode: Boolean

    // ── Plane bitmap ─────────────────────────────────────────────────
    private var planeBitmap: Bitmap? = null

    // ── Bullet bitmaps ─────────────────────────────────────────────────
    private var bulletBitmap: Bitmap? = null
    private var bulletGreenBitmap: Bitmap? = null
    private var missileStraightBitmap: Bitmap? = null
    private var missileBouncingBitmap: Bitmap? = null
    private var missileClusterBitmap: Bitmap? = null
    private var missileStealthBitmap: Bitmap? = null

    // ── Lottie blast ──────────────────────────────────────────────────
    private var blastLoaded = false

    // ── Helicopter sound ──
    private var helicopterActive = false

    // ── Sky / cloud colors (from selected theme) ─────────────────────
    private val currentTheme: com.royals.airescape.data.ThemeConfig
    private val skyColor: Int
    private val cloudPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    init {
        val themeId = effectiveLevelConfig?.themeId ?: GameData.selectedTheme
        currentTheme = com.royals.airescape.data.ThemeConfig.THEMES.firstOrNull { it.id == themeId }
            ?: com.royals.airescape.data.ThemeConfig.THEMES[0]
        skyColor = currentTheme.skyColor.toInt()
        cloudPaint.color = currentTheme.cloudColor.toInt()
        cloudPaint.alpha = currentTheme.cloudAlpha
    }

    // ── Dynamic Background Shaders & Environment FX ───────────────────
    private val bgGradientPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var lastBgHeight = 0f
    private var bgShader: LinearGradient? = null
    private val rainPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFB3E5FC.toInt()
        strokeWidth = 2.4f
        strokeCap = Paint.Cap.ROUND
    }
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeWidth = 1.6f
        style = Paint.Style.STROKE
    }
    private val biomeFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val biomeStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val biomePath = android.graphics.Path()
    private var levelBannerTimer: Float = 0f

    // ── HUD paints ───────────────────────────────────────────────────
    private val scorePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        isFakeBoldText = true
        textAlign = Paint.Align.CENTER
    }

    private val starHudPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Constants.STAR_COLOR.toInt()
        isFakeBoldText = true
        textAlign = Paint.Align.RIGHT
    }

    private val timePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF333333.toInt()
        isFakeBoldText = true
        textAlign = Paint.Align.LEFT
    }

    private val barBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF333333.toInt()
        style = Paint.Style.FILL
    }

    private val barFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val barRect = RectF()

    /**
     * Describes one power-up HUD bar. Built each frame from live player state.
     */
    private data class BarInfo(
        val active: Boolean,
        val timer: Float,
        val duration: Float,
        val label: String,
        val expiringLabel: String,
        val color: Long
    )

    // ── Combo / boss HUD paints ────────────────────────────────────────
    private val comboPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Constants.STAR_COLOR.toInt()
        isFakeBoldText = true
        textAlign = Paint.Align.CENTER
    }
    private val bossWarnPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFF1744.toInt()
        isFakeBoldText = true
        textAlign = Paint.Align.CENTER
    }

    // ── Tutorial state ────────────────────────────────────────────────
    private var tutorialStep: Int = 0
    private var tutorialTimer: Float = 0f
    private val tutorialMessages = listOf(
        "Drag joystick to steer your plane!",
        "Collect STARS for score",
        "SHIELD (S) blocks one missile hit",
        "SLOW-MO slows all missiles",
        "JAMMER freezes all missiles",
        "SPEED BOOST makes you faster",
        "2X SCORE doubles your points",
        "BULLET fires at missiles automatically"
    )
    private val tutorialPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }
    private val tutorialBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF000000.toInt()
        alpha = 150
        style = Paint.Style.FILL
    }

    // ── Daily challenge state ──────────────────────────────────────────
    private var challengesSubmitted = false

    // ── Edge arrow paints ─────────────────────────────────────────────
    private val arrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val arrowPath = android.graphics.Path()

    // ── Pause ─────────────────────────────────────────────────────────
    private var paused = false
    private val pauseButtonRect = RectF()
    private val pauseResumeRect = RectF()
    private val pauseMenuRect = RectF()

    private val pauseIconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        style = Paint.Style.FILL
    }

    // ── Game-over overlay ───────────────────────────────────────────
    private var showGameOver = false
    private var gameOverDelay = 0f
    private var gameOverAnimTimer = 0f
    private var scoreSubmitted = false
    private var isNewHighScore = false
    private val GAME_OVER_BLAST_DURATION = 0.8f

    private val watchAdButtonRect = RectF()
    private val rateButtonRect = RectF()
    private var adRewardGiven = false
    private var interstitialTriggered = false
    private var ratingTriggered = false

    private val retryButtonRect = RectF()
    private val menuButtonRect = RectF()

    private val overlayPaint = Paint().apply {
        color = 0xFF000000.toInt()
        alpha = 120
        style = Paint.Style.FILL
    }
    private val goTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF4E342E.toInt()
        isFakeBoldText = true
        textAlign = Paint.Align.CENTER
    }
    private val goScorePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF3E2723.toInt()
        isFakeBoldText = true
        textAlign = Paint.Align.CENTER
    }
    private val goDetailPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF5D4037.toInt()
        textAlign = Paint.Align.CENTER
    }
    private val goHighScorePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Constants.STAR_COLOR.toInt()
        isFakeBoldText = true
        textAlign = Paint.Align.CENTER
    }
    private val goDividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF8D6E63.toInt()
        strokeWidth = 2f
    }

    init {
        val selectedId = GameData.selectedPlane
        planeConfig = PlaneConfig.PLANES.firstOrNull { it.id == selectedId } ?: PlaneConfig.PLANES[0]
        hardMode = GameData.hardMode
        SoundManager.setSoundEnabled(GameData.soundEnabled)
    }

    // ── Screen interface ─────────────────────────────────────────────

    override fun onEnter() {
        AdManager.hideBanner()
        initGame()
        if (!showGameOver) {
            SoundManager.gameActive = true
            startHelicopterSound()
        }
    }

    override fun onExit() {
        SoundManager.gameActive = false
        stopHelicopterSound()
    }

    override fun onBackPressed(): Boolean {
        if (effectiveLevelConfig != null) {
            surfaceView.setScreen(LevelSelectScreen(surfaceView))
        } else {
            if (effectiveLevelConfig != null) surfaceView.setScreen(LevelSelectScreen(surfaceView)) else surfaceView.setScreen(MenuScreen(surfaceView))
        }
        return true
    }

    override fun update(dt: Float) {
        if (!layoutDone) {
            initGame()
        }
        if (!layoutDone) return

        // Retry loading Lottie blast if it failed during init
        if (!blastLoaded && !LottieBlast.isReady) {
            loadBlastComposition()
        }

        if (paused) return

        if (effectiveLevelConfig != null) {
            levelBannerTimer += dt
        }

        val dir = inputManager.getDirection()
        entityManager.player.inputDirection = dir

        entityManager.update(dt)

        if (entityManager.levelWon) {
            winDelay += dt
            if (winDelay >= 0.75f && effectiveLevelConfig != null) {
                SoundManager.gameActive = false
                stopHelicopterSound()
                surfaceView.setScreen(
                    LevelCompleteScreen(
                        surfaceView,
                        effectiveLevelConfig,
                        entityManager.starsCollected,
                        entityManager.score,
                        !entityManager.playerHitTaken,
                        entityManager.survivalTime
                    )
                )
                return
            }
        }

        // Tutorial progression (first game only)
        if (!GameData.tutorialShown && tutorialStep < tutorialMessages.size) {
            tutorialTimer += dt
            if (tutorialTimer >= 4f) { // 4 seconds per tip
                tutorialTimer = 0f
                tutorialStep++
                if (tutorialStep >= tutorialMessages.size) {
                    GameData.tutorialShown = true
                }
            }
        }

        if (entityManager.gameOver && !showGameOver) {
            gameOverDelay += dt
            if (gameOverDelay >= GAME_OVER_BLAST_DURATION) {
                showGameOver = true
                SoundManager.gameActive = false
                stopHelicopterSound()
                if (!scoreSubmitted) {
                    scoreSubmitted = true
                    isNewHighScore = entityManager.score > GameData.highScore
                    GameData.submitScore(entityManager.score, entityManager.starsCollected)
                    // Submit to Google Play Games leaderboard
                    PlayGamesManager.submitScore(entityManager.score)
                }
                if (!challengesSubmitted) {
                    challengesSubmitted = true
                    DailyChallengeManager.submitGameResult(
                        starsCollected = entityManager.starsCollected,
                        survivalSeconds = entityManager.survivalTime.toInt(),
                        missilesDestroyed = entityManager.missilesDestroyed,
                        shieldsCollected = entityManager.shieldsCollected
                    )
                }
                // Interstitial ad every 3rd game over
                if (!interstitialTriggered) {
                    interstitialTriggered = true
                    AdManager.gameOverCount++
                    if (AdManager.gameOverCount % 3 == 0) {
                        surfaceView.post { AdManager.showInterstitial() }
                    }
                }
                // Auto in-app review (after 5 sessions, if score >= 50)
                if (!ratingTriggered) {
                    ratingTriggered = true
                    surfaceView.post { RatingManager.onGameOver(entityManager.score) }
                }
            }
        }
        if (showGameOver) {
            gameOverAnimTimer += dt
        }
    }

    override fun render(canvas: Canvas) {
        if (!layoutDone) return

        // Dynamic gradient sky background
        renderBackground(canvas)

        // Scrolling clouds
        renderClouds(canvas)

        // Camera transform for world-space entities (with screen shake)
        canvas.save()
        canvas.translate(
            -entityManager.cameraX + entityManager.shakeOffsetX,
            -entityManager.cameraY + entityManager.shakeOffsetY
        )
        entityManager.render(canvas)
        canvas.restore()

        if (!showGameOver) {
            // Edge arrows pointing to off-screen collectibles
            renderEdgeArrows(canvas)

            // Input overlay (screen-space)
            if (!paused) inputManager.render(canvas)

            // HUD (screen-space)
            renderHud(canvas)

            if (paused) renderPauseOverlay(canvas)
        } else {
            // Game-over overlay on top of gameplay
            renderGameOverOverlay(canvas)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!layoutDone) return true
        if (paused) {
            if (event.action == MotionEvent.ACTION_DOWN) {
                val x = event.x
                val y = event.y
                if (pauseResumeRect.contains(x, y)) {
                    paused = false
                    SoundManager.gameActive = true
                    startHelicopterSound()
                    return true
                }
                if (pauseMenuRect.contains(x, y)) {
                    if (effectiveLevelConfig != null) surfaceView.setScreen(LevelSelectScreen(surfaceView)) else surfaceView.setScreen(MenuScreen(surfaceView))
                    return true
                }
            }
            return true
        }
        if (showGameOver) {
            if (event.action == MotionEvent.ACTION_DOWN) {
                val x = event.x
                val y = event.y
                if (watchAdButtonRect.contains(x, y) && AdManager.isRewardedReady() && !adRewardGiven) {
                    surfaceView.post {
                        AdManager.showRewarded(
                            onRewarded = {
                                adRewardGiven = true
                                GameData.totalStars += Constants.REWARD_AD_COINS
                                GameData.addCoins(Constants.REWARD_AD_COINS)
                            }

                        )
                    }
                    return true
                }
                if (retryButtonRect.contains(x, y)) {
                    surfaceView.setScreen(GameScreen(surfaceView, levelConfig = effectiveLevelConfig))
                    return true
                }
                if (rateButtonRect.contains(x, y)) {
                    surfaceView.post { RatingManager.showReview() }
                    return true
                }
                if (menuButtonRect.contains(x, y)) {
                    if (effectiveLevelConfig != null) surfaceView.setScreen(LevelSelectScreen(surfaceView)) else surfaceView.setScreen(MenuScreen(surfaceView))
                    return true
                }
            }
            return true
        }
        // Pause button tap
        if (event.action == MotionEvent.ACTION_DOWN && pauseButtonRect.contains(event.x, event.y)) {
            paused = true
            SoundManager.gameActive = false
            stopHelicopterSound()
            return true
        }
        return inputManager.onTouchEvent(event)
    }

    override fun onSizeChanged(width: Float, height: Float) {
        screenWidth = width
        screenHeight = height
        if (layoutDone) {
            inputManager.setScreenSize(width, height)
        }
    }

    // ── Initialisation ───────────────────────────────────────────────

    @Synchronized
    private fun initGame() {
        if (layoutDone) return
        val sw = GameSurfaceView.screenWidth.toFloat()
        val sh = GameSurfaceView.screenHeight.toFloat()
        if (sw <= 0f || sh <= 0f) return

        screenWidth = sw
        screenHeight = sh

        entityManager = EntityManager()
        entityManager.init(
            screenWidth = screenWidth,
            screenHeight = screenHeight,
            planeType = planeConfig.id % 3,
            planeColor = planeConfig.colorPrimary.toInt(),
            hardMode = hardMode,
            levelConfig = effectiveLevelConfig
        )

        // Load plane bitmap
        if (planeBitmap == null) {
            planeBitmap = loadPlaneBitmap()
        }
        entityManager.player.planeBitmap = planeBitmap
        entityManager.player.bitmapRotationOffset = planeConfig.rotationOffset
        entityManager.player.hasBuiltInGun = planeConfig.hasGun
        entityManager.player.ability = planeConfig.ability
        if (planeConfig.ability == com.royals.airescape.data.PlaneAbility.EXTRA_LIFE) {
            entityManager.player.extraLifeAvailable = true
        }

        // Load bullet bitmaps
        if (bulletBitmap == null) {
            bulletBitmap = loadBulletBitmap(R.drawable.bullet_red)
        }
        entityManager.bulletBitmap = bulletBitmap
        if (bulletGreenBitmap == null) {
            bulletGreenBitmap = loadBulletBitmap(R.drawable.bullet_green)
        }
        entityManager.bulletGreenBitmap = bulletGreenBitmap

        // Load missile-type bitmaps
        if (missileStraightBitmap == null) {
            missileStraightBitmap = loadBulletBitmap(R.drawable.missile_straight)
        }
        entityManager.missileStraightBitmap = missileStraightBitmap
        if (missileBouncingBitmap == null) {
            missileBouncingBitmap = loadBulletBitmap(R.drawable.missile_bouncing)
        }
        entityManager.missileBouncingBitmap = missileBouncingBitmap
        if (missileClusterBitmap == null) {
            missileClusterBitmap = loadBulletBitmap(R.drawable.missile_cluster)
        }
        entityManager.missileClusterBitmap = missileClusterBitmap
        if (missileStealthBitmap == null) {
            missileStealthBitmap = loadBulletBitmap(R.drawable.missile_stealth)
        }
        entityManager.missileStealthBitmap = missileStealthBitmap

        // Load Lottie blast composition
        if (!blastLoaded) {
            loadBlastComposition()
        }

        inputManager = when (GameData.controlType) {
            1 -> TouchController()
            2 -> ButtonController()
            else -> JoystickController()
        }
        inputManager.setScreenSize(screenWidth, screenHeight)

        layoutDone = true
    }

    private fun loadPlaneBitmap(): Bitmap? {
        return try {
            val drawable = ContextCompat.getDrawable(surfaceView.context, planeConfig.drawableRes)
                ?: return null
            val size = (Constants.PLAYER_RADIUS * 4f).toInt()
            val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val c = Canvas(bitmap)
            drawable.setBounds(0, 0, size, size)
            drawable.draw(c)
            bitmap
        } catch (_: Exception) {
            null
        }
    }

    private fun loadBulletBitmap(drawableRes: Int = R.drawable.bullet_red): Bitmap? {
        return try {
            val drawable = ContextCompat.getDrawable(surfaceView.context, drawableRes)
                ?: return null
            val size = (Constants.MISSILE_RADIUS * 4f).toInt()
            val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val c = Canvas(bitmap)
            drawable.setBounds(0, 0, size, size)
            drawable.draw(c)
            bitmap
        } catch (_: Exception) {
            null
        }
    }

    private fun loadBlastComposition() {
        try {
            val result = LottieCompositionFactory.fromAssetSync(surfaceView.context, "blast.json")
            val composition = result.value ?: return
            LottieBlast.preRenderFrames(composition)
            blastLoaded = true
        } catch (_: Exception) {
        }
    }

    // ── Helicopter sound ─────────────────────────────────────────────

    // ── Game-over overlay ────────────────────────────────────────────

    private fun renderGameOverOverlay(canvas: Canvas) {
        canvas.drawRect(0f, 0f, screenWidth, screenHeight, overlayPaint)
        val cx = screenWidth / 2f
        val enter = (gameOverAnimTimer / 0.45f).coerceIn(0f, 1f)
        val ease = 1f - (1f - enter) * (1f - enter)

        // ── Result card ──────────────────────────────────────────────
        val cardW = screenWidth * 0.88f
        val cardTop = screenHeight * 0.10f + (1f - ease) * screenHeight * 0.08f
        val cardBottom = screenHeight * 0.60f + (1f - ease) * screenHeight * 0.08f
        val card = RectF(cx - cardW / 2f, cardTop, cx + cardW / 2f, cardBottom)
        val accent = if (isNewHighScore) 0xFFFFD700.toInt() else 0xFF00E5FF.toInt()
        canvas.save()
        canvas.saveLayerAlpha(0f, 0f, screenWidth, screenHeight, (ease * 255).toInt())
        Renderer.drawGlassPanel(canvas, card, accent, 32f)
        val ch = card.height()

        if (effectiveLevelConfig != null) {
            val pct = (entityManager.levelProgress * 100).toInt()
            val curM = (effectiveLevelConfig.distanceMeters * entityManager.levelProgress).toInt()
            Renderer.drawShadowText(canvas, "LEVEL FAILED ($pct%)", cx, card.top + ch * 0.08f, screenWidth * 0.055f, 0xFFFF5252.toInt(), Paint.Align.CENTER)
            Renderer.drawShadowText(canvas, "Reached $curM / ${effectiveLevelConfig.distanceMeters}m", cx, card.top + ch * 0.13f, screenWidth * 0.032f, 0xFFFFB74D.toInt(), Paint.Align.CENTER)
        } else {
            Renderer.drawShadowText(canvas, "MISSION OVER", cx, card.top + ch * 0.11f, screenWidth * 0.05f, 0xFFFF8A80.toInt(), Paint.Align.CENTER)
        }

        // Big score with count-up
        val shown = (entityManager.score * ease).toInt()
        Renderer.drawShadowText(canvas, "$shown", cx, card.top + ch * 0.30f, screenWidth * 0.17f, 0xFFFFFFFF.toInt(), Paint.Align.CENTER)
        Renderer.drawShadowText(canvas, "SCORE", cx, card.top + ch * 0.37f, screenWidth * 0.032f, 0xFF7FDBFF.toInt(), Paint.Align.CENTER)

        if (isNewHighScore) {
            val pulse = 0.75f + 0.25f * sin(gameOverAnimTimer * 5f).toFloat()
            val badgeW = screenWidth * 0.5f
            val badgeH = screenWidth * 0.075f
            val by = card.top + ch * 0.46f
            val badge = RectF(cx - badgeW / 2f, by - badgeH / 2f, cx + badgeW / 2f, by + badgeH / 2f)
            Renderer.drawGlassPanel(canvas, badge, 0xFFFFD700.toInt(), badgeH / 2f, 0xFF6B4E00.toInt(), 0xFF3A2A00.toInt())
            Renderer.drawShadowText(canvas, "\uD83C\uDFC6 NEW HIGH SCORE", cx, by + badgeH * 0.18f, badgeH * 0.45f, 0xFFFFD700.toInt(), Paint.Align.CENTER, (pulse * 255).toInt())
        } else {
            Renderer.drawShadowText(canvas, "\uD83C\uDFC6 BEST ${GameData.highScore}", cx, card.top + ch * 0.47f, screenWidth * 0.04f, 0xFFFFD700.toInt(), Paint.Align.CENTER)
        }

        // Stat tiles: stars | coins | time
        val totalSec = entityManager.survivalTime.toInt()
        val stats = listOf(
            Triple("\u2605", "${entityManager.starsCollected}", "STARS"),
            Triple("\uD83E\uDE99", "+${entityManager.starsCollected}", "COINS"),
            Triple("\u23F1", String.format("%d:%02d", totalSec / 60, totalSec % 60), "TIME")
        )
        val tileGap = screenWidth * 0.02f
        val tileW = (cardW - tileGap * 4f) / 3f
        val tileH = ch * 0.2f
        val tileTop = card.top + ch * 0.56f
        stats.forEachIndexed { i, (icon, value, label) ->
            val l = card.left + tileGap + i * (tileW + tileGap)
            val tile = RectF(l, tileTop, l + tileW, tileTop + tileH)
            Renderer.drawGlassPanel(canvas, tile, 0x55FFFFFF, 16f, 0x66233358, 0x66101A33)
            Renderer.drawShadowText(canvas, "$icon $value", tile.centerX(), tile.top + tileH * 0.52f, screenWidth * 0.043f, 0xFFFFFFFF.toInt(), Paint.Align.CENTER)
            Renderer.drawShadowText(canvas, label, tile.centerX(), tile.bottom - tileH * 0.16f, screenWidth * 0.024f, 0xFF90A4AE.toInt(), Paint.Align.CENTER)
        }

        // Wallet line
        val walletRs = String.format(java.util.Locale.US, "%.2f", GameData.totalCoins / Constants.COINS_PER_RUPEE.toFloat())
        Renderer.drawShadowText(
            canvas, "Wallet  \uD83E\uDE99 ${GameData.totalCoins}  (\u20B9$walletRs)",
            cx, card.top + ch * 0.90f, screenWidth * 0.036f, 0xFFB0BEC5.toInt(), Paint.Align.CENTER
        )

        // ── Daily challenges ─────────────────────────────────────────
        val challenges = DailyChallengeManager.getTodayChallenges()
        var nextTop = card.bottom + screenHeight * 0.02f
        if (challenges.isNotEmpty()) {
            val rowH = screenWidth * 0.075f
            val panelH = rowH * (challenges.size + 1) + 8f
            val panel = RectF(cx - cardW / 2f, nextTop, cx + cardW / 2f, nextTop + panelH)
            Renderer.drawGlassPanel(canvas, panel, 0xFFFFD700.toInt(), 20f)
            Renderer.drawShadowText(canvas, "DAILY CHALLENGES", cx, panel.top + rowH * 0.75f, screenWidth * 0.031f, 0xFFFFD700.toInt(), Paint.Align.CENTER)
            challenges.forEachIndexed { i, c ->
                val y = panel.top + rowH * (i + 1) + rowH * 0.7f
                val col = if (c.isCompleted) 0xFF00E676.toInt() else 0xFFE0E0E0.toInt()
                val mark = if (c.isCompleted) "\u2713 " else ""
                Renderer.drawShadowText(canvas, "$mark${c.description}", panel.left + 16f, y, screenWidth * 0.027f, col)
                val frac = (c.progress.toFloat() / c.target.coerceAtLeast(1)).coerceIn(0f, 1f)
                val bar = RectF(panel.right - screenWidth * 0.26f, y - screenWidth * 0.014f, panel.right - 16f - screenWidth * 0.09f, y - screenWidth * 0.004f + screenWidth * 0.004f)
                Renderer.drawProgressPill(canvas, bar, frac, if (c.isCompleted) 0xFF00E676.toInt() else 0xFF00B0FF.toInt())
                Renderer.drawShadowText(canvas, if (c.isCompleted) "+${c.rewardStars}\u2605" else "${c.progress}/${c.target}", panel.right - 14f, y, screenWidth * 0.026f, if (c.isCompleted) 0xFFFFD700.toInt() else 0xFF90A4AE.toInt(), Paint.Align.RIGHT)
            }
            nextTop = panel.bottom + screenHeight * 0.02f
        }
        canvas.restore()
        canvas.restore()

        // ── Buttons ──────────────────────────────────────────────────
        val btnW = screenWidth * 0.78f
        val btnH = screenHeight * 0.058f
        val gap = screenHeight * 0.017f
        val showWatchAd = AdManager.isRewardedReady() && !adRewardGiven
        val bottomLimit = screenHeight - 0f - gap
        var top = nextTop.coerceAtMost(bottomLimit - (btnH + gap) * (if (showWatchAd) 4 else 3))

        if (showWatchAd) {
            watchAdButtonRect.set(cx - btnW / 2f, top, cx + btnW / 2f, top + btnH)
            Renderer.drawGlossyButton(canvas, watchAdButtonRect, "\uD83C\uDFAC WATCH AD  +${Constants.REWARD_AD_COINS} \u2605 +${Constants.REWARD_AD_COINS} \uD83E\uDE99", 0xFFFFC400.toInt(), 0xFF2B1B00.toInt())
            top += btnH + gap
        }
        retryButtonRect.set(cx - btnW / 2f, top, cx + btnW / 2f, top + btnH)
        Renderer.drawGlossyButton(canvas, retryButtonRect, "\u21BB  RETRY", 0xFF00E676.toInt(), 0xFF06210F.toInt())
        top += btnH + gap
        rateButtonRect.set(cx - btnW / 2f, top, cx + btnW / 2f, top + btnH)
        Renderer.drawGlossyButton(canvas, rateButtonRect, "\u2B50 RATE US", 0xFFFF9800.toInt(), 0xFF2B1600.toInt())
        top += btnH + gap
        menuButtonRect.set(cx - btnW / 2f, top, cx + btnW / 2f, top + btnH)
        Renderer.drawGlossyButton(canvas, menuButtonRect, "MENU", 0xFF607D8B.toInt(), 0xFFFFFFFF.toInt())
    }

    private fun startHelicopterSound() {
        if (!GameData.soundEnabled) return
        helicopterActive = true
        // Decode on first use (cached after that)
        SoundManager.decodeHelicopterSound(surfaceView.context, R.raw.helicopter)
        SoundManager.startHelicopterLoop()
    }

    private fun stopHelicopterSound() {
        helicopterActive = false
        SoundManager.stopHelicopterLoop()
    }

    // ── Edge arrows for off-screen collectibles ─────────────────────

    private fun renderEdgeArrows(canvas: Canvas) {
        val camX = entityManager.cameraX
        val camY = entityManager.cameraY
        val margin = 35f  // distance from screen edge
        val arrowSize = 28f

        // Stars (gold arrows)
        for (star in entityManager.stars) {
            if (!star.alive) continue
            val sx = star.position.x - camX
            val sy = star.position.y - camY
            if (sx in 0f..screenWidth && sy in 0f..screenHeight) continue // on screen
            drawEdgeArrow(canvas, sx, sy, margin, arrowSize, Constants.STAR_COLOR.toInt(), 200)
        }

        // Power-ups (shield = blue, boost = orange)
        for (pu in entityManager.powerUps) {
            if (!pu.alive) continue
            val sx = pu.position.x - camX
            val sy = pu.position.y - camY
            if (sx in 0f..screenWidth && sy in 0f..screenHeight) continue
            val color = when (pu.type) {
                com.royals.airescape.entity.PowerUpType.SHIELD -> Constants.SHIELD_COLOR.toInt()
                com.royals.airescape.entity.PowerUpType.SPEED_BOOST -> Constants.SPEED_BOOST_COLOR.toInt()
                com.royals.airescape.entity.PowerUpType.SLOW_MOTION -> Constants.SLOW_MOTION_COLOR.toInt()
                com.royals.airescape.entity.PowerUpType.MISSILE_JAMMER -> Constants.MISSILE_JAMMER_COLOR.toInt()
                com.royals.airescape.entity.PowerUpType.DOUBLE_SCORE -> Constants.DOUBLE_SCORE_COLOR.toInt()
                com.royals.airescape.entity.PowerUpType.BULLET_SHOOT -> Constants.BULLET_SHOOT_COLOR.toInt()
            }
            drawEdgeArrow(canvas, sx, sy, margin, arrowSize, color, 200)
        }
    }

    /**
     * Draw a small triangle arrow at the screen edge pointing toward (sx, sy).
     */
    private fun drawEdgeArrow(
        canvas: Canvas, sx: Float, sy: Float,
        margin: Float, size: Float, color: Int, alpha: Int
    ) {
        val cx = screenWidth / 2f
        val cy = screenHeight / 2f
        val angle = atan2(sy - cy, sx - cx)

        // Clamp to screen edge
        val edgeX = sx.coerceIn(margin, screenWidth - margin)
        val edgeY = sy.coerceIn(margin, screenHeight - margin)

        arrowPaint.color = color
        arrowPaint.alpha = alpha

        // Triangle pointing in direction of the item
        val cosA = cos(angle)
        val sinA = sin(angle)
        val tipX = edgeX + cosA * size
        val tipY = edgeY + sinA * size
        val perpX = -sinA
        val perpY = cosA
        val baseL_X = edgeX - cosA * size * 0.5f + perpX * size * 0.6f
        val baseL_Y = edgeY - sinA * size * 0.5f + perpY * size * 0.6f
        val baseR_X = edgeX - cosA * size * 0.5f - perpX * size * 0.6f
        val baseR_Y = edgeY - sinA * size * 0.5f - perpY * size * 0.6f

        arrowPath.reset()
        arrowPath.moveTo(tipX, tipY)
        arrowPath.lineTo(baseL_X, baseL_Y)
        arrowPath.lineTo(baseR_X, baseR_Y)
        arrowPath.close()
        canvas.drawPath(arrowPath, arrowPaint)
    }

    // ── Dynamic Sky & Theme Rendering ──────────────────────────────

    private fun renderBackground(canvas: Canvas) {
        val cfg = effectiveLevelConfig

        if (screenHeight != lastBgHeight || bgShader == null) {
            lastBgHeight = screenHeight
            val colors = if (cfg != null) {
                cfg.biome.getSkyColors()
            } else {
                when (currentTheme.id) {
                    1 -> intArrayOf(0xFF2A0845.toInt(), 0xFFFF4E50.toInt(), 0xFFF9D423.toInt()) // Sunset
                    2 -> intArrayOf(0xFF030811.toInt(), 0xFF0D1B2A.toInt(), 0xFF1B263B.toInt()) // Night
                    3 -> intArrayOf(0xFF090014.toInt(), 0xFF240046.toInt(), 0xFF3C096C.toInt()) // Cosmic Space
                    4 -> intArrayOf(0xFF00171F.toInt(), 0xFF003459.toInt(), 0xFF007EA7.toInt()) // Ocean
                    5 -> intArrayOf(0xFF880E4F.toInt(), 0xFFE91E63.toInt(), 0xFFF8BBD0.toInt()) // Sakura
                    else -> intArrayOf(0xFF004D40.toInt(), 0xFF00838F.toInt(), 0xFF26C6DA.toInt()) // Teal Sky
                }
            }
            bgShader = LinearGradient(
                0f, 0f, 0f, screenHeight,
                colors, null, Shader.TileMode.CLAMP
            )
            bgGradientPaint.shader = bgShader
        }
        canvas.drawRect(0f, 0f, screenWidth, screenHeight, bgGradientPaint)

        if (cfg != null) {
            // Every single level 1-100 gets its own unique Biome UI background & atmosphere!
            renderBiomeBackgroundEffect(canvas, cfg.biome)
            if (cfg.hasStorms || cfg.archetype == com.royals.airescape.level.LevelArchetype.STORM_SURGE) {
                renderStormRain(canvas)
            }
            return
        }

        // Endless mode theme backdrops
        if (currentTheme.id == 3 || currentTheme.id == 2) {
            renderStarfield(canvas)
        }
        if (currentTheme.id == 1) {
            renderSunsetMountains(canvas)
        }
    }

    private fun renderBiomeBackgroundEffect(canvas: Canvas, biome: com.royals.airescape.level.LevelBiome) {
        val t = entityManager.survivalTime
        val cx = screenWidth / 2f
        val cy = screenHeight / 2f

        when (biome.bgEffect) {
            com.royals.airescape.level.BiomeBgEffect.COASTAL_CLOUDS -> {
                renderTacticalGrid(canvas, biome.hudAccentColor)
            }
            com.royals.airescape.level.BiomeBgEffect.VOLCANIC_EMBERS -> {
                // Rising glowing volcanic embers & distant caldera silhouette
                biomeFillPaint.color = 0x77200404.toInt()
                biomePath.reset()
                biomePath.moveTo(0f, screenHeight)
                biomePath.lineTo(0f, screenHeight * 0.87f)
                biomePath.lineTo(screenWidth * 0.25f, screenHeight * 0.80f)
                biomePath.lineTo(screenWidth * 0.48f, screenHeight * 0.86f)
                biomePath.lineTo(screenWidth * 0.78f, screenHeight * 0.78f)
                biomePath.lineTo(screenWidth, screenHeight * 0.85f)
                biomePath.lineTo(screenWidth, screenHeight)
                biomePath.close()
                canvas.drawPath(biomePath, biomeFillPaint)

                for (i in 0 until 36) {
                    val h = ((i + 7) * 73856093L) and 0x7FFFFFFF
                    val ex = ((h % screenWidth.toInt()).toFloat() + sin(t * 2f + i) * 28f) % screenWidth
                    val ey = screenHeight - (((h / 53) % screenHeight.toInt()).toFloat() + t * (95f + (i % 4) * 35f)) % screenHeight
                    val px = if (ex < 0f) ex + screenWidth else ex
                    biomeFillPaint.color = if (i % 3 == 0) 0xFFFFEA00.toInt() else 0xFFFF6D00.toInt()
                    biomeFillPaint.alpha = (110 + (i % 5) * 28).coerceIn(80, 230)
                    canvas.drawCircle(px, ey, 2.2f + (i % 3) * 1.4f, biomeFillPaint)
                }
            }
            com.royals.airescape.level.BiomeBgEffect.NEON_SYNTHWAVE -> {
                // Cyberpunk synthwave glowing grid + retro horizon sun bars
                biomeFillPaint.color = 0x33FF2A85.toInt()
                canvas.drawCircle(cx, screenHeight * 0.24f, screenWidth * 0.22f, biomeFillPaint)
                biomeStrokePaint.color = 0x55FF2A85.toInt()
                biomeStrokePaint.strokeWidth = 3f
                for (i in 0 until 5) {
                    val y = screenHeight * 0.22f + i * 16f
                    canvas.drawLine(cx - screenWidth * 0.22f, y, cx + screenWidth * 0.22f, y, biomeStrokePaint)
                }
                renderTacticalGrid(canvas, 0xFFFF2A85.toInt())
            }
            com.royals.airescape.level.BiomeBgEffect.SONAR_BUBBLES -> {
                // Deep-sea pulsing sonar rings + rising bioluminescent bubbles
                biomeStrokePaint.color = 0xFF18FFFF.toInt()
                biomeStrokePaint.strokeWidth = 2.5f
                for (i in 0 until 3) {
                    val phase = ((t * 0.35f + i * 0.33f) % 1f)
                    val r = phase * screenWidth * 0.65f
                    biomeStrokePaint.alpha = ((1f - phase) * 85f).toInt().coerceIn(5, 85)
                    canvas.drawCircle(cx, cy, r, biomeStrokePaint)
                }
                biomeStrokePaint.strokeWidth = 2f
                for (i in 0 until 24) {
                    val h = ((i + 3) * 19349669L) and 0x7FFFFFFF
                    val bx = (h % screenWidth.toInt()).toFloat() + sin(t * 1.6f + i) * 18f
                    val by = screenHeight - (((h / 31) % screenHeight.toInt()).toFloat() + t * (55f + (i % 3) * 20f)) % screenHeight
                    biomeStrokePaint.alpha = 80
                    canvas.drawCircle(bx, by, 4f + (i % 4) * 2.5f, biomeStrokePaint)
                }
            }
            com.royals.airescape.level.BiomeBgEffect.RADAR_CITADEL -> {
                // Military fortress tactical radar rings + rotating radar sweep arm
                val maxR = screenWidth * 0.44f
                biomeStrokePaint.color = 0xFFFFD600.toInt()
                biomeStrokePaint.strokeWidth = 1.8f
                biomeStrokePaint.alpha = 40
                for (i in 1..4) {
                    canvas.drawCircle(cx, cy, maxR * (i / 4f), biomeStrokePaint)
                }
                canvas.drawLine(cx - maxR, cy, cx + maxR, cy, biomeStrokePaint)
                canvas.drawLine(cx, cy - maxR, cx, cy + maxR, biomeStrokePaint)
                val sweepA = t * 1.1f
                biomeStrokePaint.strokeWidth = 4f
                biomeStrokePaint.alpha = 110
                canvas.drawLine(cx, cy, cx + cos(sweepA) * maxR, cy + sin(sweepA) * maxR, biomeStrokePaint)
            }
            com.royals.airescape.level.BiomeBgEffect.VORTEX_SWIRL -> {
                // Swirling emerald canyon wind rings + speed dust streaks
                biomeStrokePaint.color = 0xFF69F0AE.toInt()
                biomeStrokePaint.strokeWidth = 2.5f
                for (i in 0 until 4) {
                    val r = screenWidth * (0.15f + i * 0.13f) + sin(t * 2f + i) * 12f
                    biomeStrokePaint.alpha = 38
                    canvas.drawCircle(cx, cy, r, biomeStrokePaint)
                }
                for (i in 0 until 26) {
                    val h = ((i + 11) * 2654435761L) and 0x7FFFFFFF
                    val sx = ((h % screenWidth.toInt()).toFloat() + t * 240f) % screenWidth
                    val sy = (((h / 71) % screenHeight.toInt()).toFloat() + t * 320f) % screenHeight
                    biomeStrokePaint.alpha = 70
                    canvas.drawLine(sx, sy, sx + 38f, sy + 24f, biomeStrokePaint)
                }
            }
            com.royals.airescape.level.BiomeBgEffect.SOLAR_CORONA -> {
                // Blazing golden solar corona arcs + radiant flare dust
                val pulse = 0.85f + 0.15f * sin(t * 3f).toFloat()
                biomeStrokePaint.color = 0xFFFFEA00.toInt()
                for (i in 1..4) {
                    biomeStrokePaint.strokeWidth = (5f - i).coerceAtLeast(1.5f)
                    biomeStrokePaint.alpha = (55 - i * 10).coerceAtLeast(15)
                    canvas.drawCircle(cx, -screenHeight * 0.08f, screenWidth * (0.28f + i * 0.15f) * pulse, biomeStrokePaint)
                }
                for (i in 0 until 28) {
                    val h = ((i + 5) * 73856093L) and 0x7FFFFFFF
                    val sx = (h % screenWidth.toInt()).toFloat()
                    val sy = (((h / 61) % screenHeight.toInt()).toFloat() + t * 140f) % screenHeight
                    biomeFillPaint.color = 0xFFFFD740.toInt()
                    biomeFillPaint.alpha = 95
                    canvas.drawCircle(sx, sy, 2f + (i % 3) * 1.2f, biomeFillPaint)
                }
            }
            com.royals.airescape.level.BiomeBgEffect.ARCTIC_SNOW -> {
                // Drifting arctic blizzard snowflakes + icy glacier peaks
                biomeFillPaint.color = 0x55E0F7FA.toInt()
                biomePath.reset()
                biomePath.moveTo(0f, screenHeight)
                biomePath.lineTo(0f, screenHeight * 0.88f)
                biomePath.lineTo(screenWidth * 0.22f, screenHeight * 0.79f)
                biomePath.lineTo(screenWidth * 0.45f, screenHeight * 0.87f)
                biomePath.lineTo(screenWidth * 0.72f, screenHeight * 0.77f)
                biomePath.lineTo(screenWidth, screenHeight * 0.86f)
                biomePath.lineTo(screenWidth, screenHeight)
                biomePath.close()
                canvas.drawPath(biomePath, biomeFillPaint)

                biomeFillPaint.color = 0xFFFFFFFF.toInt()
                for (i in 0 until 44) {
                    val h = ((i + 13) * 73856093L) and 0x7FFFFFFF
                    val sx = ((h % screenWidth.toInt()).toFloat() + sin(t * 1.8f + i) * 35f + t * 40f) % screenWidth
                    val sy = (((h / 43) % screenHeight.toInt()).toFloat() + t * (120f + (i % 4) * 35f)) % screenHeight
                    val px = if (sx < 0f) sx + screenWidth else sx
                    biomeFillPaint.alpha = (110 + (i % 4) * 35).coerceIn(90, 235)
                    canvas.drawCircle(px, sy, 2.2f + (i % 3) * 1.4f, biomeFillPaint)
                }
            }
            com.royals.airescape.level.BiomeBgEffect.NEBULA_STARS -> {
                // Glowing violet/magenta plasma nebula clouds + deep starfield
                biomeFillPaint.color = 0x2AE040FB.toInt()
                canvas.drawCircle(screenWidth * 0.25f, screenHeight * 0.30f, screenWidth * 0.38f, biomeFillPaint)
                biomeFillPaint.color = 0x2600E5FF.toInt()
                canvas.drawCircle(screenWidth * 0.78f, screenHeight * 0.65f, screenWidth * 0.35f, biomeFillPaint)
                renderStarfield(canvas)
            }
            com.royals.airescape.level.BiomeBgEffect.HEX_FORTRESS -> {
                // Imperial obsidian & gold hexagonal energy shield grid
                biomeStrokePaint.color = 0xFFFFC400.toInt()
                biomeStrokePaint.strokeWidth = 1.6f
                biomeStrokePaint.alpha = 34
                val r = 68f
                val dx = r * 1.5f
                val dy = r * 1.732f
                val offY = (-(entityManager.cameraY * 0.25f)) % dy
                var col = 0
                var x = -r
                while (x < screenWidth + r) {
                    var y = (if (offY < 0f) offY + dy else offY) - dy + (if (col % 2 == 1) dy / 2f else 0f)
                    while (y < screenHeight + dy) {
                        biomePath.reset()
                        for (k in 0 until 6) {
                            val a = (k * Math.PI / 3.0).toFloat()
                            val hx = x + cos(a) * (r * 0.92f)
                            val hy = y + sin(a) * (r * 0.92f)
                            if (k == 0) biomePath.moveTo(hx, hy) else biomePath.lineTo(hx, hy)
                        }
                        biomePath.close()
                        canvas.drawPath(biomePath, biomeStrokePaint)
                        y += dy
                    }
                    x += dx
                    col++
                }
            }
        }
    }

    private fun renderTacticalGrid(canvas: Canvas, accentColor: Int) {
        gridPaint.color = accentColor
        gridPaint.alpha = 26
        val spacing = 130f
        val offX = (-(entityManager.cameraX * 0.35f)) % spacing
        val offY = (-(entityManager.cameraY * 0.35f)) % spacing
        var x = if (offX < 0f) offX + spacing else offX
        while (x < screenWidth) {
            canvas.drawLine(x, 0f, x, screenHeight, gridPaint)
            x += spacing
        }
        var y = if (offY < 0f) offY + spacing else offY
        while (y < screenHeight) {
            canvas.drawLine(0f, y, screenWidth, y, gridPaint)
            y += spacing
        }
    }

    private fun renderStormRain(canvas: Canvas) {
        val t = entityManager.survivalTime
        val windTilt = if (entityManager.activeWindForceX != 0f) {
            (entityManager.activeWindForceX / 240f) * 28f
        } else 14f
        for (i in 0 until 38) {
            val h = ((i + 1) * 2654435761L) and 0x7FFFFFFF
            val rx = ((h % screenWidth.toInt()).toFloat() + t * (windTilt * 14f)) % screenWidth
            val ry = (((h / 97) % screenHeight.toInt()).toFloat() + t * 920f) % screenHeight
            val px = if (rx < 0f) rx + screenWidth else rx
            val py = if (ry < 0f) ry + screenHeight else ry
            rainPaint.alpha = (65 + (i % 4) * 25).coerceIn(50, 155)
            canvas.drawLine(px, py, px + windTilt, py + 34f, rainPaint)
        }
    }

    private fun renderStarfield(canvas: Canvas) {
        val starPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt() }
        val camX = entityManager.cameraX * 0.08f
        val camY = entityManager.cameraY * 0.08f
        for (i in 0 until 40) {
            val h = (i * 73856093L) and 0x7FFFFFFF
            val sx = ((h % screenWidth.toInt()) - camX) % screenWidth
            val sy = (((h / 100) % screenHeight.toInt()) - camY) % screenHeight
            val px = if (sx < 0) sx + screenWidth else sx
            val py = if (sy < 0) sy + screenHeight else sy
            starPaint.alpha = (90 + (h % 165)).toInt()
            val r = if (i % 6 == 0) 2.5f else 1.4f
            canvas.drawCircle(px, py, r, starPaint)
        }
    }

    private fun renderSunsetMountains(canvas: Canvas) {
        val mtnPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x882A0845.toInt()
            style = Paint.Style.FILL
        }
        val path = android.graphics.Path()
        val baseY = screenHeight * 0.90f
        path.moveTo(0f, screenHeight)
        path.lineTo(0f, baseY)
        path.lineTo(screenWidth * 0.28f, baseY - screenHeight * 0.045f)
        path.lineTo(screenWidth * 0.62f, baseY + screenHeight * 0.02f)
        path.lineTo(screenWidth, baseY - screenHeight * 0.035f)
        path.lineTo(screenWidth, screenHeight)
        path.close()
        canvas.drawPath(path, mtnPaint)
    }

    // ── Scrolling clouds ─────────────────────────────────────────────

    private fun renderClouds(canvas: Canvas) {
        // Draw clouds only on COASTAL_CLOUDS levels or Endless non-space themes
        val cfg = effectiveLevelConfig
        if (cfg != null && cfg.biome.bgEffect != com.royals.airescape.level.BiomeBgEffect.COASTAL_CLOUDS) {
            return
        }
        if (cfg == null && currentTheme.id == 3) return

        val camX = entityManager.cameraX
        val camY = entityManager.cameraY
        val gridSize = 400f

        val startCol = (camX / gridSize).toInt() - 1
        val startRow = (camY / gridSize).toInt() - 1
        val endCol = ((camX + screenWidth) / gridSize).toInt() + 1
        val endRow = ((camY + screenHeight) / gridSize).toInt() + 1

        for (col in startCol..endCol) {
            for (row in startRow..endRow) {
                val hash = (((col.toLong() * 73856093L + row.toLong() * 19349669L) and 0x7FFFFFFF) % 100).toInt()
                if (hash < 28) {
                    val offsetX = ((hash * 37) % gridSize.toInt()).toFloat()
                    val offsetY = ((hash * 53) % gridSize.toInt()).toFloat()
                    val worldX = col * gridSize + offsetX
                    val worldY = row * gridSize + offsetY
                    val screenX = worldX - camX
                    val screenY = worldY - camY
                    val size = 45f + (hash % 4) * 18f
                    drawCloud(canvas, screenX, screenY, size)
                }
            }
        }
    }

    private fun drawCloud(canvas: Canvas, cx: Float, cy: Float, size: Float) {
        canvas.drawCircle(cx, cy, size, cloudPaint)
        canvas.drawCircle(cx - size * 0.7f, cy + size * 0.15f, size * 0.65f, cloudPaint)
        canvas.drawCircle(cx + size * 0.7f, cy + size * 0.15f, size * 0.65f, cloudPaint)
        canvas.drawCircle(cx - size * 0.35f, cy - size * 0.3f, size * 0.55f, cloudPaint)
        canvas.drawCircle(cx + size * 0.35f, cy - size * 0.3f, size * 0.55f, cloudPaint)
    }

    // ── HUD rendering ────────────────────────────────────────────────

    private fun renderHud(canvas: Canvas) {
        val pad = screenWidth * 0.035f
        val safeTop = GameSurfaceView.safeInsetTop
        val big = screenWidth * 0.058f
        val small = screenWidth * 0.028f
        val t = entityManager.survivalTime
        val totalSeconds = t.toInt()
        val timeStr = String.format("%d:%02d", totalSeconds / 60, totalSeconds % 60)
        val cardH = big * 2.15f

        // ── Level Progress Bar (placed at the very top, strictly ABOVE score & star cards) ──
        val uiAccent = effectiveLevelConfig?.biome?.hudAccentColor ?: 0xFF00E5FF.toInt()
        val hudCorner = when (effectiveLevelConfig?.biome?.hudFrameStyle) {
            com.royals.airescape.level.HudFrameStyle.CYBER_SHARP -> 6f
            com.royals.airescape.level.HudFrameStyle.TACTICAL_ARMOR -> 11f
            com.royals.airescape.level.HudFrameStyle.PILL_GLOW -> 30f
            else -> 20f
        }
        val progH = small * 1.55f
        var progBottom = safeTop
        if (effectiveLevelConfig != null) {
            val cfg = effectiveLevelConfig
            val progW = screenWidth * 0.84f
            val progX = (screenWidth - progW) / 2f
            val progY = (safeTop + 4f).coerceAtLeast(6f)
            progBottom = progY + progH

            val pRect = RectF(progX, progY, progX + progW, progY + progH)
            val progRadius = if (cfg.biome.hudFrameStyle == com.royals.airescape.level.HudFrameStyle.CYBER_SHARP) 6f else progH / 2f
            Renderer.drawGlassPanel(canvas, pRect, uiAccent, progRadius, 0xEE0B1528.toInt(), 0xEE040814.toInt())

            val fillPillW = (progW - 6f) * entityManager.levelProgress
            if (fillPillW > 0f) {
                val fRect = RectF(progX + 3f, progY + 3f, progX + 3f + fillPillW, progY + progH - 3f)
                Renderer.drawProgressPill(canvas, fRect, entityManager.levelProgress, uiAccent)
            }

            // Moving Jet icon on track
            val jetX = (progX + 3f + fillPillW).coerceIn(progX + 14f, progX + progW - 18f)
            Renderer.drawShadowText(canvas, "✈", jetX, progY + progH * 0.74f, small * 0.90f, 0xFFFFFFFF.toInt(), Paint.Align.CENTER)

            // Finish Carrier flag on the right edge
            Renderer.drawShadowText(canvas, "🏁", progX + progW - 10f, progY + progH * 0.74f, small * 0.75f, 0xFFFFD700.toInt(), Paint.Align.CENTER)

            // Dynamic progress readout with Level Archetype badge
            val curM = (cfg.distanceMeters * entityManager.levelProgress).toInt()
            val remainingM = (cfg.distanceMeters - curM).coerceAtLeast(0)
            val progLabel = "LVL ${cfg.levelNumber} • ${cfg.archetype.badge} • ${remainingM}m LEFT"
            Renderer.drawShadowText(canvas, progLabel, screenWidth / 2f, progY + progH * 0.72f, small * 0.68f, 0xFFFFF59D.toInt(), Paint.Align.CENTER)
        }

        // ── Compact Floating Top Pills (keep 90% of sky clear for dodging!) ──
        val topY = if (effectiveLevelConfig != null) {
            maxOf(safeTop + pad * 0.7f, progBottom + 10f)
        } else {
            safeTop + pad * 0.7f
        }
        val pillH = (big * 1.48f).coerceIn(66f, 102f)

        // Compact round 3D Pause button (top-left) using GameUI
        val ps = pillH
        pauseButtonRect.set(pad, topY, pad + ps, topY + ps)
        com.royals.airescape.ui.GameUI.drawArcadeButton(
            canvas, pauseButtonRect, "\u23F8",
            topColor = 0xFF475569.toInt(), bottomColor = 0xFF1E293B.toInt(), lipColor = 0xFF0F172A.toInt(),
            isPressed = false, cornerRadius = ps / 2f, lipHeight = 6f
        )

        // Score Pill (center, pops when combo/streak is active!) using GameUI
        val scoreW = screenWidth * 0.36f
        val scoreRect = RectF((screenWidth - scoreW) / 2f, topY, (screenWidth + scoreW) / 2f, topY + pillH)
        val comboPop = if (entityManager.comboActive) 1f + 0.07f * sin(t * 10f).toFloat() else 1f
        canvas.save()
        canvas.scale(comboPop, comboPop, scoreRect.centerX(), scoreRect.centerY())
        com.royals.airescape.ui.GameUI.drawTopPill(
            canvas, scoreRect,
            if (entityManager.comboActive) "\uD83D\uDD25" else "\uD83C\uDFC6",
            "${entityManager.score}",
            if (entityManager.comboActive) 0xFFFFD700.toInt() else uiAccent
        )
        canvas.restore()

        // Coins / Stars Pill (top-right) using GameUI
        val rightW = screenWidth * 0.32f
        val rightRect = RectF(screenWidth - pad - rightW, topY, screenWidth - pad, topY + pillH)
        com.royals.airescape.ui.GameUI.drawTopPill(
            canvas, rightRect, "\u2605", "${entityManager.starsCollected}",
            0xFFFFD700.toInt(), 0xFFB45309.toInt()
        )

        // Subtle timer tag below score pill
        com.royals.airescape.ui.GameUI.drawArcadeText(
            canvas, timeStr, screenWidth / 2f, topY + pillH + small * 1.15f,
            small * 0.95f, 0xFFE2E8F0.toInt(), com.royals.airescape.ui.GameUI.OUTLINE_DARK,
            outlineWidth = 3f
        )

        // ── Power-up chips (right column, with timer pills) ─────────
        val warnTime = Constants.POWERUP_WARN_TIME
        val p = entityManager.player
        val bars = listOf(
            BarInfo(p.shieldActive, Float.MAX_VALUE, Float.MAX_VALUE, "\uD83D\uDEE1 SHIELD", "SHIELD", Constants.SHIELD_COLOR),
            BarInfo(p.speedBoostActive, p.speedBoostTimer, Constants.SPEED_BOOST_DURATION, "\u26A1 BOOST", "BOOST ENDING!", Constants.SPEED_BOOST_COLOR),
            BarInfo(p.slowMotionActive, p.slowMotionTimer, Constants.SLOW_MOTION_DURATION, "\u231B SLOW-MO", "SLOW-MO ENDING!", Constants.SLOW_MOTION_COLOR),
            BarInfo(p.missileJammerActive, p.missileJammerTimer, Constants.MISSILE_JAMMER_DURATION, "\uD83D\uDCE1 JAMMER", "JAMMER ENDING!", Constants.MISSILE_JAMMER_COLOR),
            BarInfo(p.doubleScoreActive, p.doubleScoreTimer, Constants.DOUBLE_SCORE_DURATION, "2X SCORE", "2X ENDING!", Constants.DOUBLE_SCORE_COLOR),
            BarInfo(p.bulletShootActive, p.bulletShootTimer, Constants.BULLET_SHOOT_DURATION, "\uD83C\uDFAF BULLET", "BULLET ENDING!", Constants.BULLET_SHOOT_COLOR)
        )
        val chipW = rightW
        val chipH = small * 2.5f
        var chipY = topY + cardH + 14f
        for (bar in bars) {
            if (!bar.active) continue
            val expiring = bar.timer in 0f..warnTime && bar.duration != Float.MAX_VALUE
            val flash = !expiring || (t * 8f).toInt() % 2 == 0
            val chip = RectF(screenWidth - pad - chipW, chipY, screenWidth - pad, chipY + chipH)
            Renderer.drawGlassPanel(canvas, chip, bar.color.toInt(), chipH * 0.35f)
            Renderer.drawShadowText(
                canvas, if (expiring) bar.expiringLabel else bar.label,
                chip.left + 12f, chip.top + chipH * 0.46f, small * 0.8f,
                bar.color.toInt(), Paint.Align.LEFT, if (flash) 255 else 110
            )
            val fill = if (bar.duration == Float.MAX_VALUE) 1f else (bar.timer / bar.duration).coerceIn(0f, 1f)
            val pill = RectF(chip.left + 12f, chip.bottom - chipH * 0.27f, chip.right - 12f, chip.bottom - chipH * 0.12f)
            Renderer.drawProgressPill(canvas, pill, fill, bar.color.toInt())
            chipY += chipH + 8f
        }

        // ── Combo badge ─────────────────────────────────────────────
        if (entityManager.comboActive) {
            val pulse = 1f + 0.06f * sin(t * 6f).toFloat()
            val bw2 = screenWidth * 0.34f * pulse
            val bh2 = small * 2.2f * pulse
            val cy = screenHeight * 0.115f
            val badge = RectF(screenWidth / 2f - bw2 / 2f, cy - bh2 / 2f, screenWidth / 2f + bw2 / 2f, cy + bh2 / 2f)
            Renderer.drawGlassPanel(canvas, badge, 0xFFFF9100.toInt(), bh2 / 2f, 0xE6663300.toInt(), 0xE6331A00.toInt())
            Renderer.drawShadowText(canvas, "\uD83D\uDD25 COMBO x${entityManager.starStreak}", screenWidth / 2f, cy + small * 0.4f, small * 1.05f, 0xFFFFD54F.toInt(), Paint.Align.CENTER)
        }

        // ── Missile destroy streak (combo dots) ──────────────────────
        val streak = entityManager.missileDestroyStreak
        if (streak > 0) {
            val need = Constants.MISSILE_DESTROY_STREAK_FOR_SHIELD
            val sy = screenHeight * 0.265f
            val dotR = small * 0.38f
            val gap = dotR * 3f
            val startX = screenWidth / 2f - (need - 1) * gap / 2f
            Renderer.drawShadowText(canvas, "COMBO STREAK", screenWidth / 2f, sy - dotR * 2.2f, small * 0.7f, 0xFFFFD54F.toInt(), Paint.Align.CENTER)
            for (i in 0 until need) {
                val filled = i < streak
                Renderer.drawCircle(canvas, Vector2(startX + i * gap, sy), dotR, if (filled) 0xFFFFB300L else 0x55FFFFFFL)
            }
        }

        // ── Boss warning + HP in one panel ──────────────────────────
        if (entityManager.bossAlive) {
            val pulse = 0.65f + 0.35f * sin(t * 8f).toFloat()
            val warnW = screenWidth * 0.78f
            val warnH = big * 1.9f
            val warnY = screenHeight * 0.19f
            val warnRect = RectF(screenWidth / 2f - warnW / 2f, warnY - warnH / 2f, screenWidth / 2f + warnW / 2f, warnY + warnH / 2f)
            Renderer.drawGlassPanel(canvas, warnRect, 0xFFFF1744.toInt(), 16f, 0xEE4A0010.toInt(), 0xEE1A0008.toInt())
            Renderer.drawShadowText(
                canvas, "\u26A0 TITAN MISSILE INCOMING", screenWidth / 2f, warnRect.top + warnH * 0.4f,
                small * 0.95f, 0xFFFF5252.toInt(), Paint.Align.CENTER, (pulse * 255).toInt().coerceIn(0, 255)
            )
            val boss = entityManager.bosses.firstOrNull()
            if (boss != null && boss.alive) {
                val frac = (boss.hp.toFloat() / boss.maxHp.toFloat()).coerceIn(0f, 1f)
                val hp = RectF(warnRect.left + 16f, warnRect.bottom - warnH * 0.34f, warnRect.right - 16f, warnRect.bottom - warnH * 0.16f)
                Renderer.drawProgressPill(canvas, hp, frac, 0xFFFF1744.toInt())
            }
        }

        // ── Active Crosswind Warning Badge ──────────────────────────
        if (entityManager.activeWindForceX != 0f) {
            val pulse = 0.7f + 0.3f * sin(t * 10f).toFloat()
            val windW = screenWidth * 0.44f
            val windH = small * 2.1f
            val windY = screenHeight * 0.23f
            val windRect = RectF(screenWidth / 2f - windW / 2f, windY - windH / 2f, screenWidth / 2f + windW / 2f, windY + windH / 2f)
            Renderer.drawGlassPanel(canvas, windRect, 0xFF40C4FF.toInt(), windH / 2f, 0xCC002B40.toInt(), 0xCC00131F.toInt())
            val windLabel = if (entityManager.activeWindForceX > 0f) "WIND GUST  » »" else "« «  WIND GUST"
            Renderer.drawShadowText(
                canvas, windLabel, screenWidth / 2f, windY + small * 0.36f,
                small * 0.95f, 0xFF80D8FF.toInt(), Paint.Align.CENTER, (pulse * 255).toInt().coerceIn(130, 255)
            )
        }

        // ── Level Mission Intro Banner (first 3.2 seconds) ──────────
        if (effectiveLevelConfig != null && levelBannerTimer < 3.2f) {
            val cfg = effectiveLevelConfig
            val fadeIn = (levelBannerTimer / 0.35f).coerceIn(0f, 1f)
            val fadeOut = if (levelBannerTimer > 2.5f) 1f - ((levelBannerTimer - 2.5f) / 0.7f).coerceIn(0f, 1f) else 1f
            val alpha = (fadeIn * fadeOut * 255).toInt().coerceIn(0, 255)
            val slideY = (1f - fadeIn) * -36f

            val bw = screenWidth * 0.84f
            val bh = big * 2.55f
            val by = screenHeight * 0.25f + slideY
            val bannerRect = RectF(screenWidth / 2f - bw / 2f, by, screenWidth / 2f + bw / 2f, by + bh)

            canvas.saveLayerAlpha(bannerRect.left - 12f, bannerRect.top - 12f, bannerRect.right + 12f, bannerRect.bottom + 16f, alpha)
            Renderer.drawGlassPanel(canvas, bannerRect, uiAccent, hudCorner, 0xEE0C1628.toInt(), 0xEE050A14.toInt())
            val headerTag = "${cfg.biome.name}  •  ${cfg.archetype.badge}"
            Renderer.drawShadowText(
                canvas, headerTag,
                screenWidth / 2f, bannerRect.top + bh * 0.30f, small * 0.88f, uiAccent, Paint.Align.CENTER
            )
            Renderer.drawShadowText(
                canvas, cfg.title,
                screenWidth / 2f, bannerRect.top + bh * 0.60f, small * 1.12f, 0xFFFFFFFF.toInt(), Paint.Align.CENTER
            )
            Renderer.drawShadowText(
                canvas, cfg.archetype.tip,
                screenWidth / 2f, bannerRect.top + bh * 0.86f, small * 0.80f, 0xFFB0BEC5.toInt(), Paint.Align.CENTER
            )
            canvas.restore()
        }

        // ── Tutorial tooltip (first game only) ──────────────────────
        if (!GameData.tutorialShown && tutorialStep < tutorialMessages.size) {
            val msg = tutorialMessages[tutorialStep]
            val tipW = screenWidth * 0.84f
            val tipH = screenWidth * 0.11f
            val tipY = screenHeight * 0.88f
            val tip = RectF(screenWidth / 2f - tipW / 2f, tipY - tipH / 2f, screenWidth / 2f + tipW / 2f, tipY + tipH / 2f)
            val fadeIn = (tutorialTimer / 0.5f).coerceIn(0f, 1f)
            val fadeOut = if (tutorialTimer > 3.5f) 1f - ((tutorialTimer - 3.5f) / 0.5f).coerceIn(0f, 1f) else 1f
            val a = (fadeIn * fadeOut * 255).toInt().coerceIn(0, 255)
            canvas.saveLayerAlpha(tip.left - 10f, tip.top - 10f, tip.right + 10f, tip.bottom + 14f, a)
            Renderer.drawGlassPanel(canvas, tip, 0xFF00E5FF.toInt(), tipH / 2f)
            Renderer.drawShadowText(canvas, "\uD83D\uDCA1 $msg", screenWidth / 2f, tipY + screenWidth * 0.012f, screenWidth * 0.034f, 0xFFFFFFFF.toInt(), Paint.Align.CENTER)
            canvas.restore()
        }
    }

    // ── Pause overlay ─────────────────────────────────────────────────

    private fun renderPauseOverlay(canvas: Canvas) {
        canvas.drawRect(0f, 0f, screenWidth, screenHeight, overlayPaint)
        val cx = screenWidth / 2f

        val cardW = screenWidth * 0.8f
        val cardH = screenHeight * 0.34f
        val card = RectF(cx - cardW / 2f, screenHeight * 0.33f, cx + cardW / 2f, screenHeight * 0.33f + cardH)
        Renderer.drawGlassPanel(canvas, card, 0xFF00E5FF.toInt(), 28f)

        Renderer.drawShadowText(canvas, "PAUSED", cx, card.top + cardH * 0.24f, screenWidth * 0.095f, 0xFFFFFFFF.toInt(), Paint.Align.CENTER)
        Renderer.drawShadowText(
            canvas, "Score ${entityManager.score}  \u2022  \u2605 ${entityManager.starsCollected}",
            cx, card.top + cardH * 0.38f, screenWidth * 0.036f, 0xFF7FDBFF.toInt(), Paint.Align.CENTER
        )

        val btnW = cardW * 0.8f
        val btnH = cardH * 0.18f
        val resumeTop = card.top + cardH * 0.50f
        pauseResumeRect.set(cx - btnW / 2f, resumeTop, cx + btnW / 2f, resumeTop + btnH)
        Renderer.drawGlossyButton(canvas, pauseResumeRect, "\u25B6  RESUME", 0xFF00E676.toInt(), 0xFF06210F.toInt())
        val menuTop = resumeTop + btnH + cardH * 0.1f
        pauseMenuRect.set(cx - btnW / 2f, menuTop, cx + btnW / 2f, menuTop + btnH)
        Renderer.drawGlossyButton(canvas, pauseMenuRect, "MENU", 0xFF607D8B.toInt(), 0xFFFFFFFF.toInt())
    }
}
