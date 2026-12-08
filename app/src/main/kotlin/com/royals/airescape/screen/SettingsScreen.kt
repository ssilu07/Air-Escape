package com.royals.airescape.screen

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import com.royals.airescape.data.Constants
import com.royals.airescape.data.GameData
import com.royals.airescape.engine.GameSurfaceView
import com.royals.airescape.engine.Renderer
import com.royals.airescape.engine.SoundManager

/**
 * Settings screen.
 *
 * Allows the player to configure:
 * - Control scheme: Joystick / Touch / Buttons
 * - Game mode: Normal / Fast
 * - Sound: On / Off
 *
 * All settings are persisted via [GameData].
 */
class SettingsScreen(private val surfaceView: GameSurfaceView) : Screen {

    // ── Layout ───────────────────────────────────────────────────────
    private var screenWidth = 0f
    private var screenHeight = 0f
    private var layoutDone = false

    // ── Button regions ───────────────────────────────────────────────
    // Control scheme radio buttons
    private val joystickRect = RectF()
    private val touchRect = RectF()
    private val buttonsRect = RectF()

    // Game mode toggle
    private val normalModeRect = RectF()
    private val hardModeRect = RectF()

    // Sound toggle
    private val soundOnRect = RectF()
    private val soundOffRect = RectF()

    // Colorblind toggle
    private val cbOnRect = RectF()
    private val cbOffRect = RectF()

    // Cloud sync button
    private val cloudSyncRect = RectF()

    // Privacy policy button
    private val privacyPolicyRect = RectF()

    // Back button
    private val backButtonRect = RectF()

