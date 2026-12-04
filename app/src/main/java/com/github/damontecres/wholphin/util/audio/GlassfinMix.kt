package com.github.damontecres.wholphin.util.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sinh
import kotlin.math.sqrt

/**
 * Glassfin: a dialogue-forward downmix to stereo, done in the app instead of on the server.
 *
 * It is this ffmpeg filter chain ("balanced mix v3"), filter for filter:
 *
 * ```
 * highpass=f=100:p=2:c=FC, equalizer=f=170:t=q:w=0.9:g=-4:c=FC, lowshelf=f=250:g=-1.5:c=FC,
 * equalizer=f=3000:t=o:w=1.3:g=3:c=FC, lowpass=f=110:c=LFE,
 * pan=stereo|c0=0.71*c2+0.50*c0+0.35*c4+0.12*c3|c1=0.71*c2+0.50*c1+0.35*c5+0.12*c3,
 * highpass=f=28:p=2, equalizer=f=260:t=q:w=1:g=-1.5, volume=1.4,
 * alimiter=limit=0.84:attack=4:release=80:level=disabled
 * ```
 *
 * In words: the centre (dialogue) channel loses its boom (100 Hz high-pass, 170 Hz -4 dB, a gentle
 * shelf under 250 Hz) and gains diction (+3 dB around 3 kHz); the LFE is kept under 110 Hz; the
 * centre goes to both sides at 0.71, fronts at 0.50, surrounds at 0.35, LFE at 0.12; then the
 * stereo pair loses subsonic rumble (28 Hz) and a little mud (260 Hz -1.5 dB), is raised 1.4x, and
 * a look-ahead limiter holds every peak under 0.84 (-1.5 dBFS) so nothing clips.
 *
 * 7.1 is first folded to 5.1 the way Jellyfin does (back and side surrounds at 0.707 each).
 * The filters are ports of ffmpeg's own (af_biquads.c, af_alimiter.c). They run in double
 * precision: the result matches ffmpeg running the chain in double to rounding. The server itself
 * converts to single precision first, which costs its 28 Hz filter some accuracy (errors around
 * -75 dB), and then re-encodes to AC3; the app does neither. Other layouts get a
 * plain downmix, as Jellyfin's `-ac 2` does; stereo is left alone.
 *
 * Works on interleaved float frames; one instance per stream, not thread-safe.
 */
