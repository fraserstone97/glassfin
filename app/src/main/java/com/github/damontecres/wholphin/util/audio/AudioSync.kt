package com.github.damontecres.wholphin.util.audio

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import com.github.damontecres.wholphin.mpv.MPVLib
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import timber.log.Timber

/**
 * Glassfin: "Audio Sync", for an episode or film whose sound is out of step with its picture
 * in the file itself (a rip whose sound was put in late, say). Kept for that one version, as
 * episodes of the same show can differ, so everything else stays as it is.
 *
 * Positive [offsetMs] holds the picture back (voices late); negative brings it forward
 * (voices early). The sound itself is never touched.
 */
object AudioSync {
    /** What it can be set to, in ms. */
    val rangeMs = -200..500

    /** The choices in the Audio menu, in ms: fine enough to settle it by eye. */
    val choicesMs = (rangeMs step 10).toList()

    private val offset = MutableStateFlow(0)

    /** The same as [offsetMs], for the Audio menu to follow. */
    val offsetFlow: StateFlow<Int> = offset.asStateFlow()

    /** For the player playing now. Read by [AudioSyncSink] as it plays, so a change applies at once. */
    var offsetMs: Int
        get() = offset.value
        set(value) {
            offset.value = value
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
