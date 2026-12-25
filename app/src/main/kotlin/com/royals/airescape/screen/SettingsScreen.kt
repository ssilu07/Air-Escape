package com.royals.airescape.screen

import android.app.backup.BackupManager
import android.content.Intent
import android.graphics.Canvas
import android.graphics.RectF
import android.net.Uri
import com.royals.airescape.data.Constants
import com.royals.airescape.data.GameData
import com.royals.airescape.engine.GameSurfaceView
import com.royals.airescape.engine.HapticHelper
import com.royals.airescape.engine.MusicPlayer
import com.royals.airescape.engine.SoundManager
import com.royals.airescape.ui.Icon
import com.royals.airescape.ui.Ui
import com.royals.airescape.ui.UiScreen

class SettingsScreen(view: GameSurfaceView) : UiScreen(view) {
    private var backupRequested = false
    override val backTarget = { MenuScreen(view) }

    override fun draw(c: Canvas) {
        Ui.scrim(c, w, 0f, h, 170, 215)
        val headerBottom = header(c, "Settings", balance = false) { view.setScreen(MenuScreen(view)) }
        val m = u * 5f
        list(c, RectF(0f, headerBottom, w, h)) {
            var y = headerBottom + u * 4f - scroll

            Ui.text(c, "Controls", m, y, u * 4.4f)
            y = choices(c, y + u * 5f, listOf("Joystick", "Follow touch", "Buttons"), GameData.controlType) { GameData.controlType = it }
            val hint = when (GameData.controlType) {
                1 -> "Hold a finger on the screen and the plane flies toward it."
                2 -> "Steer with arrow buttons."
                else -> "Put your thumb anywhere on the lower screen and drag."
            }
            Ui.text(c, hint, m, y + u * 1f, u * 3.6f, Ui.MUTED, bold = false, maxWidth = w - 2 * m)
            y += u * 12f

            Ui.text(c, "Difficulty", m, y, u * 4.4f)
            y = choices(c, y + u * 5f, listOf("Normal", "Hard"), if (GameData.hardMode) 1 else 0) { GameData.hardMode = it == 1 }
            Ui.text(c, "Hard: missiles are faster and come more often.", m, y + u * 1f, u * 3.6f, Ui.MUTED, bold = false, maxWidth = w - 2 * m)
            y += u * 10f

            val card = RectF(m, y, w - m, y + u * 64f)
            Ui.card(c, card, u)
            toggle(c, card, 0, "Sound", "Engine and effects", GameData.soundEnabled) {
                GameData.soundEnabled = it
                SoundManager.setSoundEnabled(it)
            }
            toggle(c, card, 1, "Music", "Menu, flight and boss themes", GameData.musicEnabled) {
                GameData.musicEnabled = it
                MusicPlayer.setEnabled(it)
            }
            toggle(c, card, 2, "Vibration", "Feedback for hits and pick-ups", GameData.hapticsEnabled) {
                GameData.hapticsEnabled = it
                if (it) { HapticHelper.init(view.context); HapticHelper.vibrateLight() }
            }
            toggle(c, card, 3, "Missile letters", "Marks each missile type with a letter", GameData.colorblindMode) { GameData.colorblindMode = it }
            y = card.bottom + u * 6f

            ghost(c, RectF(m, y, w - m, y + u * 14f), if (backupRequested) "BACKUP REQUESTED" else "BACK UP PROGRESS", if (backupRequested) Icon.CHECK else null) {
                try {
                    BackupManager(view.context).dataChanged()
                    backupRequested = true
                } catch (_: Exception) { }
            }
            y += u * 17f
            ghost(c, RectF(m, y, w - m, y + u * 14f), "PRIVACY POLICY", Icon.INFO) {
                try {
                    view.context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(Constants.PRIVACY_POLICY_URL)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                } catch (_: Exception) { }
            }
            scrollMax = y + u * 18f + scroll - bottom
        }
    }

    private fun choices(c: Canvas, y: Float, labels: List<String>, selected: Int, pick: (Int) -> Unit): Float {
        val m = u * 5f
        val row = RectF(m, y, w - m, y + u * 14f)
        Ui.card(c, row, u)
        val cell = row.width() / labels.size
        labels.forEachIndexed { i, label ->
            val r = RectF(row.left + i * cell + u, row.top + u, row.left + (i + 1) * cell - u, row.bottom - u)
            if (i == selected) Ui.surface(c, r, Ui.SKY, u * 5f, u, raised = false)
            Ui.text(c, label, r.centerX(), r.centerY(), u * 4.1f, if (i == selected) Ui.INK else Ui.TEXT, CENTER, maxWidth = r.width() - u * 2f)
            tap(r) { pick(i) }
        }
        return row.bottom + u * 3f
    }

    private fun toggle(c: Canvas, card: RectF, row: Int, title: String, note: String, on: Boolean, set: (Boolean) -> Unit) {
        val rowH = card.height() / 4f
        val r = RectF(card.left, card.top + row * rowH, card.right, card.top + (row + 1) * rowH)
        if (row > 0) Ui.box(c, RectF(r.left + u * 5f, r.top, r.right - u * 5f, r.top + u * 0.3f), Ui.LINE, 0f)
        Ui.text(c, title, r.left + u * 5f, r.top + rowH * 0.36f, u * 4.4f)
        Ui.text(c, note, r.left + u * 5f, r.top + rowH * 0.69f, u * 3.5f, Ui.MUTED, bold = false, maxWidth = r.width() - u * 30f)
        val sw = RectF(r.right - u * 19f, r.centerY() - u * 3.8f, r.right - u * 5f, r.centerY() + u * 3.8f)
        Ui.box(c, sw, if (on) Ui.GREEN else 0xFF33445E.toInt(), u * 3.8f)
        Ui.circle(c, if (on) sw.right - u * 3.8f else sw.left + u * 3.8f, sw.centerY(), u * 3f, Ui.TEXT)
        tap(r) { set(!on) }
    }
}
