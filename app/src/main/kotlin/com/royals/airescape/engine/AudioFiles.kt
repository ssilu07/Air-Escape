package com.royals.airescape.engine

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.os.SystemClock
import android.util.Log
import com.royals.airescape.BuildConfig
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Decoded sound: samples of all channels interleaved. */
class Pcm(val data: ShortArray, val rate: Int, val channels: Int) {
    val frames get() = data.size / channels
}

/**
 * Loads the game's sounds. The built-in ones come from tools/make_sounds.py and live in assets/audio.
 * A file with the same name in elevenlabs_sounds/files replaces the built-in one; see PROMPTS.md there.
 */
object AudioFiles {
    private const val BUILT_IN = "audio"

    fun effect(context: Context, name: String): Pcm? = load(context, name) { pcm ->
        val top = pcm.data.maxOfOrNull { abs(it.toInt()) } ?: 0
        if (top > 0) AudioMath.scale(pcm.data, 0.8f * 32767f / top)
        pcm
    }?.let(AudioMath::mono)

    fun engine(context: Context, name: String): Pcm? = load(context, name) { pcm ->
        val one = AudioMath.mono(pcm)
        AudioMath.loudness(one.data, 0.19f)
        AudioMath.blendEnds(one, one.frames - one.rate / 5, one.rate / 5)
    }?.let(AudioMath::mono)

    /** Stereo at [rate], cut to whole bars so that it repeats in time. */
    fun music(context: Context, name: String, bpm: Float, rate: Int): ShortArray? {
        val pcm = load(context, name) { AudioMath.loudness(it.data, 0.13f); it } ?: return null
        return AudioMath.loopBars(AudioMath.stereo(pcm, rate), bpm).data
    }

    private fun load(context: Context, name: String, adapt: (Pcm) -> Pcm): Pcm? = try {
        val began = SystemClock.elapsedRealtime()
        val assets = context.assets
        val own = assets.list("")?.firstOrNull { it.substringBeforeLast('.') == name }
        val path = own ?: assets.list(BUILT_IN)?.firstOrNull { it.substringBeforeLast('.') == name }?.let { "$BUILT_IN/$it" }
        when {
            path == null -> null
            path.endsWith(".wav") -> assets.open(path).use { AudioMath.wav(it.readBytes()) }
            else -> decode(context, path)
        }?.let { if (own != null) adapt(it) else it }
            .also { if (BuildConfig.DEBUG) Log.d("AudioFiles", "$name: ${it?.frames} frames in ${SystemClock.elapsedRealtime() - began} ms") }
    } catch (_: Exception) {
        null // The game plays on without this sound
    }

    private fun decode(context: Context, path: String): Pcm? {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            context.assets.openFd(path).use { extractor.setDataSource(it.fileDescriptor, it.startOffset, it.length) }
            val format = extractor.getTrackFormat(0)
            var rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            extractor.selectTrack(0)
            val decoder = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME) ?: return null).also { codec = it }
            decoder.configure(format, null, null, 0)
            decoder.start()

            // Sized from the length in the file, so a long piece is not copied again and again
            val seconds = if (format.containsKey(MediaFormat.KEY_DURATION)) format.getLong(MediaFormat.KEY_DURATION) / 1e6 else 10.0
            var out = ShortArray(((seconds + 0.2) * rate * channels).toInt())
            var size = 0
            var idle = 0
            var inputDone = false
            val info = MediaCodec.BufferInfo()
            while (true) {
                // Hand over as much as the decoder takes. Waiting for every small packet made long pieces slow
                while (!inputDone) {
                    val i = decoder.dequeueInputBuffer(0)
                    if (i < 0) break
                    val n = extractor.readSampleData(decoder.getInputBuffer(i)!!, 0)
                    if (n < 0) {
                        decoder.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        inputDone = true
                    } else {
                        decoder.queueInputBuffer(i, 0, n, extractor.sampleTime, 0)
                        extractor.advance()
                    }
                }
                val o = decoder.dequeueOutputBuffer(info, 5_000)
                if (o >= 0) {
                    idle = 0
                    val buffer = decoder.getOutputBuffer(o)!!
                    buffer.position(info.offset).limit(info.offset + info.size)
                    val chunk = buffer.order(ByteOrder.nativeOrder()).asShortBuffer()
                    val n = chunk.remaining()
                    if (size + n > out.size) out = out.copyOf(maxOf(size + n, out.size * 3 / 2))
                    chunk.get(out, size, n)
                    size += n
                    decoder.releaseOutputBuffer(o, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                } else if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    rate = decoder.outputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    channels = decoder.outputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                } else if (++idle > 600) break // Three seconds without a sample: give up waiting
            }
            return if (size == 0) null else Pcm(if (size == out.size) out else out.copyOf(size), rate, channels)
        } finally {
            try { codec?.stop() } catch (_: Exception) { }
            codec?.release()
            extractor.release()
        }
    }
}

