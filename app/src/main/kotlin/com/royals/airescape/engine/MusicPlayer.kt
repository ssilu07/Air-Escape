package com.royals.airescape.engine

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Handler
import android.os.Looper
import android.os.Process
import java.util.concurrent.Executors

/**
 * Plays the background music on its own thread and blends between pieces. During flight it
 * moves to a more urgent version of the same piece when missiles come close. Loading happens in the background.
 */
object MusicPlayer {
    enum class Track { MENU, FLIGHT, BOSS }

    private const val VOLUME = 0.62f
    private const val BLOCK = 512
    private const val DUCKED = 0.35f

    @Volatile private var wanted = Track.MENU
    @Volatile private var danger = 0f
    @Volatile private var ducked = false
    private var enabled = true
    private var foreground = false
    private var player: Player? = null
    private val main = Handler(Looper.getMainLooper())

    private const val RATE = 32000
    @Volatile private var app: Context? = null

    private class Loop(private val file: String, private val bpm: Float) {
        @Volatile var pcm: ShortArray? = null
        private var asked = false
        var gain = 0f
        var pos = 0

        fun prepare() {
            if (asked) return
            asked = true
            loader.execute { pcm = app?.let { AudioFiles.music(it, file, bpm, RATE) } }
        }
    }

    private val loader = Executors.newSingleThreadExecutor { r -> Thread(r, "MusicLoader").apply { isDaemon = true; priority = Thread.NORM_PRIORITY - 1 } }
    private val menu = Loop("music_menu", 84f)
    private val flight = Loop("music_flight", 128f)
    private val alarm = Loop("music_danger", 128f)
    private val boss = Loop("music_boss", 144f)

    fun play(track: Track) { wanted = track }

    /** 0 for a calm sky, 1 for a missile right behind the plane. */
    fun setDanger(level: Float) { danger = level.coerceIn(0f, 1f) }

    /** Lowers the music behind pause and result sheets. */
    fun duck(on: Boolean) { ducked = on }

    fun setEnabled(on: Boolean) { enabled = on; refresh() }

    fun resume(context: Context) {
        app = context.applicationContext
        main.removeCallbacksAndMessages(null)
        listen(context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager, 4)
    }

    /** Never talks over the player's own music. An advert's sound fades within moments, so it checks again. */
    private fun listen(audio: AudioManager?, tries: Int) {
        foreground = player != null || audio?.isMusicActive != true
        refresh()
        if (!foreground && tries > 0) main.postDelayed({ listen(audio, tries - 1) }, 800L)
    }

    fun pause() { main.removeCallbacksAndMessages(null); foreground = false; refresh() }

    private fun refresh() {
        val on = enabled && foreground
        if (on && player == null) player = Player().also { it.start() }
        else if (!on) { player?.stopping = true; player = null }
    }

    private class Player : Thread("Music") {
        @Volatile var stopping = false

        override fun run() {
            Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
            menu.prepare(); flight.prepare(); alarm.prepare()
            val out = try { open() } catch (_: Exception) { return }
            try {
                out.play()
                val mix = FloatArray(BLOCK * 2); val block = ShortArray(BLOCK * 2)
                var master = 0f; var alarmLevel = 0f
                while (true) {
                    val target = if (stopping) 0f else if (ducked) VOLUME * DUCKED else VOLUME
                    master += (target - master) * if (stopping) 0.25f else 0.04f
                    if (stopping && master < 0.004f) break
                    // The boss theme is only loaded when it is needed; the flight theme goes on until it is there
                    var track = wanted
                    if (track == Track.BOSS) { boss.prepare(); if (boss.pcm == null) track = Track.FLIGHT }
                    // The alarm comes in fast and leaves slowly
                    alarmLevel += (danger - alarmLevel) * if (danger > alarmLevel) 0.06f else 0.014f
                    mix.fill(0f)
                    val flying = track == Track.FLIGHT
                    add(menu, if (track == Track.MENU) 1f else 0f, mix)
                    // Both versions of the flight theme have the same length and stay on the same beat
                    if (flight.pcm != null && flight.pcm?.size == alarm.pcm?.size) alarm.pos = if (flight.gain < 0.001f) 0 else flight.pos
                    add(flight, if (flying) if (alarm.pcm == null) 1f else 1f - alarmLevel else 0f, mix)
                    add(alarm, if (flying) alarmLevel else 0f, mix)
                    add(boss, if (track == Track.BOSS) 1f else 0f, mix)
                    for (i in block.indices) block[i] = (mix[i] * master).coerceIn(-32000f, 32000f).toInt().toShort()
                    if (out.write(block, 0, block.size) < 0) break
                }
            } catch (_: Exception) {
            } finally {
                try { out.pause(); out.flush() } catch (_: Exception) { }
                out.release()
            }
        }

        private fun add(loop: Loop, target: Float, mix: FloatArray) {
            val pcm = loop.pcm ?: return
            if (target == 0f && loop.gain < 0.001f) {
                loop.gain = 0f
                // The two flight versions must keep the same position; everything else starts over
                if (loop !== alarm) { loop.pos = 0; return }
            }
            val from = loop.gain
            loop.gain += (target - loop.gain) * 0.05f
            val step = (loop.gain - from) / BLOCK
            var g = from; var p = loop.pos
            for (i in 0 until BLOCK) {
                mix[i * 2] += pcm[p] * g; mix[i * 2 + 1] += pcm[p + 1] * g
                g += step; p += 2
                if (p >= pcm.size) p = 0
            }
            loop.pos = p
        }

        private fun open(): AudioTrack {
            val min = AudioTrack.getMinBufferSize(RATE, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT)
            return AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                .setAudioFormat(
                    AudioFormat.Builder().setSampleRate(RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build()
                )
                .setBufferSizeInBytes(maxOf(min, BLOCK * 4 * 4))
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        }
    }
}
