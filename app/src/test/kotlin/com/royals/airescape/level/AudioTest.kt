package com.royals.airescape.level

import com.royals.airescape.engine.AudioMath
import com.royals.airescape.engine.Pcm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

class AudioTest {
    private val dir = File("src/main/assets/audio")

    private fun biggestStep(d: ShortArray) = (1 until d.size).maxOf { abs(d[it] - d[it - 1]) }

    @Test
    fun `every sound the game asks for exists and is loud enough`() {
        for (name in listOf("engine_prop", "engine_jet", "gun", "explosion", "explosion_small", "near_miss", "warning", "shield_hit")) {
            val p = AudioMath.wav(File(dir, "$name.wav").readBytes())
            assertNotNull(name, p); p!!
            assertEquals(name, 1, p.channels)
            val top = p.data.maxOf { abs(it.toInt()) }
            assertTrue("$name peak $top", top in 8000..32766)
            if (name.startsWith("engine")) assertTrue("$name clicks when it repeats", abs(p.data.first() - p.data.last()) <= biggestStep(p.data))
        }
    }

    @Test
    fun `music opens correctly and its end leads back into its start`() {
        for ((name, bpm, bars) in listOf(Triple("menu", 84f, 16), Triple("flight", 128f, 32), Triple("danger", 128f, 32), Triple("boss", 144f, 24))) {
            val p = AudioMath.wav(File(dir, "music_$name.wav").readBytes())!!
            assertEquals(name, 2, p.channels); assertEquals(name, 32000, p.rate)
            val rms = Math.sqrt(p.data.sumOf { it.toDouble() * it } / p.data.size) / 32768
            assertTrue("$name rms $rms", rms in 0.08..0.2)
            assertTrue("$name clips", p.data.count { abs(it.toInt()) > 32700 } < 5)
            val loop = AudioMath.loopBars(p, bpm)
            assertEquals(name, Math.round(bars * 240.0 / bpm * 32000), loop.frames.toLong())
            // What follows the last bar is the first bar again, so the two must sound the same
            var ab = 0.0; var aa = 0.0; var bb = 0.0
            for (i in 0 until 12000) { val a = p.data[i].toDouble(); val b = p.data[loop.frames * 2 + i].toDouble(); ab += a * b; aa += a * a; bb += b * b }
            assertTrue("$name seam ${ab / Math.sqrt(aa * bb)}", ab / Math.sqrt(aa * bb) > 0.98)
        }
        assertEquals("the two flight themes must have one length", File(dir, "music_flight.wav").length(), File(dir, "music_danger.wav").length())
    }

    @Test
    fun `any recording is cut to whole bars and repeats smoothly`() {
        val rate = 32000
        // A steady note that does not fit the bar length: the hard case for a loop
        fun note(seconds: Double) = Pcm(ShortArray((seconds * rate).toInt() * 2) { (12000 * sin(2 * PI * 331.7 * (it / 2) / rate)).toInt().toShort() }, rate, 2)
        for (seconds in listOf(52.0, 51.3, 60.5, 3.0, 1.0)) {
            val src = note(seconds); val loop = AudioMath.loopBars(src, 128f)
            assertTrue("$seconds longer than its source", loop.frames < src.frames)
            if (seconds > 2) assertEquals("$seconds not whole bars", 0.0, (loop.frames / (rate * 240.0 / 128)).let { it - Math.round(it) }, 1e-4)
            for (c in 0..1) {
                val step = abs(loop.data[c] - loop.data[loop.data.size - 2 + c])
                assertTrue("$seconds jumps by $step", step < 1000)
            }
        }
    }

    @Test
    fun `other formats are converted and levelled without clipping`() {
        val low = Pcm(ShortArray(44100) { (900 * sin(2 * PI * 440 * it / 44100)).toInt().toShort() }, 44100, 1)
        val st = AudioMath.stereo(low, 32000)
        assertEquals(32000, st.frames); assertEquals(2, st.channels)
        AudioMath.loudness(st.data, 0.13f)
        val rms = Math.sqrt(st.data.sumOf { it.toDouble() * it } / st.data.size) / 32768
        assertEquals(0.13, rms, 0.005)
        val spiky = ShortArray(32000).also { it[5] = 20000; it[9] = 3000 }
        AudioMath.loudness(spiky, 0.5f)
        assertTrue(spiky.maxOf { it.toInt() } in 31000..32001)
    }
}
