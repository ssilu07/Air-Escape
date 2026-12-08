package com.royals.airescape.screen

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import androidx.core.content.ContextCompat
import com.royals.airescape.ads.AdManager
import com.royals.airescape.data.GameData
import com.royals.airescape.data.PlaneConfig
import com.royals.airescape.data.ThemeConfig
import com.royals.airescape.engine.GameSurfaceView
import com.royals.airescape.engine.PlayGamesManager
import com.royals.airescape.engine.Renderer
import com.royals.airescape.ui.GameUI
import com.royals.airescape.util.Vector2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Decluttered 3D Arcade Main Menu powered by [GameUI].
 * - Top row: Coin pill + Star pill + compact round Settings icon button
 * - Center: Animated floating Hero Plane + bold 3D outlined "AIR ESCAPE" logo + Normal/Hard pill switch
 * - Bottom: ONE huge pulsing 3D PLAY button + neat 5-icon bottom dock (Planes, Themes, Wallet, Guide, Ranks)
 */
class MenuScreen(private val surfaceView: GameSurfaceView) : Screen {

    // ── Interactive Rects ────────────────────────────────────────────
    private val coinsPillRect = RectF()
    private val starsPillRect = RectF()
    private val settingsIconRect = RectF()

    private val normalPillRect = RectF()
    private val hardPillRect = RectF()
    private val playButtonRect = RectF()

    private val planesDockRect = RectF()
    private val themesDockRect = RectF()
    private val walletDockRect = RectF()
    private val guideDockRect = RectF()
    private val ranksDockRect = RectF()

    // ── Active Pressed Target for Tactile Compression ────────────────
    private var pressedTarget: RectF? = null

    private var screenWidth = 0f
    private var screenHeight = 0f
    private var layoutDone = false
    private var animTimer = 0f
    private var heroBitmap: Bitmap? = null

