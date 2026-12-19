package com.github.damontecres.wholphin.ui

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.Activity
import android.database.ContentObserver
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import androidx.annotation.RequiresApi
import androidx.annotation.VisibleForTesting
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.AbstractComposeView
import androidx.core.view.ViewCompat
import com.github.damontecres.wholphin.ui.glass.GlassDebug
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import timber.log.Timber
import java.lang.reflect.Field
import java.lang.reflect.Modifier

/**
 * Stops Compose's accessibility bookkeeping while nothing on the device uses it.
 *
 * Compose counts accessibility as on whenever any accessibility service is enabled. It then
 * re-reads the semantics tree and sends change events after every change on screen, which costs
 * the main thread several milliseconds per change on a slow TV. A service that only filters keys
 * or watches for announcements (a launcher's remote handling, say) is enough to switch that on.
 *
 * While no enabled service gives spoken, braille, audible, haptic or visual feedback, none is an
 * accessibility tool, none reads window content changes and touch exploration is off, the gate
 * tells the activity's Compose accessibility delegate that no services are enabled. Nodes are
 * still built when something asks for them. The gate lifts as soon as that changes: the
 * accessibility manager's listeners and every resume check again. Android 13 and later report any
 * change to the enabled services; before that, the system's list of enabled services is watched
 * instead, so a screen reader switched on is seen at once on older TVs too, where the saving
 * matters most. Any failure leaves Compose's normal behaviour.
 *
 * Switch it off from adb with GlassDebug's name "a11ygate".
 */