    // ── Paints ───────────────────────────────────────────────────────
    private val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        isFakeBoldText = true
        textAlign = Paint.Align.CENTER
    }

    private val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFCCCCCC.toInt()
        isFakeBoldText = true
        textAlign = Paint.Align.LEFT
    }

    private val optionBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val optionTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }

    private val selectedBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF00E676.toInt()
        style = Paint.Style.STROKE
        strokeWidth = 3f
    }

    // ── Layout ───────────────────────────────────────────────────────

    private fun layoutIfNeeded() {
        val sw = GameSurfaceView.screenWidth.toFloat()
        val sh = GameSurfaceView.screenHeight.toFloat()
        if (sw <= 0f || sh <= 0f) return

        screenWidth = sw
        screenHeight = sh

        val padding = sw * 0.05f
        val optionW = (sw - padding * 4f) / 3f
        val optionH = sh * 0.05f

        // ── Control Scheme (3 radio buttons in a row) ────────────────
        val controlY = sh * 0.18f
        joystickRect.set(padding, controlY, padding + optionW, controlY + optionH)
        touchRect.set(padding * 2f + optionW, controlY, padding * 2f + optionW * 2f, controlY + optionH)
        buttonsRect.set(padding * 3f + optionW * 2f, controlY, padding * 3f + optionW * 3f, controlY + optionH)

        // ── Game Mode (2 buttons in a row) ───────────────────────────
        val modeY = sh * 0.34f
        val modeW = (sw - padding * 3f) / 2f
        normalModeRect.set(padding, modeY, padding + modeW, modeY + optionH)
        hardModeRect.set(padding * 2f + modeW, modeY, padding * 2f + modeW * 2f, modeY + optionH)

        // ── Sound (2 buttons in a row) ───────────────────────────────
        val soundY = sh * 0.50f
        soundOnRect.set(padding, soundY, padding + modeW, soundY + optionH)
        soundOffRect.set(padding * 2f + modeW, soundY, padding * 2f + modeW * 2f, soundY + optionH)

        // ── Colorblind mode (2 buttons in a row) ────────────────────
        val cbY = sh * 0.66f
        cbOnRect.set(padding, cbY, padding + modeW, cbY + optionH)
        cbOffRect.set(padding * 2f + modeW, cbY, padding * 2f + modeW * 2f, cbY + optionH)

        // ── Cloud sync button ──────────────────────────────────────
        val syncW = sw * 0.5f
        val syncH = sh * 0.042f
        val syncY = sh * 0.76f
        cloudSyncRect.set((sw - syncW) / 2f, syncY, (sw + syncW) / 2f, syncY + syncH)

        // ── Privacy policy button ──────────────────────────────────
        val privW = sw * 0.5f
        val privH = sh * 0.042f
        val privY = sh * 0.815f
        privacyPolicyRect.set((sw - privW) / 2f, privY, (sw + privW) / 2f, privY + privH)

        // ── Back button ──────────────────────────────────────────────
        val backW = sw * 0.6f
        val backH = sh * 0.05f
        backButtonRect.set(
            (sw - backW) / 2f, sh * 0.875f,
            (sw + backW) / 2f, sh * 0.875f + backH
        )

        layoutDone = true
    }

    // ── Screen interface ─────────────────────────────────────────────

    override fun update(dt: Float) {
        if (!layoutDone) layoutIfNeeded()
    }

    override fun render(canvas: Canvas) {
        if (!layoutDone) return

        val bgTheme = com.royals.airescape.data.ThemeConfig.THEMES.firstOrNull { it.id == GameData.selectedTheme }
            ?: com.royals.airescape.data.ThemeConfig.THEMES[0]
        com.royals.airescape.ui.GameUIHelper.drawAtmosphericSky(canvas, screenWidth, screenHeight, bgTheme, 0f)

        val padding = screenWidth * 0.05f

        // Outlined Title
        com.royals.airescape.ui.GameUIHelper.drawOutlinedText(
            canvas, "SETTINGS", screenWidth / 2f, screenHeight * 0.095f,
            (screenWidth * 0.078f).coerceIn(42f, 76f),
            com.royals.airescape.ui.UITheme.TEXT_WHITE, com.royals.airescape.ui.UITheme.OUTLINE_DARK
        )

        // ── Control Scheme section ───────────────────────────────────
        val secSize = (screenWidth * 0.040f).coerceIn(22f, 38f)
        com.royals.airescape.ui.GameUIHelper.drawOutlinedText(
            canvas, "CONTROL SCHEME", padding, screenHeight * 0.15f, secSize,
            com.royals.airescape.ui.UITheme.CYAN, com.royals.airescape.ui.UITheme.OUTLINE_DARK, Paint.Align.LEFT, useDisplayFont = false
        )

        val controlType = GameData.controlType
        drawOption(canvas, joystickRect, "Joystick", controlType == 0)
        drawOption(canvas, touchRect, "Touch", controlType == 1)
        drawOption(canvas, buttonsRect, "Buttons", controlType == 2)

        // ── Game Mode section ────────────────────────────────────────
        com.royals.airescape.ui.GameUIHelper.drawOutlinedText(
            canvas, "GAME MODE", padding, screenHeight * 0.31f, secSize,
            com.royals.airescape.ui.UITheme.CYAN, com.royals.airescape.ui.UITheme.OUTLINE_DARK, Paint.Align.LEFT, useDisplayFont = false
        )

        val hardMode = GameData.hardMode
        drawOption(canvas, normalModeRect, "Normal", !hardMode)
        drawOption(canvas, hardModeRect, "Hard", hardMode)

        // ── Sound section ────────────────────────────────────────────
        com.royals.airescape.ui.GameUIHelper.drawOutlinedText(
            canvas, "SOUND", padding, screenHeight * 0.47f, secSize,
            com.royals.airescape.ui.UITheme.CYAN, com.royals.airescape.ui.UITheme.OUTLINE_DARK, Paint.Align.LEFT, useDisplayFont = false
        )

        val soundOn = GameData.soundEnabled
        drawOption(canvas, soundOnRect, "On", soundOn)
        drawOption(canvas, soundOffRect, "Off", !soundOn)

        val descSize = (screenWidth * 0.030f).coerceIn(18f, 28f)
        val controlDesc = when (controlType) {
            0 -> "Drag the virtual joystick to move"
            1 -> "Touch anywhere to move toward that point"
            2 -> "Use D-pad buttons to move"
            else -> ""
        }
        com.royals.airescape.ui.GameUIHelper.drawOutlinedText(
            canvas, controlDesc, screenWidth / 2f, screenHeight * 0.18f + screenHeight * 0.05f + screenWidth * 0.045f,
            descSize, com.royals.airescape.ui.UITheme.TEXT_MUTED, com.royals.airescape.ui.UITheme.OUTLINE_DARK,
            useDisplayFont = false, outlineWidth = 3f
        )

        val modeDesc = if (hardMode) "Faster & more missiles" else "Standard game speed"
        com.royals.airescape.ui.GameUIHelper.drawOutlinedText(
            canvas, modeDesc, screenWidth / 2f, screenHeight * 0.34f + screenHeight * 0.05f + screenWidth * 0.045f,
            descSize, com.royals.airescape.ui.UITheme.TEXT_MUTED, com.royals.airescape.ui.UITheme.OUTLINE_DARK,
            useDisplayFont = false, outlineWidth = 3f
        )

        // ── Colorblind Mode section ─────────────────────────────────
        com.royals.airescape.ui.GameUIHelper.drawOutlinedText(
            canvas, "COLORBLIND MODE", padding, screenHeight * 0.63f, secSize,
            com.royals.airescape.ui.UITheme.CYAN, com.royals.airescape.ui.UITheme.OUTLINE_DARK, Paint.Align.LEFT, useDisplayFont = false
        )

        val cbOn = GameData.colorblindMode
        drawOption(canvas, cbOnRect, "On", cbOn)
        drawOption(canvas, cbOffRect, "Off", !cbOn)

        val cbDesc = if (cbOn) "Symbols on missiles for clarity" else "Default missile appearance"
        com.royals.airescape.ui.GameUIHelper.drawOutlinedText(
            canvas, cbDesc, screenWidth / 2f, screenHeight * 0.66f + screenHeight * 0.05f + screenWidth * 0.045f,
            descSize, com.royals.airescape.ui.UITheme.TEXT_MUTED, com.royals.airescape.ui.UITheme.OUTLINE_DARK,
            useDisplayFont = false, outlineWidth = 3f
        )

        // ── Action Buttons (3D Arcade style) ────────────────────────
        com.royals.airescape.ui.GameUIHelper.draw3DButton(canvas, cloudSyncRect, "CLOUD BACKUP", com.royals.airescape.ui.UITheme.BTN_CYAN)
        com.royals.airescape.ui.GameUIHelper.draw3DButton(canvas, privacyPolicyRect, "PRIVACY POLICY", com.royals.airescape.ui.UITheme.BTN_SLATE)
        com.royals.airescape.ui.GameUIHelper.draw3DButton(canvas, backButtonRect, "BACK", com.royals.airescape.ui.UITheme.BTN_SLATE)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_DOWN && layoutDone) {
            val x = event.x
            val y = event.y

            // Control scheme
            if (joystickRect.contains(x, y)) {
                GameData.controlType = 0
                return true
            }
            if (touchRect.contains(x, y)) {
                GameData.controlType = 1
                return true
            }
            if (buttonsRect.contains(x, y)) {
                GameData.controlType = 2
                return true
            }

            // Game mode
            if (normalModeRect.contains(x, y)) {
                GameData.hardMode = false
                return true
            }
            if (hardModeRect.contains(x, y)) {
                GameData.hardMode = true
                return true
            }

            // Sound
            if (soundOnRect.contains(x, y)) {
                GameData.soundEnabled = true
                SoundManager.setSoundEnabled(true)
                return true
            }
            if (soundOffRect.contains(x, y)) {
                GameData.soundEnabled = false
                SoundManager.setSoundEnabled(false)
                return true
            }

            // Colorblind mode
            if (cbOnRect.contains(x, y)) {
                GameData.colorblindMode = true
                return true
            }
            if (cbOffRect.contains(x, y)) {
                GameData.colorblindMode = false
                return true
            }

            // Cloud sync — triggers Android backup manager
            if (cloudSyncRect.contains(x, y)) {
                try {
                    val bm = android.app.backup.BackupManager(surfaceView.context)
                    bm.dataChanged()
                } catch (_: Exception) { }
                return true
            }

            // Privacy policy
            if (privacyPolicyRect.contains(x, y)) {
                try {
                    val browserIntent = android.content.Intent(
                        android.content.Intent.ACTION_VIEW,
                        android.net.Uri.parse(Constants.PRIVACY_POLICY_URL)
                    )
                    browserIntent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                    surfaceView.context.startActivity(browserIntent)
                } catch (_: Exception) { }
                return true
            }

            // Back
            if (backButtonRect.contains(x, y)) {
                surfaceView.setScreen(MenuScreen(surfaceView))
                return true
            }
        }
        return true
    }

    override fun onBackPressed(): Boolean {
        surfaceView.setScreen(MenuScreen(surfaceView))
        return true
    }

    // ── Option button rendering ──────────────────────────────────────

    private fun drawOption(canvas: Canvas, rect: RectF, label: String, selected: Boolean) {
        val style = if (selected) com.royals.airescape.ui.UITheme.BTN_PLAY_GREEN else com.royals.airescape.ui.UITheme.BTN_SLATE
        com.royals.airescape.ui.GameUIHelper.draw3DButton(canvas, rect, label, style, cornerRadius = 16f, lipHeight = 6f)
    }
}
