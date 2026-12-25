package com.royals.airescape.screen

import android.graphics.Canvas
import android.graphics.RectF
import com.royals.airescape.ads.AdManager
import com.royals.airescape.data.GameData
import com.royals.airescape.engine.GameSurfaceView
import com.royals.airescape.engine.PlayGamesManager
import com.royals.airescape.ui.Icon
import com.royals.airescape.ui.Ui
import com.royals.airescape.ui.UiScreen

/** Home screen: the chosen plane in flight, one main action, and everything else one tap away. */
class MenuScreen(view: GameSurfaceView) : UiScreen(view) {

    override fun onEnter() {
        Backdrop.reset()
        AdManager.showBanner()
    }

    override fun onExit() = AdManager.hideBanner()

    override fun draw(c: Canvas) {
        Ui.scrim(c, w, 0f, h * 0.30f, 150, 0)
        Ui.scrim(c, w, h * 0.48f, h, 0, 215)

        // Balances and settings
        val cy = top + u * 7.5f
        iconButton(c, u * 10f, cy, Icon.GEAR) { view.setScreen(SettingsScreen(view)) }
        var right = w - u * 4f
        right -= pill(c, right, cy, Icon.WALLET, Ui.number(GameData.totalCoins), Ui.GREEN) { view.setScreen(WalletScreen(view)) } + u * 2f
        pill(c, right, cy, Icon.STAR, Ui.number(GameData.totalStars), Ui.GOLD) { view.setScreen(PlaneSelectScreen(view)) }

        // Title
        val ty = cy + u * 19f
        Ui.wordmark(c, "AIR ESCAPE", w / 2f, ty, u * 14f, w - u * 14f)
        Ui.text(c, "Dodge. Survive. Collect.", w / 2f, ty + u * 10f, u * 4.2f, Ui.TEXT, CENTER, bold = false, shadow = true)

        val m = u * 5f
        val base = bottom - GameSurfaceView.bannerHeight - u * 3f
        val rowH = u * 17f

        // Secondary destinations. The dot says the current plane can be upgraded
        val upgradeReady = GameData.canUpgrade(GameData.selectedPlane)
        val items = listOf(
            Triple(Icon.PLANE, "Hangar") { view.setScreen(PlaneSelectScreen(view)) },
            Triple(Icon.WORLD, "Worlds") { view.setScreen(ThemeSelectScreen(view)) },
            Triple(Icon.ROCKET, "Threats") { view.setScreen(MissileInfoScreen(view)) },
            Triple(Icon.TROPHY, "Ranks") { PlayGamesManager.showLeaderboard() }
        )
        val gap = u * 2.5f
        val cell = (w - 2 * m - gap * (items.size - 1)) / items.size
        items.forEachIndexed { i, (icon, label, action) ->
            val r = RectF(m + i * (cell + gap), base - rowH, m + i * (cell + gap) + cell, base)
            Ui.orb(c, r.centerX(), r.top + u * 6.2f, u * if (isPressed(r)) 5.8f else 6.2f, Ui.CARD, u)
            icon.draw(c, r.centerX(), r.top + u * 6.2f, u * 6.6f, Ui.TEXT)
            if (i == 0 && upgradeReady) Ui.circle(c, r.centerX() + u * 4.6f, r.top + u * 1.6f, u * 1.7f, Ui.GOLD)
            Ui.text(c, label, r.centerX(), r.bottom - u * 1.8f, u * 3.4f, Ui.TEXT, CENTER, bold = false, shadow = true)
            tap(r, action)
        }

        // Main action
        val campaign = GameData.isLevelMode
        val play = RectF(m, base - rowH - gap * 1.6f - u * 17f, w - m, base - rowH - gap * 1.6f)
        button(c, play, if (campaign) "PLAY LEVEL ${GameData.highestLevelUnlocked}" else "START ENDLESS", Icon.PLAY, Ui.GOLD) {
            if (GameData.isLevelMode) {
                view.setScreen(LevelSelectScreen(view, openCurrent = true))
            } else view.setScreen(GameScreen(view, levelConfig = null))
        }

        // Mode switch
        val tabs = RectF(m, play.top - gap * 1.4f - u * 12f, w - m, play.top - gap * 1.4f)
        Ui.surface(c, tabs, Ui.CARD, tabs.height() / 2f, u)
        val halfW = tabs.width() / 2f
        for ((i, label) in listOf("Campaign", "Endless").withIndex()) {
            val r = RectF(tabs.left + i * halfW + u, tabs.top + u, tabs.left + (i + 1) * halfW - u, tabs.bottom - u)
            val on = campaign == (i == 0)
            if (on) Ui.surface(c, r, Ui.SKY, r.height() / 2f, u, raised = false)
            Ui.text(c, label, r.centerX(), r.centerY(), u * 4.4f, if (on) Ui.INK else Ui.TEXT, CENTER)
            tap(r) { GameData.isLevelMode = i == 0 }
        }
        val note = if (campaign) "${GameData.totalCampaignStars} mission stars earned" else "Best score ${Ui.number(GameData.highScore)}"
        Ui.text(c, note, w / 2f, tabs.top - u * 5f, u * 4f, Ui.TEXT, CENTER, bold = false, shadow = true)
    }
}
