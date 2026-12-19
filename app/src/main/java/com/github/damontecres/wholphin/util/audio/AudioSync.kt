package com.github.damontecres.wholphin.util.audio

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import com.github.damontecres.wholphin.mpv.MPVLib
import timber.log.Timber

/**
 * Glassfin: "Audio Sync", for a show whose sound is out of step with its picture in the file
 * itself (a rip whose sound was put in late, say). Kept per show (or per film) and applied
 * to that show's episodes only, so everything else stays as it is.
 *
 * Positive [offsetMs] holds the picture back (voices late); negative brings it forward
 * (voices early). The sound itself is never touched.
 */
object AudioSync {
    /** The choices in the Audio menu, in ms. */
    val choicesMs = listOf(-200, -160, -120, -80, -40, 0, 40, 80, 120, 160, 200, 250, 300, 400, 500)

    /** For the player playing now. Read by [AudioSyncSink] as it plays, so a change applies at once. */
    @Volatile
    var offsetMs: Int = 0
        set(value) {
            field = value
            if (mpvAttached) applyToMpv()
        }

    @Volatile
    private var mpvAttached = false

    /** Call right after creating an MPV player (MPV is set up synchronously). */
    fun attachMpv() {
        mpvAttached = true
        applyToMpv()
    }

    fun detachMpv() {
        mpvAttached = false
    }

    private fun applyToMpv() {
        try {
            // MPV's audio-delay delays the sound; a negative one delays the picture
            MPVLib.setPropertyDouble("audio-delay", -offsetMs / 1000.0)
        } catch (e: Throwable) {
            Timber.w(e, "Could not set MPV's audio-delay")
        }
    }

    /** "Off", "Voices late 80 ms", "Voices early 40 ms". */
    fun label(ms: Int): String =
        when {
            ms == 0 -> "Off"
            ms > 0 -> "Voices late $ms ms"
            else -> "Voices early ${-ms} ms"
        }
}

/**
 * Applies [AudioSync] in ExoPlayer: the picture follows the sound's clock, so reporting the clock
 * [AudioSync.offsetMs] earlier shows each frame that much later (and later, earlier).
 */
@OptIn(UnstableApi::class)
class AudioSyncSink(
    sink: AudioSink,
) : ForwardingAudioSink(sink) {
    override fun getCurrentPositionUs(sourceEnded: Boolean): Long {
        val position = super.getCurrentPositionUs(sourceEnded)
        val offsetUs = AudioSync.offsetMs * 1000L
        return if (position == AudioSink.CURRENT_POSITION_NOT_SET || offsetUs == 0L) position else position - offsetUs
    }
}
