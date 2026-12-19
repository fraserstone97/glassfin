package com.github.damontecres.wholphin.ui

import android.accessibilityservice.AccessibilityServiceInfo
import android.view.accessibility.AccessibilityEvent
import com.github.damontecres.wholphin.ui.AccessibilityGate.ServiceTraits
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which enabled accessibility services let Compose skip its semantics work. */
class AccessibilityGateTest {
    // A launcher's remote key filter: generic feedback, reads window content, listens only for
    // announcements
    private val keyFilter =
        ServiceTraits(
            feedbackType = AccessibilityServiceInfo.FEEDBACK_GENERIC,
            eventTypes = ANNOUNCEMENT,
            canRetrieveWindowContent = true,
            isAccessibilityTool = false,
        )

    // A launcher's power handling: generic feedback, nothing else
    private val powerWatch = keyFilter.copy(canRetrieveWindowContent = false)

    private val screenReader =
        ServiceTraits(
            feedbackType = AccessibilityServiceInfo.FEEDBACK_SPOKEN or AccessibilityServiceInfo.FEEDBACK_HAPTIC,
            eventTypes = AccessibilityEvent.TYPES_ALL_MASK,
            canRetrieveWindowContent = true,
            isAccessibilityTool = true,
        )

    @Test
    fun launcherServicesAloneCanBeGated() {
        assertFalse(AccessibilityGate.needsSemantics(keyFilter))
        assertFalse(AccessibilityGate.needsSemantics(powerWatch))
        assertTrue(AccessibilityGate.canGate(listOf(keyFilter, powerWatch), touchExploration = false))
        assertTrue(AccessibilityGate.canGate(emptyList(), touchExploration = false))
    }

    @Test
    fun anyPresentingFeedbackKeepsSemantics() {
        listOf(
            AccessibilityServiceInfo.FEEDBACK_SPOKEN,
            AccessibilityServiceInfo.FEEDBACK_HAPTIC,
            AccessibilityServiceInfo.FEEDBACK_AUDIBLE,
            AccessibilityServiceInfo.FEEDBACK_VISUAL,
            AccessibilityServiceInfo.FEEDBACK_BRAILLE,
        ).forEach { feedback ->
            val service = powerWatch.copy(feedbackType = feedback or AccessibilityServiceInfo.FEEDBACK_GENERIC)
            assertTrue("feedback $feedback", AccessibilityGate.needsSemantics(service))
            assertFalse(AccessibilityGate.canGate(listOf(keyFilter, service), touchExploration = false))
        }
    }

    @Test
    fun screenReaderKeepsSemantics() {
        assertFalse(AccessibilityGate.canGate(listOf(keyFilter, powerWatch, screenReader), touchExploration = false))
    }

    @Test
    fun accessibilityToolWithGenericFeedbackKeepsSemantics() {
        // Switch and voice control tools can report generic feedback
        val tool = powerWatch.copy(isAccessibilityTool = true)
        assertTrue(AccessibilityGate.needsSemantics(tool))
    }

    @Test
    fun serviceReadingScreenChangesKeepsSemantics() {
        val reader =
            keyFilter.copy(eventTypes = AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED or AccessibilityEvent.TYPE_VIEW_FOCUSED)
        assertTrue(AccessibilityGate.needsSemantics(reader))
        // Events alone, without reading the window, don't need Compose's tree
        assertFalse(AccessibilityGate.needsSemantics(reader.copy(canRetrieveWindowContent = false)))
    }

    @Test
    fun touchExplorationKeepsSemantics() {
        assertFalse(AccessibilityGate.canGate(listOf(keyFilter), touchExploration = true))
        assertFalse(AccessibilityGate.canGate(emptyList(), touchExploration = true))
    }

    private companion object {
        @Suppress("DEPRECATION")
        const val ANNOUNCEMENT = AccessibilityEvent.TYPE_ANNOUNCEMENT
    }
}
