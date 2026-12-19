package com.github.damontecres.wholphin.ui.glass

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.SystemClock
import android.view.KeyEvent
import com.github.damontecres.wholphin.util.WholphinDispatchers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * What the remote last did, fed from MainActivity.dispatchKeyEvent. Lockups use it to tilt in from
 * the direction focus arrived from, and to tell a remote move (tick) from a programmatic one.
 */
object GlassInput {
    /** The last direction pressed: -1/0/+1 across and down. */
    @Volatile
    var dirX = 0
        private set

    @Volatile
    var dirY = 0
        private set

    @Volatile
    private var lastDirectionAt = 0L

    /** Whether the last direction key was a held repeat (a fast move). */
    @Volatile
    var repeating = false
        private set

    fun onKey(event: KeyEvent) {
        if (event.action != KeyEvent.ACTION_DOWN) return
        val (x, y) =
            when (event.keyCode) {
                KeyEvent.KEYCODE_DPAD_LEFT -> -1 to 0
                KeyEvent.KEYCODE_DPAD_RIGHT -> 1 to 0
                KeyEvent.KEYCODE_DPAD_UP -> 0 to -1
                KeyEvent.KEYCODE_DPAD_DOWN -> 0 to 1
                else -> return
            }
        dirX = x
        dirY = y
        repeating = event.repeatCount > 0
        lastDirectionAt = SystemClock.uptimeMillis()
    }

    /** True when focus has just moved because of a D-pad press (not a page opening). */
    fun movedByRemote(): Boolean = SystemClock.uptimeMillis() - lastDirectionAt < 350
}

/** OK / Enter / centre keys that select. */
fun isSelectKey(keyCode: Int): Boolean =
    keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
        keyCode == KeyEvent.KEYCODE_ENTER ||
        keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER ||
        keyCode == KeyEvent.KEYCODE_BUTTON_A

/**
 * Navigation sounds in the spirit of tvOS, as Glass Home's Clicks: a short glassy tick when focus
 * moves (panned with where it lands, quieter on fast moves), a rounder "tock" on select and a
 * lower tick on Back. Synthesised once into the cache and played through a SoundPool.
 */
object GlassSounds {
    @Volatile
    private var pool: SoundPool? = null

    @Volatile
    private var move = 0

    @Volatile
    private var select = 0

    @Volatile
    private var back = 0
    private var lastMove = 0L

    /** Off unless switched on in Settings (many sound systems don't want them). */
    @Volatile
    var enabled = false

    fun loadSetting(c: Context) {
        enabled = c.getSharedPreferences("sounds", Context.MODE_PRIVATE).getBoolean("nav_sounds", false)
    }

    fun setEnabled(
        c: Context,
        on: Boolean,
    ) {
        enabled = on
        c.getSharedPreferences("sounds", Context.MODE_PRIVATE).edit().putBoolean("nav_sounds", on).apply()
        if (on) initInBackground(c)
    }

    /**
     * Builds the sound pool off the main thread (it talks to the audio service and may write the
     * sounds to the cache), once.
     */
    fun initInBackground(c: Context) {
        if (pool != null) return
        val app = c.applicationContext
        CoroutineScope(SupervisorJob() + WholphinDispatchers.IO).launch { init(app) }
    }

    @Synchronized
    fun init(c: Context) {
        if (pool != null) return
        val app = c.applicationContext
        loadSetting(app)
        val p =
            SoundPool
                .Builder()
                .setMaxStreams(3)
                .setAudioAttributes(
                    AudioAttributes
                        .Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build(),
                ).build()
        pool = p
        move = load(app, p, "tick", floatArrayOf(2350f, 1180f), floatArrayOf(0.55f, 0.3f), 0.0055f, 0.045f, 0.32f, 0f)
        select = load(app, p, "tock", floatArrayOf(880f, 1760f, 2640f), floatArrayOf(0.6f, 0.28f, 0.1f), 0.016f, 0.11f, 0.42f, -0.06f)
        back = load(app, p, "back", floatArrayOf(620f, 1240f), floatArrayOf(0.6f, 0.25f), 0.011f, 0.08f, 0.3f, -0.04f)
    }

    /** A struck glassy tone, synthesised once into the cache (same as Glass Home's v2 clicks). */
    private fun load(
        c: Context,
        p: SoundPool,
        name: String,
        freqs: FloatArray,
        amps: FloatArray,
        decay: Float,
        len: Float,
        gain: Float,
        glide: Float,
    ): Int =
        try {
            val f = File(c.cacheDir, "click_${name}_v2.wav")
            if (!f.exists()) {
                val rate = 44100
                val n = (rate * len).roundToInt()
                val pcm = ShortArray(n)
                val noise = java.util.Random(7)
                for (i in 0 until n) {
                    val t = i / rate.toFloat()
                    val env = exp(-t / decay) * min(1f, t / 0.001f)
                    var v = 0.0
                    for (k in freqs.indices) {
                        val fr = freqs[k] * (1f + glide * t / len)
                        v += amps[k] * sin(2 * PI * fr * t) * exp(-t * k * 60.0)
                    }
                    v += (noise.nextFloat() - 0.5f) * 0.25f * exp(-t / 0.0012)
                    pcm[i] = (v * env * gain).coerceIn(-1.0, 1.0).times(32767).roundToInt().toShort()
                }
                val b = ByteBuffer.allocate(44 + n * 2).order(ByteOrder.LITTLE_ENDIAN)
                b
                    .put("RIFF".toByteArray())
                    .putInt(36 + n * 2)
                    .put("WAVE".toByteArray())
                    .put("fmt ".toByteArray())
                    .putInt(16)
                    .putShort(1)
                    .putShort(1)
                    .putInt(rate)
                    .putInt(rate * 2)
                    .putShort(2)
                    .putShort(16)
                    .put("data".toByteArray())
                    .putInt(n * 2)
                for (s in pcm) b.putShort(s)
                FileOutputStream(f).use { it.write(b.array()) }
            }
            p.load(f.path, 1)
        } catch (_: Exception) {
            0
        }

    private fun play(
        c: Context,
        id: () -> Int,
        left: Float,
        right: Float,
    ) {
        if (!enabled) return
        // Never built on the main thread: a sound asked for before the pool is ready is skipped
        val p = pool ?: return initInBackground(c)
        val sound = id()
        if (sound != 0) p.play(sound, left, right, 1, 0, 1f)
    }

    /** Focus moved to something x across the screen (0 left, 1 right). */
    fun move(
        c: Context,
        x: Float,
        fast: Boolean = GlassInput.repeating,
    ) {
        val now = SystemClock.uptimeMillis()
        if (now - lastMove < 55) return
        lastMove = now
        val vol = if (fast) 0.45f / 0.7f else 1f
        val p = x.coerceIn(0f, 1f)
        play(c, { move }, vol * (1f - 0.6f * p), vol * (0.4f + 0.6f * p))
    }

    fun select(c: Context) = play(c, { select }, 0.75f, 0.75f)

    fun back(c: Context) = play(c, { back }, 0.6f, 0.6f)
}
