package com.github.damontecres.wholphin.ui.playback

import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import com.github.damontecres.wholphin.ui.BACK_TOLERANT
import com.github.damontecres.wholphin.ui.FORWARD_TOLERANT
import com.github.damontecres.wholphin.ui.seekToWith
import io.mockk.confirmVerified
import io.mockk.mockk
import io.mockk.verify
import io.mockk.verifyOrder
import org.junit.Assert.assertEquals
import org.junit.Test

/** A keyframe-tolerant seek applies to that one seek, then the player goes back to exact seeks. */
class SeekWithParamsTest {
    @Test
    fun exoPlayerSeeksWithTheParamsThenGoesBackToExact() {
        val exo = mockk<ExoPlayer>(relaxed = true)
        exo.seekToWith(BACK_TOLERANT, 590_000L)
        verifyOrder {
            exo.setSeekParameters(BACK_TOLERANT)
            exo.seekTo(590_000L)
            exo.setSeekParameters(SeekParameters.EXACT)
        }
    }

    @Test
    fun otherPlayersOnlySeek() {
        val player = mockk<Player>(relaxed = true)
        player.seekToWith(FORWARD_TOLERANT, 610_000L)
        verify(exactly = 1) { player.seekTo(610_000L) }
        confirmVerified(player)
    }

    @Test
    fun skipBackNeverLandsAfterTheTarget() {
        assertEquals(2_000_000L, BACK_TOLERANT.toleranceBeforeUs)
        assertEquals(0L, BACK_TOLERANT.toleranceAfterUs)
        assertEquals(1_500_000L, FORWARD_TOLERANT.toleranceBeforeUs)
        assertEquals(1_500_000L, FORWARD_TOLERANT.toleranceAfterUs)
    }
}