class AccessibilityGate(
    private val activity: Activity,
) {
    private val manager: AccessibilityManager? = activity.getSystemService(AccessibilityManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private val refreshNow = Runnable { refresh() }
    private val recheck = Runnable { refresh() }
    private val recheckLate = Runnable { refresh() }
    private val stateListener = AccessibilityManager.AccessibilityStateChangeListener { refreshSoon() }
    private val touchListener = AccessibilityManager.TouchExplorationStateChangeListener { refreshSoon() }
    private var servicesListener: Any? = null
    private var servicesObserver: ContentObserver? = null
    private var installed = false
    private var gated = false
    private var broken = false

    /** Starts watching the accessibility state. Call once, after setContent. */
    fun install(scope: CoroutineScope) {
        if (installed || manager == null) return
        installed = true
        manager.addAccessibilityStateChangeListener(stateListener)
        manager.addTouchExplorationStateChangeListener(touchListener)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            servicesListener = Api33.addServicesListener(activity, manager) { refreshSoon() }
        } else {
            servicesObserver = watchEnabledServices()
        }
        // Runs once the window is attached, after Compose has set up its delegate
        activity.window.decorView.post(refreshNow)
        scope.launch {
            snapshotFlow { GlassDebug.skip(DEBUG_NAME) }.drop(1).collect { refresh() }
        }
    }

    /** Checks the accessibility state again and gates or ungates Compose to match. */
    fun refresh() {
        if (!installed || broken) return
        try {
            val gate = shouldGate()
            if (!gate && !gated) return
            val delegates = mutableListOf<Any>()
            collectComposeDelegates(activity.window.decorView, delegates)
            for (delegate in delegates) {
                val field = enabledServicesField(delegate) ?: return giveUp("no service list field")
                // Empty: Compose takes accessibility as off. Null: Compose asks the system again.
                field.set(delegate, if (gate) ArrayList<AccessibilityServiceInfo>() else null)
            }
            if (gate != gated) Timber.i("Accessibility gate %s for %s views", if (gate) "on" else "off", delegates.size)
            gated = gate && delegates.isNotEmpty()
        } catch (ex: Exception) {
            giveUp(ex.toString())
        }
    }

    /** Stops watching. Call from onDestroy. */
    fun release() {
        handler.removeCallbacks(refreshNow)
        handler.removeCallbacks(recheck)
        handler.removeCallbacks(recheckLate)
        if (!installed || manager == null) return
        installed = false
        manager.removeAccessibilityStateChangeListener(stateListener)
        manager.removeTouchExplorationStateChangeListener(touchListener)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Api33.removeServicesListener(manager, servicesListener)
        servicesListener = null
        servicesObserver?.let { activity.contentResolver.unregisterContentObserver(it) }
        servicesObserver = null
    }

    // After Compose's own listener has run (it clears its copy of the service list on a change)
    private fun refreshSoon() {
        handler.removeCallbacks(refreshNow)
        handler.post(refreshNow)
    }

    /** Before Android 13: the enabled services' setting, which changes whenever one is switched on or off. */
    private fun watchEnabledServices(): ContentObserver? =
        try {
            object : ContentObserver(handler) {
                override fun onChange(selfChange: Boolean) {
                    // The setting changes before Android has started the service, so look again
                    // once it is likely to be running
                    refreshSoon()
                    handler.removeCallbacks(recheck)
                    handler.removeCallbacks(recheckLate)
                    handler.postDelayed(recheck, 1_000)
                    handler.postDelayed(recheckLate, 3_000)
                }
            }.also {
                activity.contentResolver.registerContentObserver(
                    Settings.Secure.getUriFor(Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES),
                    false,
                    it,
                )
            }
        } catch (ex: Exception) {
            // Without it a change could go unseen until the next resume: don't gate at all
            giveUp(ex.toString())
            null
        }

    private fun shouldGate(): Boolean {
        val m = manager ?: return false
        if (GlassDebug.skip(DEBUG_NAME) || !m.isEnabled) return false
        val services =
            m
                .getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
                .orEmpty()
                .map { it.traits() }
        return canGate(services, touchExploration = m.isTouchExplorationEnabled)
    }

    private fun giveUp(why: String) {
        broken = true
        Timber.w("Accessibility gate unavailable, Compose keeps its normal behaviour: %s", why)
        // Hand the decision back to Compose wherever it may already have been gated
        gated = false
        try {
            val delegates = mutableListOf<Any>()
            collectComposeDelegates(activity.window.decorView, delegates)
            delegates.forEach { enabledServicesField(it)?.set(it, null) }
        } catch (_: Exception) {
        }
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private object Api33 {
        fun addServicesListener(
            activity: Activity,
            manager: AccessibilityManager,
            onChange: () -> Unit,
        ): Any {
            val listener = AccessibilityManager.AccessibilityServicesStateChangeListener { onChange() }
            manager.addAccessibilityServicesStateChangeListener(activity.mainExecutor, listener)
            return listener
        }

        fun removeServicesListener(
            manager: AccessibilityManager,
            listener: Any?,
        ) {
            if (listener is AccessibilityManager.AccessibilityServicesStateChangeListener) {
                manager.removeAccessibilityServicesStateChangeListener(listener)
            }
        }
    }

    /** What the gate needs to know about an enabled accessibility service. */
    @VisibleForTesting
    internal data class ServiceTraits(
        val feedbackType: Int,
        val eventTypes: Int,
        val canRetrieveWindowContent: Boolean,
        val isAccessibilityTool: Boolean,
    )

    companion object {
        const val DEBUG_NAME = "a11ygate"

        /** Feedback that presents the screen to the viewer in some way. */
        private const val PRESENTING_FEEDBACK =
            AccessibilityServiceInfo.FEEDBACK_SPOKEN or
                AccessibilityServiceInfo.FEEDBACK_HAPTIC or
                AccessibilityServiceInfo.FEEDBACK_AUDIBLE or
                AccessibilityServiceInfo.FEEDBACK_VISUAL or
                AccessibilityServiceInfo.FEEDBACK_BRAILLE

        /** Event types that come from what is on screen (everything but announcements and notifications). */
        @Suppress("DEPRECATION")
        private const val SCREEN_EVENTS =
            AccessibilityEvent.TYPES_ALL_MASK and
                (AccessibilityEvent.TYPE_ANNOUNCEMENT or AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED).inv()

        /** Whether this service needs Compose to keep its semantics up to date and send events. */
        @VisibleForTesting
        internal fun needsSemantics(service: ServiceTraits): Boolean =
            service.feedbackType and PRESENTING_FEEDBACK != 0 ||
                service.isAccessibilityTool ||
                (service.canRetrieveWindowContent && service.eventTypes and SCREEN_EVENTS != 0)

        /** Whether Compose's accessibility work can stop with these services enabled. */
        @VisibleForTesting
        internal fun canGate(
            services: List<ServiceTraits>,
            touchExploration: Boolean,
        ): Boolean = !touchExploration && services.none(::needsSemantics)

        private fun AccessibilityServiceInfo.traits() =
            ServiceTraits(
                feedbackType = feedbackType,
                eventTypes = eventTypes,
                canRetrieveWindowContent =
                    capabilities and AccessibilityServiceInfo.CAPABILITY_CAN_RETRIEVE_WINDOW_CONTENT != 0,
                // Before Android 12 there is no such flag; screen readers still show by their feedback
                isAccessibilityTool = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && isAccessibilityTool,
            )

        /** Compose's accessibility delegates in this window (one per Compose view). */
        private fun collectComposeDelegates(
            view: View,
            out: MutableList<Any>,
        ) {
            if (view !is ViewGroup) return
            val composeRoot = view is AbstractComposeView
            for (i in 0 until view.childCount) {
                val child = view.getChildAt(i)
                if (composeRoot) {
                    val delegate = ViewCompat.getAccessibilityDelegate(child)
                    if (delegate is AccessibilityManager.AccessibilityStateChangeListener &&
                        delegate is AccessibilityManager.TouchExplorationStateChangeListener &&
                        delegate is View.OnAttachStateChangeListener
                    ) {
                        out += delegate
                    }
                }
                collectComposeDelegates(child, out)
            }
        }

        private val fields = HashMap<Class<*>, Field?>()

        /**
         * The delegate's cached list of enabled services: found by name, or else (when the build
         * renames fields) as its only changeable List field. Null when that isn't certain.
         */
        private fun enabledServicesField(delegate: Any): Field? {
            val field =
                fields.getOrPut(delegate.javaClass) {
                    val declared = delegate.javaClass.declaredFields.filter { !Modifier.isStatic(it.modifiers) }
                    (
                        declared.firstOrNull { it.name == "_enabledServices" && it.type == List::class.java }
                            ?: declared
                                .filter { !Modifier.isFinal(it.modifiers) && it.type == List::class.java }
                                .singleOrNull()
                    )?.also { it.isAccessible = true }
                } ?: return null
            // Whatever it holds now must look like a list of services
            val value = field.get(delegate)
            return field.takeIf { value == null || (value is List<*> && value.all { it is AccessibilityServiceInfo }) }
        }
    }
}
