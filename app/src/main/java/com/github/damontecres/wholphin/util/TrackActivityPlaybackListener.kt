package com.github.damontecres.wholphin.util

import androidx.annotation.OptIn
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import com.github.damontecres.wholphin.ui.launchIO
import com.github.damontecres.wholphin.ui.playback.CurrentPlayback
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.playStateApi
import org.jellyfin.sdk.model.api.PlayMethod
import org.jellyfin.sdk.model.api.PlaybackOrder
import org.jellyfin.sdk.model.api.PlaybackProgressInfo
import org.jellyfin.sdk.model.api.PlaybackStartInfo
import org.jellyfin.sdk.model.api.PlaybackStopInfo
import org.jellyfin.sdk.model.api.RepeatMode
import org.jellyfin.sdk.model.extensions.inWholeTicks
import timber.log.Timber
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

/**
 * Listens to playback and reports it to the server: a start report the first time it plays, a
 * progress report at every play or pause and every 10 s while playing, and a stop report with the
 * position at the end. While paused (or buffering) in the same spot it sends a keep-alive every
 * 60 s instead (30 s for a transcode), so the server keeps the session and any transcode going
 * without a report and a saved position every few seconds.
 *
 * The player is only touched on the main thread; the reports themselves go out in the background.
 */
@OptIn(UnstableApi::class)
class TrackActivityPlaybackListener(
    private val api: ApiClient,
    private val player: Player,
    private val getState: () -> PlaybackItemState?,
) : Player.Listener {
    private val coroutineScope = CoroutineScope(WholphinDispatchers.Main)

    /** Set before the start report is sent, so a quick play-pause-play still sends just one. */
    private val started = AtomicBoolean(false)
    private val released = AtomicBoolean(false)

    @Volatile
    private var startJob: Job? = null

    // Main thread only from here on
    private var initialized = false
    private var ticker: Job? = null
    private var lastReportedPosition = Long.MIN_VALUE

    /** Ticks since the last report while paused in the same spot. */
    private var quietTicks = 0

    fun init() {
        if (!started.compareAndSet(false, true)) return
        startJob =
            launch("reportPlaybackStart") {
                val state = getState.invoke()
                if (state == null) {
                    // Nothing to report yet: the next time it plays tries again
                    started.set(false)
                    return@launch
                }
                val playing = withContext(WholphinDispatchers.Main) { player.isPlaying }
                Timber.v("reportPlaybackStart for ${state.itemId}")
                try {
                    api.playStateApi.reportPlaybackStart(
                        PlaybackStartInfo(
                            canSeek = true,
                            itemId = state.itemId,
                            isPaused = !playing,
                            playMethod = state.playMethod,
                            repeatMode = RepeatMode.REPEAT_NONE,
                            playbackOrder = PlaybackOrder.DEFAULT,
                            isMuted = false,
                            audioStreamIndex = state.audioStreamIndex,
                            subtitleStreamIndex = state.subtitleStreamIndex,
                            playSessionId = state.playSessionId,
                            liveStreamId = state.liveStreamId,
                        ),
                    )
                } catch (ex: Exception) {
                    // Not reported: the next time it plays tries again
                    started.set(false)
                    throw ex
                }
                withContext(WholphinDispatchers.Main) {
                    if (released.get()) return@withContext
                    initialized = true
                    lastReportedPosition = player.currentPosition
                    // A pause or resume while the start report was on its way goes out now
                    if (player.isPlaying != playing) report(player.currentPosition, player.isPlaying)
                    startTicker()
                }
            }
    }

    private fun startTicker() {
        ticker?.cancel()
        ticker =
            coroutineScope.launch(ExceptionHandler()) {
                while (isActive) {
                    delay(TICK_MS)
                    val position = player.currentPosition
                    val playing = player.isPlaying
                    if (playing || position != lastReportedPosition || ++quietTicks >= keepAliveTicks()) {
                        report(position, playing)
                    }
                }
            }
    }

    /**
     * Ticks between keep-alives while paused. The server stops a transcode or remux it hasn't
     * heard about for a minute, so those get one twice as often.
     */
    private fun keepAliveTicks(): Int =
        if (getState.invoke()?.playMethod == PlayMethod.DIRECT_PLAY) KEEP_ALIVE_TICKS else TRANSCODE_KEEP_ALIVE_TICKS

    fun release() {
        if (!released.compareAndSet(false, true)) return
        ticker?.cancel()
        ticker = null
        val position = player.currentPosition.milliseconds
        val start = startJob
        launch("reportPlaybackStopped") {
            // The stop report never overtakes a start report still on its way
            start?.join()
            getState.invoke()?.let { state ->
                Timber.v("reportPlaybackStopped for ${state.itemId} at $position")
                if (position < Duration.ZERO) {
                    Timber.w("Negative position when reporting playback stopped: %s", position)
                }
                api.playStateApi.reportPlaybackStopped(
                    PlaybackStopInfo(
                        itemId = state.itemId,
                        positionTicks = position.inWholeTicks.takeIf { it >= 0 },
                        failed = false,
                        playSessionId = state.playSessionId,
                        liveStreamId = state.liveStreamId,
                    ),
                )
            }
        }
    }

    override fun onIsPlayingChanged(isPlaying: Boolean) {
        if (initialized) {
            report(player.currentPosition, isPlaying)
        } else if (isPlaying) {
            init()
        }
    }

    override fun onPlaybackStateChanged(playbackState: Int) {
        if (playbackState == Player.STATE_ENDED) {
            Timber.v("onPlaybackStateChanged STATE_ENDED")
            report(player.duration, player.isPlaying)
        }
    }

    /** Sends a progress report with what the player said on the main thread. */
    private fun report(
        position: Long,
        playing: Boolean,
    ) {
        if (released.get()) return
        lastReportedPosition = position
        quietTicks = 0
        if (position <= 0) return
        launch("saveActivity") {
            getState.invoke()?.let { state ->
                Timber.v("saveActivity: itemId=${state.itemId}, pos=$position")
                api.playStateApi.reportPlaybackProgress(
                    PlaybackProgressInfo(
                        itemId = state.itemId,
                        positionTicks = position.milliseconds.inWholeTicks,
                        canSeek = true,
                        isPaused = !playing,
                        isMuted = false,
                        playMethod = state.playMethod,
                        repeatMode = RepeatMode.REPEAT_NONE,
                        playbackOrder = PlaybackOrder.DEFAULT,
                        audioStreamIndex = state.audioStreamIndex,
                        subtitleStreamIndex = state.subtitleStreamIndex,
                        playSessionId = state.playSessionId,
                        liveStreamId = state.liveStreamId,
                    ),
                )
            }
        }
    }

    private fun launch(
        name: String,
        block: suspend CoroutineScope.() -> Unit,
    ): Job =
        coroutineScope.launchIO {
            try {
                block.invoke(this)
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                Timber.w(ex, "Exception during %s", name)
            }
        }

    companion object {
        /** How often progress is reported while playing. */
        internal const val TICK_MS = 10_000L

        /** While paused in the same spot, a keep-alive goes out every this many ticks (60 s). */
        internal const val KEEP_ALIVE_TICKS = 6

        /** The same for a transcode or remux (30 s), see [keepAliveTicks]. */
        internal const val TRANSCODE_KEEP_ALIVE_TICKS = 3
    }
}

data class PlaybackItemState(
    val itemId: UUID,
    val playMethod: PlayMethod,
    val audioStreamIndex: Int? = null,
    val subtitleStreamIndex: Int? = null,
    val playSessionId: String? = null,
    val liveStreamId: String? = null,
) {
    constructor(
        playback: CurrentPlayback,
    ) : this(
        itemId = playback.item.id,
        playMethod = playback.playMethod,
        audioStreamIndex = playback.audioIndex.takeIf { it >= 0 },
        subtitleStreamIndex = playback.subtitleIndex.takeIf { it >= 0 },
        playSessionId = playback.playSessionId,
        liveStreamId = playback.liveStreamId,
    )
}
