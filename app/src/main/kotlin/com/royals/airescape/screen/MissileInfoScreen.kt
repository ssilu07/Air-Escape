package com.royals.airescape.screen

import android.graphics.Canvas
import android.graphics.RectF
import com.royals.airescape.engine.GameSurfaceView
import com.royals.airescape.engine.gl.Meshes
import com.royals.airescape.ui.Icon
import com.royals.airescape.ui.Ui
import com.royals.airescape.ui.UiScreen

/** Field guide to the missiles, each shown as its real in-game model. */
class MissileInfoScreen(view: GameSurfaceView) : UiScreen(view) {
    private class Threat(val name: String, val mesh: Int, val zoom: Float, val summary: String, val facts: List<String>)

    private val threats = listOf(
        Threat("Homing", Meshes.MISSILE_HOMING, 150f, "Tracks your plane steadily", listOf("Speeds up the longer it flies", "Turns wide: cut inside its curve", "Lure two of them into each other")),
        Threat("Straight", Meshes.MISSILE_STRAIGHT, 150f, "Fast rocket on a fixed line", listOf("The fastest missile", "Never changes direction", "One sidestep is enough")),
        Threat("Bouncing", Meshes.MISSILE_BOUNCING, 150f, "Ricochets around the area", listOf("Bounces off canyon walls", "Keeps its speed every time", "Burns out after four bounces")),
        Threat("Cluster", Meshes.MISSILE_CLUSTER, 150f, "Splits when destroyed", listOf("Homes in like a normal missile", "Breaks into three small ones", "Destroy it from a distance")),
        Threat("Stealth", Meshes.MISSILE_STEALTH, 150f, "Fades in and out of sight", listOf("Keeps tracking while hidden", "Shows itself for about a second", "Remember where it was heading")),
        Threat("Titan", Meshes.BOSS, 430f, "Boss of every tenth level", listOf("Takes many hits to bring down", "Your plane gets a gun for the fight", "The exit opens once it is destroyed"))
    )
    private var index = 0
    override val backTarget = { MenuScreen(view) }

    override fun onEnter() { Backdrop.reset(); show(0) }
    override fun onExit() = Backdrop.reset()
    override fun onSwipe(direction: Int) = show(index + direction)

    private fun show(i: Int) {
        index = (i + threats.size) % threats.size
        Backdrop.meshId = threats[index].mesh
        Backdrop.distance = threats[index].zoom
        Backdrop.aimBelow = threats[index].zoom * 0.10f
    }

    override fun draw(c: Canvas) {
        Ui.scrim(c, w, 0f, h * 0.22f, 150, 0)
        header(c, "Threats", balance = false) { view.setScreen(MenuScreen(view)) }
        val t = threats[index]
        iconButton(c, u * 9f, h * 0.42f, Icon.PREV) { show(index - 1) }
        iconButton(c, w - u * 9f, h * 0.42f, Icon.NEXT) { show(index + 1) }

        val card = RectF(u * 5f, bottom - u * 62f, w - u * 5f, bottom - u * 3f)
        Ui.card(c, card, u)
        val l = card.left + u * 5f; val r = card.right - u * 5f
        Ui.text(c, t.name, l, card.top + u * 8f, u * 7f)
        Ui.text(c, "${index + 1} of ${threats.size}", r, card.top + u * 8f, u * 3.8f, Ui.MUTED, RIGHT, bold = false)
        Ui.text(c, t.summary, l, card.top + u * 16.5f, u * 4.4f, Ui.SKY, bold = false, maxWidth = r - l)
        t.facts.forEachIndexed { i, f ->
            val y = card.top + u * (27f + i * 8f)
            Ui.circle(c, l + u * 1.5f, y, u * 0.9f, Ui.GOLD)
            Ui.text(c, f, l + u * 5f, y, u * 4.1f, bold = false, maxWidth = r - l - u * 5f)
        }
        val cell = (r - l) / threats.size
        for (i in threats.indices) {
            val x = l + cell * i
            val seg = RectF(x + u * 0.8f, card.bottom - u * 7f, x + cell - u * 0.8f, card.bottom - u * 5.8f)
            Ui.box(c, seg, if (i == index) Ui.SKY else 0x33FFFFFF, u)
            tap(RectF(x, card.bottom - u * 11f, x + cell, card.bottom - u * 1.5f)) { show(i) }
        }
    }
}
