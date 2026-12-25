package com.royals.airescape.screen

import android.graphics.Canvas
import android.graphics.RectF
import com.royals.airescape.data.GameData
import com.royals.airescape.engine.GameSurfaceView
import com.royals.airescape.level.LevelConfig
import com.royals.airescape.level.LevelManager
import com.royals.airescape.level.LevelMode
import com.royals.airescape.ui.Icon
import com.royals.airescape.ui.Ui
import com.royals.airescape.ui.UiScreen

/**
 * Campaign map: 50 sectors of ten levels. Only the sectors on screen are drawn, so all 500 levels
 * scroll smoothly. Tapping a level shows its briefing before launch.
 */
class LevelSelectScreen(view: GameSurfaceView, openCurrent: Boolean = false) : UiScreen(view) {
    private val sectors = LevelManager.TOTAL_LEVELS / 10
    private var briefing: LevelConfig? = if (openCurrent) LevelManager.getLevel(GameData.highestLevelUnlocked) else null
    private var positioned = false

    // Star counts are read once instead of on every frame
    private val starCache = IntArray(LevelManager.TOTAL_LEVELS + 1) { if (it == 0) 0 else GameData.getLevelStars(it) }
    private val total = starCache.sum()

    private val sectorH get() = u * 66f
    private val listTop get() = top + u * 17f

    override fun onEnter() = Backdrop.reset()

    override fun onBackPressed(): Boolean {
        if (briefing != null) briefing = null else view.setScreen(MenuScreen(view))
        return true
    }

    override fun draw(c: Canvas) {
        Ui.scrim(c, w, 0f, h, 170, 200)
        scrollMax = sectors * sectorH + u * 20f - (bottom - listTop)
        val highest = GameData.highestLevelUnlocked
        if (!positioned) {
            positioned = true
            scrollTo(((highest - 1) / 10) * sectorH - u * 6f)
        }

        header(c, "Campaign", balance = false) { view.setScreen(MenuScreen(view)) }
        pill(c, w - u * 4f, top + u * 7.5f, Icon.STAR, "$total / ${LevelManager.TOTAL_LEVELS * 3}", Ui.GOLD)

        list(c, RectF(0f, listTop, w, h)) {
            val first = (scroll / sectorH).toInt().coerceIn(0, sectors - 1)
            val last = ((scroll + h) / sectorH).toInt().coerceIn(0, sectors - 1)
            for (s in first..last) sector(c, s, listTop + s * sectorH - scroll, highest)
        }

        // Shortcut back to the current level once it is scrolled away
        val currentY = ((highest - 1) / 10) * sectorH
        if (briefing == null && (currentY < scroll - sectorH || currentY > scroll + h - listTop)) {
            button(c, centred(w / 2f, bottom - u * 9f, u * 56f, u * 13f), "GO TO LEVEL $highest", Icon.PLANE) { scrollTo(currentY - u * 6f) }
        }
        briefing?.let { sheet(c, it) }
    }

    private fun sector(c: Canvas, s: Int, y: Float, highest: Int) {
        val m = u * 5f
        val firstLevel = s * 10 + 1
        val open = highest >= firstLevel
        val card = RectF(m, y, w - m, y + sectorH - u * 5f)
        Ui.card(c, card, u, if (open) Ui.CARD else Ui.CARD_SOFT)
        Ui.text(c, LevelManager.sectorName(firstLevel), card.left + u * 5f, y + u * 8f, u * 5.2f, if (open) Ui.TEXT else Ui.MUTED, maxWidth = card.width() * 0.62f)
        val got = (firstLevel..firstLevel + 9).sumOf { starCache[it] }
        if (open) {
            Ui.text(c, "$got / 30", card.right - u * 5f, y + u * 8f, u * 4f, Ui.GOLD, RIGHT)
        } else Icon.LOCK.draw(c, card.right - u * 7f, y + u * 8f, u * 5.4f, Ui.MUTED)

        val cell = (card.width() - u * 6f) / 5f
        for (i in 0 until 10) {
            val lvl = firstLevel + i
            val cx = card.left + u * 3f + cell * (i % 5 + 0.5f)
            val cy = y + u * 24f + (i / 5) * u * 23f
            val unlocked = lvl <= highest
            val boss = lvl % 10 == 0
            val r = centred(cx, cy, cell - u * 2.4f, u * 15f)
            val fill = when {
                lvl == highest -> Ui.GOLD
                !unlocked -> 0x26FFFFFF
                boss -> 0xFFB3263E.toInt()
                else -> 0xFF2C648C.toInt()
            }
            val round = u * 7f
            if (unlocked) Ui.orb(c, cx, cy, round, fill, u) else Ui.circle(c, cx, cy, round, 0x1CFFFFFF)
            if (boss) Ui.ring(c, cx, cy, round + u * 0.9f, Ui.RED, u * 0.5f)
            if (unlocked) {
                Ui.text(c, "$lvl", cx, cy, u * 6f, if (lvl == highest) Ui.INK else Ui.TEXT, CENTER)
                if (lvl == highest && starCache[lvl] == 0) {
                    Ui.text(c, "NEXT", cx, r.bottom + u * 3.6f, u * 3.3f, Ui.GOLD, CENTER)
                } else stars(c, cx, r.bottom + u * 3.6f, u * 4f, starCache[lvl])
                tap(RectF(r.left, r.top, r.right, r.bottom + u * 6f)) { briefing = LevelManager.getLevel(lvl) }
            } else {
                Icon.LOCK.draw(c, cx, cy - u * 1.6f, u * 5f, 0x80FFFFFF.toInt())
                Ui.text(c, "$lvl", cx, cy + u * 4.4f, u * 3.3f, 0x99FFFFFF.toInt(), CENTER, bold = false)
            }
        }
    }

