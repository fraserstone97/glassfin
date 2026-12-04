package com.github.damontecres.wholphin.util.audio

import com.github.damontecres.wholphin.mpv.MPVLib
import timber.log.Timber

/**
 * Glassfin: the stereo dialogue mix ([GlassfinMix]) for MPV, the player Glassfin falls back
 * to when the TV's own player can't play a file.
 *
 * MPV runs the server's own ffmpeg chain through its lavfi audio filter, set whenever the decoded
 * sound changes channel count: the dialogue chain for 5.1, the same with Jellyfin's 7.1 fold
 * first for 7.1, and MPV's plain stereo downmix for anything else. Stereo is left alone.
 */
object MpvStereoMix : MPVLib.EventObserver {
    private const val CHANNELS = "audio-params/channel-count"
    private const val MPV_FORMAT_INT64 = 4

    private const val CHAIN =
        "highpass=f=100:p=2:c=FC,equalizer=f=170:t=q:w=0.9:g=-4:c=FC,lowshelf=f=250:g=-1.5:c=FC," +
            "equalizer=f=3000:t=o:w=1.3:g=3:c=FC,lowpass=f=110:c=LFE," +
            "pan=stereo|c0=0.71*c2+0.50*c0+0.35*c4+0.12*c3|c1=0.71*c2+0.50*c1+0.35*c5+0.12*c3," +
            "highpass=f=28:p=2,equalizer=f=260:t=q:w=1:g=-1.5,volume=1.4," +
            "alimiter=limit=0.84:attack=4:release=80:level=disabled"
    private const val FOLD_7_1 =
        "pan=5.1(side)|c0=c0|c1=c1|c2=c2|c3=c3|c4=0.707*c4+0.707*c6|c5=0.707*c5+0.707*c7"

    @Volatile
    private var appliedFor = -1

    /** Call right after creating an MPV player, which sets MPV up synchronously. */
    fun attach() {
        try {
            appliedFor = -1
            MPVLib.removeObserver(this)
            MPVLib.addObserver(this)
            // Anything without the dialogue chain is downmixed to stereo by MPV itself
            MPVLib.setPropertyString("audio-channels", "stereo")
            MPVLib.observeProperty(CHANNELS, MPV_FORMAT_INT64)
        } catch (e: Throwable) {
            Timber.w(e, "Could not attach the stereo mix to MPV")
        }
    }

    fun detach() {
        MPVLib.removeObserver(this)
    }

    internal fun filterFor(
        channels: Int,
        enhanceDialogue: Boolean = InAppStereoMix.enhanceDialogue,
    ): String =
        when {
            !enhanceDialogue -> ""
            channels == 6 -> "lavfi=[$CHAIN]"
            channels == 8 -> "lavfi=[$FOLD_7_1,$CHAIN]"
            else -> ""
        }

    /** Applies a change of [InAppStereoMix.enhanceDialogue] to the sound playing now. */
    fun refresh() {
        val channels = appliedFor
        if (channels < 0) return
        appliedFor = -1
        eventProperty(CHANNELS, channels.toLong())
    }

    override fun eventProperty(
        property: String,
        value: Long,
    ) {
        if (property != CHANNELS) return
        val channels = value.toInt()
        if (channels == appliedFor) return
        appliedFor = channels
        val filter = filterFor(channels)
        Timber.i("MPV stereo mix for %d channels: %s", channels, if (filter.isEmpty()) "none" else "dialogue chain")
        try {
            MPVLib.setPropertyString("af", filter)
        } catch (e: Throwable) {
            Timber.w(e, "Could not set MPV's audio filter")
        }
    }

    override fun eventProperty(property: String) = Unit

    override fun eventProperty(
        property: String,
        value: Boolean,
    ) = Unit

    override fun eventProperty(
        property: String,
        value: String,
    ) = Unit

    override fun eventProperty(
        property: String,
        value: Double,
    ) = Unit

    override fun event(eventId: Int) = Unit

    override fun eventEndFile(
        reason: Int,
        error: Int,
    ) = Unit
}
