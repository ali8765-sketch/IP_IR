package com.v2ray.ang.handler

import com.v2ray.ang.dto.V2rayConfig.OutboundBean.MuxBean

/**
 * Chapar's connection sharing (D-068). Without it every DNS query opens its own connection to the server, with a
 * full handshake. UDP, which in Chapar is DNS, shares one connection; TCP keeps one connection each, as Vision
 * requires (concurrency -1).
 */
object ChaparMux {

    /** The mux settings for a VLESS link with a flow, or null for any other link. */
    fun udpOnly(protocol: String, flow: String?): MuxBean? =
        if (protocol.equals("vless", ignoreCase = true) && !flow.isNullOrEmpty()) {
            MuxBean(enabled = true, concurrency = -1, xudpConcurrency = 8, xudpProxyUDP443 = "reject")
        } else {
            null
        }
}
