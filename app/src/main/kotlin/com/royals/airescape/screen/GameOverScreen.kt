package com.royals.airescape.screen

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import com.royals.airescape.data.Constants
import com.royals.airescape.data.GameData
import com.royals.airescape.engine.GameSurfaceView
import com.royals.airescape.level.LevelManager
import com.royals.airescape.ui.ArcadeButtonState
import com.royals.airescape.ui.ConfettiSystem
import com.royals.airescape.ui.GameUIHelper
import com.royals.airescape.ui.UITheme
import kotlin.math.sin

/**
 * Play-Store-grade Game Over screen with dimmed backdrop, counting-up score,
 * celebratory confetti on New Best, and tactile 3D Play Again / Home buttons.
 */
class GameOverScreen(
    private val surfaceView: GameSurfaceView,
    private val score: Int,
    private val starsCollected: Int,
    private val survivalTime: Float
) : Screen {

    private var isNewHighScore = false
    private var scoreSubmitted = false
    private var screenWidth = 0f
    private var screenHeight = 0f
    private var layoutDone = false
    private var animTimer = 0f
    private var confettiTriggered = false

    private val retryButtonRect = RectF()
    private val menuButtonRect = RectF()
    private val retryBtnState = ArcadeButtonState()
    private val menuBtnState = ArcadeButtonState()
    private val confetti = ConfettiSystem()

    private val overlayPaint = Paint().apply {
        color = 0xDC08040C.toInt()
        style = Paint.Style.FILL
    }

    override fun onEnter() {
        submitScoreIfNeeded()
    }

    private fun submitScoreIfNeeded() {
        if (scoreSubmitted) return
        scoreSubmitted = true
        if (score > GameData.highScore) {
            GameData.highScore = score
            isNewHighScore = true
        }
        GameData.totalStars += starsCollected
        GameData.addCoins(starsCollected * Constants.COINS_PER_STAR)
    }

    private fun layoutIfNeeded() {
        val sw = GameSurfaceView.screenWidth.toFloat()
        val sh = GameSurfaceView.screenHeight.toFloat()
        if (sw <= 0f || sh <= 0f) return
        screenWidth = sw
        screenHeight = sh
        layoutDone = true
    }

    override fun update(dt: Float) {
        if (!layoutDone) layoutIfNeeded()
        animTimer += dt
        retryBtnState.update(dt)
        menuBtnState.update(dt)
        confetti.update(dt)
    }

    override fun render(canvas: Canvas) {
        if (!layoutDone) layoutIfNeeded()
        val sw = if (screenWidth > 0f) screenWidth else canvas.width.toFloat()
        val sh = if (screenHeight > 0f) screenHeight else canvas.height.toFloat()

        if (isNewHighScore && !confettiTriggered && sw > 0f) {
            confettiTriggered = true
            confetti.burst(sw * 0.5f, sh * 0.30f, 55)
        }

        canvas.drawRect(0f, 0f, sw, sh, overlayPaint)

        val safeTop = GameSurfaceView.safeInsetTop
        val safeBottom = GameSurfaceView.safeInsetBottom + GameSurfaceView.bannerHeight
        val usableH = (sh - safeTop - safeBottom).coerceAtLeast(sh * 0.70f)

        val cx = sw * 0.5f
        val cardW = sw * 0.88f
        val cardH = usableH * 0.72f
        val cardTop = safeTop + (usableH - cardH) * 0.5f
        val card = RectF(cx - cardW * 0.5f, cardTop, cx + cardW * 0.5f, cardTop + cardH)

        // 1. Premium 3D Card
        val accent = if (isNewHighScore) UITheme.GOLD else UITheme.RED
        GameUIHelper.drawPremiumCard(canvas, card, accent, 34f)

        // 2. Title
        val titleSize = (sw * 0.105f).coerceIn(48f, 96f)
        GameUIHelper.drawOutlinedText(canvas, "GAME OVER", cx, cardTop + cardH * 0.14f, titleSize, UITheme.RED, UITheme.OUTLINE_DARK)

        if (isNewHighScore) {
            val badgePulse = 1f + 0.06f * sin(animTimer * 6f)
            canvas.save()
            canvas.scale(badgePulse, badgePulse, cx, cardTop + cardH * 0.23f)
            GameUIHelper.drawOutlinedText(
                canvas, "\u2605 NEW HIGH SCORE! \u2605", cx, cardTop + cardH * 0.235f,
                (sw * 0.048f).coerceIn(26f, 48f), UITheme.GOLD, UITheme.OUTLINE_DARK
            )
            canvas.restore()
        }

        // 3. Counting-up Score & Run Stats
        val frac = (animTimer / 0.75f).coerceIn(0f, 1f)
        val shownScore = (score * frac).toInt()
        val shownCoins = (starsCollected * Constants.COINS_PER_STAR * frac).toInt()

        val statRect = RectF(card.left + cardW * 0.08f, cardTop + cardH * 0.29f, card.right - cardW * 0.08f, cardTop + cardH * 0.59f)
        GameUIHelper.drawPremiumCard(canvas, statRect, UITheme.CYAN, 22f, 0xCC0D1B35.toInt(), 0xCC071022.toInt())

        GameUIHelper.drawOutlinedText(
            canvas, "$shownScore", cx, statRect.top + statRect.height() * 0.38f,
            (sw * 0.12f).coerceIn(58f, 112f), UITheme.TEXT_WHITE, UITheme.OUTLINE_DARK
        )
        GameUIHelper.drawOutlinedText(
            canvas, "BEST: ${GameData.highScore}", cx, statRect.top + statRect.height() * 0.58f,
            (sw * 0.038f).coerceIn(22f, 38f), UITheme.GOLD, UITheme.OUTLINE_DARK, useDisplayFont = false
        )
        GameUIHelper.drawOutlinedText(
            canvas, "STARS: $starsCollected   \u2022   +$shownCoins \u20B9   \u2022   ${survivalTime.toInt()}s",
            cx, statRect.top + statRect.height() * 0.82f,
            (sw * 0.032f).coerceIn(18f, 32f), UITheme.CYAN, UITheme.OUTLINE_DARK, useDisplayFont = false
        )

        // 4. Prominent Tactile 3D Buttons
        val btnW = cardW * 0.84f
        val btnH = (cardH * 0.13f).coerceIn(82f, 134f)
        val retryTop = cardTop + cardH * 0.65f
        retryButtonRect.set(cx - btnW * 0.5f, retryTop, cx + btnW * 0.5f, retryTop + btnH)

        val menuTop = retryTop + btnH + cardH * 0.04f
        val menuH = (cardH * 0.105f).coerceIn(70f, 112f)
        menuButtonRect.set(cx - btnW * 0.5f, menuTop, cx + btnW * 0.5f, menuTop + menuH)

        val retryPulse = 1f + 0.022f * sin(animTimer * 4.5f)
        GameUIHelper.draw3DButton(canvas, retryButtonRect, "PLAY AGAIN", UITheme.BTN_PLAY_GREEN, retryBtnState, pulseScale = retryPulse)
        GameUIHelper.draw3DButton(canvas, menuButtonRect, "HOME", UITheme.BTN_SLATE, menuBtnState)

        confetti.render(canvas)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (retryBtnState.handleTouch(event, retryButtonRect)) {
            val lvl = if (GameData.isLevelMode) LevelManager.getLevel(GameData.selectedLevel) else null
            surfaceView.setScreen(GameScreen(surfaceView, lvl))
            return true
        }
        if (menuBtnState.handleTouch(event, menuButtonRect)) {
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
