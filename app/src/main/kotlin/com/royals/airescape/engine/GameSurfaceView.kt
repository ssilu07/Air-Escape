package com.royals.airescape.engine

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.opengl.GLSurfaceView
import android.view.Choreographer
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import com.royals.airescape.data.GameData
import com.royals.airescape.engine.gl.FrameQueue
import com.royals.airescape.engine.gl.Palette
import com.royals.airescape.engine.gl.Terrain
import com.royals.airescape.engine.gl.WorldRenderer
import com.royals.airescape.screen.MenuScreen
import com.royals.airescape.screen.Screen

/**
 * Hosts the game: a 3D OpenGL surface at the back and a transparent canvas for menus and HUD on top.
 *
 * Input, simulation and scene building all run on the main thread, paced by the display. The GL
 * thread only ever sees finished frames, so neither side can observe half-updated game state.
 */
@SuppressLint("ViewConstructor")
class GameSurfaceView(context: Context) : FrameLayout(context), Choreographer.FrameCallback {

    private val frames = FrameQueue()
    private val renderer = WorldRenderer(frames)
    private val world = GLSurfaceView(context).apply {
        setEGLContextClientVersion(2)
        setEGLConfigChooser(WorldRenderer.ConfigChooser())
        preserveEGLContextOnPause = true
        setRenderer(renderer)
        renderMode = GLSurfaceView.RENDERMODE_WHEN_DIRTY
    }
    private val startSky = Paint()
    private val overlay = object : View(context) {
        override fun onDraw(canvas: Canvas) {
            // Sky stands in for the 3D world while the graphics driver is still starting up
            if (!renderer.started) canvas.drawPaint(startSky)
            currentScreen?.render(canvas)
        }
    }

    var currentScreen: Screen? = null
        private set

    private var running = false
    private var lastNanos = 0L
    private var accumulator = 0f

    /** True once the ground near the camera can be seen. */
    fun isLandscapeReady(terrain: Terrain): Boolean = renderer.readyTerrain === terrain

    init {
        isFocusable = true
        isFocusableInTouchMode = true
        addView(world, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(overlay, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    companion object {
        /** Very sharp displays render the world at this width; menus stay at native resolution. */
        private const val MAX_WORLD_WIDTH = 1080
        private const val STEP = 1f / 60f

        var screenWidth: Int = 0
            private set
        var screenHeight: Int = 0
            private set
        var safeInsetTop: Float = 0f
        var safeInsetBottom: Float = 0f
        var bannerHeight: Float = 0f
    }

    // ---- Public API ----

    fun setScreen(screen: Screen) {
        currentScreen?.onExit()
        currentScreen = screen
        MusicPlayer.duck(false)
        MusicPlayer.play(screen.music)
        if (screenWidth > 0 && screenHeight > 0) {
            screen.onSizeChanged(screenWidth.toFloat(), screenHeight.toFloat())
        }
        screen.onEnter()
        overlay.invalidate()
    }

    fun resume() {
        world.onResume()
        MusicPlayer.setEnabled(GameData.musicEnabled)
        MusicPlayer.resume(context)
        if (!running) {
            running = true
            lastNanos = 0L
            Choreographer.getInstance().postFrameCallback(this)
        }
    }

    fun pause() {
        currentScreen?.onExit()
        MusicPlayer.pause()
        running = false
        Choreographer.getInstance().removeFrameCallback(this)
        world.onPause()
    }

    fun resumeScreen() {
        currentScreen?.onEnter()
    }

    // ---- Layout ----

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w <= 0 || h <= 0) return
        screenWidth = w
        screenHeight = h
        val sky = Palette.of(0)
        startSky.shader = LinearGradient(0f, 0f, 0f, h.toFloat(), sky.skyTop, sky.fog, Shader.TileMode.CLAMP)
        val shortSide = minOf(w, h)
        if (shortSide > MAX_WORLD_WIDTH) {
            val k = MAX_WORLD_WIDTH / shortSide.toFloat()
            world.holder.setFixedSize((w * k).toInt(), (h * k).toInt())
        } else {
            world.holder.setSizeFromLayout()
        }
        val screen = currentScreen
        if (screen == null) setScreen(MenuScreen(this)) else screen.onSizeChanged(w.toFloat(), h.toFloat())
    }

    // ---- Frame loop ----

    override fun doFrame(now: Long) {
        if (!running) return
        Choreographer.getInstance().postFrameCallback(this)
        val elapsed = if (lastNanos == 0L) STEP else ((now - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.1f)
        lastNanos = now
        accumulator += elapsed
        // Tolerance keeps a 60 Hz display at exactly one step per picture
        while (accumulator >= STEP * 0.98f) {
            accumulator -= STEP
            currentScreen?.update(STEP)
        }
        accumulator = accumulator.coerceAtLeast(0f)
        val screen = currentScreen ?: return
        frames.acquire()?.let { frame ->
            screen.buildScene(frame)
            frames.publish(frame)
            world.requestRender()
        }
        overlay.invalidate()
    }

    // ---- Touch ----

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean =
        currentScreen?.onTouchEvent(event) ?: super.onTouchEvent(event)
}
