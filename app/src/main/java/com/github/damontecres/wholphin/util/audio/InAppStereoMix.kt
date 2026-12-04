package com.github.damontecres.wholphin.util.audio

import com.github.damontecres.wholphin.preferences.MediaExtensionStatus
import com.github.damontecres.wholphin.preferences.PlaybackOverrides
import timber.log.Timber

/**
 * Glassfin: whether surround sound is mixed to stereo here ([GlassfinMixAudioSink]) instead of
 * on the server.
 *
 * It needs the FFmpeg decoder, so that every surround format (DTS, TrueHD, E-AC3, ...) decodes
 * here whatever the TV's own decoders are. When it is active the device profile asks the server
 * for the file's own sound, which also lets the picture play straight from the file.
 */
object InAppStereoMix {
    /**
     * tvOS's "Enhance Dialogue", for the player playing now: on, 5.1 and 7.1 get the
     * dialogue mix ([GlassfinMix]); off, a plain stereo downmix. Read by the mix as it plays, so changing it takes
     * effect at once.
     */
    @Volatile
    var enhanceDialogue: Boolean = true

    fun isActive(overrides: PlaybackOverrides): Boolean =
        overrides.downmixStereo &&
            !overrides.serverStereoMix &&
            overrides.mediaExtensionsEnabled != MediaExtensionStatus.MES_DISABLED &&
            ffmpegAvailable

    val ffmpegAvailable: Boolean by lazy {
        try {
            Class
                .forName("androidx.media3.decoder.ffmpeg.FfmpegLibrary")
                .getMethod("isAvailable")
                .invoke(null) as Boolean
        } catch (e: Throwable) {
            Timber.w(e, "FFmpeg decoder not available")
            false
        }
    }
}
