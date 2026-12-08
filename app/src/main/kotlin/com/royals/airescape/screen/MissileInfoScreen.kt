package com.royals.airescape.screen

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.MotionEvent
import com.royals.airescape.ads.AdManager
import com.royals.airescape.data.Constants
import com.royals.airescape.engine.GameSurfaceView
import com.royals.airescape.engine.Renderer
import kotlin.math.abs

class MissileInfoScreen(private val surfaceView: GameSurfaceView) : Screen {

    data class MissileInfo(
        val name: String,
        val color: Long,
        val symbol: String,
        val tagline: String,
        val details: List<String>
    )

    private val missiles: List<MissileInfo> = listOf(
        MissileInfo(
            "HOMING", 0xFFFF1744, "H",
            "Tracks your plane steadily",
            listOf("Steers toward your plane", "Ramps up speed over time", "Guide them into collisions!")
        ),
        MissileInfo(
            "STRAIGHT", 0xFFFF9100, "S",
            "High-speed rocket",
            listOf("Moves at ultra-fast speeds", "Cannot steer or change direction", "Dodge quickly as it launches!")
        ),
        MissileInfo(
            "BOUNCING", 0xFFFFEA00, "B",
            "Edge ricochet missile",
            listOf("Bounces off screen edges", "Retains speed on each bounce", "Creates chaotic criss-cross patterns")
        ),
        MissileInfo(
            "CLUSTER", 0xFFAA00FF, "C",
            "Splits on destruction",
            listOf("Normal tracking behavior", "Splits into 3 mini missiles on death", "Clear out immediately after impact!")
        ),
        MissileInfo(
            "STEALTH", 0xFF00E5FF, "T",
            "Invisibility cloak",
            listOf("Periodically vanishes from sight", "Still continues tracking your plane", "Predict its path while hidden")
        ),
        MissileInfo(
            "BOSS", 0xFFD50000, "★",
            "Giant titan missile",
            listOf("Takes 5 hits to destroy", "Displays live health bar", "Gives +200 bonus score on defeat")
        )
    )

    private var screenWidth = 0f
    private var screenHeight = 0f
    private var layoutDone = false

    private val backButtonRect = RectF()
    private val cardRects = Array(missiles.size) { RectF() }

    private var scrollOffset = 0f
    private var totalContentHeight = 0f
    private var lastTouchY = 0f
    private var isDragging = false

    private var cardPadding = 0f
    private var cardW = 0f
    private var cardH = 0f
    private var cardGap = 0f
    private var topMargin = 0f

