package com.royals.airescape.screen

import android.graphics.Canvas
import android.graphics.RectF
import com.royals.airescape.data.GameData
import com.royals.airescape.data.ThemeConfig
import com.royals.airescape.engine.GameSurfaceView
import com.royals.airescape.ui.Icon
import com.royals.airescape.ui.Ui
import com.royals.airescape.ui.UiScreen

/** World picker for endless mode, previewed live behind the interface. */
class ThemeSelectScreen(view: GameSurfaceView) : UiScreen(view) {
    private val themes = ThemeConfig.THEMES
    private var index = themes.indexOfFirst { it.id == GameData.selectedTheme }.coerceAtLeast(0)
    override val backTarget = { MenuScreen(view) }

    override fun onEnter() {
        Backdrop.reset()
        show(index)
    }

    override fun onExit() = Backdrop.reset()
    override fun onSwipe(direction: Int) = show(index + direction)

    private fun show(i: Int) {
        index = (i + themes.size) % themes.size
        Backdrop.themeId = themes[index].id
    }

    override fun draw(c: Canvas) {
        Ui.scrim(c, w, 0f, h * 0.22f, 150, 0)
        header(c, "Worlds") { view.setScreen(MenuScreen(view)) }
        val t = themes[index]
        iconButton(c, u * 9f, h * 0.45f, Icon.PREV) { show(index - 1) }
        iconButton(c, w - u * 9f, h * 0.45f, Icon.NEXT) { show(index + 1) }

        val card = RectF(u * 5f, bottom - u * 60f, w - u * 5f, bottom - u * 3f)
        Ui.card(c, card, u)
        val l = card.left + u * 5f; val r = card.right - u * 5f
        Ui.text(c, t.name, l, card.top + u * 8f, u * 7f)
        Ui.text(c, "Used in Endless. Campaign levels have their own world.", l, card.top + u * 16f, u * 3.7f, Ui.MUTED, bold = false, maxWidth = r - l)

        val cell = (r - l) / themes.size
        themes.forEachIndexed { i, q ->
            val cx = l + cell * (i + 0.5f); val cy = card.top + u * 28f; val rad = u * 5.4f
            Ui.circle(c, cx, cy, rad, q.skyColor.toInt())
            if (!GameData.isThemeUnlocked(q.id)) {
                Ui.circle(c, cx, cy, rad, 0x99000814.toInt())
                Icon.LOCK.draw(c, cx, cy, u * 5f, Ui.TEXT)
            } else if (q.id == GameData.selectedTheme) Icon.CHECK.draw(c, cx, cy, u * 6f, Ui.TEXT)
            Ui.ring(c, cx, cy, rad, if (i == index) Ui.TEXT else 0x40FFFFFF, u * if (i == index) 0.8f else 0.3f)
            tap(centred(cx, cy, cell, u * 13f)) { show(i) }
        }

        val b = RectF(l, card.bottom - u * 17f, r, card.bottom - u * 4f)
        when {
            t.id == GameData.selectedTheme -> button(c, b, "SELECTED", Icon.CHECK, Ui.CARD, Ui.GREEN) {}
            GameData.isThemeUnlocked(t.id) -> button(c, b, "USE THIS WORLD", null, Ui.GREEN) { GameData.selectedTheme = t.id }
            GameData.totalStars >= t.unlockCost -> button(c, b, "UNLOCK FOR ${t.unlockCost}", Icon.STAR, Ui.GOLD) {
                GameData.totalStars -= t.unlockCost
                GameData.unlockTheme(t.id)
                GameData.selectedTheme = t.id
            }
            else -> button(c, b, "NEEDS ${t.unlockCost - GameData.totalStars} MORE STARS", Icon.LOCK, 0xFF2A3A54.toInt(), Ui.TEXT, enabled = false) {}
        }
    }
}
