package com.github.damontecres.wholphin.util.audio

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.Util
import androidx.media3.exoplayer.audio.AudioSink
import com.google.common.primitives.ImmutableIntArray
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.sin

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [30])
class GlassfinMixAudioSinkTest {
    private val wrapped = mockk<AudioSink>(relaxed = true)
    private val configs = mutableListOf<AudioSink.AudioSinkConfig>()
    private val received = mutableListOf<Float>()

    /** How many calls the wrapped sink refuses before taking a buffer, as a full track would. */
    private var refusals = 0

    init {
        every { wrapped.configure(capture(configs)) } returns Unit
        val buffer = slot<ByteBuffer>()
        every { wrapped.handleBuffer(capture(buffer), any(), any()) } answers {
            if (refusals > 0) {
                refusals--
                false
            } else {
                val floats = buffer.captured.order(ByteOrder.nativeOrder()).asFloatBuffer()
                while (floats.hasRemaining()) received.add(floats.get())
                buffer.captured.position(buffer.captured.limit())
                true
            }
        }
        every { wrapped.getFormatSupport(any()) } returns AudioSink.SINK_FORMAT_SUPPORTED_WITH_TRANSCODING
    }

    private fun pcm(
        encoding: Int,
        channels: Int,
    ) = Util.getPcmFormat(encoding, channels, 48000)

    private fun input(
        frames: Int,
        channels: Int,
    ) = FloatArray(frames * channels) { i -> (0.4 * sin(i * 0.37 + (i % channels))).toFloat() }

    private fun floatBuffer(samples: FloatArray): ByteBuffer =
        ByteBuffer.allocateDirect(samples.size * 4).order(ByteOrder.nativeOrder()).also {
            it.asFloatBuffer().put(samples)
        }

    private fun expectedMix(
        samples: FloatArray,
        channels: Int,
    ): FloatArray {
        val frames = samples.size / channels
        return FloatArray(frames * 2).also { GlassfinMix(48000, channels).process(samples, 0, frames, it, 0) }
    }

    @Test
    fun takesSurroundPcmAndRefusesCompressedSound() {
        val sink = GlassfinMixAudioSink(wrapped, enabled = true)
        assertEquals(AudioSink.SINK_FORMAT_SUPPORTED_DIRECTLY, sink.getFormatSupport(pcm(C.ENCODING_PCM_FLOAT, 6)))
        assertEquals(AudioSink.SINK_FORMAT_SUPPORTED_DIRECTLY, sink.getFormatSupport(pcm(C.ENCODING_PCM_16BIT, 8)))
        val ac3 =
            Format
                .Builder()
                .setSampleMimeType(MimeTypes.AUDIO_AC3)
                .setChannelCount(6)
                .setSampleRate(48000)
                .build()
        assertEquals(AudioSink.SINK_FORMAT_UNSUPPORTED, sink.getFormatSupport(ac3))
        assertFalse(sink.supportsFormat(ac3))
        // Stereo is the wrapped sink's business
        assertEquals(AudioSink.SINK_FORMAT_SUPPORTED_WITH_TRANSCODING, sink.getFormatSupport(pcm(C.ENCODING_PCM_16BIT, 2)))
    }

    @Test
    fun offLeavesEverythingToTheWrappedSink() {
        val sink = GlassfinMixAudioSink(wrapped, enabled = false)
        assertEquals(AudioSink.SINK_FORMAT_SUPPORTED_WITH_TRANSCODING, sink.getFormatSupport(pcm(C.ENCODING_PCM_FLOAT, 6)))
        val config = AudioSink.AudioSinkConfig.Builder(pcm(C.ENCODING_PCM_FLOAT, 6)).build()
        sink.configure(config)
        assertEquals(6, configs.single().format.channelCount)
    }

