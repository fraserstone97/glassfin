package com.github.damontecres.wholphin.ui.playback

import androidx.annotation.IntRange
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.Channel.Factory.CONFLATED
import kotlinx.coroutines.flow.consumeAsFlow
import kotlinx.coroutines.flow.debounce

/**
 * The visibility state of the playback controls. Can [pulseControls] to show the controls for a specified time.
 *
 * A coroutine must call [observe]
 */
class ControllerViewState internal constructor(
    @param:IntRange(from = 0)
    var hideMilliseconds: Long,
    val controlsEnabled: Boolean,
) {
    private val channel = Channel<Long>(CONFLATED)
    private var _controlsVisible by mutableStateOf(false)
    val controlsVisible get() = _controlsVisible

    /**
     * Glassfin: set while playback is paused. As on tvOS, the controls then stay up instead of
     * timing out: the usual timeout never hides them, though Back still does.
     */
    var pinned = false

    fun showControls(milliseconds: Long = hideMilliseconds) {
        if (controlsEnabled) {
            _controlsVisible = true
        }
        pulseControls(milliseconds)
    }

    fun hideControls() {
        _controlsVisible = false
    }

    fun pulseControls(milliseconds: Long = hideMilliseconds) {
        channel.trySend(if (pinned && milliseconds == hideMilliseconds) Long.MAX_VALUE else milliseconds)
    }

    @OptIn(FlowPreview::class)
    suspend fun observe() {
        channel
            .consumeAsFlow()
            .debounce { it }
            .collect {
                _controlsVisible = false
            }
    }
}
