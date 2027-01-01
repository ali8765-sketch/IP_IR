package com.v2ray.ang.ui.chapar

import com.v2ray.ang.ui.main.MainServiceEvent

/**
 * Pure rules of the Chapar screen, kept free of Android so they run as JVM tests.
 */
object ChaparModes {

    /**
     * The naming contract with the server (ChaparLinks refuses any other name): "Chapar-Iran" or "Chapar-Tor",
     * test links add "-<tag>"; older links said "Free" for Iran. Since D-080 the app has no Tor mode, but the
     * server still sends the link (older apps and the computer app use it) and an older version of this app may
     * have stored it. Only the word right after "Chapar-" counts, so "Chapar-Iran-Tor1" is not Tor.
     */
    fun isTor(remarks: String): Boolean {
        val words = remarks.split('-')
        return words.size >= 2 && words[0].equals("Chapar", ignoreCase = true) && words[1].equals("Tor", ignoreCase = true)
    }

    /** The profiles this app offers: everything but Tor. */
    fun usable(profiles: List<ChaparProfile>): List<ChaparProfile> = profiles.filterNot { isTor(it.remarks) }

    /** Next connection state for a service event; null when the event is not about the connection. */
    fun onServiceEvent(current: ConnectionState, event: MainServiceEvent): ConnectionState? = when (event) {
        MainServiceEvent.StateRunning,
        MainServiceEvent.StateStartSuccess -> ConnectionState.Connected

        // "Not running" also answers the status query sent when the screen opens; it must not
        // hide a start that is still in progress or a failure the user has not seen yet.
        MainServiceEvent.StateNotRunning -> when (current) {
            ConnectionState.Connecting, is ConnectionState.Failed -> current
            else -> ConnectionState.Disconnected
        }

        is MainServiceEvent.StateStartFailure -> ConnectionState.Failed(event.message?.takeIf { it.isNotBlank() })

        // A failed start stops the service, which then reports "stopped": keep showing the failure until
        // the user acts, instead of flashing it away. While connecting, "stopped" is the answer to the stop
        // sent before a new start (after a failure, or a restart for a new bypass list): the start follows.
        MainServiceEvent.StateStopSuccess -> when (current) {
            ConnectionState.Connecting, is ConnectionState.Failed -> current
            else -> ConnectionState.Disconnected
        }
        else -> null
    }
}
