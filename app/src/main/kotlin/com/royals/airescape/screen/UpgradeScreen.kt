package com.royals.airescape.screen

import android.graphics.Canvas
import android.graphics.RectF
import com.royals.airescape.data.GameData
import com.royals.airescape.data.PlaneConfig
import com.royals.airescape.data.Upgrade
import com.royals.airescape.engine.GameSurfaceView
import com.royals.airescape.engine.HapticHelper
import com.royals.airescape.ui.Icon
import com.royals.airescape.ui.Ui
import com.royals.airescape.ui.UiScreen

/** Workshop: spend parts on one plane. */
class UpgradeScreen(view: GameSurfaceView, private val plane: PlaneConfig) : UiScreen(view) {
    override val backTarget = { PlaneSelectScreen(view, plane.id) }
    private var bought: Upgrade? = null
    private var boughtAt = 0f

    override fun onEnter() {
        Backdrop.reset()
        Backdrop.distance = 400f
        Backdrop.aimBelow = 58f
        Backdrop.planeId = plane.id
        HapticHelper.init(view.context)
    }

    override fun onExit() = Backdrop.reset()

    override fun draw(c: Canvas) {
        Ui.scrim(c, w, 0f, h * 0.22f, 150, 0)
        header(c, plane.name, balance = false) { view.setScreen(PlaneSelectScreen(view, plane.id)) }
        pill(c, w - u * 4f, top + u * 7.5f, Icon.WRENCH, Ui.number(GameData.parts), Ui.SKY)

        val m = u * 5f
        val rowH = u * 22f
        val card = RectF(m, bottom - rowH * 4 - u * 17f, w - m, bottom - u * 3f)
        Ui.card(c, card, u)
        Upgrade.entries.forEachIndexed { i, up -> row(c, up, RectF(card.left, card.top + u * 2f + i * rowH, card.right, card.top + u * 2f + (i + 1) * rowH), i > 0) }
        Ui.text(c, "Earn parts by clearing levels, beating missiles and close calls", w / 2f, card.bottom - u * 6f, u * 3.4f, Ui.MUTED, CENTER, bold = false, maxWidth = card.width() - u * 8f)
    }

    private fun row(c: Canvas, up: Upgrade, r: RectF, line: Boolean) {
        val level = GameData.upgradeLevel(plane.id, up)
        val l = r.left + u * 5f; val right = r.right - u * 5f
        if (line) Ui.box(c, RectF(l, r.top, right, r.top + u * 0.3f), Ui.LINE, 0f)
        val fresh = if (bought == up) (1f - (time - boughtAt) / 0.7f).coerceIn(0f, 1f) else 0f
        val icon = when (up) { Upgrade.ENGINE -> Icon.ROCKET; Upgrade.ARMOUR -> Icon.SHIELD; Upgrade.MAGNET -> Icon.MAGNET; Upgrade.GUNS -> Icon.TARGET }
        icon.draw(c, l + u * 3.4f, r.top + u * 7f, u * (6.6f + 2.4f * fresh), if (level > 0) Ui.GOLD else Ui.TEXT)
        val x = l + u * 9.5f
        Ui.text(c, up.label, x, r.top + u * 5f, u * 4.6f)
        for (i in 0 until Upgrade.MAX) {
            Ui.box(c, RectF(x + i * u * 6.4f, r.top + u * 9f, x + i * u * 6.4f + u * 5.4f, r.top + u * 10.6f), if (i < level) Ui.GOLD else 0x33FFFFFF, u * 0.8f)
        }
        val full = level >= Upgrade.MAX
        // What the next level brings, or what a finished one already does
        Ui.text(c, if (full) up.effect(level) else "Next: ${up.effect(level + 1)}", l, r.top + u * 16.5f, u * 3.6f, Ui.MUTED, bold = false, maxWidth = right - l)
        val b = RectF(right - u * 25f, r.top + u * 2.6f, right, r.top + u * 12.6f)
        if (full) Ui.text(c, "MAX", b.centerX(), b.centerY(), u * 4.4f, Ui.GREEN, CENTER)
        else {
            val cost = Upgrade.cost(level); val can = GameData.parts >= cost
            button(c, b, "$cost", Icon.WRENCH, if (can) Ui.GOLD else 0xFF2A3A54.toInt(), if (can) Ui.INK else Ui.TEXT, enabled = can) {
                if (GameData.buyUpgrade(plane.id, up)) { bought = up; boughtAt = time; HapticHelper.vibrateMedium() }
            }
        }
    }
}
