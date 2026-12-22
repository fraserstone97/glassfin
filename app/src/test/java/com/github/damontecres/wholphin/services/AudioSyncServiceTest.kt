package com.github.damontecres.wholphin.services

import com.github.damontecres.wholphin.util.audio.AudioSync
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioSyncServiceTest {
    @Test
    fun `reads the saved map whichever way the ids are written`() {
        val saved = """{"0A1B2C3D-4E5F-6071-8293-a4b5c6d7e8f9": 90, "f9e8d7c6b5a493827160f5e4d3c2b1a0": -40}"""
        val parsed = AudioSyncService.parse(saved)
        assertEquals(90, parsed[AudioSyncService.keyOf("0a1b2c3d4e5f60718293a4b5c6d7e8f9")])
        assertEquals(-40, parsed[AudioSyncService.keyOf("f9e8d7c6-b5a4-9382-7160-f5e4d3c2b1a0")])
    }

    @Test
    fun `nothing saved means no values`() {
        assertTrue(AudioSyncService.parse(null).isEmpty())
        assertTrue(AudioSyncService.parse("").isEmpty())
    }

    @Test
    fun `leaves out values beyond what the menu allows`() {
        assertEquals(setOf("b"), AudioSyncService.parse("""{"a": 9000, "b": 500, "c": -300}""").keys)
    }

    @Test
    fun `the menu moves 10 ms at a time and has Off`() {
        val choices = AudioSync.choicesMs
        assertTrue(0 in choices && 100 in choices)
        assertTrue(choices.zipWithNext().all { (a, b) -> b - a == 10 })
        assertEquals(AudioSync.rangeMs.last, choices.last())
    }
}
