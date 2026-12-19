package com.github.damontecres.wholphin.ui.playback.overlay

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.lang.ref.WeakReference
import java.util.WeakHashMap

@UnstableApi
@Composable
fun rememberSeekBarState(
    player: Player,
    scope: CoroutineScope,
): SeekBarState {
    val seekBarState = remember(player) { SeekBarState(player, scope) }
    DisposableEffect(seekBarState) {
        SeekBarState.register(player, seekBarState)
        onDispose {
            SeekBarState.unregister(player, seekBarState)
            seekBarState.cancelPending()
        }
    }
    return seekBarState
}

/**
 * Seeks for the scrub bar and the D-pad. A move waits [debounceMs] for the next one, so a run of
 * presses ends in a single seek, unless [commitNow] applies it at once (a click on the bar).
 */
@UnstableApi
class SeekBarState(
    private val player: Player,
    private val scope: CoroutineScope,
    private val debounceMs: Long = SEEK_DEBOUNCE_MS,
) {
    var isEnabled by mutableStateOf(player.isCommandAvailable(Player.COMMAND_SEEK_FORWARD))
        private set

    private var pendingMs: Long? = null
    private var pendingJob: Job? = null

    /** True while a move is waiting to be applied. */
    val isSeekPending: Boolean
        get() = pendingMs != null

    fun onValueChange(positionMs: Long) {
        pendingMs = positionMs
        pendingJob?.cancel()
        pendingJob =
            scope.launch {
                delay(debounceMs)
                pendingJob = null
                applyPending()
            }
    }

    /**
     * Applies a waiting move straight away instead of after the pause, then plays if paused when
     * [resume] is set (a click on the bar, as on Apple TV). Leaving the bar uses resume = false,
     * so a paused film stays paused.
     */
    fun commitNow(resume: Boolean = true) {
        pendingJob?.cancel()
        pendingJob = null
        applyPending()
        if (resume && !player.playWhenReady) player.play()
    }

    /** Drops a waiting move without seeking. */
    fun cancelPending() {
        pendingJob?.cancel()
        pendingJob = null
        pendingMs = null
    }

    private fun applyPending() {
        val target = pendingMs ?: return
        pendingMs = null
        player.seekNearKeyframe(target)
    }

    companion object {
        // Held weakly both ways: a state refers to its player, so a strong value would keep the
        // entry alive for ever.
        private val byPlayer = WeakHashMap<Player, WeakReference<SeekBarState>>()

        /** The state made for [player] by [rememberSeekBarState] while it is on screen. */
        fun of(player: Player): SeekBarState? = byPlayer[player]?.get()

        internal fun register(
            player: Player,
            state: SeekBarState,
        ) {
            byPlayer[player] = WeakReference(state)
        }

        internal fun unregister(
            player: Player,
            state: SeekBarState,
        ) {
            if (of(player) === state) byPlayer.remove(player)
        }
    }
}

/** How long a scrub move waits for the next one before it seeks. */
const val SEEK_DEBOUNCE_MS = 650L

/**
 * Scrub seeks may land up to 1.5 s either side of the target, on a keyframe, so long-GOP 4K
 * moves at once instead of decoding up to the exact frame.
 */
@UnstableApi
internal val SCRUB_SEEK_PARAMETERS = SeekParameters(1_500_000, 1_500_000)

/**
 * Seeks with [SCRUB_SEEK_PARAMETERS], then puts exact seeking back. The player handles these in
 * order, so the tolerance covers this seek only. Players other than ExoPlayer just seek.
 */
@UnstableApi
private fun Player.seekNearKeyframe(positionMs: Long) {
    val exo = this as? ExoPlayer
    if (exo == null) {
        seekTo(positionMs)
        return
    }
    exo.setSeekParameters(SCRUB_SEEK_PARAMETERS)
    exo.seekTo(positionMs)
    exo.setSeekParameters(SeekParameters.EXACT)
}
