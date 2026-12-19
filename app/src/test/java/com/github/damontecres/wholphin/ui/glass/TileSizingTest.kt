package com.github.damontecres.wholphin.ui.glass

import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.services.ImageUrlService
import io.mockk.every
import io.mockk.mockk
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.imageApi
import org.jellyfin.sdk.api.operations.ImageApi
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ImageType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID
import kotlin.math.abs

class TileSizingTest {
    @Test
    fun shadowSizesRoundUpToSixteenPxSteps() {
        assertEquals(16, shadowBucket(1))
        assertEquals(16, shadowBucket(16))
        assertEquals(32, shadowBucket(17))
        assertEquals(272, shadowBucket(260))
        assertEquals(0, shadowBucket(0))
    }

    @Test
    fun focusedArtIsDecodedAboutOneToOne() {
        // On the TV a real px is a dp at density 2 (UIs render at 1920x1080).
        val density = 2f
        for (shape in LockupShape.entries) {
            val art = shape.artSize(density)
            // The focused tile draws its art at the tile's growth times the art's own zoom.
            val shownW = shape.w * shape.scale * ART_FOCUSED_ZOOM
            val shownH = shape.h * shape.scale * ART_FOCUSED_ZOOM
            assertTrue("$shape width ${art.width} vs $shownW", abs(art.width - shownW) <= 0.5f)
            assertTrue("$shape height ${art.height} vs $shownH", abs(art.height - shownH) <= 0.5f)
        }
        assertEquals(294, LockupShape.Poster.artSize(density).width)
        assertEquals(441, LockupShape.Poster.artSize(density).height)
        assertEquals(369, LockupShape.LandscapeSmall.artSize(density).width)
    }

    @Test
    fun artUrlAsksForTheDecodeSize() {
        val api = mockk<ApiClient>()
        every { api.baseUrl } returns "http://localhost"
        every { api.createUrl(any(), any(), any(), any()) } answers { callOriginal() }
        every { api.imageApi } returns ImageApi(api)
        val service = ImageUrlService(api)
        val item =
            BaseItem(
                BaseItemDto(
                    id = UUID.randomUUID(),
                    type = BaseItemKind.MOVIE,
                    imageTags = mapOf(ImageType.PRIMARY to "p", ImageType.THUMB to "t"),
                ),
            )
        for (shape in LockupShape.entries) {
            val art = shape.artSize(2f)
            for (kind in listOf(TileArt.Poster, TileArt.Landscape, TileArt.UpNext)) {
                val url = service.glassUrl(item, kind, art.width, art.height)!!
                val query =
                    url
                        .substringAfter('?')
                        .split('&')
                        .associate { it.substringBefore('=') to it.substringAfter('=') }
                assertEquals("$shape $kind", art.width.toString(), query["fillWidth"])
                assertEquals("$shape $kind", art.height.toString(), query["fillHeight"])
            }
        }
    }

    @Test
    fun categoryTitlesKeepTheirSizeWhenTheyFit() {
        // 20 px a character at full size.
        val width = { word: String -> word.length * 20 }
        assertEquals(1f, categoryTitleScale("Science Fiction", 362, width), 0f)
        assertEquals(1f, categoryTitleScale("Drama", 362, width), 0f)
        assertEquals(1f, categoryTitleScale("", 362, width), 0f)
    }

    @Test
    fun categoryTitlesShrinkToTheLargestSizeThatFits() {
        val width = { word: String -> word.length * 20 }
        val maxW = 362
        // "Documentaries" (13 letters, 260 px) fits; "Superheroes-and-villains" (24, 480 px) doesn't.
        val scale = categoryTitleScale("Superheroes-and-villains Collection", maxW, width)
        val shrunk = 480 * scale
        assertTrue("shrunk to $shrunk", shrunk <= maxW)
        assertTrue("shrunk to $shrunk, more than needed", shrunk >= maxW * 0.97f)
        // The widest word decides, wherever it is.
        assertEquals(scale, categoryTitleScale("Collection Superheroes-and-villains", maxW, width), 0f)
        // No room measured yet: left alone.
        assertEquals(1f, categoryTitleScale("Superheroes-and-villains", 0, width), 0f)
    }

    @Test
    fun endFadeStopsAreFractionsInOrder() {
        val cases =
            listOf(
                Triple(260f, 400f, 62f),
                Triple(260f, 261f, 62f),
                Triple(260f, 2000f, 100f),
                Triple(50f, 400f, 100f), // the fade is wider than the box
                Triple(260f, 200f, 62f), // fits (not drawn faded, but still sane)
            )
        for ((boxW, textW, fade) in cases) {
            val (start, end) = endFadeStops(boxW, textW, fade)
            assertTrue("$boxW/$textW/$fade: $start..$end", start in 0f..1f && end in 0f..1f)
            assertTrue("$boxW/$textW/$fade: $start..$end", start <= end)
        }
        // Opaque to the fade's start, gone at the box edge.
        val (start, end) = endFadeStops(260f, 400f, 60f)
        assertEquals(200f / 400f, start, 1e-6f)
        assertEquals(260f / 400f, end, 1e-6f)
        assertEquals(1f to 1f, endFadeStops(260f, 0f, 60f))
    }
}
