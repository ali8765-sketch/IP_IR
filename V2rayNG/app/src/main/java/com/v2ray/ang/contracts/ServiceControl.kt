package com.v2ray.ang.contracts

import android.app.Service
import android.net.Network
import android.os.ParcelFileDescriptor

interface ServiceControl {
    /**
     * Gets the service instance.
     * @return The service instance.
     */
    fun getService(): Service

    /**
     * Starts the service.
     */
    fun startService()

    /**
     * Stops the service.
     */
    fun stopService()

    /**
     * Protects the VPN socket.
     * @param socket The socket to protect.
     * @return True if the socket is protected, false otherwise.
     */
    fun vpnProtect(socket: Int): Boolean

    /**
     * Declares the networks the tunnel runs on top of.
     * Only meaningful for the VPN service, the other run modes have no interface to report.
     *
     * @param networks The upstream networks, null to let the system pick.
     * @return True if the networks were accepted.
     */
    fun setUnderlyingNetworks(networks: Array<Network>?): Boolean = false

    /**
     * Chapar: replaces the running VPN interface by one with the current settings, without a moment on the
     * ordinary network. Blocks; never call it on the main thread.
     *
     * @return The new interface, or null if there is none to replace or it could not be replaced.
     */
    fun rebuildInterface(): ParcelFileDescriptor? = null

    /**
     * Chapar: stops the separate packet tunnel while the core is replaced. The VPN interface stays up.
     *
     * @return True if a tunnel ran and [resumeTunnel] has to follow; false if this run mode has none.
     */
    fun pauseTunnel(): Boolean = false

    /**
     * Chapar: starts the tunnel again with the current local port and login, after the core has bound the port.
     *
     * @return False if it did not start. True also when the VPN is being stopped and needs no tunnel any more.
     */
    fun resumeTunnel(): Boolean = true
}
