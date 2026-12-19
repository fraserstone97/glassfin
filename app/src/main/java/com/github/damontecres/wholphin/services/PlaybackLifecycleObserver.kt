package com.github.damontecres.wholphin.services

import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import dagger.hilt.android.scopes.ActivityRetainedScoped
import javax.inject.Inject

/**
 * Stops theme music whenever the app loses the front of the screen.
 *
 * Video playback is deliberately left alone. A see-through panel from another app (a launcher's
 * Control Centre, the TV's own Picture and Sound panels) only pauses this activity, so a film keeps
 * moving under it and its play/pause stays with the media session, whose state such a panel shows
 * and controls. Leaving the app stops the activity, and the playback page releases the player then.
 * The ExoPlayer backend handles audio focus, so a voice assistant that takes focus still pauses it.
 */
@ActivityRetainedScoped
class PlaybackLifecycleObserver
    @Inject
    constructor(
        private val themeSongPlayer: ThemeSongPlayer,
    ) : DefaultLifecycleObserver {
        override fun onPause(owner: LifecycleOwner) {
            themeSongPlayer.stop()
        }

        override fun onStop(owner: LifecycleOwner) {
            themeSongPlayer.stop()
        }
    }
