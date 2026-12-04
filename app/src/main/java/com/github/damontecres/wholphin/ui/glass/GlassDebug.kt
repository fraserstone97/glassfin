package com.github.damontecres.wholphin.ui.glass

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import timber.log.Timber

/**
 * Drawing features that can be switched off from adb to see what each costs the TV's GPU:
 *
 *     adb shell am broadcast -a app.glasshome.glassfin.GLASS_DEBUG --es off "shadows,scrim"
 *     adb shell am broadcast -a app.glasshome.glassfin.GLASS_DEBUG --es off ""
 *
 * Only a sender holding android.permission.DUMP (adb's shell, the system) can reach it. Names:
 * heroimg, scrim, herotext, homebg, shadows, overlay, tileart, captions, sidebar.
 */
object GlassDebug {
    var off by mutableStateOf(emptySet<String>())
        private set

    /** True when [name] is switched off. Read in draw code, so a change redraws at once. */
    fun skip(name: String): Boolean {
        val o = off
        return o.isNotEmpty() && name in o
    }

    private var registered = false

    fun register(context: Context) {
        if (registered) return
        registered = true
        val receiver =
            object : BroadcastReceiver() {
                override fun onReceive(
                    c: Context,
                    intent: Intent,
                ) {
                    off =
                        intent
                            .getStringExtra("off")
                            .orEmpty()
                            .split(',')
                            .map { it.trim() }
                            .filter { it.isNotEmpty() }
                            .toSet()
                    Timber.i("GlassDebug: off=%s", off)
                }
            }
        ContextCompat.registerReceiver(
            context.applicationContext,
            receiver,
            IntentFilter("app.glasshome.glassfin.GLASS_DEBUG"),
            Manifest.permission.DUMP,
            null,
            ContextCompat.RECEIVER_EXPORTED,
        )
    }
}
