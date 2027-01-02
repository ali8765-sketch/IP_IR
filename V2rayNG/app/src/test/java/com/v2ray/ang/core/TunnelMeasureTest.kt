package com.v2ray.ang.core

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TunnelMeasureTest {

    private val asked = java.util.Collections.synchronizedList(mutableListOf<String>())

    /** Sites that do not answer stay silent for 12 seconds, as in the core. */
    private suspend fun TestScope.measure(vararg answering: String) =
        measureTunnel("first", "second", "iran", StandardTestDispatcher(testScheduler)) { url ->
            asked += url
            if (url !in answering) {
                delay(12_000)
                throw Exception("no answer from $url")
            }
            42L
        }

    @Test
    fun aWorkingTunnelAsksOnce() = runTest {
        val result = measure("first", "second", "iran")
        assertEquals(42L, result.delayMillis)
        assertFalse(result.iranOnly)
        assertEquals(listOf("first"), asked)
    }

    @Test
    fun theSecondForeignSiteIsEnough() = runTest {
        val result = measure("second", "iran")
        assertEquals(42L, result.delayMillis)
        assertFalse(result.iranOnly)
    }

    @Test
    fun onlyTheIranianSiteAnswers() = runTest {
        val result = measure("iran")
        assertEquals(42L, result.delayMillis)
        assertTrue(result.iranOnly)
        assertEquals(17_000L, testScheduler.currentTime) // the screen says "Checking" for so long
    }

    @Test
    fun nothingAnswers() = runTest {
        val result = measure()
        assertEquals(-1L, result.delayMillis)
        assertFalse(result.iranOnly)
        assertEquals(setOf("first", "second", "iran"), asked.toSet())
    }
}
