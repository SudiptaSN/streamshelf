package io.github.sudiptasn.streamshelf.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConnectivityTest {
    @Test
    fun requiresValidatedCapabilityForOnlineStateAndHandlesHandoffOnLost() {
        assertFalse(Connectivity.evaluateState(hasInternet = true, isValidated = false, isNotMetered = true).online)
        val unmetered = Connectivity.evaluateState(hasInternet = true, isValidated = true, isNotMetered = true)
        assertTrue(unmetered.online)
        assertFalse(unmetered.metered)

        val cellular = Connectivity.evaluateState(hasInternet = true, isValidated = true, isNotMetered = false)
        assertTrue(cellular.online)
        assertTrue(cellular.metered)

        // Losing Wi-Fi while cellular is active must keep cellular state rather than dropping offline.
        assertEquals(cellular, Connectivity.stateOnLost(lostId = 100L, activeId = 200L, activeState = cellular))
        assertEquals(Connectivity.OFFLINE, Connectivity.stateOnLost(lostId = 100L, activeId = 100L, activeState = cellular))
        assertEquals(Connectivity.OFFLINE, Connectivity.stateOnLost(lostId = 100L, activeId = null, activeState = cellular))
    }

    @Test
    fun networkKeyTrackerIncrementsOnlyOnTransitionsOrNetworkChange() {
        val tracker = Connectivity.NetworkKeyTracker()
        assertFalse(tracker.record(online = true, networkId = 10L))
        // Repeated callback for same network should not bump networkKey.
        assertFalse(tracker.record(online = true, networkId = 10L))
        // Handoff to cellular must bump.
        assertTrue(tracker.record(online = true, networkId = 20L))
        // Going offline must bump.
        assertTrue(tracker.record(online = false, networkId = null))
        // Coming back online must bump even if previous network handle returns.
        assertTrue(tracker.record(online = true, networkId = 20L))
    }
}
