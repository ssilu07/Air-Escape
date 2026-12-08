package com.royals.airescape.level

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Defines and renders the Left & Right flight corridor boundaries for Level Mode.
 * Prevents the player from flying off to the sides to bypass obstacles, and renders
 * distinct sector wall architecture ([WallPattern]) across Levels 1-100+.
 */
class CorridorWall(
    val targetDistance: Float,
    val corridorWidth: Float,
    val curveAmplitude: Float = 0f,
    val curveFreq: Float = 0.0012f,
    val accentColor: Int = 0xFF00E5FF.toInt(),
    val zoneColor: Int = 0xBB1A0610.toInt(),
    val wallPattern: WallPattern = WallPattern.ENERGY_STRIPES
) {
    val halfWidth: Float = corridorWidth / 2f
    private var animTimer: Float = 0f

    private val dangerZonePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val stripePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 6f
    }
    private val railGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 18f
        strokeCap = Paint.Cap.ROUND
    }
    private val railSecondaryPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 5f
        strokeCap = Paint.Cap.ROUND
    }
    private val railCorePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        style = Paint.Style.STROKE
        strokeWidth = 4.5f
        strokeCap = Paint.Cap.ROUND
    }
    private val pylonPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val detailFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val leftPath = Path()
    private val rightPath = Path()
    private val leftZonePath = Path()
    private val rightZonePath = Path()
    private val detailPath = Path()

    fun update(dt: Float) {
        animTimer += dt
    }

    /**
     * Smoothly curved corridor center X at world coordinate [y].
     * Always smoothly returns to 0f near spawn (y >= -200) and near finish line (y <= -targetDistance + 400).
     */
    fun getCenterX(y: Float): Float {
        if (curveAmplitude == 0f || targetDistance <= 0f) return 0f
        val progress = ((-y) / targetDistance).coerceIn(0f, 1f)
        val envelope = sin(progress * PI).toFloat().coerceIn(0f, 1f)
        val smoothEnv = envelope * envelope
        return sin((-y) * curveFreq) * curveAmplitude * smoothEnv
    }

    fun getLeftX(y: Float): Float = getCenterX(y) - halfWidth

    fun getRightX(y: Float): Float = getCenterX(y) + halfWidth

    fun render(canvas: Canvas, cameraX: Float, cameraY: Float, screenWidth: Float, screenHeight: Float) {
        val step = 90f
        val topY = ((cameraY - 180f) / step).toInt() * step
        val bottomY = cameraY + screenHeight + 180f
        val farLeft = cameraX - 200f
        val farRight = cameraX + screenWidth + 200f

        leftPath.reset()
        rightPath.reset()
        leftZonePath.reset()
        rightZonePath.reset()

        var first = true
        var y = topY
        var segIdx = (topY / step).toInt()
        while (y <= bottomY) {
            val jag = when (wallPattern) {
                WallPattern.CANYON_ROCK -> ((segIdx * 37 % 5) - 2) * 10f
                WallPattern.CRYSTAL_SHARDS -> if (segIdx % 2 == 0) 14f else -8f
                else -> 0f
            }
            val lx = getLeftX(y) + jag
            val rx = getRightX(y) - jag
            if (first) {
                leftPath.moveTo(lx, y)
                rightPath.moveTo(rx, y)
                leftZonePath.moveTo(farLeft, y)
                leftZonePath.lineTo(lx, y)
                rightZonePath.moveTo(farRight, y)
                rightZonePath.lineTo(rx, y)
                first = false
            } else {
                leftPath.lineTo(lx, y)
                rightPath.lineTo(rx, y)
                leftZonePath.lineTo(lx, y)
                rightZonePath.lineTo(rx, y)
            }
            y += step
            segIdx++
        }
        val endY = y - step
        leftZonePath.lineTo(farLeft, endY)
        leftZonePath.close()
        rightZonePath.lineTo(farRight, endY)
        rightZonePath.close()

        val pulse = 0.65f + 0.35f * sin(animTimer * 5f).toFloat()

        // 1. Out-of-bounds danger zone fill
        dangerZonePaint.color = zoneColor
        canvas.drawPath(leftZonePath, dangerZonePaint)
        canvas.drawPath(rightZonePath, dangerZonePaint)

        // 2. Pattern-specific architectural details along the walls
        renderWallPatternDetails(canvas, cameraX, cameraY, screenWidth, bottomY, pulse)

        // 3. Glowing boundary rails
        railGlowPaint.color = accentColor
        railGlowPaint.alpha = (155 * pulse).toInt().coerceIn(70, 230)
        canvas.drawPath(leftPath, railGlowPaint)
        canvas.drawPath(rightPath, railGlowPaint)

        railCorePaint.alpha = 235
        canvas.drawPath(leftPath, railCorePaint)
        canvas.drawPath(rightPath, railCorePaint)

        // 4. Periodic wall pylons / beacons
        val pylonStep = 280f
        val startPylonY = ((cameraY - 280f) / pylonStep).toInt() * pylonStep
        var py = startPylonY
        var idx = (startPylonY / pylonStep).toInt()
        while (py <= bottomY) {
            val lx = getLeftX(py)
            val rx = getRightX(py)
            val lit = ((idx + (animTimer * 4f).toInt()) % 3) == 0
            pylonPaint.color = if (lit) 0xFFFFFFFF.toInt() else accentColor
            pylonPaint.alpha = if (lit) 255 else 195
            if (lx in (cameraX - 50f)..(cameraX + screenWidth + 50f)) {
                drawPylonMarker(canvas, lx, py, lit, isLeft = true)
            }
            if (rx in (cameraX - 50f)..(cameraX + screenWidth + 50f)) {
                drawPylonMarker(canvas, rx, py, lit, isLeft = false)
            }
            py += pylonStep
            idx++
        }
    }

    private fun renderWallPatternDetails(
        canvas: Canvas,
        cameraX: Float,
        cameraY: Float,
        screenWidth: Float,
        bottomY: Float,
        pulse: Float
    ) {
        when (wallPattern) {
            WallPattern.ENERGY_STRIPES -> {
                stripePaint.color = accentColor
                stripePaint.alpha = (70 * pulse).toInt().coerceIn(30, 115)
                val stripeStep = 130f
                var sy = ((cameraY - 200f) / stripeStep).toInt() * stripeStep
                while (sy <= bottomY) {
                    val lx = getLeftX(sy)
                    val rx = getRightX(sy)
                    if (lx > cameraX - 180f) canvas.drawLine(lx - 10f, sy, lx - 95f, sy + 55f, stripePaint)
                    if (rx < cameraX + screenWidth + 180f) canvas.drawLine(rx + 10f, sy, rx + 95f, sy + 55f, stripePaint)
                    sy += stripeStep
                }
            }
            WallPattern.CANYON_ROCK -> {
                // Stratified geological ridges parallel to canyon wall
                stripePaint.color = accentColor
                stripePaint.alpha = 55
                val step = 150f
                var sy = ((cameraY - 200f) / step).toInt() * step
                while (sy <= bottomY) {
                    val lx = getLeftX(sy)
                    val rx = getRightX(sy)
                    if (lx > cameraX - 200f) {
                        canvas.drawLine(lx - 28f, sy, lx - 58f, sy + 75f, stripePaint)
                        canvas.drawLine(lx - 58f, sy + 75f, lx - 34f, sy + 140f, stripePaint)
                    }
                    if (rx < cameraX + screenWidth + 200f) {
                        canvas.drawLine(rx + 28f, sy, rx + 58f, sy + 75f, stripePaint)
                        canvas.drawLine(rx + 58f, sy + 75f, rx + 34f, sy + 140f, stripePaint)
                    }
                    sy += step
                }
            }
            WallPattern.NEON_DUAL_RAIL -> {
                // Second glowing parallel synthwave rail + horizontal neon rungs
                railSecondaryPaint.color = 0xFF00F5D4.toInt()
                railSecondaryPaint.alpha = (145 * pulse).toInt().coerceIn(80, 220)
                val step = 110f
                var sy = ((cameraY - 200f) / step).toInt() * step
                while (sy <= bottomY) {
                    val lx = getLeftX(sy)
                    val rx = getRightX(sy)
                    val nlx = getLeftX(sy + step)
                    val nrx = getRightX(sy + step)
                    if (lx > cameraX - 150f) {
                        canvas.drawLine(lx - 36f, sy, nlx - 36f, sy + step, railSecondaryPaint)
                        canvas.drawLine(lx, sy, lx - 36f, sy, railSecondaryPaint)
                    }
                    if (rx < cameraX + screenWidth + 150f) {
                        canvas.drawLine(rx + 36f, sy, nrx + 36f, sy + step, railSecondaryPaint)
                        canvas.drawLine(rx, sy, rx + 36f, sy, railSecondaryPaint)
                    }
                    sy += step
                }
            }
            WallPattern.SONAR_BUOYS -> {
                // Expanding concentric sonar rings outside deep-sea trench walls
                stripePaint.color = accentColor
                val step = 260f
                var sy = ((cameraY - 260f) / step).toInt() * step
                while (sy <= bottomY) {
                    val ringR = 22f + ((animTimer * 45f) % 60f)
                    stripePaint.alpha = ((1f - (ringR - 22f) / 60f) * 140f).toInt().coerceIn(15, 140)
                    val lx = getLeftX(sy)
                    val rx = getRightX(sy)
                    if (lx > cameraX - 160f) canvas.drawCircle(lx - 36f, sy, ringR, stripePaint)
                    if (rx < cameraX + screenWidth + 160f) canvas.drawCircle(rx + 36f, sy, ringR, stripePaint)
                    sy += step
                }
            }
            WallPattern.STEEL_RIVETS -> {
                // Armored military plates with rivets & hazard yellow-black chevrons
                stripePaint.color = accentColor
                stripePaint.alpha = 135
                detailFillPaint.color = 0xFF90A4AE.toInt()
                val step = 160f
                var sy = ((cameraY - 200f) / step).toInt() * step
                while (sy <= bottomY) {
                    val lx = getLeftX(sy)
                    val rx = getRightX(sy)
                    if (lx > cameraX - 180f) {
                        canvas.drawLine(lx - 14f, sy, lx - 14f, sy + step * 0.72f, stripePaint)
                        canvas.drawCircle(lx - 42f, sy + 35f, 4.5f, detailFillPaint)
                        canvas.drawCircle(lx - 42f, sy + 115f, 4.5f, detailFillPaint)
                    }
                    if (rx < cameraX + screenWidth + 180f) {
                        canvas.drawLine(rx + 14f, sy, rx + 14f, sy + step * 0.72f, stripePaint)
                        canvas.drawCircle(rx + 42f, sy + 35f, 4.5f, detailFillPaint)
                        canvas.drawCircle(rx + 42f, sy + 115f, 4.5f, detailFillPaint)
                    }
                    sy += step
                }
            }
            WallPattern.CRYSTAL_SHARDS -> {
                // Translucent arctic ice crystals jutting from walls
                detailFillPaint.color = 0xFFB3E5FC.toInt()
                detailFillPaint.alpha = 70
                val step = 170f
                var sy = ((cameraY - 200f) / step).toInt() * step
                while (sy <= bottomY) {
                    val lx = getLeftX(sy)
                    val rx = getRightX(sy)
                    if (lx > cameraX - 180f) {
                        detailPath.reset()
                        detailPath.moveTo(lx - 6f, sy)
                        detailPath.lineTo(lx - 78f, sy + 30f)
                        detailPath.lineTo(lx - 18f, sy + 70f)
                        detailPath.close()
                        canvas.drawPath(detailPath, detailFillPaint)
                    }
                    if (rx < cameraX + screenWidth + 180f) {
                        detailPath.reset()
                        detailPath.moveTo(rx + 6f, sy)
                        detailPath.lineTo(rx + 78f, sy + 30f)
                        detailPath.lineTo(rx + 18f, sy + 70f)
                        detailPath.close()
                        canvas.drawPath(detailPath, detailFillPaint)
                    }
                    sy += step
                }
            }
            WallPattern.HEX_BARRIER -> {
                // Hexagonal fortress shield cells along both walls
                stripePaint.color = accentColor
                stripePaint.alpha = (95 * pulse).toInt().coerceIn(45, 160)
                val step = 140f
                var sy = ((cameraY - 200f) / step).toInt() * step
                while (sy <= bottomY) {
                    val lx = getLeftX(sy)
                    val rx = getRightX(sy)
                    if (lx > cameraX - 180f) drawHex(canvas, lx - 44f, sy, 32f, stripePaint)
                    if (rx < cameraX + screenWidth + 180f) drawHex(canvas, rx + 44f, sy, 32f, stripePaint)
                    sy += step
                }
            }
        }
    }

    private fun drawHex(canvas: Canvas, cx: Float, cy: Float, r: Float, paint: Paint) {
        detailPath.reset()
        for (i in 0 until 6) {
            val a = (i * PI / 3.0).toFloat()
            val hx = cx + cos(a) * r
            val hy = cy + sin(a) * r
            if (i == 0) detailPath.moveTo(hx, hy) else detailPath.lineTo(hx, hy)
        }
        detailPath.close()
        canvas.drawPath(detailPath, paint)
    }

    private fun drawPylonMarker(canvas: Canvas, x: Float, y: Float, lit: Boolean, isLeft: Boolean) {
        when (wallPattern) {
            WallPattern.STEEL_RIVETS, WallPattern.HEX_BARRIER -> {
                val s = if (lit) 10f else 7.5f
                canvas.drawRect(x - s, y - s, x + s, y + s, pylonPaint)
            }
            WallPattern.CRYSTAL_SHARDS -> {
                val s = if (lit) 12f else 8f
                val dir = if (isLeft) 1f else -1f
                detailPath.reset()
                detailPath.moveTo(x + dir * s, y)
                detailPath.lineTo(x, y - s)
                detailPath.lineTo(x - dir * s, y)
                detailPath.lineTo(x, y + s)
                detailPath.close()
                canvas.drawPath(detailPath, pylonPaint)
            }
            else -> {
                canvas.drawCircle(x, y, if (lit) 10f else 7f, pylonPaint)
            }
        }
    }
}
