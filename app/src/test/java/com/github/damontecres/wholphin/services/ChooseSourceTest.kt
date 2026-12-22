package com.github.damontecres.wholphin.services

import io.mockk.every
import io.mockk.mockk
import org.jellyfin.sdk.model.api.MediaSourceInfo
import org.jellyfin.sdk.model.api.MediaStream
import org.jellyfin.sdk.model.api.MediaStreamType
import org.junit.Assert
import org.junit.Test

class ChooseSourceTest {
    private val service =
        mockk<StreamChoiceService> {
            every { chooseSource(any<List<MediaSourceInfo>>()) } answers { callOriginal() }
        }

    private fun source(
        id: String,
        width: Int,
        height: Int,
    ): MediaSourceInfo {
        val video =
            mockk<MediaStream> {
                every { type } returns MediaStreamType.VIDEO
                every { this@mockk.width } returns width
                every { this@mockk.height } returns height
            }
        return mockk {
            every { this@mockk.id } returns id
            every { mediaStreams } returns listOf(video)
        }
    }

    @Test
    fun `taller frame of the same width does not beat the first version`() {
        val cinema = source("cinema", 1920, 800)
        val openMatte = source("open", 1920, 1080)
        Assert.assertEquals("cinema", service.chooseSource(listOf(cinema, openMatte))?.id)
    }

    @Test
    fun `wider picture still wins`() {
        val hd = source("hd", 1920, 1080)
        val uhd = source("uhd", 3840, 1600)
        Assert.assertEquals("uhd", service.chooseSource(listOf(hd, uhd))?.id)
    }

    @Test
    fun `equal versions keep the server's order`() {
        val uk = source("uk", 3840, 1636)
        val us = source("us", 3840, 1636)
        Assert.assertEquals("uk", service.chooseSource(listOf(uk, us))?.id)
    }
}