/** Arithmetic on samples, free of Android so it can be tested. */
object AudioMath {
    fun wav(bytes: ByteArray): Pcm? {
        val b = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        if (bytes.size < 44 || String(bytes, 0, 4) != "RIFF") return null
        var channels = 0; var rate = 0; var block = 0; var adpcm = false; var p = 12
        while (p + 8 <= bytes.size) {
            val id = String(bytes, p, 4); val size = b.getInt(p + 4)
            if (size < 0) return null
            if (id == "fmt ") {
                adpcm = b.getShort(p + 8).toInt() == 0x11
                if (!adpcm && b.getShort(p + 22).toInt() != 16) return null
                block = b.getShort(p + 20).toInt() and 0xFFFF
                channels = b.getShort(p + 10).toInt(); rate = b.getInt(p + 12)
            } else if (id == "data" && channels > 0) {
                if (adpcm) return Pcm(adpcm(bytes, p + 8, min(size, bytes.size - p - 8), block, channels), rate, channels)
                val out = ShortArray(min(size, bytes.size - p - 8) / 2)
                b.position(p + 8); b.asShortBuffer().get(out)
                return Pcm(out, rate, channels)
            }
            p += 8 + size + (size and 1)
        }
        return null
    }

    private val STEPS = IntArray(89).also { t ->
        "7 8 9 10 11 12 13 14 16 17 19 21 23 25 28 31 34 37 41 45 50 55 60 66 73 80 88 97 107 118 130 143 157 173 190 209 230 253 279 307 337 371 408 449 494 544 598 658 724 796 876 963 1060 1166 1282 1411 1552 1707 1878 2066 2272 2499 2749 3024 3327 3660 4026 4428 4871 5358 5894 6484 7132 7845 8630 9493 10442 11487 12635 13899 15289 16818 18500 20350 22385 24623 27086 29794 32767"
            .split(' ').forEachIndexed { i, v -> t[i] = v.toInt() }
    }
    private val INDEX = intArrayOf(-1, -1, -1, -1, 2, 4, 6, 8)

    /** IMA ADPCM as stored in WAV: four bits per sample, each a step up or down from the last one. */
    private fun adpcm(d: ByteArray, start: Int, size: Int, block: Int, ch: Int): ShortArray {
        val perBlock = (block / ch - 4) * 2 + 1
        val out = ShortArray(size / block * perBlock * ch)
        for (n in 0 until size / block) for (c in 0 until ch) {
            var p = start + n * block + c * 4
            var o = n * perBlock * ch + c
            var value = (d[p].toInt() and 0xFF) or (d[p + 1].toInt() shl 8)
            var index = d[p + 2].toInt().coerceIn(0, 88)
            out[o] = value.toShort(); o += ch
            p += 4 * ch
            for (word in 0 until (perBlock - 1) / 8) {
                for (k in 0 until 8) {
                    val code = (d[p + k / 2].toInt() shr (k and 1) * 4) and 15
                    val step = STEPS[index]
                    var diff = step shr 3
                    if (code and 1 != 0) diff += step shr 2
                    if (code and 2 != 0) diff += step shr 1
                    if (code and 4 != 0) diff += step
                    value = (if (code and 8 != 0) value - diff else value + diff).coerceIn(-32768, 32767)
                    index = (index + INDEX[code and 7]).coerceIn(0, 88)
                    out[o] = value.toShort(); o += ch
                }
                p += 4 * ch
            }
        }
        return out
    }

    fun mono(p: Pcm): Pcm {
        if (p.channels == 1) return p
        return Pcm(ShortArray(p.frames) { f -> var s = 0; for (c in 0 until p.channels) s += p.data[f * p.channels + c]; (s / p.channels).toShort() }, p.rate, 1)
    }

    fun stereo(p: Pcm, rate: Int): Pcm {
        if (p.channels == 2 && p.rate == rate) return p
        val n = (p.frames.toLong() * rate / p.rate).toInt(); val step = p.rate.toDouble() / rate
        return Pcm(ShortArray(n * 2) { i ->
            val x = (i / 2) * step; val a = x.toInt().coerceAtMost(p.frames - 1); val b = min(a + 1, p.frames - 1)
            val c = min(i % 2, p.channels - 1); val s = p.data[a * p.channels + c]
            (s + (p.data[b * p.channels + c] - s) * (x - a)).toInt().toShort()
        }, rate, 2)
    }

    fun scale(d: ShortArray, gain: Float) { for (i in d.indices) d[i] = (d[i] * gain).toInt().coerceIn(-32767, 32767).toShort() }

    /** Brings recordings of different loudness to the same level, without clipping. */
    fun loudness(d: ShortArray, rms: Float) {
        var sum = 0.0; var top = 1
        for (s in d) { sum += s.toDouble() * s; top = maxOf(top, abs(s.toInt())) }
        if (sum > 0) scale(d, min(rms * 32768f / sqrt(sum / d.size).toFloat(), 32000f / top))
    }

    fun loopBars(p: Pcm, bpm: Float): Pcm {
        val bar = 240.0 / bpm * p.rate; val least = p.rate / 20
        val bars = ((p.frames - least) / bar).toInt()
        if (bars < 1) return blendEnds(p, p.frames - least, least)
        val length = (bars * bar).roundToInt()
        return blendEnds(p, length, min(p.frames - length, p.rate / 4))
    }

    /** Keeps [length] frames; what follows them fades out over the start, so the repeat cannot be heard. */
    fun blendEnds(p: Pcm, length: Int, fade: Int): Pcm {
        if (length <= fade || fade < 1) return p
        val ch = p.channels; val out = p.data.copyOf(length * ch)
        for (f in 0 until fade) {
            val w = f / fade.toFloat()
            for (c in 0 until ch) { val i = f * ch + c; out[i] = (out[i] * w + p.data[(length + f) * ch + c] * (1f - w)).toInt().toShort() }
        }
        return Pcm(out, p.rate, ch)
    }
}
