package com.v2ray.ang.dto

import java.io.Serializable

/** Chapar: bytes sent and received through the VPN since it was started, sent from the daemon to the screen. */
data class TrafficTotals(val up: Long, val down: Long) : Serializable
