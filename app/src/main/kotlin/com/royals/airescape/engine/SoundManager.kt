package com.royals.airescape.engine

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.SystemClock
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

/**
 * Engine and effect sounds using [AudioTrack]. The sounds themselves come from [AudioFiles].
 * All loading and playback runs on background threads so the game loop is never blocked.
 */
object SoundManager {

    private const val SAMPLE_RATE = 22050
    private const val ENGINE_CHUNK_SAMPLES = 2048
    private const val MISSILE_WARNING_COOLDOWN_MS = 1800L

    @Volatile private var soundEnabled = true
    /** When false, gameplay sound effects are suppressed (game over, ads, etc.). */
    @Volatile var gameActive = false
    private var executor: ExecutorService? = null
    @Volatile private var lastWarningTimeMs = 0L

    private fun ensureExecutor(): ExecutorService {
        if (executor == null || executor!!.isShutdown) {
            // Several effects may overlap. When all voices are busy a sound is dropped, never queued late.
            executor = ThreadPoolExecutor(
                0, 10, 10L, TimeUnit.SECONDS, SynchronousQueue(),
                { r -> Thread(r, "SoundManager").apply { isDaemon = true } },
                ThreadPoolExecutor.DiscardPolicy()
            )
        }
        return executor!!
    }

    fun setSoundEnabled(enabled: Boolean) {
        soundEnabled = enabled
        if (!enabled) {
            stopEngineLoop()
        }
    }

    fun isSoundEnabled(): Boolean = soundEnabled

    // ---- Cached sound buffers (generated once, reused every play) ----

    private val soundCache = HashMap<String, ShortArray>(12)

    private fun cachedBuffer(key: String, generator: () -> ShortArray): ShortArray {
        return synchronized(soundCache) {
            soundCache.getOrPut(key) { generator() }
        }
    }

    // ---- Public sound methods ----

    fun playExplosion() = playEffect("explosion", 0.08f)

    /** Whoosh of a missile that has just missed. */
    fun playNearMiss() = playEffect("near_miss", 0.08f)

    /** Two short beeps for an incoming missile, rate-limited by cooldown. */
    fun playMissileWarning() {
        if (!soundEnabled || !gameActive) return
        val now = SystemClock.elapsedRealtime()
        if (now - lastWarningTimeMs < MISSILE_WARNING_COOLDOWN_MS) return
        lastWarningTimeMs = now
        playEffect("warning", 0f)
    }

    fun playStarCollect() = playAsync {
        playBuffer(cachedBuffer("star") {
            generateBuffer(120, 880f, 1760f, Waveform.SINE, 0.5f, false)
        })
    }

    fun playPowerUp() = playAsync {
        playBuffer(cachedBuffer("powerup") {
            val buf1 = generateBuffer(80, 660f, 660f, Waveform.SINE, 0.5f, false)
            val buf2 = generateBuffer(140, 990f, 1320f, Waveform.SINE, 0.5f, true)
            val combined = ShortArray(buf1.size + buf2.size)
            buf1.copyInto(combined, 0)
            buf2.copyInto(combined, buf1.size)
            combined
        })
    }

    fun playShieldHit() = playEffect("shield_hit", 0.05f)

    fun playBulletFire() = playEffect("gun", 0.07f, 0.45f)

    fun playMissileCollide() = playEffect("explosion_small", 0.10f)

    // ---- Effects from files ----

    private val effects = ConcurrentHashMap<String, Pcm>()

    private fun loadEffects(context: Context) {
        for (name in arrayOf("gun", "explosion", "explosion_small", "near_miss", "warning", "shield_hit")) {
            if (!effects.containsKey(name)) AudioFiles.effect(context, name)?.let { effects[name] = it }
        }
    }

    /** [vary] shifts the pitch a little each time, so repeated shots and blasts do not sound copied. */
    private fun playEffect(name: String, vary: Float, volume: Float = 1f) {
        val sound = effects[name] ?: return
        playAsync {
            val pitch = 1f + (Random.nextFloat() * 2f - 1f) * vary
            playBuffer(sound.data, (sound.rate * pitch).toInt(), volume)
        }
    }

