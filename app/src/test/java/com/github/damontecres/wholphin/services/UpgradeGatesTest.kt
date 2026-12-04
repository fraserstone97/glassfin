package com.github.damontecres.wholphin.services

import com.github.damontecres.wholphin.util.Version
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Updating Glassfin must not re-run Wholphin's old migrations; a fresh install runs them all. */
class UpgradeGatesTest {
    private val lastWholphinGate = Version.fromString("1.0.10")

    @Test
    fun freshInstallRunsEveryStep() {
        val (previous, current) = wholphinUpgradeGates(null)
        assertTrue(previous.isEqualOrBefore(Version.fromString("0.1.0-2-g0")))
        assertEquals(WHOLPHIN_BASE, current)
    }

    @Test
    fun glassfinUpdateRunsNoWholphinStep() {
        for (old in listOf("1.0.0", "1.0.1", "1.2.0")) {
            val (previous, current) = wholphinUpgradeGates(old)
            assertFalse(old, previous.isEqualOrBefore(lastWholphinGate))
            assertFalse(old, current.isEqualOrBefore(Version.fromString("1.0.8-0-g0")))
        }
    }
}