    @Test
    fun surroundIsConfiguredAsStereoFloatAndMixed() {
        val sink = GlassfinMixAudioSink(wrapped, enabled = true)
        sink.configure(AudioSink.AudioSinkConfig.Builder(pcm(C.ENCODING_PCM_FLOAT, 6)).build())
        val out = configs.single().format
        assertEquals(2, out.channelCount)
        assertEquals(C.ENCODING_PCM_FLOAT, out.pcmEncoding)
        assertEquals(48000, out.sampleRate)

        val samples = input(1000, 6)
        val buffer = floatBuffer(samples)
        // The track is full twice: the same (now read) buffer comes back until it is taken
        refusals = 2
        assertFalse(sink.handleBuffer(buffer, 0, 1))
        assertFalse(buffer.hasRemaining())
        assertFalse(sink.handleBuffer(buffer, 0, 1))
        assertTrue(sink.handleBuffer(buffer, 0, 1))

        val want = expectedMix(samples, 6)
        assertEquals(want.size, received.size)
        for (i in want.indices) assertEquals(want[i], received[i], 0f)
    }

    @Test
    fun sixteenBitIsReadAsTheDecoderWroteIt() {
        val sink = GlassfinMixAudioSink(wrapped, enabled = true)
        sink.configure(AudioSink.AudioSinkConfig.Builder(pcm(C.ENCODING_PCM_16BIT, 6)).build())
        val shorts = ShortArray(600) { i -> ((i * 997) % 20000 - 10000).toShort() }
        val buffer = ByteBuffer.allocateDirect(shorts.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        buffer.asShortBuffer().put(shorts)
        assertTrue(sink.handleBuffer(buffer, 0, 1))
        val want = expectedMix(FloatArray(shorts.size) { shorts[it] / 32768f }, 6)
        for (i in want.indices) assertEquals(want[i], received[i], 1e-7f)
    }

    @Test
    fun channelMappingIsAppliedBeforeTheMix() {
        val sink = GlassfinMixAudioSink(wrapped, enabled = true)
        // The decoder's frame holds the channels in reverse order
        val map = intArrayOf(5, 4, 3, 2, 1, 0)
        sink.configure(
            AudioSink.AudioSinkConfig
                .Builder(pcm(C.ENCODING_PCM_FLOAT, 6))
                .setOutputChannelMapping(ImmutableIntArray.copyOf(map))
                .build(),
        )
        val ordered = input(300, 6)
        val reversed = FloatArray(ordered.size) { i -> ordered[(i / 6) * 6 + (5 - i % 6)] }
        assertTrue(sink.handleBuffer(floatBuffer(reversed), 0, 1))
        val want = expectedMix(ordered, 6)
        for (i in want.indices) assertEquals(want[i], received[i], 0f)
    }

    @Test
    fun flushStartsTheFiltersAfresh() {
        val sink = GlassfinMixAudioSink(wrapped, enabled = true)
        sink.configure(AudioSink.AudioSinkConfig.Builder(pcm(C.ENCODING_PCM_FLOAT, 8)).build())
        val samples = input(500, 8)
        assertTrue(sink.handleBuffer(floatBuffer(samples), 0, 1))
        sink.flush()
        received.clear()
        assertTrue(sink.handleBuffer(floatBuffer(samples), 0, 1))
        val want = expectedMix(samples, 8)
        var worst = 0f
        for (i in want.indices) worst = maxOf(worst, abs(want[i] - received[i]))
        assertEquals(0f, worst, 0f)
        verify { wrapped.flush() }
    }

    @Test
    fun theDecodersSurroundLayoutIsNotPassedOnWithTheStereoMix() {
        val sink = GlassfinMixAudioSink(wrapped, enabled = true)
        // As the TV's AAC decoder reports 5.1: FL FR FC LFE BL BR
        val surround =
            pcm(C.ENCODING_PCM_16BIT, 6)
                .buildUpon()
                .setChannelMask(252)
                .build()
        sink.configure(AudioSink.AudioSinkConfig.Builder(surround).build())
        val out = configs.single().format
        assertEquals(2, out.channelCount)
        assertEquals(Format.NO_VALUE, out.channelMask)
    }
}
