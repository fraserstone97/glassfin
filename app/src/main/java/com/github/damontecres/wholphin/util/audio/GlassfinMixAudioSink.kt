@file:OptIn(markerClass = [UnstableApi::class])

package com.github.damontecres.wholphin.util.audio

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.AudioOffloadSupport
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Glassfin: plays surround sound as the stereo dialogue mix ([GlassfinMix]).
 *
 * The decoders hand this sink the file's own channels (5.1, 7.1, ...). For those, the wrapped
 * sink is configured for stereo float at the same sample rate and gets the mix instead, so the
 * TV never does its own downmix and nothing is re-encoded on the way. Stereo and mono go
 * through untouched, as on the server.
 *
 * While [enabled], compressed formats are reported as unsupported so the player decodes them
 * (no AC3 / E-AC3 passthrough to the TV, which would skip the mix), and multichannel PCM is
 * reported as supported directly so the FFmpeg decoder outputs float.
 *
 * [sink] should be a `DefaultAudioSink` with float output on, so the mix reaches the TV in full
 * precision.
 */
class GlassfinMixAudioSink(
    private val sink: AudioSink,
    private val enabled: Boolean,
) : ForwardingAudioSink(sink) {
    /** The mix for the current configuration, or null when buffers pass straight through. */
    private var mix: GlassfinMix? = null
    private var inputEncoding: Int = C.ENCODING_INVALID
    private var inputChannels: Int = 0

    /** Input channel `i` is read from `channelMap[i]` of each frame, as a sink would map it. */
    private var channelMap: IntArray? = null
    private var inputFrameChannels: Int = 0

    private var inputScratch = FloatArray(0)
    private var outputScratch = FloatArray(0)
    private var outputBuffer: ByteBuffer = ByteBuffer.allocateDirect(0).order(ByteOrder.nativeOrder())

    /** The mixed buffer being handed to [sink], until it has taken all of it. */
    private var pending: ByteBuffer? = null
    private var pendingPresentationTimeUs: Long = 0L

    private fun mixes(format: Format): Boolean =
        enabled &&
            MimeTypes.AUDIO_RAW == format.sampleMimeType &&
            format.channelCount in 3..8 &&
            format.pcmEncoding in MIXABLE_ENCODINGS

    override fun getFormatSupport(format: Format): Int =
        when {
            !enabled -> super.getFormatSupport(format)
            MimeTypes.AUDIO_RAW != format.sampleMimeType -> AudioSink.SINK_FORMAT_UNSUPPORTED
            mixes(format) -> AudioSink.SINK_FORMAT_SUPPORTED_DIRECTLY
            else -> super.getFormatSupport(format)
        }

    override fun supportsFormat(format: Format): Boolean = getFormatSupport(format) != AudioSink.SINK_FORMAT_UNSUPPORTED

    override fun getFormatOffloadSupport(format: Format): AudioOffloadSupport =
        if (enabled) AudioOffloadSupport.DEFAULT_UNSUPPORTED else super.getFormatOffloadSupport(format)

    override fun configure(audioSinkConfig: AudioSink.AudioSinkConfig) {
        pending = null
        val format = audioSinkConfig.format
        if (!mixes(format)) {
            mix = null
            super.configure(audioSinkConfig)
            return
        }
        val mapping = audioSinkConfig.outputChannelMapping?.toArray()
        val channels = mapping?.size ?: format.channelCount
        if (channels <= 2) {
            // A mapping that already picks stereo out of the frame: nothing left to mix
            mix = null
            super.configure(audioSinkConfig)
            return
        }
        inputEncoding = format.pcmEncoding
        inputFrameChannels = format.channelCount
        inputChannels = channels
        channelMap = mapping
        mix = GlassfinMix(format.sampleRate, channels)
        val stereo =
            format
                .buildUpon()
                .setChannelCount(2)
                // The decoder's own layout (a TV's AAC decoder labels 5.1 as such) no longer
                // applies, and a stereo track with a 5.1 layout is refused
                .setChannelMask(Format.NO_VALUE)
                .setPcmEncoding(C.ENCODING_PCM_FLOAT)
                .build()
        super.configure(
            AudioSink.AudioSinkConfig
                .Builder(stereo)
                .setTimeline(audioSinkConfig.timeline)
                .setMediaPeriodId(audioSinkConfig.mediaPeriodId)
                .build(),
        )
    }

    override fun handleBuffer(
        buffer: ByteBuffer,
        presentationTimeUs: Long,
        encodedAccessUnitCount: Int,
    ): Boolean {
        val mix = mix ?: return super.handleBuffer(buffer, presentationTimeUs, encodedAccessUnitCount)
        if (pending == null) {
            if (!buffer.hasRemaining()) return true
            pending = mixBuffer(mix, buffer)
            pendingPresentationTimeUs = presentationTimeUs
        }
        val out = pending!!
        // The decoder's buffer is fully read into [out]; the caller keeps offering it (now
        // empty) until this returns true, which is when the sink has taken all of [out]
        val handled = super.handleBuffer(out, pendingPresentationTimeUs, 1)
        if (handled) pending = null
        return handled
    }

    /** Reads all of [buffer] as frames of [inputFrameChannels] and returns the stereo mix. */
    private fun mixBuffer(
        mix: GlassfinMix,
        buffer: ByteBuffer,
    ): ByteBuffer {
        val bytesPerSample = bytesPerSample(inputEncoding)
        val frameBytes = bytesPerSample * inputFrameChannels
        val frames = buffer.remaining() / frameBytes
        val samples = frames * inputChannels
        if (inputScratch.size < samples) inputScratch = FloatArray(samples)
        if (outputScratch.size < frames * 2) outputScratch = FloatArray(frames * 2)
        readFloats(buffer, frames)
        mix.enhanceDialogue = InAppStereoMix.enhanceDialogue
        // A partial frame at the end can't be mixed: drop it, as a sink would
        buffer.position(buffer.limit())
        mix.process(inputScratch, 0, frames, outputScratch, 0)

        val outBytes = frames * 2 * 4
        val out =
            outputBuffer.takeIf { it.capacity() >= outBytes }
                ?: ByteBuffer.allocateDirect(outBytes * 2).order(ByteOrder.nativeOrder()).also { outputBuffer = it }
        out.clear()
        out.asFloatBuffer().put(outputScratch, 0, frames * 2)
        out.limit(outBytes)
        return out
    }

    private fun readFloats(
        buffer: ByteBuffer,
        frames: Int,
    ) {
        val map = channelMap
        val frameChannels = inputFrameChannels
        val channels = inputChannels
        val start = buffer.position()
        val bigEndian = inputEncoding in BIG_ENDIAN_ENCODINGS
        val bytesPerSample = bytesPerSample(inputEncoding)
        val source = buffer.duplicate().order(if (bigEndian) ByteOrder.BIG_ENDIAN else ByteOrder.LITTLE_ENDIAN)
        val scratch = inputScratch
        if (map == null && inputEncoding == C.ENCODING_PCM_FLOAT) {
            // The FFmpeg decoder's usual output: copy it in one go
            source.asFloatBuffer().get(scratch, 0, frames * channels)
            return
        }
        if (map == null && inputEncoding == C.ENCODING_PCM_16BIT) {
            val shorts = source.asShortBuffer()
            for (i in 0 until frames * channels) scratch[i] = shorts.get(i) / 32768f
            return
        }
        for (f in 0 until frames) {
            val frameStart = start + f * frameChannels * bytesPerSample
            for (c in 0 until channels) {
                val sourceChannel = map?.get(c) ?: c
                val at = frameStart + sourceChannel * bytesPerSample
                scratch[f * channels + c] = sampleAt(source, at, bigEndian)
            }
        }
    }

    private fun sampleAt(
        source: ByteBuffer,
        at: Int,
        bigEndian: Boolean,
    ): Float =
        when (inputEncoding) {
            C.ENCODING_PCM_FLOAT -> {
                source.getFloat(at)
            }

            C.ENCODING_PCM_16BIT, C.ENCODING_PCM_16BIT_BIG_ENDIAN -> {
                source.getShort(at) / 32768f
            }

            C.ENCODING_PCM_24BIT, C.ENCODING_PCM_24BIT_BIG_ENDIAN -> {
                val b0 = source.get(at).toInt() and 0xFF
                val b1 = source.get(at + 1).toInt() and 0xFF
                val b2 = source.get(at + 2).toInt()
                val v = if (bigEndian) (b0.toByte().toInt() shl 16) or (b1 shl 8) or (b2 and 0xFF) else (b2 shl 16) or (b1 shl 8) or b0
                v / 8388608f
            }

            C.ENCODING_PCM_32BIT, C.ENCODING_PCM_32BIT_BIG_ENDIAN -> {
                (source.getInt(at) / 2147483648.0).toFloat()
            }

            C.ENCODING_PCM_8BIT -> {
                ((source.get(at).toInt() and 0xFF) - 128) / 128f
            }

            else -> {
                0f
            }
        }

    override fun hasPendingData(): Boolean = pending != null || super.hasPendingData()

    override fun isEnded(): Boolean = pending == null && super.isEnded()

    override fun flush() {
        pending = null
        mix?.reset()
        super.flush()
    }

    override fun reset() {
        pending = null
        mix?.reset()
        super.reset()
    }

    companion object {
        private val MIXABLE_ENCODINGS =
            setOf(
                C.ENCODING_PCM_8BIT,
                C.ENCODING_PCM_16BIT,
                C.ENCODING_PCM_16BIT_BIG_ENDIAN,
                C.ENCODING_PCM_24BIT,
                C.ENCODING_PCM_24BIT_BIG_ENDIAN,
                C.ENCODING_PCM_32BIT,
                C.ENCODING_PCM_32BIT_BIG_ENDIAN,
                C.ENCODING_PCM_FLOAT,
            )

        private val BIG_ENDIAN_ENCODINGS =
            setOf(
                C.ENCODING_PCM_16BIT_BIG_ENDIAN,
                C.ENCODING_PCM_24BIT_BIG_ENDIAN,
                C.ENCODING_PCM_32BIT_BIG_ENDIAN,
            )

        private fun bytesPerSample(encoding: Int): Int =
            when (encoding) {
                C.ENCODING_PCM_8BIT -> 1
                C.ENCODING_PCM_16BIT, C.ENCODING_PCM_16BIT_BIG_ENDIAN -> 2
                C.ENCODING_PCM_24BIT, C.ENCODING_PCM_24BIT_BIG_ENDIAN -> 3
                else -> 4
            }
    }
}
