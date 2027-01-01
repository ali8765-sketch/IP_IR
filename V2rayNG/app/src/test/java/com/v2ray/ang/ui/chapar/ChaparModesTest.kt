package com.v2ray.ang.ui.chapar

import com.v2ray.ang.ui.main.MainServiceEvent
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class ChaparModesTest {

    @Test
    fun onlyTheWordAfterChaparMakesATorProfile() {
        for (name in listOf("Chapar-Tor-u1", "chapar-tor", "Chapar-Tor")) assertTrue(ChaparModes.isTor(name), name)
        for (name in listOf("Chapar-Iran-u1", "Chapar-Free-u1", "Toronto", "Chapar-Tortoise", "Chapar-Iran-Tor", "Tor", "")) {
            assertFalse(ChaparModes.isTor(name), name)
        }
    }

    @Test
    fun torProfilesOfOlderVersionsAreNotOffered() {
        val iran = ChaparProfile("g-iran", "Chapar-Iran")
        val tor = ChaparProfile("g-tor", "Chapar-Tor")
        assertEquals(listOf(iran), ChaparModes.usable(listOf(tor, iran)))
        assertEquals(emptyList<ChaparProfile>(), ChaparModes.usable(listOf(tor)))
    }

    @Test
    fun serviceEventsDriveTheConnectionState() {
        val d = ConnectionState.Disconnected
        assertEquals(ConnectionState.Connected, ChaparModes.onServiceEvent(d, MainServiceEvent.StateStartSuccess))
        assertEquals(ConnectionState.Connected, ChaparModes.onServiceEvent(d, MainServiceEvent.StateRunning))
        assertEquals(d, ChaparModes.onServiceEvent(ConnectionState.Connected, MainServiceEvent.StateStopSuccess))
        assertEquals(d, ChaparModes.onServiceEvent(ConnectionState.Connected, MainServiceEvent.StateNotRunning))
        assertEquals(
            ConnectionState.Failed("boom"),
            ChaparModes.onServiceEvent(ConnectionState.Connecting, MainServiceEvent.StateStartFailure("boom")),
        )
        assertEquals(
            ConnectionState.Failed(null),
            ChaparModes.onServiceEvent(ConnectionState.Connecting, MainServiceEvent.StateStartFailure(" ")),
        )
    }

    @Test
    fun notRunningKeepsAStartInProgressOrAnUnseenFailure() {
        assertEquals(
            ConnectionState.Connecting,
            ChaparModes.onServiceEvent(ConnectionState.Connecting, MainServiceEvent.StateNotRunning),
        )
        val failed = ConnectionState.Failed("x")
        assertEquals(failed, ChaparModes.onServiceEvent(failed, MainServiceEvent.StateNotRunning))
    }

    @Test
    fun testEventsDoNotTouchTheConnection() {
        assertNull(ChaparModes.onServiceEvent(ConnectionState.Connected, MainServiceEvent.MeasureConfigFinish("r")))
    }

    @Test
    fun aFailedStartStaysVisibleWhenTheServiceReportsItStopped() {
        val failed = ConnectionState.Failed("port in use")
        // A start failure is followed by the service's own "stopped": the failure must not flash away.
        val afterFailure = ChaparModes.onServiceEvent(ConnectionState.Connecting, MainServiceEvent.StateStartFailure("port in use"))
        assertEquals(failed, afterFailure)
        assertEquals(failed, ChaparModes.onServiceEvent(failed, MainServiceEvent.StateStopSuccess))
    }

    @Test
    fun theStopBeforeANewStartDoesNotEndTheStart() {
        assertEquals(
            ConnectionState.Connecting,
            ChaparModes.onServiceEvent(ConnectionState.Connecting, MainServiceEvent.StateStopSuccess),
        )
        assertEquals(
            ConnectionState.Disconnected,
            ChaparModes.onServiceEvent(ConnectionState.Disconnecting, MainServiceEvent.StateStopSuccess),
        )
    }

    @Test
    fun theTunnelMayBeHeldInEveryStateButANormalStop() {
        assertEquals(false, ChaparUiState(connection = ConnectionState.Disconnected).mayHoldTunnel)
        for (c in listOf(ConnectionState.Connecting, ConnectionState.Connected, ConnectionState.Disconnecting, ConnectionState.Failed(null))) {
            assertEquals(true, ChaparUiState(connection = c).mayHoldTunnel)
        }
        assertEquals(false, ChaparUiState(connection = ConnectionState.Connecting).accountActionsEnabled)
        assertEquals(true, ChaparUiState(connection = ConnectionState.Connected).accountActionsEnabled)
    }
}
