package com.royals.airescape.ui

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import com.royals.airescape.data.GameData
import com.royals.airescape.engine.GameSurfaceView
import com.royals.airescape.screen.Backdrop
import com.royals.airescape.screen.Screen
import kotlin.math.abs
import kotlin.math.exp

/**
 * Base for screens made of buttons. Buttons are declared while drawing, together with their action,
 * so what is visible and what can be tapped can never drift apart.
 *
 * A tap counts on release, which lets people slide off a button to cancel and drag lists freely.
 */
abstract class UiScreen(protected val view: GameSurfaceView) : Screen {

    protected var w = 0f
    protected var h = 0f

    /** One hundredth of the layout width. All sizes derive from it. */
    protected var u = 1f
    protected var time = 0f
    protected val top: Float get() = GameSurfaceView.safeInsetTop
    protected val bottom: Float get() = h - GameSurfaceView.safeInsetBottom

    private class Hit(val rect: RectF, val action: () -> Unit)

    private var hits = ArrayList<Hit>()
    private var clip: RectF? = null
    private var pressed: Hit? = null
    private var downX = 0f
    private var downY = 0f
    private var lastY = 0f
    private var lastTime = 0L
    private var dragging = false

    // Vertical scrolling
    protected var scroll = 0f
    protected var scrollMax = 0f
    private var velocity = 0f

    protected abstract fun draw(c: Canvas)
    protected open fun onSwipe(direction: Int) {}
    protected open val backTarget: (() -> Screen)? = null

    override fun update(dt: Float) {
        time += dt
        Backdrop.advance(dt)
        if (!dragging && abs(velocity) > 5f) {
            scrollTo(scroll + velocity * dt)
            velocity *= exp(-3.2f * dt)
        }
    }

    protected fun scrollTo(y: Float) {
        scroll = y.coerceIn(0f, scrollMax.coerceAtLeast(0f))
    }

    override fun render(canvas: Canvas) {
        if (w <= 0f) return
        hits.clear()
        clip = null
        draw(canvas)
    }

    override fun onSizeChanged(width: Float, height: Float) {
        w = width; h = height
        u = minOf(width, height * 0.56f) / 100f
    }

