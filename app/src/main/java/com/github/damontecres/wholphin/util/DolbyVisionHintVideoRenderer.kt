@file:OptIn(markerClass = [UnstableApi::class])

package com.github.damontecres.wholphin.util

import android.content.Context
import android.hardware.display.DisplayManager
import android.os.Build
import android.view.Display
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DecoderReuseEvaluation
import androidx.media3.exoplayer.FormatHolder
import androidx.media3.exoplayer.video.MediaCodecVideoRenderer
import timber.log.Timber

/**
 * Glassfin: a [MediaCodecVideoRenderer] that plays streamed Dolby Vision as Dolby Vision.
 *
 * A stream's video format reaches the renderer as plain HEVC when the server copies the picture
 * into HLS (see [DolbyVisionHint]). When the playing item carries a [DolbyVisionHint], that HEVC
 * format is relabelled with the hint's Dolby Vision codec string before media3 picks a decoder,
 * exactly as the Matroska extractor labels the same picture in direct play. That only happens on a
 * display that reports Dolby Vision, the one place media3 would choose a Dolby Vision decoder.
 * From there media3's own rules apply: the Dolby Vision decoder first, the HEVC decoders as
 * fallback, and Wholphin's bitstream filters (profile 7 conversion, HDR10+ masking) whenever a
 * Dolby Vision decoder was chosen.
 *
 * With [convertProfile7] on, a profile 7 hint is advertised as profile 8.1, as
 * [DolbyVisionProfile7ExtractorsFactory] does for direct play.
 */
class DolbyVisionHintVideoRenderer(
    builder: MediaCodecVideoRenderer.Builder,
    private val context: Context,
    private val convertProfile7: Boolean,
) : MediaCodecVideoRenderer(builder) {
    private val window = Timeline.Window()
    private val period = Timeline.Period()

    override fun onInputFormatChanged(formatHolder: FormatHolder): DecoderReuseEvaluation? {
        val format = formatHolder.format
        if (format != null && format.sampleMimeType == MimeTypes.VIDEO_H265 && format.drmInitData == null) {
            currentHint()?.let { hint ->
                // media3 only uses a Dolby Vision decoder on a Dolby Vision display; anywhere else
                // the stream stays plain HEVC, exactly as before
                if (displaySupportsDolbyVision()) {
                    val relabelled = relabel(format, hint)
                    Timber.i("Dolby Vision: %s relabelled %s", format.codecs, relabelled.codecs)
                    formatHolder.format = relabelled
                } else {
                    Timber.i("Dolby Vision: %s left as HEVC, the display does not report Dolby Vision", hint.codecs)
                }
            }
        }
        return super.onInputFormatChanged(formatHolder)
    }

    private fun relabel(
        format: Format,
        hint: DolbyVisionHint,
    ): Format {
        val dolbyVision =
            format
                .buildUpon()
                .setSampleMimeType(MimeTypes.VIDEO_DOLBY_VISION)
                .setCodecs(hint.codecs)
                .build()
        return if (convertProfile7) DolbyVisionProfile7Conversion.advertiseAsProfile8(dolbyVision) else dolbyVision
    }

    /** The hint on the media item this renderer's current stream belongs to. */
    private fun currentHint(): DolbyVisionHint? {
        val periodUid = mediaPeriodId?.periodUid ?: return null
        val timeline = timeline
        val periodIndex = timeline.getIndexOfPeriod(periodUid)
        if (periodIndex == C.INDEX_UNSET) return null
        timeline.getPeriod(periodIndex, period)
        timeline.getWindow(period.windowIndex, window)
        return window.mediaItem.localConfiguration?.tag as? DolbyVisionHint
    }

    /** media3's own test before it offers Dolby Vision decoders (MediaCodecVideoRenderer.Api26). */
    private fun displaySupportsDolbyVision(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
        val display =
            (context.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager)
                ?.getDisplay(Display.DEFAULT_DISPLAY) ?: return false
        @Suppress("DEPRECATION")
        return display.isHdr &&
            display.hdrCapabilities?.supportedHdrTypes?.contains(Display.HdrCapabilities.HDR_TYPE_DOLBY_VISION) == true
    }
}
