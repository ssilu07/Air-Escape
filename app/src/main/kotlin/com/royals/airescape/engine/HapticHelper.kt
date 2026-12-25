package com.royals.airescape.engine

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.content.ContextCompat
import com.royals.airescape.data.GameData

/**
 * Lightweight, non-blocking haptic feedback helper.
 * Respects [GameData.hapticsEnabled] and the `VIBRATE` manifest permission.
 */
object HapticHelper {

    @Volatile
    private var vibrator: Vibrator? = null

    @Volatile
    private var hasPermission = false

    @Volatile
    private var hasAmplitudeControl = false

    fun init(context: Context) {
        val appCtx = context.applicationContext
        hasPermission = ContextCompat.checkSelfPermission(
            appCtx,
            Manifest.permission.VIBRATE
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasPermission) {
            vibrator = null
            return
        }

        val vib = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = appCtx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vm?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            appCtx.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }

        vibrator = if (vib?.hasVibrator() == true) vib else null
        hasAmplitudeControl = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator?.hasAmplitudeControl() == true
        } else {
            false
        }
    }

    /** Light 15ms tick for near-miss or bullet hit. */
    fun vibrateLight() {
        vibrateOneShot(15L, 90)
    }

    /** Medium 40ms pulse for shield break / extra life hit. */
    fun vibrateMedium() {
        vibrateOneShot(40L, 180)
    }

    /** Heavy 80ms double-pulse for player explosion / game over. */
    fun vibrateHeavyDouble() {
        if (!canVibrate()) return
        val vib = vibrator ?: return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val timings = longArrayOf(0L, 80L, 60L, 80L)
                val amplitudes = if (hasAmplitudeControl) {
                    intArrayOf(0, 255, 0, 220)
                } else {
                    intArrayOf(0, VibrationEffect.DEFAULT_AMPLITUDE, 0, VibrationEffect.DEFAULT_AMPLITUDE)
                }
                vib.vibrate(VibrationEffect.createWaveform(timings, amplitudes, -1))
            } else {
                @Suppress("DEPRECATION")
                vib.vibrate(longArrayOf(0L, 80L, 60L, 80L), -1)
            }
        } catch (_: Exception) {
            // Ignore vibration failures on restricted devices
        }
    }

    fun cancel() {
        try {
            vibrator?.cancel()
        } catch (_: Exception) { }
    }

    private fun canVibrate(): Boolean {
        return hasPermission && vibrator != null && GameData.hapticsEnabled
    }

    private fun vibrateOneShot(durationMs: Long, amplitude: Int) {
        if (!canVibrate()) return
        val vib = vibrator ?: return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val amp = if (hasAmplitudeControl) amplitude else VibrationEffect.DEFAULT_AMPLITUDE
                vib.vibrate(VibrationEffect.createOneShot(durationMs, amp))
            } else {
                @Suppress("DEPRECATION")
                vib.vibrate(durationMs)
            }
        } catch (_: Exception) {
            // Ignore vibration failures on restricted devices
        }
    }
}
