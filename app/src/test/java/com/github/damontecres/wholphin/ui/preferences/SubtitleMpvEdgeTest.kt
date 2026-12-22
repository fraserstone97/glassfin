package com.github.damontecres.wholphin.ui.preferences

import android.content.res.Configuration
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Density
import com.github.damontecres.wholphin.preferences.BackgroundStyle
import com.github.damontecres.wholphin.preferences.EdgeStyle
import com.github.damontecres.wholphin.preferences.SubtitlePreferences
import com.github.damontecres.wholphin.preferences.resetSubtitles
import com.github.damontecres.wholphin.ui.preferences.subtitle.SubtitleSettings.applyToMpv
import com.github.damontecres.wholphin.ui.preferences.subtitle.SubtitleSettings.calculateEdgeSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** MPV draws an outline only for a solid edge; a wrapping box takes the background colour. */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [30])
class SubtitleMpvEdgeTest {
    private val density = Density(2f)
    private val configuration = Configuration().apply { screenHeightDp = 540 }

    private fun style(block: SubtitlePreferences.Builder.() -> Unit): SubtitlePreferences =
        SubtitlePreferences
            .newBuilder()
            .apply {
                resetSubtitles()
                block()
            }.build()

    /** The value each property ends up with. */
    private fun SubtitlePreferences.mpvProperties(): Map<String, String> {
        val set = linkedMapOf<String, String>()
        applyToMpv(configuration, density) { name, value -> set[name] = value }
        return set
    }

    private fun mpvColor(color: Color) = "${color.red}/${color.green}/${color.blue}/${color.alpha}"

    @Test
    fun `no edge has no outline`() {
        val props = style { edgeStyle = EdgeStyle.EDGE_NONE }.mpvProperties()
        assertEquals(0.0, props.getValue("sub-outline-size").toDouble(), 0.0)
        assertEquals(0.0, props.getValue("sub-shadow-offset").toDouble(), 0.0)
    }

    @Test
    fun `drop shadow has a shadow and no outline`() {
        val props = style { edgeStyle = EdgeStyle.EDGE_SHADOW }.mpvProperties()
        assertEquals(0.0, props.getValue("sub-outline-size").toDouble(), 0.0)
        assertNotEquals(0.0, props.getValue("sub-shadow-offset").toDouble(), 0.0)
        assertEquals(mpvColor(Color.Black), props.getValue("sub-back-color"))
    }

    @Test
    fun `solid edge outline follows the edge thickness`() {
        val thin =
            style {
                edgeStyle = EdgeStyle.EDGE_SOLID
                edgeThickness = 2
            }
        val thick =
            style {
                edgeStyle = EdgeStyle.EDGE_SOLID
                edgeThickness = 10
            }
        assertEquals(
            thin.calculateEdgeSize(density) * .8,
            thin.mpvProperties().getValue("sub-outline-size").toDouble(),
            1e-6,
        )
        assertEquals(
            thick.calculateEdgeSize(density) * .8,
            thick.mpvProperties().getValue("sub-outline-size").toDouble(),
            1e-6,
        )
        assertEquals(0.0, thick.mpvProperties().getValue("sub-shadow-offset").toDouble(), 0.0)
    }

    @Test
    fun `solid edge outline uses the edge colour`() {
        val prefs =
            style {
                edgeStyle = EdgeStyle.EDGE_SOLID
                edgeColor = 0x0000FF
                fontOpacity = 100
            }
        assertEquals(mpvColor(Color(0xFF0000FF)), prefs.mpvProperties().getValue("sub-outline-color"))
    }

    @Test
    fun `wrapping box takes the background colour and keeps a padding`() {
        val prefs =
            style {
                backgroundStyle = BackgroundStyle.BG_WRAP
                backgroundColor = 0xFF0000
                backgroundOpacity = 100
                edgeColor = 0x00FF00
                edgeStyle = EdgeStyle.EDGE_NONE
            }
        val props = prefs.mpvProperties()
        assertEquals("opaque-box", props.getValue("sub-border-style"))
        assertEquals(mpvColor(Color(0xFFFF0000)), props.getValue("sub-outline-color"))
        assertEquals(prefs.calculateEdgeSize(density) * .8, props.getValue("sub-outline-size").toDouble(), 1e-6)
    }
}