    private val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        isFakeBoldText = true
        textAlign = Paint.Align.CENTER
    }

    private val cardBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF1E1E2E.toInt()
        style = Paint.Style.FILL
    }

    private val namePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        isFakeBoldText = true
    }

    private val taglinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFBBBBBB.toInt()
    }

    private val detailPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF888888.toInt()
    }

    private val symbolPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        isFakeBoldText = true
        textAlign = Paint.Align.CENTER
    }

    private val missilePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val missilePath = Path()

    override fun onEnter() {
        AdManager.showBanner()
    }

    override fun onExit() {
        AdManager.hideBanner()
    }

    override fun onBackPressed(): Boolean {
        surfaceView.setScreen(MenuScreen(surfaceView))
        return true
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

        val padding = sw * 0.04f
        val backBtnW = sw * 0.22f
        val backBtnH = (usableH * 0.052f).coerceIn(70f, 130f)
        val topY = safeTop + usableH * 0.015f
        backButtonRect.set(padding, topY, padding + backBtnW, topY + backBtnH)

        cardPadding = padding
        cardW = sw - padding * 2f
        cardH = usableH * 0.16f
        cardGap = usableH * 0.018f
        topMargin = topY + backBtnH + usableH * 0.035f

        totalContentHeight = topMargin + missiles.size * (cardH + cardGap) + safeBottom

        updateCardPositions()
        layoutDone = true
    }

    private fun updateCardPositions() {
        for (i in missiles.indices) {
            val top = topMargin + scrollOffset + i * (cardH + cardGap)
            cardRects[i].set(cardPadding, top, cardPadding + cardW, top + cardH)
        }
    }

    override fun update(dt: Float) {
        if (!layoutDone) layoutIfNeeded()
    }

    override fun render(canvas: Canvas) {
        if (!layoutDone) return

        val bgTheme = com.royals.airescape.data.ThemeConfig.THEMES.firstOrNull { it.id == com.royals.airescape.data.GameData.selectedTheme }
            ?: com.royals.airescape.data.ThemeConfig.THEMES[0]
        com.royals.airescape.ui.GameUIHelper.drawAtmosphericSky(canvas, screenWidth, screenHeight, bgTheme, 0f)

        // Render cards
        for (i in missiles.indices) {
            val rect = cardRects[i]
            if (rect.bottom >= topMargin && rect.top <= screenHeight) {
                drawMissileCard(canvas, rect, missiles[i])
            }
        }

        // Sticky top header card
        val headerRect = RectF(0f, 0f, screenWidth, topMargin - 10f)
        com.royals.airescape.ui.GameUIHelper.drawPremiumCard(canvas, headerRect, com.royals.airescape.ui.UITheme.CYAN, 0f)

        // Back button & Outlined Title
        com.royals.airescape.ui.GameUIHelper.draw3DButton(canvas, backButtonRect, "BACK", com.royals.airescape.ui.UITheme.BTN_SLATE)
        com.royals.airescape.ui.GameUIHelper.drawOutlinedText(
            canvas, "MISSILE GUIDE", screenWidth / 2f, backButtonRect.centerY() + screenWidth * 0.020f,
            (screenWidth * 0.058f).coerceIn(32f, 56f),
            com.royals.airescape.ui.UITheme.TEXT_WHITE, com.royals.airescape.ui.UITheme.OUTLINE_DARK
        )
    }

    private fun drawMissileCard(canvas: Canvas, rect: RectF, info: MissileInfo) {
        // 3D Aviation Card with threat color accent
        com.royals.airescape.ui.GameUIHelper.drawPremiumCard(canvas, rect, info.color.toInt(), 22f)

        // Missile Icon
        val iconCx = rect.left + rect.height() * 0.42f
        val iconCy = rect.centerY()
        drawMissileIcon(canvas, iconCx, iconCy, rect.height() * 0.25f, info.color)

        // Outlined Name
        val textLeft = rect.left + rect.height() * 0.85f
        com.royals.airescape.ui.GameUIHelper.drawOutlinedText(
            canvas, info.name, textLeft, rect.top + rect.height() * 0.34f,
            (rect.height() * 0.22f).coerceIn(26f, 44f),
            info.color.toInt(), com.royals.airescape.ui.UITheme.OUTLINE_DARK, Paint.Align.LEFT
        )

        // Tagline
        com.royals.airescape.ui.GameUIHelper.drawOutlinedText(
            canvas, info.tagline, textLeft, rect.top + rect.height() * 0.56f,
            (rect.height() * 0.14f).coerceIn(18f, 30f),
            com.royals.airescape.ui.UITheme.TEXT_WHITE, com.royals.airescape.ui.UITheme.OUTLINE_DARK,
            Paint.Align.LEFT, useDisplayFont = false, outlineWidth = 3f
        )

        // Bullets / Details
        val bulletText = info.details.joinToString("  \u2022  ")
        com.royals.airescape.ui.GameUIHelper.drawOutlinedText(
            canvas, bulletText, textLeft, rect.top + rect.height() * 0.80f,
            (rect.height() * 0.115f).coerceIn(15f, 24f),
            com.royals.airescape.ui.UITheme.TEXT_MUTED, com.royals.airescape.ui.UITheme.OUTLINE_DARK,
            Paint.Align.LEFT, useDisplayFont = false, outlineWidth = 2.5f
        )
    }

    private fun drawMissileIcon(canvas: Canvas, cx: Float, cy: Float, size: Float, color: Long) {
        missilePaint.color = color.toInt()
        missilePath.reset()
        missilePath.moveTo(cx + size, cy)
        missilePath.lineTo(cx - size * 0.7f, cy - size * 0.6f)
        missilePath.lineTo(cx - size * 0.7f, cy + size * 0.6f)
        missilePath.close()
        canvas.drawPath(missilePath, missilePaint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!layoutDone) return true
        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                lastTouchY = event.y
                isDragging = false
                if (backButtonRect.contains(event.x, event.y)) {
                    surfaceView.setScreen(MenuScreen(surfaceView))
                    return true
                }
            }
            MotionEvent.ACTION_MOVE -> {
                val dy = event.y - lastTouchY
                if (abs(dy) > 10f) {
                    isDragging = true
                }
                if (isDragging) {
                    scrollOffset += dy
                    val minScroll = -(totalContentHeight - screenHeight).coerceAtLeast(0f)
                    scrollOffset = scrollOffset.coerceIn(minScroll, 0f)
                    lastTouchY = event.y
                    updateCardPositions()
                }
            }
        }
        return true
    }
}
