package com.github.damontecres.wholphin.ui.playback

import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import com.github.damontecres.wholphin.ui.glass.GlassDebug
import io.github.peerless2012.ass.media.AssHandler

/** How long a stopped ExoPlayer is kept before it is released. */
internal const val DEFERRED_RELEASE_MS = 1_000L

/**
 * Lets go of a video player when playback is left or the player is swapped. Main thread only.
 *
 * ExoPlayer is stopped at once: the sound stops, and its playback thread shuts the decoders and
 * the sound output down in the background. Releasing it straight away would instead hold the main
 * thread (and so the transition back) until that is done. The release itself follows a second
 * later, when there is nothing left for it to wait for, and the player's libass subtitle renderer
 * is freed with it. A new playback inside that second releases the old player first anyway (see
 * PlayerFactory.createVideoPlayer), so its decoders are always free for the next one.
 *
 * MPV is released at once, as is every player while the "deferrelease" debug switch is off.
 */
@OptIn(UnstableApi::class)
internal fun releasePlayer(
    player: Player,
    assHandler: AssHandler?,
    mediaSession: MediaSession?,
    defer: Boolean = !GlassDebug.skip("deferrelease"),
) {
    if (defer && player is ExoPlayer) {
        player.stop()
        mediaSession?.release()
        // Not a coroutine: the view model's scope is already cancelled when it is cleared
        Handler(Looper.getMainLooper()).postDelayed(
            {
                if (!player.isReleased) player.release()
                assHandler?.release()
            },
            DEFERRED_RELEASE_MS,
        )
    } else {
        player.release()
        mediaSession?.release()
    }
}
