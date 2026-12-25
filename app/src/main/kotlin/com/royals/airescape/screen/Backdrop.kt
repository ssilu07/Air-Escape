package com.royals.airescape.screen

import com.royals.airescape.data.GameData
import com.royals.airescape.engine.GameSurfaceView
import com.royals.airescape.engine.gl.Camera3D
import com.royals.airescape.engine.gl.Frame
import com.royals.airescape.engine.gl.Meshes
import com.royals.airescape.engine.gl.Terrain
import kotlin.math.cos
import kotlin.math.sin

/** Live 3D scene behind the menus: the chosen plane cruising over the chosen world. */
object Backdrop {
    /** Overrides for previews; null follows the player's selection. */
    var planeId: Int? = null
    var themeId: Int? = null

    /** Shows this model instead of the plane. */
    var meshId: Int? = null

    /** Camera distance; smaller shows the plane larger. */
    var distance = 520f

    /** How far below the plane the camera aims, which moves the plane up the screen. */
    var aimBelow = 78f

    /** Heading of the camera around the plane, eased toward its target so screens blend smoothly. */
    private var shownDistance = 520f
    private var shownAim = 78f
    private var time = 0f
    private val camera = Camera3D()
    private var terrain: Terrain? = null

    fun reset() {
        planeId = null
        themeId = null
        meshId = null
        distance = 520f
        aimBelow = 78f
    }

    fun advance(dt: Float) {
        time += dt
        val k = (dt * 5f).coerceAtMost(1f)
        shownDistance += (distance - shownDistance) * k
        shownAim += (aimBelow - shownAim) * k
    }

    fun build(frame: Frame) {
        val theme = themeId ?: GameData.selectedTheme
        val ground = terrain?.takeIf { it.theme == theme } ?: Terrain(theme, null, 77).also { terrain = it }
        val z = -(time * 230f) % 400000f
        val sway = sin(time * 0.7f)
        val y = 30f + sin(time * 1.1f) * 7f
        val a = 2.45f + sin(time * 0.16f) * 0.45f
        val d = shownDistance
        camera.look(
            sin(a) * d, y + d * 0.34f, z + cos(a) * d,
            0f, y - shownAim, z, 45f,
            GameSurfaceView.screenWidth.toFloat(), GameSurfaceView.screenHeight.toFloat()
        )
        frame.begin(camera, theme, time, ground)
        val id = planeId ?: GameData.selectedPlane
        val roll = sway * 0.22f
        val shadow = ground.heightAt(0f, z) + 4f
        val model = meshId
        if (model != null) {
            frame.mesh(model, 0f, y, z, yaw = -sway * 0.06f, roll = time * 0.8f, shadowOn = shadow)
        } else {
            frame.mesh(Meshes.PLANE_FIRST + id, 0f, y, z, yaw = -sway * 0.06f, pitch = 0.03f, roll = roll, shadowOn = shadow)
            PlaneFx.exhaust(frame, id, 0f, y, z, 0f, roll, time, false)
        }
        for (i in 0 until 12) {
            val cz = z - 3400f + ((i * 977f + time * 90f) % 5200f)
            val cx = ((i * 653) % 2600) - 1300f
            frame.sprite(cx, -190f - (i % 4) * 25f, cz, 210f + (i % 3) * 70f, -1, 0.30f, Frame.SMOKE, false)
        }
    }
}