    override fun onBackPressed(): Boolean {
        val target = backTarget ?: return false
        view.setScreen(target())
        return true
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x; downY = event.y; lastY = event.y; lastTime = event.eventTime
                dragging = false
                velocity = 0f
                pressed = hits.lastOrNull { it.rect.contains(event.x, event.y) }
            }
            MotionEvent.ACTION_MOVE -> {
                val slop = u * 2.2f
                if (!dragging && (abs(event.y - downY) > slop || abs(event.x - downX) > slop)) {
                    dragging = true
                    pressed = null
                    lastY = event.y
                }
                if (dragging && scrollMax > 0f) {
                    val dy = lastY - event.y
                    val dt = (event.eventTime - lastTime).coerceAtLeast(1L) / 1000f
                    scrollTo(scroll + dy)
                    velocity = velocity * 0.4f + (dy / dt) * 0.6f
                }
                lastY = event.y; lastTime = event.eventTime
            }
            MotionEvent.ACTION_UP -> {
                val hit = pressed
                pressed = null
                if (dragging) {
                    val dx = event.x - downX
                    if (abs(dx) > w * 0.14f && abs(dx) > abs(event.y - downY) * 1.4f) onSwipe(if (dx < 0) 1 else -1)
                } else if (hit != null && hit.rect.contains(event.x, event.y)) hit.action()
                dragging = false
            }
            MotionEvent.ACTION_CANCEL -> { pressed = null; dragging = false }
        }
        return true
    }

    // ---- Building blocks ----

    /** Registers a tappable area. Inside a scrolling list only its visible part reacts. */
    protected fun tap(r: RectF, action: () -> Unit) {
        val area = RectF(r)
        clip?.let { if (!area.intersect(it)) return }
        hits.add(Hit(area, action))
    }

    /** Swallows taps on everything declared before it, for dialogs and sheets. */
    protected fun modal() {
        hits.clear()
    }

    protected fun isPressed(r: RectF): Boolean = pressed != null && !dragging && r.contains(downX, downY)

    protected inline fun list(c: Canvas, area: RectF, content: () -> Unit) {
        c.save()
        c.clipRect(area)
        beginClip(area)
        content()
        beginClip(null)
        c.restore()
    }

    @PublishedApi
    internal fun beginClip(r: RectF?) { clip = r }

    protected fun button(
        c: Canvas, r: RectF, label: String, icon: Icon? = null, color: Int = Ui.SKY, textColor: Int = Ui.INK,
        enabled: Boolean = true, action: () -> Unit
    ) {
        val down = enabled && isPressed(r)
        val rad = r.height() / 2f
        c.save()
        if (down) c.scale(0.97f, 0.97f, r.centerX(), r.centerY())
        val a = if (enabled) 1f else 0.45f
        Ui.surface(c, r, Ui.alpha(color, a), rad, u, raised = enabled)
        val size = (r.height() * 0.36f).coerceIn(u * 3.4f, u * 5.4f)
        val iconSize = size * 1.5f
        val room = r.width() - u * 6f - if (icon != null) iconSize + u * 1.6f else 0f
        val tw = minOf(Ui.measure(label, size), room)
        val total = tw + if (icon != null) iconSize + u * 1.6f else 0f
        var x = r.centerX() - total / 2f
        if (icon != null) {
            icon.draw(c, x + iconSize / 2f, r.centerY(), iconSize, textColor)
            x += iconSize + u * 1.6f
        }
        Ui.text(c, label, x, r.centerY(), size, textColor, maxWidth = room)
        c.restore()
        if (enabled) tap(r, action)
    }

    /** Quiet button for secondary choices. */
    protected fun ghost(c: Canvas, r: RectF, label: String, icon: Icon? = null, action: () -> Unit) {
        button(c, r, label, icon, Ui.CARD, Ui.TEXT, action = action)
    }

    protected fun iconButton(c: Canvas, cx: Float, cy: Float, icon: Icon, action: () -> Unit) {
        val rad = u * 6f
        val r = RectF(cx - rad, cy - rad, cx + rad, cy + rad)
        Ui.orb(c, cx, cy, if (isPressed(r)) rad * 0.94f else rad, Ui.CARD, u)
        icon.draw(c, cx, cy, rad * 1.05f, Ui.TEXT)
        tap(RectF(r).apply { inset(-u * 1.5f, -u * 1.5f) }, action)
    }

    /** Back arrow, title and the star balance. Returns the y below the header. */
    protected fun header(c: Canvas, title: String, balance: Boolean = true, back: () -> Unit): Float {
        val cy = top + u * 7.5f
        iconButton(c, u * 10f, cy, Icon.BACK, back)
        var right = w - u * 4f
        if (balance) right -= pill(c, right, cy, Icon.STAR, Ui.number(GameData.totalStars), Ui.GOLD) + u * 2f
        Ui.text(c, title, u * 19f, cy, u * 6f, maxWidth = right - u * 19f, shadow = true)
        return cy + u * 9f
    }

    /** Right-aligned value pill; returns its width. */
    protected fun pill(c: Canvas, right: Float, cy: Float, icon: Icon, value: String, color: Int, action: (() -> Unit)? = null): Float {
        val size = u * 4f
        val width = Ui.measure(value, size) + u * 11f
        val r = RectF(right - width, cy - u * 4f, right, cy + u * 4f)
        Ui.surface(c, r, Ui.CARD, u * 4f, u)
        icon.draw(c, r.left + u * 4.6f, cy, u * 5f, color)
        Ui.text(c, value, r.left + u * 8f, cy, size)
        if (action != null) tap(r, action)
        return width
    }

    protected fun stars(c: Canvas, cx: Float, cy: Float, size: Float, earned: Int) {
        for (i in 0 until 3) Icon.STAR.draw(c, cx + (i - 1) * size * 1.05f, cy, size, if (i < earned) Ui.GOLD else 0x40FFFFFF)
    }

    protected fun centred(cx: Float, cy: Float, width: Float, height: Float) =
        RectF(cx - width / 2f, cy - height / 2f, cx + width / 2f, cy + height / 2f)

    protected val CENTER = Paint.Align.CENTER
    protected val RIGHT = Paint.Align.RIGHT
}
