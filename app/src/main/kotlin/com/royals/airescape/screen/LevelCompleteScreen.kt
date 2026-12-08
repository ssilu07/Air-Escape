package com.royals.airescape.screen

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import com.royals.airescape.data.Constants
import com.royals.airescape.data.GameData
import com.royals.airescape.engine.GameSurfaceView
import com.royals.airescape.engine.SoundManager
import com.royals.airescape.level.LevelConfig
import com.royals.airescape.level.LevelManager
import com.royals.airescape.ui.ArcadeButtonState
import com.royals.airescape.ui.ConfettiSystem
import com.royals.airescape.ui.GameUIHelper
import com.royals.airescape.ui.UITheme
import kotlin.math.sin

/**
 * Celebratory Play-Store-grade Victory screen with confetti burst, animated 1-3 star pop,
 * counting-up score & coins earned, and tactile 3D action buttons.
 */
class LevelCompleteScreen(
    private val surfaceView: GameSurfaceView,
    private val levelConfig: LevelConfig,
    private val starsCollected: Int,
    private val score: Int,
    private val flawless: Boolean,
    private val survivalTime: Float
) : Screen {

    private var screenWidth = 0f
    private var screenHeight = 0f
    private var animTimer = 0f
    private var confettiTriggered = false

    private val starsEarned: Int
    private val totalCoinsEarned: Int

    private val nextLevelButtonRect = RectF()
    private val replayButtonRect = RectF()
    private val mapButtonRect = RectF()

    private val nextBtnState = ArcadeButtonState()
    private val replayBtnState = ArcadeButtonState()
    private val mapBtnState = ArcadeButtonState()
    private val confetti = ConfettiSystem()

    private val overlayPaint = Paint().apply {
        color = 0xDD060B18.toInt()
        style = Paint.Style.FILL
    }

    init {
        var s = 1
        if (starsCollected >= (levelConfig.targetStars * 0.5f).toInt()) s++
        if (flawless || starsCollected >= levelConfig.targetStars) s++
        starsEarned = s.coerceIn(1, 3)

        totalCoinsEarned = levelConfig.rewardCoins + starsCollected * Constants.COINS_PER_STAR

        GameData.setLevelStars(levelConfig.levelNumber, starsEarned)
        GameData.setLevelHighScore(levelConfig.levelNumber, score)
        GameData.highestLevelUnlocked = (levelConfig.levelNumber + 1).coerceAtMost(LevelManager.TOTAL_LEVELS)
        GameData.totalStars += starsCollected
        GameData.addCoins(totalCoinsEarned)

        SoundManager.playPowerUp()
    }

    override fun update(dt: Float) {
        animTimer += dt
        nextBtnState.update(dt)
        replayBtnState.update(dt)
        mapBtnState.update(dt)
        confetti.update(dt)
    }

    override fun render(canvas: Canvas) {
        if (screenWidth <= 0f || screenHeight <= 0f) {
            val sw = GameSurfaceView.screenWidth.toFloat()
            val sh = GameSurfaceView.screenHeight.toFloat()
            screenWidth = if (sw > 0f) sw else canvas.width.toFloat()
            screenHeight = if (sh > 0f) sh else canvas.height.toFloat()
        }

        if (!confettiTriggered && screenWidth > 0f) {
            confettiTriggered = true
            confetti.burst(screenWidth * 0.5f, screenHeight * 0.28f, 65)
        }

        canvas.drawRect(0f, 0f, screenWidth, screenHeight, overlayPaint)

        val safeTop = GameSurfaceView.safeInsetTop
        val safeBottom = GameSurfaceView.safeInsetBottom + GameSurfaceView.bannerHeight
        val usableH = (screenHeight - safeTop - safeBottom).coerceAtLeast(screenHeight * 0.70f)

        val cx = screenWidth * 0.5f
        val cardW = screenWidth * 0.88f
        val cardH = usableH * 0.78f
        val cardTop = safeTop + (usableH - cardH) * 0.5f
        val card = RectF(cx - cardW * 0.5f, cardTop, cx + cardW * 0.5f, cardTop + cardH)

        // 1. Premium 3D Victory Card
        GameUIHelper.drawPremiumCard(canvas, card, UITheme.GREEN, 34f)

        // 2. Victory Header Ribbon
        val titleSize = (screenWidth * 0.088f).coerceIn(42f, 84f)
        GameUIHelper.drawOutlinedText(canvas, "MISSION COMPLETE!", cx, cardTop + cardH * 0.12f, titleSize, UITheme.GREEN, UITheme.OUTLINE_DARK)
        GameUIHelper.drawOutlinedText(
            canvas, levelConfig.title, cx, cardTop + cardH * 0.185f,
            (screenWidth * 0.036f).coerceIn(22f, 36f), UITheme.CYAN, UITheme.OUTLINE_DARK, useDisplayFont = false
        )

        // 3. Animated 3-Star Rating Pop-In
        val starY = cardTop + cardH * 0.32f
        val starSpacing = cardW * 0.25f
        val baseStarR = (screenWidth * 0.072f).coerceIn(36f, 68f)
        for (i in 0 until 3) {
            val sx = cx + (i - 1) * starSpacing
            val sy = if (i == 1) starY - 18f else starY
            val earned = (i + 1) <= starsEarned
            val delay = i * 0.18f
            val t = ((animTimer - delay) / 0.28f).coerceIn(0f, 1f)
            val pop = if (earned) (0.4f + 0.6f * t + sin(t * Math.PI).toFloat() * 0.22f) else 0.85f
            canvas.save()
            canvas.scale(pop, pop, sx, sy)
            GameUIHelper.drawStarIcon(canvas, sx, sy, if (i == 1) baseStarR * 1.15f else baseStarR, earned && t > 0.05f)
            canvas.restore()
        }

        // 4. Counting-Up Stats Box
        val countFrac = (animTimer / 0.85f).coerceIn(0f, 1f)
        val shownScore = (score * countFrac).toInt()
        val shownCoins = (totalCoinsEarned * countFrac).toInt()

        val statRect = RectF(card.left + cardW * 0.07f, cardTop + cardH * 0.44f, card.right - cardW * 0.07f, cardTop + cardH * 0.63f)
        GameUIHelper.drawPremiumCard(canvas, statRect, UITheme.GOLD, 22f, 0xCC0D1B35.toInt(), 0xCC071022.toInt())

        val rowSize = (screenWidth * 0.044f).coerceIn(24f, 44f)
        GameUIHelper.drawOutlinedText(canvas, "SCORE:  $shownScore", cx, statRect.top + statRect.height() * 0.34f, rowSize, UITheme.TEXT_WHITE, UITheme.OUTLINE_DARK)
        GameUIHelper.drawOutlinedText(canvas, "COINS EARNED:  +$shownCoins \u20B9", cx, statRect.top + statRect.height() * 0.66f, rowSize * 0.88f, UITheme.GOLD, UITheme.OUTLINE_DARK)
        val bonusText = if (flawless) "FLAWLESS FLIGHT BONUS!" else "TIME: ${survivalTime.toInt()}s  \u2022  STARS: $starsCollected"
        GameUIHelper.drawOutlinedText(canvas, bonusText, cx, statRect.top + statRect.height() * 0.90f, (screenWidth * 0.030f).coerceIn(18f, 30f), UITheme.CYAN, UITheme.OUTLINE_DARK, useDisplayFont = false)

        // 5. Tactile 3D Buttons
        val btnW = cardW * 0.84f
        val btnH = (cardH * 0.115f).coerceIn(76f, 126f)
        val nextTop = cardTop + cardH * 0.68f
        nextLevelButtonRect.set(cx - btnW * 0.5f, nextTop, cx + btnW * 0.5f, nextTop + btnH)

        val subTop = nextTop + btnH + cardH * 0.035f
        val subGap = cardW * 0.04f
        val halfBtnW = (btnW - subGap) * 0.5f
        val subH = (cardH * 0.095f).coerceIn(66f, 108f)
        replayButtonRect.set(cx - btnW * 0.5f, subTop, cx - btnW * 0.5f + halfBtnW, subTop + subH)
        mapButtonRect.set(cx - btnW * 0.5f + halfBtnW + subGap, subTop, cx + btnW * 0.5f, subTop + subH)

        val nextPulse = 1f + 0.022f * sin(animTimer * 4.5f)
        val hasNext = levelConfig.levelNumber < LevelManager.TOTAL_LEVELS
        GameUIHelper.draw3DButton(
            canvas, nextLevelButtonRect,
            if (hasNext) "NEXT LEVEL" else "ALL COMPLETE!",
            UITheme.BTN_PLAY_GREEN, nextBtnState, pulseScale = nextPulse
        )
        GameUIHelper.draw3DButton(canvas, replayButtonRect, "REPLAY", UITheme.BTN_CYAN, replayBtnState)
        GameUIHelper.draw3DButton(canvas, mapButtonRect, "HOME", UITheme.BTN_SLATE, mapBtnState)

        // 6. Confetti over card
        confetti.render(canvas)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (nextBtnState.handleTouch(event, nextLevelButtonRect)) {
            val nextLvl = (levelConfig.levelNumber + 1).coerceAtMost(LevelManager.TOTAL_LEVELS)
            GameData.selectedLevel = nextLvl
            surfaceView.setScreen(GameScreen(surfaceView, LevelManager.getLevel(nextLvl)))
            return true
        }
        if (replayBtnState.handleTouch(event, replayButtonRect)) {
            surfaceView.setScreen(GameScreen(surfaceView, levelConfig))
            return true
        }
        if (mapBtnState.handleTouch(event, mapButtonRect)) {
            surfaceView.setScreen(MenuScreen(surfaceView))
            return true
        }
        return event.actionMasked == MotionEvent.ACTION_DOWN
    }

    override fun onBackPressed(): Boolean {
        surfaceView.setScreen(MenuScreen(surfaceView))
        return true
    }
}
