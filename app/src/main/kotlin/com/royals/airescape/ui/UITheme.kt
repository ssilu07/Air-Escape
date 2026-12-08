package com.royals.airescape.ui

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import androidx.core.content.res.ResourcesCompat
import com.royals.airescape.R

/**
 * Unified Play-Store-grade 3D Arcade / Aviation UI Design System.
 * Holds bundled custom arcade fonts and cohesive tactile 3D button/card palettes.
 */
object UITheme {

    var displayFont: Typeface = Typeface.DEFAULT_BOLD
        private set
    var bodyFont: Typeface = Typeface.DEFAULT_BOLD
        private set

    private var initialized = false

    fun init(context: Context) {
        if (initialized) return
        initialized = true
        try {
            displayFont = ResourcesCompat.getFont(context, R.font.lilita_one) ?: Typeface.DEFAULT_BOLD
        } catch (_: Exception) {
            displayFont = Typeface.DEFAULT_BOLD
        }
        try {
            bodyFont = ResourcesCompat.getFont(context, R.font.russo_one) ?: Typeface.DEFAULT_BOLD
        } catch (_: Exception) {
            bodyFont = Typeface.DEFAULT_BOLD
        }
    }

    // ── Core Brand & Surface Colors ──────────────────────────────────
    const val OUTLINE_DARK = 0xFF0A1120.toInt()
    const val CARD_TOP = 0xF21A2B4C.toInt()
    const val CARD_BOTTOM = 0xF50B1428.toInt()
    const val CARD_LIP = 0xFF060C18.toInt()
    const val CARD_BORDER = 0xFF38BDF8.toInt()
    const val PILL_BG = 0xCC0A1326.toInt()
    const val TEXT_WHITE = 0xFFFFFFFF.toInt()
    const val TEXT_MUTED = 0xFFB0C4DE.toInt()
    const val GOLD = 0xFFFFD700.toInt()
    const val GOLD_DARK = 0xFFB45309.toInt()
    const val CYAN = 0xFF00E5FF.toInt()
    const val GREEN = 0xFF00E676.toInt()
    const val RED = 0xFFFF1744.toInt()
    const val ORANGE = 0xFFFF9100.toInt()
    const val PURPLE = 0xFF8B5CF6.toInt()

    data class ButtonStyle(
        val topColor: Int,
        val bottomColor: Int,
        val lipColor: Int,
        val borderColor: Int,
        val textColor: Int = TEXT_WHITE
    )

    val BTN_PLAY_GREEN = ButtonStyle(
        topColor = 0xFF34F585.toInt(),
        bottomColor = 0xFF00B84F.toInt(),
        lipColor = 0xFF006B2E.toInt(),
        borderColor = 0xFF063B1B.toInt(),
        textColor = TEXT_WHITE
    )

    val BTN_GOLD = ButtonStyle(
        topColor = 0xFFFFE55C.toInt(),
        bottomColor = 0xFFFFA800.toInt(),
        lipColor = 0xFFB36200.toInt(),
        borderColor = 0xFF5C3100.toInt(),
        textColor = TEXT_WHITE
    )

    val BTN_CYAN = ButtonStyle(
        topColor = 0xFF38E8FF.toInt(),
        bottomColor = 0xFF0091EA.toInt(),
        lipColor = 0xFF004F8A.toInt(),
        borderColor = 0xFF032D52.toInt(),
        textColor = TEXT_WHITE
    )

    val BTN_RED = ButtonStyle(
        topColor = 0xFFFF5E78.toInt(),
        bottomColor = 0xFFE5002B.toInt(),
        lipColor = 0xFF8C001A.toInt(),
        borderColor = 0xFF47000D.toInt(),
        textColor = TEXT_WHITE
    )

    val BTN_PURPLE = ButtonStyle(
        topColor = 0xFFB388FF.toInt(),
        bottomColor = 0xFF651FFF.toInt(),
        lipColor = 0xFF3B0CA3.toInt(),
        borderColor = 0xFF1E0557.toInt(),
        textColor = TEXT_WHITE
    )

    val BTN_SLATE = ButtonStyle(
        topColor = 0xFF33496B.toInt(),
        bottomColor = 0xFF1B2942.toInt(),
        lipColor = 0xFF0D1626.toInt(),
        borderColor = 0xFF4B6994.toInt(),
        textColor = TEXT_WHITE
    )

    val BTN_LOCKED = ButtonStyle(
        topColor = 0xFF475569.toInt(),
        bottomColor = 0xFF283242.toInt(),
        lipColor = 0xFF141A24.toInt(),
        borderColor = 0xFF1E293B.toInt(),
        textColor = 0xFF94A3B8.toInt()
    )

    fun styleFromColor(baseColor: Int, textColor: Int = TEXT_WHITE): ButtonStyle {
        val r = Color.red(baseColor)
        val g = Color.green(baseColor)
        val b = Color.blue(baseColor)
        val top = Color.rgb((r + 48).coerceAtMost(255), (g + 48).coerceAtMost(255), (b + 48).coerceAtMost(255))
        val lip = Color.rgb((r * 0.52f).toInt(), (g * 0.52f).toInt(), (b * 0.52f).toInt())
        val border = Color.rgb((r * 0.30f).toInt(), (g * 0.30f).toInt(), (b * 0.30f).toInt())
        return ButtonStyle(top, baseColor, lip, border, textColor)
    }
}
