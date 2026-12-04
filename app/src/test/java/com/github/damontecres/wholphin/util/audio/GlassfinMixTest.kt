package com.github.damontecres.wholphin.util.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sin

/**
 * Checks [GlassfinMix] against the server: the expected files are the real Jellyfin ffmpeg's
 * output for the same generated 5.1 and 7.1 signal through the v3 chain, run in double
 * precision. The signal has a 3x burst in the middle, so the
 * limiter's look-ahead and release are exercised too.
 */
class GlassfinMixTest {
    private fun signal(
        n: Int,
        c: Int,
    ): Double {
        val fs = 48000.0
        val base = doubleArrayOf(0.30, 0.30, 0.45, 0.50, 0.25, 0.25, 0.20, 0.20)[c]
        val f1 = doubleArrayOf(220.0, 330.0, 140.0, 45.0, 520.0, 610.0, 700.0, 800.0)[c]
        val f2 = doubleArrayOf(3100.0, 2700.0, 2900.0, 90.0, 4100.0, 3600.0, 5000.0, 5200.0)[c]
        val burst = if (n in 12000 until 18000) 3.0 else 1.0
        return burst * base * (sin(2 * PI * f1 * n / fs) + 0.4 * sin(2 * PI * f2 * n / fs + c))
    }

    private fun expected(channels: Int): FloatArray {
        val bytes = javaClass.getResourceAsStream("/glassfinmix/expected$channels.f32")!!.readBytes()
        val fb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
        return FloatArray(fb.remaining()).also { fb.get(it) }
    }

    private fun run(
        channels: Int,
        blocks: IntArray,
    ): FloatArray {
        val frames = 24000
        val input = FloatArray(frames * channels) { signal(it / channels, it % channels).toFloat() }
        val out = FloatArray(frames * 2)
        val mix = GlassfinMix(48000, channels)
        var done = 0
        var b = 0
        while (done < frames) {
            val n = minOf(blocks[b++ % blocks.size], frames - done)
            mix.process(input, done * channels, n, out, done * 2)
            done += n
        }
        return out
    }

    private fun assertMatchesServer(channels: Int) {
        val want = expected(channels)
        // Uneven block sizes, as the audio sink hands over whatever the decoder produced
        val got = run(channels, intArrayOf(1536, 7, 4096, 333))
        assertEquals(want.size, got.size)
        var worst = 0.0
        var peak = 0.0
        var sumSq = 0.0
        for (i in want.indices) {
            val d = (want[i] - got[i]).toDouble()
            worst = max(worst, abs(d))
            sumSq += d * d
            peak = max(peak, abs(got[i]).toDouble())
        }
        val rms = kotlin.math.sqrt(sumSq / want.size)
        // The app's input is float (as decoders deliver it), the fixture's was double: the
        // remaining differences are that rounding, below -110 dBFS
        assertTrue("worst difference $worst", worst < 3e-6)
        assertTrue("rms difference $rms", rms < 3e-7)
        assertTrue("peak $peak over the limit", peak <= 0.84 + 1e-6)
    }

    @Test
    fun fivePointOneMatchesTheServersMix() = assertMatchesServer(6)

    @Test
    fun sevenPointOneMatchesTheServersMix() = assertMatchesServer(8)

    @Test
    fun plainDownmixNeverExceedsFullScale() {
        for (ch in intArrayOf(1, 3, 4, 5, 6, 7, 8)) {
            val m = GlassfinMix.plainMatrix(ch)
            assertTrue("$ch channels", m[0].sum() <= 1.0 + 1e-9 && m[1].sum() <= 1.0 + 1e-9)
        }
    }

    @Test
    fun enhanceDialogueOffIsThePlainDownmixAndOnComesBack() {
        val frames = 4800
        val input = FloatArray(frames * 6) { signal(it / 6, it % 6).toFloat() * 0.5f }
        val out = FloatArray(frames * 2)
        val mix = GlassfinMix(48000, 6)
        mix.enhanceDialogue = false
        mix.process(input, 0, frames, out, 0)
        val m = GlassfinMix.plainMatrix(6)
        for (f in 0 until frames) {
            var l = 0.0
            var r = 0.0
            for (c in 0 until 6) {
                l += m[0][c] * input[f * 6 + c]
                r += m[1][c] * input[f * 6 + c]
            }
            assertEquals(l.toFloat(), out[f * 2], 1e-6f)
            assertEquals(r.toFloat(), out[f * 2 + 1], 1e-6f)
        }
        // Back on: the same as a fresh dialogue mix, as the filters start afresh
        mix.enhanceDialogue = true
        val again = FloatArray(frames * 2)
        mix.process(input, 0, frames, again, 0)
        val fresh = FloatArray(frames * 2)
        GlassfinMix(48000, 6).process(input, 0, frames, fresh, 0)
        for (i in fresh.indices) assertEquals(fresh[i], again[i], 0f)
    }
}
