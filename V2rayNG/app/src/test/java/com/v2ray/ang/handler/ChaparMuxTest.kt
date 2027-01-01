package com.v2ray.ang.handler

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class ChaparMuxTest {
    @Test
    fun vlessWithVisionGivesUdpOnlyMux() {
        val mux = ChaparMux.udpOnly("vless", "xtls-rprx-vision")
        assertNotNull(mux)
        assertEquals(true, mux!!.enabled)
        assertEquals(-1, mux.concurrency)
        assertEquals(8, mux.xudpConcurrency)
        assertEquals("reject", mux.xudpProxyUDP443)
    }

    @Test
    fun protocolNameIsCaseInsensitive() {
        assertNotNull(ChaparMux.udpOnly("VLESS", "xtls-rprx-vision"))
    }

    @Test
    fun vlessWithoutFlowGivesNull() {
        assertNull(ChaparMux.udpOnly("vless", ""))
        assertNull(ChaparMux.udpOnly("vless", null))
    }

    @Test
    fun otherProtocolsGiveNull() {
        assertNull(ChaparMux.udpOnly("vmess", "xtls-rprx-vision"))
    }
}