    // ---- Engine continuous loop (propeller or jet) ----

    private val engines = HashMap<String, Pcm>() // Used by the engine worker only
    @Volatile private var helicopterTrack: AudioTrack? = null
    @Volatile private var helicopterLooping = false
    private var helicopterThread: Thread? = null
    @Volatile private var activeBaseSampleRate = 44100
    @Volatile private var activeBaseVolume = 0.5f
    @Volatile private var activeIsJet = false
    @Volatile private var smoothedPitchMult = 1.0f
    @Volatile private var smoothedVolume = 0.5f
    @Volatile private var lastAppliedRate = 0
    @Volatile private var lastAppliedVolume = -1f

    /** Decoding, starting and stopping the engine take turns here, away from the main thread. */
    private val engineWorker = Executors.newSingleThreadExecutor { r -> Thread(r, "EngineSound").apply { isDaemon = true } }
    @Volatile private var engineWanted = false

    fun startEngine(context: Context, isJet: Boolean) {
        if (!soundEnabled) return
        engineWanted = true
        val app = context.applicationContext
        engineWorker.execute {
            val name = if (isJet) "engine_jet" else "engine_prop"
            val sound = engines[name] ?: AudioFiles.engine(app, name)?.also { engines[name] = it }
            if (engineWanted && sound != null) startEngineLoop(sound, isJet)
            loadEffects(app)
        }
    }

    /** Start looping the plane-appropriate engine sound (propeller or jet). */
    private fun startEngineLoop(sound: Pcm, isJet: Boolean, volume: Float = 0.5f) {
        if (!soundEnabled) return
        if (helicopterLooping) return

        val pcm = sound.data
        val sampleRate = sound.rate
        if (pcm.isEmpty()) return

        helicopterLooping = true
        activeIsJet = isJet
        activeBaseSampleRate = sampleRate
        activeBaseVolume = volume.coerceIn(0.05f, 1.0f)
        smoothedPitchMult = 1.0f
        smoothedVolume = activeBaseVolume
        lastAppliedRate = sampleRate
        lastAppliedVolume = activeBaseVolume

        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .build()
            )
            .setBufferSizeInBytes(maxOf(minBuf, ENGINE_CHUNK_SAMPLES * 4))
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()

        try {
            track.setVolume(activeBaseVolume)
        } catch (_: Exception) { }

        helicopterTrack = track
        track.play()

