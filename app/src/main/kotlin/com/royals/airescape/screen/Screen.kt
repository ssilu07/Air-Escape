package com.royals.airescape.screen

import android.graphics.Canvas
import android.view.MotionEvent
import com.royals.airescape.engine.MusicPlayer
import com.royals.airescape.engine.gl.Frame

/** Contract for all game screens (menu, gameplay, wallet and so on). */
interface Screen {
    /** Piece that plays while this screen is open. */
    val music: MusicPlayer.Track get() = MusicPlayer.Track.MENU

    fun update(dt: Float)

    /** Fills the 3D world shown behind the interface. */
    fun buildScene(frame: Frame) = Backdrop.build(frame)

    /** Draws the interface on top of the 3D world. */
    fun render(canvas: Canvas)
    fun onTouchEvent(event: MotionEvent): Boolean
    fun onEnter() {}
    fun onExit() {}
    fun onSizeChanged(width: Float, height: Float) {}

    /** Return true if the screen handled the back press. */
    fun onBackPressed(): Boolean = false
}