class GlassfinMix(
    private val sampleRate: Int,
    private val inputChannels: Int,
) {
    /** Whether this layout gets the dialogue mix (5.1 and 7.1); otherwise a plain downmix. */
    val isDialogueMix: Boolean = inputChannels == 6 || inputChannels == 8

    private val centre =
        arrayOf(
            Biquad.highpass(sampleRate, 100.0, 0.707),
            Biquad.peaking(sampleRate, 170.0, Width.Q(0.9), -4.0),
            Biquad.lowShelf(sampleRate, 250.0, 0.5, -1.5),
            Biquad.peaking(sampleRate, 3000.0, Width.Octave(1.3), 3.0),
        )
    private val lfe = Biquad.lowpass(sampleRate, 110.0, 0.707)
    private val stereoFilters =
        Array(2) {
            arrayOf(
                Biquad.highpass(sampleRate, 28.0, 0.707),
                Biquad.peaking(sampleRate, 260.0, Width.Q(1.0), -1.5),
            )
        }
    private val limiter = Limiter(sampleRate, channels = 2, limit = 0.84, attackMs = 4.0, releaseMs = 80.0)
    private val plain = plainMatrix(inputChannels)

    /**
     * tvOS's "Enhance Dialogue": on, 5.1 and 7.1 get the dialogue mix; off, the plain downmix
     * every other layout gets. Can change while playing.
     */
    @Volatile
    var enhanceDialogue: Boolean = true

    private var enhancing = true

    /**
     * Mixes [frames] frames from [input] (interleaved, [inputChannels] per frame, nominal -1..1)
     * into [output] (interleaved stereo), starting at the given offsets.
     */
    fun process(
        input: FloatArray,
        inputOffset: Int,
        frames: Int,
        output: FloatArray,
        outputOffset: Int,
    ) {
        var i = inputOffset
        var o = outputOffset
        val enhance = isDialogueMix && enhanceDialogue
        if (enhance && !enhancing) reset() // start the filters afresh, not from stale sound
        enhancing = enhance
        val m = if (enhance) null else plain
        for (n in 0 until frames) {
            if (m != null) {
                var l = 0.0
                var r = 0.0
                for (c in 0 until inputChannels) {
                    val x = input[i + c].toDouble()
                    l += m[0][c] * x
                    r += m[1][c] * x
                }
                output[o] = l.toFloat()
                output[o + 1] = r.toFloat()
            } else {
                val fl = input[i].toDouble()
                val fr = input[i + 1].toDouble()
                var c = input[i + 2].toDouble()
                var lf = input[i + 3].toDouble()
                val sl: Double
                val sr: Double
                if (inputChannels == 8) {
                    // pan=5.1(side)|...|c4=0.707*c4+0.707*c6|c5=0.707*c5+0.707*c7
                    sl = 0.707 * input[i + 4] + 0.707 * input[i + 6]
                    sr = 0.707 * input[i + 5] + 0.707 * input[i + 7]
                } else {
                    sl = input[i + 4].toDouble()
                    sr = input[i + 5].toDouble()
                }
                for (f in centre) c = f.process(c)
                lf = lfe.process(lf)
                var l = 0.71 * c + 0.50 * fl + 0.35 * sl + 0.12 * lf
                var r = 0.71 * c + 0.50 * fr + 0.35 * sr + 0.12 * lf
                for (f in stereoFilters[0]) l = f.process(l)
                for (f in stereoFilters[1]) r = f.process(r)
                limiter.process(l * 1.4, r * 1.4, output, o)
            }
            i += inputChannels
            o += 2
        }
    }

    /** Clears the filters' memory, for a seek. */
    fun reset() {
        centre.forEach { it.reset() }
        lfe.reset()
        stereoFilters.forEach { side -> side.forEach { it.reset() } }
        limiter.reset()
    }

    sealed interface Width {
        data class Q(
            val q: Double,
        ) : Width

        data class Octave(
            val octaves: Double,
        ) : Width
    }

    /** One ffmpeg biquad (af_biquads.c, direct form I, double precision). */
    class Biquad private constructor(
        private val b0: Double,
        private val b1: Double,
        private val b2: Double,
        private val a1: Double,
        private val a2: Double,
    ) {
        private var i1 = 0.0
        private var i2 = 0.0
        private var o1 = 0.0
        private var o2 = 0.0

        fun process(x: Double): Double {
            // ffmpeg: o = b0*x + b1*i1 + b2*i2 - a1*o1 - a2*o2 (its a1/a2 are stored negated)
            val y = b0 * x + b1 * i1 + b2 * i2 - a1 * o1 - a2 * o2
            i2 = i1
            i1 = x
            o2 = o1
            o1 = y
            return y
        }

        fun reset() {
            i1 = 0.0
            i2 = 0.0
            o1 = 0.0
            o2 = 0.0
        }

        companion object {
            private fun normalised(
                a0: Double,
                a1: Double,
                a2: Double,
                b0: Double,
                b1: Double,
                b2: Double,
            ) = Biquad(b0 / a0, b1 / a0, b2 / a0, a1 / a0, a2 / a0)

            private fun w0(
                rate: Int,
                f: Double,
            ) = 2 * PI * f / rate

            private fun alpha(
                w0: Double,
                width: Width,
            ) = when (width) {
                is Width.Q -> sin(w0) / (2 * width.q)
                is Width.Octave -> sin(w0) * sinh(ln(2.0) / 2 * width.octaves * w0 / sin(w0))
            }

            fun highpass(
                rate: Int,
                f: Double,
                q: Double,
            ): Biquad {
                val w0 = w0(rate, f)
                val alpha = alpha(w0, Width.Q(q))
                return normalised(
                    1 + alpha,
                    -2 * cos(w0),
                    1 - alpha,
                    (1 + cos(w0)) / 2,
                    -(1 + cos(w0)),
                    (1 + cos(w0)) / 2,
                )
            }

            fun lowpass(
                rate: Int,
                f: Double,
                q: Double,
            ): Biquad {
                val w0 = w0(rate, f)
                val alpha = alpha(w0, Width.Q(q))
                return normalised(
                    1 + alpha,
                    -2 * cos(w0),
                    1 - alpha,
                    (1 - cos(w0)) / 2,
                    1 - cos(w0),
                    (1 - cos(w0)) / 2,
                )
            }

            /** ffmpeg's "equalizer". */
            fun peaking(
                rate: Int,
                f: Double,
                width: Width,
                gainDb: Double,
            ): Biquad {
                val a = 10.0.pow(gainDb / 40)
                val w0 = w0(rate, f)
                val alpha = alpha(w0, width)
                return normalised(
                    1 + alpha / a,
                    -2 * cos(w0),
                    1 - alpha / a,
                    1 + alpha * a,
                    -2 * cos(w0),
                    1 - alpha * a,
                )
            }

            /** ffmpeg's two-pole "lowshelf" with its width given as Q. */
            fun lowShelf(
                rate: Int,
                f: Double,
                q: Double,
                gainDb: Double,
            ): Biquad {
                val a = 10.0.pow(gainDb / 40)
                val w0 = w0(rate, f)
                val alpha = alpha(w0, Width.Q(q))
                val beta = 2 * sqrt(a)
                val c = cos(w0)
                return normalised(
                    (a + 1) + (a - 1) * c + beta * alpha,
                    -2 * ((a - 1) + (a + 1) * c),
                    (a + 1) + (a - 1) * c - beta * alpha,
                    a * ((a + 1) - (a - 1) * c + beta * alpha),
                    2 * a * ((a - 1) - (a + 1) * c),
                    a * ((a + 1) - (a - 1) * c - beta * alpha),
                )
            }
        }
    }

    /**
     * ffmpeg's look-ahead limiter (af_alimiter.c) with these settings: auto release off, auto
     * level off, levels in and out 1, no latency compensation. Peaks are found [attackMs] ahead
     * and the gain ramps down to meet them, then recovers over [releaseMs].
     */
    class Limiter(
        private val sampleRate: Int,
        private val channels: Int,
        private val limit: Double,
        attackMs: Double,
        releaseMs: Double,
    ) {
        private val release = releaseMs / 1000.0
        private val bufferSize =
            (sampleRate * (attackMs / 1000.0) * channels).toInt().let { it - it % channels }
        private val capacity = sampleRate * channels / 10 + channels
        private val buffer = DoubleArray(capacity)
        private val nextPos = IntArray(capacity) { -1 }
        private val nextDelta = DoubleArray(capacity)
        private var pos = 0
        private var att = 1.0
        private var delta = 0.0
        private var nextIter = 0
        private var nextLen = 0

        fun reset() {
            buffer.fill(0.0)
            nextPos.fill(-1)
            nextDelta.fill(0.0)
            pos = 0
            att = 1.0
            delta = 0.0
            nextIter = 0
            nextLen = 0
        }

        /** Takes one stereo frame (l, r) and writes the delayed, limited frame to [out] at [o]. */
        fun process(
            l: Double,
            r: Double,
            out: FloatArray,
            o: Int,
        ) {
            buffer[pos] = l
            buffer[pos + 1] = r
            var peak = max(abs(l), abs(r))

            if (peak > limit) {
                val patt = min(limit / peak, 1.0)
                val rdelta = (1.0 - patt) / (sampleRate * release)
                val d = (limit / peak - att) / bufferSize * channels
                var found = false
                if (d < delta) {
                    delta = d
                    nextPos[0] = pos
                    nextPos[1] = -1
                    nextDelta[0] = rdelta
                    nextLen = 1
                    nextIter = 0
                } else {
                    var i = nextIter
                    while (i < nextIter + nextLen) {
                        val j = i % bufferSize
                        var ppeak = 0.0
                        if (nextPos[j] >= 0) {
                            for (c in 0 until channels) ppeak = max(ppeak, abs(buffer[nextPos[j] + c]))
                        }
                        val pdelta =
                            (limit / peak - limit / ppeak) /
                                (((bufferSize - nextPos[j] + pos) % bufferSize) / channels)
                        if (pdelta < nextDelta[j]) {
                            nextDelta[j] = pdelta
                            found = true
                            break
                        }
                        i++
                    }
                    if (found) {
                        nextLen = i - nextIter + 1
                        nextPos[(nextIter + nextLen) % bufferSize] = pos
                        nextDelta[(nextIter + nextLen) % bufferSize] = rdelta
                        nextPos[(nextIter + nextLen + 1) % bufferSize] = -1
                        nextLen++
                    }
                }
            }

            val b = (pos + channels) % bufferSize
            peak = 0.0
            for (c in 0 until channels) peak = max(peak, abs(buffer[b + c]))

            att += delta
            var outL = buffer[b] * att
            var outR = buffer[b + 1] * att

            if ((pos + channels) % bufferSize == nextPos[nextIter]) {
                delta = nextDelta[nextIter]
                att = limit / peak
                nextLen -= 1
                nextPos[nextIter] = -1
                nextIter = (nextIter + 1) % bufferSize
            }

            if (att > 1.0) {
                att = 1.0
                delta = 0.0
                nextIter = 0
                nextLen = 0
                nextPos[0] = -1
            }
            if (att <= 0.0) {
                att = 0.0000000000001
                delta = (1.0 - att) / (sampleRate * release)
            }
            if (att != 1.0 && (1.0 - att) < 0.0000000000001) att = 1.0
            if (delta != 0.0 && abs(delta) < 0.00000000000001) delta = 0.0

            outL = outL.coerceIn(-limit, limit)
            outR = outR.coerceIn(-limit, limit)
            out[o] = outL.toFloat()
            out[o + 1] = outR.toFloat()
            pos = (pos + channels) % bufferSize
        }
    }

    companion object {
        private const val SQRT1_2 = 0.7071067811865476

        /**
         * A plain stereo downmix for layouts the dialogue mix doesn't cover, as ffmpeg's `-ac 2`
         * builds it (centre and surrounds at -3 dB, LFE dropped), scaled so no output can exceed
         * full scale. Android's channel order: FL FR FC LFE BL BR (then SL SR); 3 channels are
         * FL FR FC, 4 are FL FR BL BR, 5 are FL FR FC BL BR, 7 are 6.1 (FL FR FC LFE BC SL SR).
         */
        internal fun plainMatrix(channels: Int): Array<DoubleArray> {
            val l = DoubleArray(channels)
            val r = DoubleArray(channels)
            when (channels) {
                1 -> {
                    l[0] = 1.0
                    r[0] = 1.0
                }

                2 -> {
                    l[0] = 1.0
                    r[1] = 1.0
                }

                3 -> {
                    l[0] = 1.0; r[1] = 1.0; l[2] = SQRT1_2; r[2] = SQRT1_2
                }

                4 -> {
                    l[0] = 1.0; r[1] = 1.0; l[2] = SQRT1_2; r[3] = SQRT1_2
                }

                5 -> {
                    l[0] = 1.0; r[1] = 1.0; l[2] = SQRT1_2; r[2] = SQRT1_2; l[3] = SQRT1_2; r[4] = SQRT1_2
                }

                6 -> {
                    // 5.1: FL FR FC LFE SL SR
                    l[0] = 1.0; r[1] = 1.0; l[2] = SQRT1_2; r[2] = SQRT1_2; l[4] = SQRT1_2; r[5] = SQRT1_2
                }

                7 -> {
                    l[0] = 1.0; r[1] = 1.0; l[2] = SQRT1_2; r[2] = SQRT1_2
                    l[4] = 0.5; r[4] = 0.5; l[5] = SQRT1_2; r[6] = SQRT1_2
                }

                8 -> {
                    // 7.1: FL FR FC LFE BL BR SL SR
                    l[0] = 1.0; r[1] = 1.0; l[2] = SQRT1_2; r[2] = SQRT1_2
                    l[4] = SQRT1_2; r[5] = SQRT1_2; l[6] = SQRT1_2; r[7] = SQRT1_2
                }

                else -> {
                    // Unknown layouts: the first two channels as they are.
                    l[0] = 1.0
                    if (channels > 1) r[1] = 1.0 else r[0] = 1.0
                }
            }
            val most = max(l.sum(), r.sum())
            if (most > 1.0 && channels > 2) {
                for (c in 0 until channels) {
                    l[c] /= most
                    r[c] /= most
                }
            }
            return arrayOf(l, r)
        }
    }
}