        helicopterThread = Thread({
            var offset = 0
            try {
                while (helicopterLooping) {
                    val t = helicopterTrack ?: break
                    val remaining = pcm.size - offset
                    val count = minOf(ENGINE_CHUNK_SAMPLES, remaining)
                    val written = t.write(pcm, offset, count)
                    if (written < 0) break
                    offset += count
                    if (offset >= pcm.size) offset = 0
                }
            } catch (_: Exception) { }
        }, "EngineLoop").apply { isDaemon = true; start() }
    }

    /**
     * Smoothly modulate engine pitch and volume based on current speed ratio and boost state.
     * Safe to call every frame from the game loop; non-blocking and no-op if sound is disabled.
     */
    fun setEngineIntensity(speedRatio: Float, boosting: Boolean) {
        if (!soundEnabled || !helicopterLooping) return
        val track = helicopterTrack ?: return
        if (track.state != AudioTrack.STATE_INITIALIZED) return

        val clampedRatio = speedRatio.coerceIn(0.6f, 2.0f)
        val targetPitch = if (activeIsJet) {
            (0.86f + (clampedRatio - 0.8f) * 0.32f + (if (boosting) 0.20f else 0f)).coerceIn(0.78f, 1.45f)
        } else {
            (0.85f + (clampedRatio - 0.8f) * 0.28f + (if (boosting) 0.18f else 0f)).coerceIn(0.78f, 1.38f)
        }
        val targetVol = (activeBaseVolume * (0.82f + (clampedRatio - 0.8f) * 0.35f + (if (boosting) 0.30f else 0f)))
            .coerceIn(0.05f, 0.75f)

        // Smooth interpolation to avoid abrupt steps
        smoothedPitchMult += (targetPitch - smoothedPitchMult) * 0.15f
        smoothedVolume += (targetVol - smoothedVolume) * 0.15f

        val newRate = (activeBaseSampleRate * smoothedPitchMult).toInt()
            .coerceIn((activeBaseSampleRate * 0.5f).toInt(), (activeBaseSampleRate * 2.0f).toInt())

        try {
            if (abs(newRate - lastAppliedRate) >= 40) {
                track.setPlaybackRate(newRate)
                lastAppliedRate = newRate
            }
            if (abs(smoothedVolume - lastAppliedVolume) >= 0.01f) {
                track.setVolume(smoothedVolume)
                lastAppliedVolume = smoothedVolume
            }
        } catch (_: Exception) { }
    }

    /** Stop the engine loop and release its AudioTrack cleanly. */
    fun stopEngineLoop() {
        engineWanted = false
        helicopterLooping = false
        engineWorker.execute { releaseEngine() }
    }

    private fun releaseEngine() {
        helicopterLooping = false
        val thread = helicopterThread
        helicopterThread = null
        val track = helicopterTrack
        helicopterTrack = null
        try {
            thread?.join(250)
        } catch (_: Exception) { }
        try {
            track?.pause()
            track?.flush()
            track?.stop()
            track?.release()
        } catch (_: Exception) { }
    }

    fun release() {
        stopEngineLoop()
        executor?.shutdownNow()
        executor = null
        synchronized(soundCache) {
            soundCache.clear()
        }
    }

    // ---- Internal synthesis & playback helpers ----

    private enum class Waveform { SINE, SQUARE }

    private fun playAsync(block: () -> Unit) {
        if (!soundEnabled || !gameActive) return
        try {
            ensureExecutor().submit {
                try {
                    if (soundEnabled && gameActive) block()
                } catch (_: Exception) {
                    // Swallow audio errors silently
                }
            }
        } catch (_: Exception) {
            // Executor may be shut down
        }
    }

    private fun generateBuffer(
        durationMs: Int,
        startFreq: Float,
        endFreq: Float,
        waveform: Waveform,
        volume: Float,
        fadeOut: Boolean
    ): ShortArray {
        val numSamples = (SAMPLE_RATE * durationMs / 1000f).toInt()
        val buffer = ShortArray(numSamples)
        var phase = 0.0

        for (i in 0 until numSamples) {
            val t = i.toFloat() / numSamples
            val freq = startFreq + (endFreq - startFreq) * t
            val increment = 2.0 * PI * freq / SAMPLE_RATE

            val sample = when (waveform) {
                Waveform.SINE -> sin(phase)
                Waveform.SQUARE -> if (sin(phase) >= 0.0) 1.0 else -1.0
            }

            val envelope = if (fadeOut) (1.0f - t) else 1.0f
            val value = (sample * volume * envelope * Short.MAX_VALUE).toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            buffer[i] = value.toShort()

            phase += increment
            if (phase > 2.0 * PI) phase -= 2.0 * PI
        }
        return buffer
    }

    private fun playBuffer(buffer: ShortArray, rate: Int = SAMPLE_RATE, volume: Float = 1f) {
        val bufferSize = buffer.size * 2
        val minBuf = AudioTrack.getMinBufferSize(
            rate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        val trackBufSize = maxOf(bufferSize, minBuf)

        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setSampleRate(rate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .build()
            )
            .setBufferSizeInBytes(trackBufSize)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()

        try {
            track.write(buffer, 0, buffer.size)
            track.setVolume(volume)
            track.play()
            val durationMs = (buffer.size * 1000L) / rate + 50
            Thread.sleep(durationMs)
        } finally {
            try {
                track.stop()
            } catch (_: Exception) { }
            try {
                track.release()
            } catch (_: Exception) { }
        }
    }
}