    private data class BgMissile(var pos: Vector2, var vel: Vector2, var angle: Float, var alpha: Int)
    private val bgMissiles = mutableListOf<BgMissile>()
    private var bgSpawnTimer = 0f
    private val trailPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = 0x55FFFFFF
    }

    override fun onEnter() {
        AdManager.showBanner()
        loadHeroPlaneBitmap()
    }

    override fun onExit() {
        AdManager.hideBanner()
    }

    private fun loadHeroPlaneBitmap() {
        val cfg = PlaneConfig.PLANES.firstOrNull { it.id == GameData.selectedPlane } ?: PlaneConfig.PLANES[0]
        try {
            val drawable = ContextCompat.getDrawable(surfaceView.context, cfg.drawableRes) ?: return
            val sz = 176
            val bmp = Bitmap.createBitmap(sz, sz, Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)
            drawable.setBounds(0, 0, sz, sz)
            drawable.draw(c)
            heroBitmap = bmp
        } catch (_: Exception) {
            heroBitmap = null
        }
    }

    private fun layoutIfNeeded() {
        val sw = GameSurfaceView.screenWidth.toFloat()
        val sh = GameSurfaceView.screenHeight.toFloat()
        if (sw <= 0f || sh <= 0f) return

        screenWidth = sw
        screenHeight = sh

        val safeTop = GameSurfaceView.safeInsetTop
        val safeBottom = GameSurfaceView.safeInsetBottom + GameSurfaceView.bannerHeight
        val usableH = (sh - safeTop - safeBottom).coerceAtLeast(sh * 0.70f)
        val pad = sw * 0.04f

        // 1. Top row: Coin pill + Star pill + round Settings icon
        val topH = (usableH * 0.052f).coerceIn(56f, 84f)
        val topY = safeTop + usableH * 0.015f
        val settingsSize = topH
        settingsIconRect.set(sw - pad - settingsSize, topY, sw - pad, topY + settingsSize)

        val pillGap = sw * 0.025f
        val availPillW = (sw - pad * 2f - settingsSize - pillGap * 2f) * 0.5f
        coinsPillRect.set(pad, topY, pad + availPillW, topY + topH)
        starsPillRect.set(pad + availPillW + pillGap, topY, pad + availPillW * 2f + pillGap, topY + topH)

        // 2. Normal / Hard pill switch (below floating hero plane)
        val switchW = sw * 0.68f
        val switchH = (usableH * 0.056f).coerceIn(60f, 88f)
        val switchGap = sw * 0.03f
        val halfSwitchW = (switchW - switchGap) * 0.5f
        val switchLeft = (sw - switchW) * 0.5f
        val switchTop = safeTop + usableH * 0.535f
        normalPillRect.set(switchLeft, switchTop, switchLeft + halfSwitchW, switchTop + switchH)
        hardPillRect.set(switchLeft + halfSwitchW + switchGap, switchTop, switchLeft + switchW, switchTop + switchH)

        // 3. ONE huge pulsing 3D PLAY button
        val playW = sw * 0.82f
        val playH = (usableH * 0.125f).coerceIn(116f, 180f)
        val playTop = switchTop + switchH + usableH * 0.038f
        playButtonRect.set((sw - playW) * 0.5f, playTop, (sw + playW) * 0.5f, playTop + playH)

        // 4. Neat 5-icon bottom dock (Planes, Themes, Wallet, Guide, Leaderboard)
        val dockCount = 5
        val dockGap = sw * 0.022f
        val dockW = sw * 0.92f
        val itemW = (dockW - dockGap * (dockCount - 1)) / dockCount
        val itemH = (usableH * 0.105f).coerceIn(88f, 134f)
        val dockStartX = (sw - dockW) * 0.5f
        val dockTop = playTop + playH + usableH * 0.055f

        val dockRects = listOf(planesDockRect, themesDockRect, walletDockRect, guideDockRect, ranksDockRect)
        for (i in dockRects.indices) {
            val left = dockStartX + i * (itemW + dockGap)
            dockRects[i].set(left, dockTop, left + itemW, dockTop + itemH)
        }

        layoutDone = true
    }

    override fun update(dt: Float) {
        if (!layoutDone) layoutIfNeeded()
        animTimer += dt

        bgSpawnTimer -= dt
        if (bgSpawnTimer <= 0f && screenWidth > 0f) {
            bgSpawnTimer = Random.nextFloat() * 1.1f + 0.7f
            if (bgMissiles.size < 10) spawnBgMissile()
        }

        val iter = bgMissiles.iterator()
        while (iter.hasNext()) {
            val m = iter.next()
            m.pos = m.pos + m.vel * dt
            if (m.pos.x < -120f || m.pos.x > screenWidth + 120f ||
                m.pos.y < -120f || m.pos.y > screenHeight + 120f
            ) {
                iter.remove()
            }
        }
    }

    private fun spawnBgMissile() {
        val fromLeft = Random.nextBoolean()
        val startX = if (fromLeft) -40f else screenWidth + 40f
        val startY = Random.nextFloat() * screenHeight * 0.72f + screenHeight * 0.08f
        val speed = Random.nextFloat() * 140f + 120f
        val angle = if (fromLeft) (Random.nextFloat() - 0.5f) * 0.45f else Math.PI.toFloat() + (Random.nextFloat() - 0.5f) * 0.45f
        bgMissiles.add(BgMissile(Vector2(startX, startY), Vector2(cos(angle) * speed, sin(angle) * speed), angle, 95))
    }

    override fun render(canvas: Canvas) {
        if (!layoutDone) layoutIfNeeded()
        val sw = if (screenWidth > 0f) screenWidth else canvas.width.toFloat()
        val sh = if (screenHeight > 0f) screenHeight else canvas.height.toFloat()

        // 1. Rich 3-stop Atmospheric Sky + Parallax Clouds/Stars
        val theme = ThemeConfig.THEMES.firstOrNull { it.id == GameData.selectedTheme } ?: ThemeConfig.THEMES[0]
        Renderer.drawAtmosphericSky(canvas, sw, sh, theme, animTimer)

        // Ambient flying missiles
        for (m in bgMissiles) {
            val back = Vector2(cos(m.angle), sin(m.angle))
            for (t in 1..4) {
                val tp = m.pos - back * (t * 14f)
                trailPaint.alpha = (m.alpha * (1f - t / 5f)).toInt().coerceIn(0, 140)
                canvas.drawCircle(tp.x, tp.y, 4.5f - t * 0.7f, trailPaint)
            }
            Renderer.drawTriangle(canvas, m.pos, m.angle, 14f, 24f, 0x77FF5252)
        }

        val safeTop = GameSurfaceView.safeInsetTop
        val usableH = (sh - safeTop - GameSurfaceView.safeInsetBottom - GameSurfaceView.bannerHeight).coerceAtLeast(sh * 0.70f)

        // 2. Top row: Coin Pill + Star Pill + Settings Icon
        GameUI.drawTopPill(canvas, coinsPillRect, "\u20B9", "${GameData.totalCoins}", 0xFFFFD700.toInt(), 0xFFB45309.toInt())
        GameUI.drawTopPill(canvas, starsPillRect, "\u2605", "${GameData.totalStars}", 0xFF00E5FF.toInt(), 0xFF0284C7.toInt())
        GameUI.drawArcadeButton(
            canvas, settingsIconRect, "\u2699",
            topColor = 0xFF475569.toInt(), bottomColor = 0xFF1E293B.toInt(), lipColor = 0xFF0F172A.toInt(),
            isPressed = pressedTarget === settingsIconRect, cornerRadius = settingsIconRect.height() / 2f, lipHeight = 6f
        )

        // 3. Center: Bold 3D Outlined "AIR ESCAPE" Title
        val logoY = safeTop + usableH * 0.19f + sin(animTimer * 2.4f) * 5f
        val logoSize = (sw * 0.145f).coerceIn(66f, 132f)
        GameUI.drawArcadeText(canvas, "AIR ESCAPE", sw * 0.5f, logoY, logoSize, 0xFFFFFFFF.toInt(), GameUI.OUTLINE_DARK)
        GameUI.drawArcadeText(
            canvas, "BEST SCORE: ${GameData.highScore}",
            sw * 0.5f, logoY + logoSize * 0.42f, (sw * 0.036f).coerceIn(22f, 36f),
            0xFFFFD700.toInt(), GameUI.OUTLINE_DARK
        )

        // 4. Center: Animated Floating Hero Plane
        val heroX = sw * 0.5f + sin(animTimer * 1.6f) * 24f
        val heroY = safeTop + usableH * 0.39f + cos(animTimer * 2.4f) * 14f
        val tilt = sin(animTimer * 1.6f) * 10f
        Renderer.drawExhaustFlame(
            canvas, Vector2(heroX, heroY + 60f), (-Math.PI / 2.0).toFloat(),
            52f + sin(animTimer * 22f) * 10f, 26f, isBoost = true
        )
        val bmp = heroBitmap
        if (bmp != null) {
            canvas.save()
            canvas.translate(heroX, heroY)
            canvas.rotate(tilt)
            canvas.drawBitmap(bmp, null, RectF(-82f, -82f, 82f, 82f), null)
            canvas.restore()
        } else {
            Renderer.drawPlane(canvas, Vector2(heroX, heroY), (-Math.PI / 2.0).toFloat(), 60f, 0xFF00E676, 1)
        }

        // 5. Normal / Hard Pill Switch
        val isHard = GameData.hardMode
        GameUI.drawArcadeButton(
            canvas, normalPillRect, "NORMAL",
            topColor = if (!isHard) 0xFF38E8FF.toInt() else 0xFF33496B.toInt(),
            bottomColor = if (!isHard) 0xFF0091EA.toInt() else 0xFF1B2942.toInt(),
            lipColor = if (!isHard) 0xFF004F8A.toInt() else 0xFF0D1626.toInt(),
            isPressed = pressedTarget === normalPillRect, cornerRadius = normalPillRect.height() / 2f, lipHeight = 7f
        )
        GameUI.drawArcadeButton(
            canvas, hardPillRect, "HARD",
            topColor = if (isHard) 0xFFFF5E78.toInt() else 0xFF33496B.toInt(),
            bottomColor = if (isHard) 0xFFE5002B.toInt() else 0xFF1B2942.toInt(),
            lipColor = if (isHard) 0xFF8C001A.toInt() else 0xFF0D1626.toInt(),
            isPressed = pressedTarget === hardPillRect, cornerRadius = hardPillRect.height() / 2f, lipHeight = 7f
        )

        // 6. ONE Huge Pulsing 3D PLAY Button
        val pulse = 1f + 0.028f * sin(animTimer * 4.8f)
        val sub = if (GameData.isLevelMode) "LEVEL ${GameData.selectedLevel}  \u2022  TAP TO FLY" else "ENDLESS FLIGHT"
        GameUI.drawArcadeButton(
            canvas, playButtonRect, "PLAY",
            topColor = 0xFF34F585.toInt(), bottomColor = 0xFF00B84F.toInt(), lipColor = 0xFF006B2E.toInt(),
            isPressed = pressedTarget === playButtonRect, borderColor = 0xFF063B1B.toInt(),
            cornerRadius = 34f, lipHeight = 14f, pulseScale = pulse, subtitle = sub
        )

        // 7. Neat 5-Icon Bottom Dock (Planes, Themes, Wallet, Guide, Leaderboard)
        GameUI.drawDockIcon(canvas, planesDockRect, "\u2708", "PLANES", 0xFF38E8FF.toInt(), 0xFF0091EA.toInt(), 0xFF004F8A.toInt(), pressedTarget === planesDockRect)
        GameUI.drawDockIcon(canvas, themesDockRect, "\u2600", "THEMES", 0xFFB388FF.toInt(), 0xFF651FFF.toInt(), 0xFF3B0CA3.toInt(), pressedTarget === themesDockRect)
        GameUI.drawDockIcon(canvas, walletDockRect, "\u20B9", "WALLET", 0xFFFFE55C.toInt(), 0xFFFFA800.toInt(), 0xFFB36200.toInt(), pressedTarget === walletDockRect)
        GameUI.drawDockIcon(canvas, guideDockRect, "\uD83D\uDE80", "GUIDE", 0xFFFF5E78.toInt(), 0xFFE5002B.toInt(), 0xFF8C001A.toInt(), pressedTarget === guideDockRect)
        GameUI.drawDockIcon(canvas, ranksDockRect, "\uD83C\uDFC6", "RANKS", 0xFF34F585.toInt(), 0xFF00B84F.toInt(), 0xFF006B2E.toInt(), pressedTarget === ranksDockRect)
    }

    private fun hitTarget(x: Float, y: Float): RectF? {
        val candidates = listOf(
            playButtonRect, normalPillRect, hardPillRect, settingsIconRect,
            planesDockRect, themesDockRect, walletDockRect, guideDockRect, ranksDockRect
        )
        return candidates.firstOrNull { it.contains(x, y) }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!layoutDone) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                pressedTarget = hitTarget(event.x, event.y)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (pressedTarget != null && !pressedTarget!!.contains(event.x, event.y)) {
                    pressedTarget = null
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                val target = pressedTarget
                pressedTarget = null
                if (target != null && target.contains(event.x, event.y)) {
                    when (target) {
                        playButtonRect -> {
                            if (GameData.isLevelMode) surfaceView.setScreen(LevelSelectScreen(surfaceView))
                            else surfaceView.setScreen(GameScreen(surfaceView, null))
                        }
                        normalPillRect -> GameData.hardMode = false
                        hardPillRect -> GameData.hardMode = true
                        settingsIconRect -> surfaceView.setScreen(SettingsScreen(surfaceView))
                        planesDockRect -> surfaceView.setScreen(PlaneSelectScreen(surfaceView))
                        themesDockRect -> surfaceView.setScreen(ThemeSelectScreen(surfaceView))
                        walletDockRect -> surfaceView.setScreen(WalletScreen(surfaceView))
                        guideDockRect -> surfaceView.setScreen(MissileInfoScreen(surfaceView))
                        ranksDockRect -> PlayGamesManager.showLeaderboard()
                    }
                }
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                pressedTarget = null
                return true
            }
        }
        return false
    }
}
