package com.github.damontecres.wholphin.services

import android.os.Handler
import android.os.Looper
import androidx.media3.common.C
import androidx.media3.exoplayer.DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF
import androidx.media3.exoplayer.DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON
import androidx.media3.exoplayer.DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER
import com.github.damontecres.wholphin.util.DolbyVisionHintVideoRenderer
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [30])
class PlayerFactoryModesTest {
    @Test
    fun preferredExtensionsDoNotGoAheadOfTheHardwareVideoDecoder() {
        assertEquals(EXTENSION_RENDERER_MODE_ON, videoExtensionMode(EXTENSION_RENDERER_MODE_PREFER))
    }

    @Test
    fun onAndOffAreKeptForVideo() {
        assertEquals(EXTENSION_RENDERER_MODE_ON, videoExtensionMode(EXTENSION_RENDERER_MODE_ON))
        assertEquals(EXTENSION_RENDERER_MODE_OFF, videoExtensionMode(EXTENSION_RENDERER_MODE_OFF))
    }

    @Test
    fun glassfinNeverTunnelsWhateverIsStored() {
        for (stored in listOf(true, false, null)) {
            assertEquals("stored $stored", false, videoTunneling(stored, flavor = "glassfin"))
        }
    }

    @Test
    fun otherBuildsKeepTheStoredTunnelingSetting() {
        assertEquals(true, videoTunneling(true, flavor = "default"))
        assertEquals(false, videoTunneling(false, flavor = "default"))
        assertEquals(null, videoTunneling(null, flavor = "default"))
    }

    @Test
    fun softwareAv1StaysBehindTheHardwareDecoderWhenExtensionsArePreferred() {
        assumeTrue("AV1 extension not in this build", av1ExtensionPresent())

        val video = videoRenderers(EXTENSION_RENDERER_MODE_PREFER)

        assertEquals(2, video.size)
        assertTrue(video[0] is DolbyVisionHintVideoRenderer)
        assertEquals(LIBDAV1D_RENDERER, video[1].javaClass.name)
    }

    @Test
    fun noSoftwareVideoDecoderWhenExtensionsAreOff() {
        val video = videoRenderers(EXTENSION_RENDERER_MODE_OFF)

        assertEquals(1, video.size)
        assertTrue(video[0] is DolbyVisionHintVideoRenderer)
    }

    private fun videoRenderers(mode: Int) =
        WholphinRenderersFactory(RuntimeEnvironment.getApplication(), av1Enabled = true)
            .setExtensionRendererMode(mode)
            .createRenderers(
                Handler(Looper.getMainLooper()),
                mockk(relaxed = true),
                mockk(relaxed = true),
                mockk(relaxed = true),
                mockk(relaxed = true),
            ).filter { it.trackType == C.TRACK_TYPE_VIDEO }

    private fun av1ExtensionPresent(): Boolean =
        try {
            Class.forName(LIBDAV1D_RENDERER)
            true
        } catch (_: ClassNotFoundException) {
            false
        }

    private companion object {
        const val LIBDAV1D_RENDERER = "androidx.media3.decoder.av1.Libdav1dVideoRenderer"
    }
}
