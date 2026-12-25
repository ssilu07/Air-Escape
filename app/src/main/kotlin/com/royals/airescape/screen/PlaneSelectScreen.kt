package com.royals.airescape.screen

import android.graphics.Canvas
import android.graphics.RectF
import com.royals.airescape.data.GameData
import com.royals.airescape.data.PlaneAbility
import com.royals.airescape.data.PlaneConfig
import com.royals.airescape.data.Upgrade
import com.royals.airescape.engine.GameSurfaceView
import com.royals.airescape.ui.Icon
import com.royals.airescape.ui.Ui
import com.royals.airescape.ui.UiScreen

/** Hangar: swipe through the planes in 3D, compare them, unlock and equip. */
class PlaneSelectScreen(view: GameSurfaceView, startPlane: Int = GameData.selectedPlane) : UiScreen(view) {
    private val planes = PlaneConfig.PLANES
    private var index = planes.indexOfFirst { it.id == startPlane }.coerceAtLeast(0)
    override val backTarget = { MenuScreen(view) }

    override fun onEnter() {
        Backdrop.reset()
        Backdrop.distance = 400f
        Backdrop.aimBelow = 34f
        show(index)
    }

    override fun onExit() = Backdrop.reset()
    override fun onSwipe(direction: Int) = show(index + direction)

    private fun show(i: Int) {
        index = (i + planes.size) % planes.size
        Backdrop.planeId = planes[index].id
    }

    override fun draw(c: Canvas) {
        Ui.scrim(c, w, 0f, h * 0.22f, 150, 0)
        header(c, "Hangar") { view.setScreen(MenuScreen(view)) }
        val p = planes[index]
        val owned = GameData.isPlaneUnlocked(p.id)

        iconButton(c, u * 9f, h * 0.40f, Icon.PREV) { show(index - 1) }
        iconButton(c, w - u * 9f, h * 0.40f, Icon.NEXT) { show(index + 1) }

        val m = u * 5f
        val card = RectF(m, bottom - u * 86f, w - m, bottom - u * 3f)
        Ui.card(c, card, u)
        val l = card.left + u * 5f; val r = card.right - u * 5f
        Ui.text(c, p.name, l, card.top + u * 8f, u * 7f, maxWidth = (r - l) * 0.62f)
        Ui.text(c, "${index + 1} of ${planes.size}", r, card.top + u * 8f, u * 3.8f, Ui.MUTED, RIGHT, bold = false)

        val speed = RectF(l + u * 20f, card.top + u * 17.5f, r - u * 15f, card.top + u * 20.5f)
        Ui.text(c, "Speed", l, speed.centerY(), u * 4f, Ui.MUTED, bold = false)
        Ui.bar(c, speed, (p.speedModifier * (1f + GameData.upgradeLevel(p.id, Upgrade.ENGINE) * 0.01f) - 0.7f) / 0.65f, Ui.SKY)
        Ui.text(c, "${Math.round(p.speedModifier * (1f + GameData.upgradeLevel(p.id, Upgrade.ENGINE) * 0.01f) * 100)}%", r, speed.centerY(), u * 4f, Ui.TEXT, RIGHT)

        var y = card.top + u * 29f
        perk(c, Icon.TARGET, if (p.hasGun) "Built-in gun fires on its own" else "No gun: outfly them or grab a pick-up", p.hasGun, l, y, r)
        y += u * 9f
        perk(c, Icon.BOLT, p.ability.description, p.ability != PlaneAbility.NONE, l, y, r)

        // Quick picker
        val cell = (r - l) / 5f
        val gridTop = card.top + u * 44f
        planes.forEachIndexed { i, q ->
            val cx = l + cell * (i % 5 + 0.5f)
            val cy = gridTop + u * 5f + (i / 5) * u * 11f
            val rad = u * 4.7f
            Ui.circle(c, cx, cy, rad, if (i == index) Ui.SKY else 0x33FFFFFF)
            (if (GameData.isPlaneUnlocked(q.id)) Icon.PLANE else Icon.LOCK).draw(c, cx, cy, rad * 1.15f, if (i == index) Ui.INK else Ui.TEXT)
            if (q.id == GameData.selectedPlane) Ui.ring(c, cx, cy, rad + u * 0.6f, Ui.GREEN, u * 0.6f)
            tap(centred(cx, cy, cell, u * 11f)) { show(i) }
        }

        val b = RectF(l, card.bottom - u * 17f, r, card.bottom - u * 4f)
        if (owned) {
            val mid = l + (r - l) * 0.5f
            val left = RectF(l, b.top, mid - u * 1.2f, b.bottom)
            if (p.id == GameData.selectedPlane) button(c, left, "EQUIPPED", Icon.CHECK, Ui.CARD, Ui.GREEN) {}
            else button(c, left, "EQUIP", Icon.PLANE, Ui.GREEN) { GameData.selectedPlane = p.id }
            button(c, RectF(mid + u * 1.2f, b.top, r, b.bottom), "UPGRADE", Icon.WRENCH, if (GameData.canUpgrade(p.id)) Ui.GOLD else Ui.CARD, if (GameData.canUpgrade(p.id)) Ui.INK else Ui.TEXT) {
                view.setScreen(UpgradeScreen(view, p))
            }
        } else when {
            GameData.totalStars >= p.unlockCost -> button(c, b, "UNLOCK FOR ${p.unlockCost}", Icon.STAR, Ui.GOLD) {
                GameData.totalStars -= p.unlockCost
                GameData.unlockPlane(p.id)
                GameData.selectedPlane = p.id
            }
            else -> button(c, b, "NEEDS ${p.unlockCost - GameData.totalStars} MORE STARS", Icon.LOCK, 0xFF2A3A54.toInt(), Ui.TEXT, enabled = false) {}
        }
    }

    private fun perk(c: Canvas, icon: Icon, label: String, active: Boolean, l: Float, y: Float, r: Float) {
        icon.draw(c, l + u * 3f, y, u * 6f, if (active) Ui.GOLD else 0x80B4C4D8.toInt())
        Ui.text(c, label, l + u * 8f, y, u * 4f, if (active) Ui.TEXT else Ui.MUTED, bold = false, maxWidth = r - l - u * 8f)
    }
}
