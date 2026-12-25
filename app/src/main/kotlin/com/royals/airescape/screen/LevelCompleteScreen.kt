package com.royals.airescape.screen

import android.graphics.Canvas
import android.graphics.RectF
import com.royals.airescape.data.Constants
import com.royals.airescape.data.GameData
import com.royals.airescape.data.Parts
import com.royals.airescape.engine.GameSurfaceView
import com.royals.airescape.engine.SoundManager
import com.royals.airescape.level.LevelConfig
import com.royals.airescape.level.LevelManager
import com.royals.airescape.ui.Icon
import com.royals.airescape.ui.Ui
import com.royals.airescape.ui.UiScreen
import kotlin.math.sin

/** Victory screen. Creating it saves the result, so it must be created exactly once per win. */
class LevelCompleteScreen(
    view: GameSurfaceView,
    private val levelConfig: LevelConfig,
    private val starsCollected: Int,
    private val score: Int,
    private val flawless: Boolean,
    private val survivalTime: Float,
    starsAvailable: Int,
    flightParts: Int
) : UiScreen(view) {

    // Scales with what the level really contains, so three stars are always possible and never free
    private val target = maxOf(levelConfig.targetStars, starsAvailable * 6 / 10).coerceAtMost(starsAvailable).coerceAtLeast(1)
    private val halfDone = starsCollected * 2 >= target
    private val best = flawless || starsCollected >= target
    private val starsEarned = 1 + (if (halfDone) 1 else 0) + (if (best) 1 else 0)
    override val backTarget = { LevelSelectScreen(view) }

    private val partsEarned = flightParts + Parts.forLevel(levelConfig.levelNumber, firstTime = GameData.getLevelStars(levelConfig.levelNumber) == 0)

    init {
        GameData.parts += partsEarned
        GameData.setLevelStars(levelConfig.levelNumber, starsEarned)
        GameData.setLevelHighScore(levelConfig.levelNumber, score)
        GameData.highestLevelUnlocked = (levelConfig.levelNumber + 1).coerceAtMost(LevelManager.TOTAL_LEVELS)
        GameData.totalStars += starsCollected
        GameData.addCoins(levelConfig.rewardCoins + starsCollected * Constants.COINS_PER_STAR)
        SoundManager.playPowerUp()
    }

    override fun onEnter() {
        Backdrop.reset()
        Backdrop.themeId = levelConfig.themeId
        Backdrop.aimBelow = 120f
    }

    override fun onExit() = Backdrop.reset()

    override fun draw(c: Canvas) {
        Ui.scrim(c, w, 0f, h, 90, 200)
        val m = u * 5f
        val card = RectF(m, bottom - u * 128f, w - m, bottom - u * 3f)
        Ui.text(c, "LEVEL ${levelConfig.levelNumber} CLEARED", w / 2f, card.top - u * 9f, u * 8f, Ui.TEXT, CENTER, maxWidth = w - 2 * m, shadow = true)
        Ui.card(c, card, u)

        // Stars pop in one after another
        for (i in 0 until 3) {
            val t = ((time - 0.25f - i * 0.28f) / 0.32f).coerceIn(0f, 1f)
            val pop = t * (1f + 0.35f * sin(t * Math.PI.toFloat()))
            val x = w / 2f + (i - 1) * u * 21f
            val y = card.top + u * if (i == 1) 14f else 17f
            Icon.STAR.draw(c, x, y, u * 20f, 0x33FFFFFF)
            if (i < starsEarned) Icon.STAR.draw(c, x, y, u * 20f * pop, Ui.GOLD)
        }

        val l = card.left + u * 6f; val r = card.right - u * 6f
        condition(c, "Reached the exit", true, l, r, card.top + u * 35f)
        condition(c, "Stars collected: $starsCollected of ${(target + 1) / 2}", halfDone, l, r, card.top + u * 43f)
        condition(c, if (flawless) "No damage taken" else "No damage, or $target stars", best, l, r, card.top + u * 51f)

        val count = ((time - 0.3f) / 0.8f).coerceIn(0f, 1f)
        val tiles = listOf(
            "Score" to Ui.number((score * count).toInt()),
            "Time" to Ui.clock(survivalTime.toInt()),
            "Coins" to "+${((levelConfig.rewardCoins + starsCollected) * count).toInt()}",
            "Parts" to "+${(partsEarned * count).toInt()}"
        )
        val gap = u * 2.5f
        val cell = (r - l - 3 * gap) / 4f
        tiles.forEachIndexed { i, (label, value) ->
            val t = RectF(l + i * (cell + gap), card.top + u * 59f, l + i * (cell + gap) + cell, card.top + u * 77f)
            Ui.box(c, t, 0x1FFFFFFF, u * 3f)
            Ui.text(c, value, t.centerX(), t.top + u * 7f, u * 6f, if (i == 2) Ui.GOLD else if (i == 3) Ui.SKY else Ui.TEXT, CENTER, maxWidth = cell - u * 3f)
            Ui.text(c, label, t.centerX(), t.top + u * 13.5f, u * 3.6f, Ui.MUTED, CENTER, bold = false)
        }

        val more = levelConfig.levelNumber < LevelManager.TOTAL_LEVELS
        button(c, RectF(l, card.top + u * 83f, r, card.top + u * 99f), if (more) "NEXT LEVEL" else "CAMPAIGN MAP", Icon.PLAY, Ui.GOLD) {
            view.setScreen(if (more) GameScreen(view, LevelManager.getLevel(levelConfig.levelNumber + 1)) else LevelSelectScreen(view))
        }
        val half = (r - l - gap) / 2f
        ghost(c, RectF(l, card.top + u * 103f, l + half, card.top + u * 117f), "REPLAY", Icon.RETRY) { view.setScreen(GameScreen(view, levelConfig)) }
        ghost(c, RectF(r - half, card.top + u * 103f, r, card.top + u * 117f), "MAP", Icon.WORLD) { view.setScreen(LevelSelectScreen(view)) }
    }

    private fun condition(c: Canvas, label: String, met: Boolean, l: Float, r: Float, y: Float) {
        Icon.STAR.draw(c, l + u * 3f, y, u * 6f, if (met) Ui.GOLD else 0x40FFFFFF)
        Ui.text(c, label, l + u * 9f, y, u * 4.1f, if (met) Ui.TEXT else Ui.MUTED, bold = false, maxWidth = r - l - u * 9f)
    }
}