    private fun sheet(c: Canvas, cfg: LevelConfig) {
        c.drawColor(0xA0050B16.toInt())
        modal()
        tap(RectF(0f, 0f, w, h)) { briefing = null }
        val m = u * 5f
        val card = RectF(m, bottom - u * if (cfg.hasBoss) 94f else 88f, w - m, bottom - u * 4f)
        Ui.card(c, card, u, 0xF7101C30.toInt())
        tap(card) {}
        val l = card.left + u * 6f; val r = card.right - u * 6f
        Ui.text(c, "Level ${cfg.levelNumber}", l, card.top + u * 10f, u * 8f)
        stars(c, r - u * 12f, card.top + u * 10f, u * 8f, starCache[cfg.levelNumber])
        Ui.text(c, cfg.title.substringAfter(": "), l, card.top + u * 19f, u * 4.4f, Ui.SKY, maxWidth = r - l)

        modeIcon(cfg.mode).draw(c, l + u * 4f, card.top + u * 32f, u * 8f, Ui.GOLD)
        Ui.paragraph(c, goal(cfg), l + u * 11f, card.top + u * 25.5f, r - l - u * 11f, u * 4.1f, Ui.TEXT)
        val best = GameData.getLevelHighScore(cfg.levelNumber)
        Ui.text(c, "Reward", l, card.top + u * 46f, u * 3.8f, Ui.MUTED, bold = false)
        Ui.text(c, "${cfg.rewardCoins} coins", r, card.top + u * 46f, u * 4f, Ui.TEXT, RIGHT)
        Ui.text(c, "Best score", l, card.top + u * 53f, u * 3.8f, Ui.MUTED, bold = false)
        Ui.text(c, if (best > 0) Ui.number(best) else "Not flown yet", r, card.top + u * 53f, u * 4f, Ui.TEXT, RIGHT)
        if (cfg.hasBoss) {
            Icon.WARNING.draw(c, l + u * 2.5f, card.top + u * 61f, u * 5f, Ui.RED)
            Ui.text(c, "Titan boss guards the exit", l + u * 7f, card.top + u * 61f, u * 3.9f, Ui.RED, bold = false)
        }
        button(c, RectF(l, card.bottom - u * 20f, r, card.bottom - u * 5f), "FLY", Icon.PLAY, Ui.GOLD) {
            view.setScreen(GameScreen(view, levelConfig = cfg))
        }
    }

    private fun modeIcon(m: LevelMode) = when (m) {
        LevelMode.CANYON_RUN -> Icon.WORLD
        LevelMode.CHECKPOINT_RECON -> Icon.TARGET
        LevelMode.STEALTH_RADAR -> Icon.SIGNAL
        LevelMode.TARGET_STRIKE -> Icon.TARGET
        LevelMode.LOCKDOWN_SURVIVAL -> Icon.HOURGLASS
    }

    companion object {
        /** One plain sentence describing how the level is won. */
        fun goal(cfg: LevelConfig): String = when (cfg.mode) {
            LevelMode.CANYON_RUN -> "Fly ${cfg.distanceMeters} m through the canyon${if (cfg.hasBoss) " and defeat the Titan." else " to the finish."}"
            LevelMode.CHECKPOINT_RECON -> "Fly through all ${cfg.reconRingsCount} rings, then reach the exit."
            LevelMode.STEALTH_RADAR -> "Slip past ${cfg.radarConesCount} radar beams. Being seen calls in missiles."
            LevelMode.TARGET_STRIKE -> "Destroy all ${cfg.targetDronesCount} drones to open the exit. Your gun fires on its own."
            LevelMode.LOCKDOWN_SURVIVAL -> "Stay alive for ${cfg.lockdownDurationSec.toInt()} seconds, then enter the portal."
        }
    }
}
