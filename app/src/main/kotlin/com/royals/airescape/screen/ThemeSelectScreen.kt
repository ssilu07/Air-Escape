package com.royals.airescape.screen

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import com.royals.airescape.ads.AdManager
import com.royals.airescape.data.Constants
import com.royals.airescape.data.GameData
import com.royals.airescape.data.ThemeConfig
import com.royals.airescape.engine.GameSurfaceView
import com.royals.airescape.engine.Renderer

class ThemeSelectScreen(private val surfaceView: GameSurfaceView) : Screen {

    private val themes: List<ThemeConfig> = ThemeConfig.THEMES
    private var screenWidth = 0f
    private var screenHeight = 0f
    private var layoutDone = false

    private val cardRects = Array(themes.size) { RectF() }
    private val backButtonRect = RectF()

    private val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        isFakeBoldText = true
        textAlign = Paint.Align.CENTER
    }

    private val cardBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val cardBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3f
    }

    private val lockedOverlayPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x88000000.toInt()
        style = Paint.Style.FILL
    }

    private val namePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        isFakeBoldText = true
        textAlign = Paint.Align.CENTER
    }

    private val costPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Constants.STAR_COLOR.toInt()
        isFakeBoldText = true
        textAlign = Paint.Align.CENTER
    }

    private val selectedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF00E676.toInt()
        isFakeBoldText = true
        textAlign = Paint.Align.CENTER
    }

    private val detailPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFCCCCCC.toInt()
        textAlign = Paint.Align.CENTER
    }

    private val starsHudPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Constants.STAR_COLOR.toInt()
        isFakeBoldText = true
        textAlign = Paint.Align.RIGHT
    }

    private val skyPreviewPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val cloudPreviewPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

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

        // 2 columns x 3 rows grid
        val gridTop = topY + backBtnH + usableH * 0.035f
        val cols = 2
        val rows = 3
        val colGap = sw * 0.04f
        val rowGap = usableH * 0.02f
        val cardW = (sw - padding * 2f - colGap) / cols
        val cardH = (usableH * 0.78f - rowGap * 2f) / rows

        for (i in themes.indices) {
            val c = i % cols
            val r = i / cols
            val left = padding + c * (cardW + colGap)
            val top = gridTop + r * (cardH + rowGap)
            cardRects[i].set(left, top, left + cardW, top + cardH)
        }

        layoutDone = true
    }

    override fun update(dt: Float) {
        if (!layoutDone) layoutIfNeeded()
    }

    override fun render(canvas: Canvas) {
        if (!layoutDone) return

        val activeTheme = themes.firstOrNull { it.id == GameData.selectedTheme } ?: themes[0]
        com.royals.airescape.ui.GameUIHelper.drawAtmosphericSky(canvas, screenWidth, screenHeight, activeTheme, 0f)
        val padding = screenWidth * 0.04f

        // Back button
        com.royals.airescape.ui.GameUIHelper.draw3DButton(canvas, backButtonRect, "BACK", com.royals.airescape.ui.UITheme.BTN_SLATE)

        // Outlined Title
        com.royals.airescape.ui.GameUIHelper.drawOutlinedText(
            canvas, "SKY THEMES", screenWidth / 2f, backButtonRect.centerY() + screenWidth * 0.022f,
            (screenWidth * 0.062f).coerceIn(34f, 60f),
            com.royals.airescape.ui.UITheme.TEXT_WHITE, com.royals.airescape.ui.UITheme.OUTLINE_DARK
        )

        // Stars Pill (top right)
        val pillW = screenWidth * 0.26f
        val pillRect = RectF(screenWidth - padding - pillW, backButtonRect.top, screenWidth - padding, backButtonRect.bottom)
        com.royals.airescape.ui.GameUIHelper.drawCurrencyPill(
            canvas, pillRect, "\u2605", "${GameData.totalStars}",
            com.royals.airescape.ui.UITheme.GOLD, com.royals.airescape.ui.UITheme.GOLD_DARK
        )

        val selectedThemeId = GameData.selectedTheme

        for (i in themes.indices) {
            val theme = themes[i]
            val rect = cardRects[i]
            val isUnlocked = GameData.isThemeUnlocked(theme.id)
            val isSelected = theme.id == selectedThemeId

            // 3D Card background
            val accent = when {
                isSelected -> com.royals.airescape.ui.UITheme.GREEN
                isUnlocked -> com.royals.airescape.ui.UITheme.CYAN
                else -> 0xFF475569.toInt()
            }
            com.royals.airescape.ui.GameUIHelper.drawPremiumCard(canvas, rect, accent, 22f)

            // Multi-stop Gradient Sky & Cloud preview area
            val previewH = rect.height() * 0.52f
            val previewRect = RectF(rect.left + 8f, rect.top + 8f, rect.right - 8f, rect.top + previewH)
            skyPreviewPaint.shader = android.graphics.LinearGradient(
                0f, previewRect.top, 0f, previewRect.bottom,
                intArrayOf(theme.skyTopColor.toInt(), theme.skyMidColor.toInt(), theme.skyBottomColor.toInt()),
                floatArrayOf(0f, 0.55f, 1f), android.graphics.Shader.TileMode.CLAMP
            )
            canvas.drawRoundRect(previewRect, 14f, 14f, skyPreviewPaint)
            skyPreviewPaint.shader = null

            cloudPreviewPaint.color = theme.cloudColor.toInt()
            cloudPreviewPaint.alpha = theme.cloudAlpha + 35
            canvas.drawCircle(previewRect.centerX() - 22f, previewRect.centerY(), 18f, cloudPreviewPaint)
            canvas.drawCircle(previewRect.centerX() + 10f, previewRect.centerY() - 4f, 24f, cloudPreviewPaint)
            canvas.drawCircle(previewRect.centerX() + 30f, previewRect.centerY() + 4f, 16f, cloudPreviewPaint)

            // Outlined Name
            com.royals.airescape.ui.GameUIHelper.drawOutlinedText(
                canvas, theme.name, rect.centerX(), rect.top + rect.height() * 0.70f,
                (rect.height() * 0.125f).coerceIn(24f, 40f),
                com.royals.airescape.ui.UITheme.TEXT_WHITE, com.royals.airescape.ui.UITheme.OUTLINE_DARK
            )

            // Status / Cost Badge
            val statusY = rect.top + rect.height() * 0.89f
            val statusSize = (rect.height() * 0.10f).coerceIn(20f, 32f)
            when {
                isSelected -> com.royals.airescape.ui.GameUIHelper.drawOutlinedText(
                    canvas, "\u2713 EQUIPPED", rect.centerX(), statusY, statusSize,
                    com.royals.airescape.ui.UITheme.GREEN, com.royals.airescape.ui.UITheme.OUTLINE_DARK, useDisplayFont = false
                )
                isUnlocked -> com.royals.airescape.ui.GameUIHelper.drawOutlinedText(
                    canvas, "TAP TO EQUIP", rect.centerX(), statusY, statusSize * 0.88f,
                    com.royals.airescape.ui.UITheme.CYAN, com.royals.airescape.ui.UITheme.OUTLINE_DARK, useDisplayFont = false
                )
                else -> com.royals.airescape.ui.GameUIHelper.drawOutlinedText(
                    canvas, "\u2605 ${theme.unlockCost}", rect.centerX(), statusY, statusSize,
                    com.royals.airescape.ui.UITheme.GOLD, com.royals.airescape.ui.UITheme.OUTLINE_DARK
                )
            }
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_DOWN && layoutDone) {
            val x = event.x
            val y = event.y

            if (backButtonRect.contains(x, y)) {
                surfaceView.setScreen(MenuScreen(surfaceView))
                return true
            }

            for (i in themes.indices) {
                if (cardRects[i].contains(x, y)) {
                    val theme = themes[i]
                    if (GameData.isThemeUnlocked(theme.id)) {
                        GameData.selectedTheme = theme.id
                    } else if (GameData.totalStars >= theme.unlockCost) {
                        GameData.totalStars -= theme.unlockCost
                        GameData.unlockTheme(theme.id)
                        GameData.selectedTheme = theme.id
                    }
                    return true
                }
            }
        }
        return true
    }
}
