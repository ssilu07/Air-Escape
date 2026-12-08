package com.royals.airescape.level

import android.graphics.Canvas
import android.graphics.Paint
import com.royals.airescape.entity.Entity
import com.royals.airescape.util.Vector2
import kotlin.math.sin

enum class LaserGateMode {
    /** Full-width barrier that cycles ON and OFF with a clear charge-up warning. */
    PULSING_FULL,
    /** Permanently active wall-to-wall laser with a fixed safe gap marked by green pylons. */
    STATIC_GAP,
    /** Wall-to-wall active laser whose safe gap smoothly slides left and right. */
    SLIDING_GAP,
    /** Two laser jaws extending from left/right walls that rhythmically close and open. */
    CLOSING_DOORS
}

/**
 * Full-corridor high-energy laser barrier with multiple distinct gameplay mechanics.
 * Always spans wall-to-wall ([xStart]..[xEnd]) so players cannot bypass it from the sides.
 */
class LaserGate(
    val yPosition: Float,
    val xStart: Float,
    val xEnd: Float,
    val mode: LaserGateMode = LaserGateMode.PULSING_FULL,
    private val cyclePeriod: Float = 3.6f,
    private val activeRatio: Float = 0.62f,
    private val gapCenterFraction: Float = 0.5f, // 0..1 across corridor for STATIC_GAP
    private val gapWidth: Float = 310f,
    private val slideSpeed: Float = 0.9f,
    private val phaseOffset: Float = 0f,
    private val beamColor: Int = 0xFFFF1744.toInt()
) : Entity(
    position = Vector2((xStart + xEnd) / 2f, yPosition),
    radius = (xEnd - xStart) / 2f
) {
    private var timer: Float = phaseOffset
    var isBeamActive: Boolean = true
        private set

    // Current safe gap bounds [gapLeft, gapRight] (when mode uses a gap)
    private var gapLeft: Float = 0f
    private var gapRight: Float = 0f

    private val pylonPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF37474F.toInt()
        style = Paint.Style.FILL
    }
    private val pylonLedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val beamCorePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeWidth = 5f
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val beamGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeWidth = 17f
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val guidePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF00E676.toInt()
        strokeWidth = 3f
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    init {
        recomputeGap()
    }

    override fun update(dt: Float) {
        timer += dt
        when (mode) {
            LaserGateMode.PULSING_FULL -> {
                val cycleTime = timer % cyclePeriod
                isBeamActive = cycleTime < (cyclePeriod * activeRatio)
            }
            LaserGateMode.STATIC_GAP,
            LaserGateMode.SLIDING_GAP,
            LaserGateMode.CLOSING_DOORS -> {
                isBeamActive = true
                recomputeGap()
            }
        }
    }

    private fun recomputeGap() {
        val totalW = (xEnd - xStart).coerceAtLeast(400f)
        val clampedGap = gapWidth.coerceIn(210f, totalW * 0.55f)
        val margin = clampedGap / 2f + 50f

        when (mode) {
            LaserGateMode.STATIC_GAP -> {
                val cx = (xStart + totalW * gapCenterFraction).coerceIn(xStart + margin, xEnd - margin)
                gapLeft = cx - clampedGap / 2f
                gapRight = cx + clampedGap / 2f
            }
            LaserGateMode.SLIDING_GAP -> {
                val t = 0.5f + 0.5f * sin(timer * slideSpeed)
                val cx = (xStart + margin) + t * ((xEnd - margin) - (xStart + margin))
                gapLeft = cx - clampedGap / 2f
                gapRight = cx + clampedGap / 2f
            }
            LaserGateMode.CLOSING_DOORS -> {
                // Opens wide (clampedGap * 1.45) then closes nearly shut (60f) rhythmically
                val wave = 0.5f + 0.5f * sin(timer * (2f * Math.PI.toFloat() / cyclePeriod))
                val openWidth = 40f + wave * (clampedGap * 1.35f)
                val cx = (xStart + xEnd) / 2f
                gapLeft = (cx - openWidth / 2f).coerceAtLeast(xStart + 40f)
                gapRight = (cx + openWidth / 2f).coerceAtMost(xEnd - 40f)
            }
            LaserGateMode.PULSING_FULL -> {
                gapLeft = xStart
                gapRight = xStart
            }
        }
    }

    /**
     * Checks if a point entity collides with any active beam segment.
     */
    fun checkCollision(targetPos: Vector2, targetRadius: Float): Boolean {
        if (!alive) return false
        if (targetPos.y !in (yPosition - targetRadius - 5f)..(yPosition + targetRadius + 5f)) {
            return false
        }

        return when (mode) {
            LaserGateMode.PULSING_FULL -> {
                isBeamActive && targetPos.x in (xStart - targetRadius)..(xEnd + targetRadius)
            }
            LaserGateMode.STATIC_GAP,
            LaserGateMode.SLIDING_GAP,
            LaserGateMode.CLOSING_DOORS -> {
                val hitLeftSegment = (gapLeft > xStart + 10f) &&
                    (targetPos.x in (xStart - targetRadius)..(gapLeft + targetRadius - 6f))
                val hitRightSegment = (gapRight < xEnd - 10f) &&
                    (targetPos.x in (gapRight - targetRadius + 6f)..(xEnd + targetRadius))
                hitLeftSegment || hitRightSegment
            }
        }
    }

    private fun drawBeamSegment(canvas: Canvas, sx: Float, ex: Float, pulse: Float) {
        if (ex - sx < 8f) return
        beamGlowPaint.color = beamColor
        beamGlowPaint.alpha = (145 * pulse).toInt().coerceIn(70, 230)
        canvas.drawLine(sx, yPosition, ex, yPosition, beamGlowPaint)

        beamCorePaint.color = 0xFFFFFFFF.toInt()
        beamCorePaint.alpha = 255
        canvas.drawLine(sx, yPosition, ex, yPosition, beamCorePaint)
    }

    private fun drawPylon(canvas: Canvas, x: Float, active: Boolean, isGapMarker: Boolean = false) {
        val r = if (isGapMarker) 14f else 18f
        canvas.drawCircle(x, yPosition, r, pylonPaint)
        pylonLedPaint.color = when {
            isGapMarker -> 0xFF00E676.toInt()
            active -> beamColor
            else -> 0xFF00E676.toInt()
        }
        canvas.drawCircle(x, yPosition, r * 0.52f, pylonLedPaint)
    }

    override fun render(canvas: Canvas) {
        if (!alive) return

        val pulse = 0.65f + 0.35f * sin(timer * 10f).toFloat()

        when (mode) {
            LaserGateMode.PULSING_FULL -> {
                if (isBeamActive) {
                    drawBeamSegment(canvas, xStart, xEnd, pulse)
                } else {
                    val cycleTime = timer % cyclePeriod
                    val timeLeft = (cyclePeriod - cycleTime)
                    if (timeLeft < 0.85f) {
                        beamCorePaint.color = 0xFFFF9100.toInt()
                        beamCorePaint.alpha = ((1f - timeLeft / 0.85f) * 220).toInt().coerceIn(30, 220)
                        canvas.drawLine(xStart, yPosition, xEnd, yPosition, beamCorePaint)
                    }
                }
                drawPylon(canvas, xStart, isBeamActive)
                drawPylon(canvas, xEnd, isBeamActive)
            }
            LaserGateMode.STATIC_GAP,
            LaserGateMode.SLIDING_GAP,
            LaserGateMode.CLOSING_DOORS -> {
                // Draw left and right lethal beams
                drawBeamSegment(canvas, xStart, gapLeft, pulse)
                drawBeamSegment(canvas, gapRight, xEnd, pulse)

                // Subtle green safe-lane guide chevron inside the gap if passable
                val currentGap = gapRight - gapLeft
                if (currentGap > 120f) {
                    val gx = (gapLeft + gapRight) / 2f
                    guidePaint.alpha = (110 + 70 * pulse).toInt().coerceIn(80, 200)
                    canvas.drawLine(gx - 18f, yPosition + 12f, gx, yPosition - 8f, guidePaint)
                    canvas.drawLine(gx + 18f, yPosition + 12f, gx, yPosition - 8f, guidePaint)
                }

                // Wall anchor pylons
                drawPylon(canvas, xStart, true)
                drawPylon(canvas, xEnd, true)
                // Gap edge pylons (bright green if open enough, red if nearly shut)
                val gapOpen = currentGap > 115f
                drawPylon(canvas, gapLeft, !gapOpen, isGapMarker = gapOpen)
                drawPylon(canvas, gapRight, !gapOpen, isGapMarker = gapOpen)
            }
        }
    }
}
