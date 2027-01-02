package com.v2ray.ang.ui.chapar

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Test

private class Rig(scope: CoroutineScope) {
    var clock = 1_000_000L
    val requests = mutableListOf<String>()
    var reloads = 0
    val events = mutableListOf<ChaparEvent>()
    val shown = mutableListOf<TunnelHealth>()
    val check = TunnelCheck(
        scope = scope,
        request = { requests += it },
        reload = { reloads++ },
        record = { events += it },
        show = { shown += it },
        now = { clock },
    )

    fun answer(ok: Boolean) = check.onResult(requests.last(), ok)
    fun answerIranOnly() = check.onResult(requests.last(), ok = true, iranOnly = true)
}

@OptIn(ExperimentalCoroutinesApi::class)
class TunnelCheckTest {
    @Test
    fun firstCheckPasses() = runTest {
        val rig = Rig(backgroundScope)
        rig.check.onConnected()
        runCurrent()
        assertEquals(1, rig.requests.size)
        assertEquals(listOf(TunnelHealth.CHECKING), rig.shown)
        rig.answer(true)
        runCurrent()
        assertEquals(listOf(TunnelHealth.CHECKING, TunnelHealth.OK), rig.shown)
        assertEquals(0, rig.reloads)
        assertEquals(emptyList<ChaparEvent>(), rig.events)
    }

    @Test
    fun onlyIranianSitesAnsweringIsNotADeadTunnelAndIsAskedAgain() = runTest {
        val rig = Rig(backgroundScope)
        rig.check.onConnected()
        runCurrent()
        rig.answerIranOnly()
        runCurrent()
        assertEquals(TunnelHealth.IRAN_ONLY, rig.shown.last())
        assertEquals(0, rig.reloads) // a reload would only cut the sites that do open
        assertEquals(listOf(ChaparEvent.TUNNEL_IRAN_ONLY), rig.events)
        rig.check.onStillRunning() // the screen came back a moment later
        runCurrent()
        assertEquals(2, rig.requests.size)
        assertEquals(TunnelHealth.IRAN_ONLY, rig.shown.last()) // no flicker while asking
        rig.answer(true)
        runCurrent()
        assertEquals(TunnelHealth.OK, rig.shown.last())
    }

    @Test
    fun failureReloadsOnceThenPasses() = runTest {
        val rig = Rig(backgroundScope)
        rig.check.onConnected()
        runCurrent()
        rig.answer(false)
        runCurrent()
        assertEquals(1, rig.reloads)
        assertEquals(listOf(ChaparEvent.TUNNEL_RELOAD), rig.events)
        rig.check.onConnected()
        runCurrent()
        assertEquals(2, rig.requests.size)
        rig.answer(true)
        runCurrent()
        assertEquals(listOf(ChaparEvent.TUNNEL_RELOAD, ChaparEvent.TUNNEL_OK), rig.events)
        assertEquals(TunnelHealth.OK, rig.shown.last())
    }

    @Test
    fun failingTwiceIsDeadWithoutSecondReload() = runTest {
        val rig = Rig(backgroundScope)
        rig.check.onConnected()
        runCurrent()
        rig.answer(false)
        runCurrent()
        rig.check.onConnected()
        runCurrent()
        rig.answer(false)
        runCurrent()
        assertEquals(1, rig.reloads)
        assertEquals(TunnelHealth.DEAD, rig.shown.last())
        assertEquals(listOf(ChaparEvent.TUNNEL_RELOAD, ChaparEvent.TUNNEL_DEAD), rig.events)
    }

    @Test
    fun staleIdIsIgnored() = runTest {
        val rig = Rig(backgroundScope)
        rig.check.onConnected()
        runCurrent()
        val id = rig.requests.last()
        rig.check.onResult("other-id", true)
        rig.check.onCancelled("other-id")
        runCurrent()
        assertEquals(listOf(TunnelHealth.CHECKING), rig.shown)
        rig.check.onResult(id, true)
        runCurrent()
        assertEquals(TunnelHealth.OK, rig.shown.last())
        rig.check.onResult(id, false)
        runCurrent()
        assertEquals(TunnelHealth.OK, rig.shown.last())
        assertEquals(0, rig.reloads)
    }

    @Test
    fun cancelledAsksAgainAfterTwoSeconds() = runTest {
        val rig = Rig(backgroundScope)
        rig.check.onConnected()
        runCurrent()
        val first = rig.requests.last()
        rig.check.onCancelled(first)
        runCurrent()
        assertEquals(1, rig.requests.size)
        advanceTimeBy(1_999)
        runCurrent()
        assertEquals(1, rig.requests.size)
        advanceTimeBy(1)
        runCurrent()
        assertEquals(2, rig.requests.size)
        assertNotEquals(first, rig.requests.last())
        assertEquals(0, rig.reloads)
    }

    @Test
    fun threeCancelledAnswersCountAsFailedCheck() = runTest {
        val rig = Rig(backgroundScope)
        rig.check.onConnected()
        runCurrent()
        repeat(2) {
            rig.check.onCancelled(rig.requests.last())
            advanceTimeBy(2_000)
            runCurrent()
        }
        assertEquals(3, rig.requests.size)
        assertEquals(0, rig.reloads)
        rig.check.onCancelled(rig.requests.last())
        runCurrent()
        assertEquals(1, rig.reloads)
    }

    @Test
    fun noAnswerFor30SecondsCountsAsFailed() = runTest {
        val rig = Rig(backgroundScope)
        rig.check.onConnected()
        runCurrent()
        advanceTimeBy(29_999)
        runCurrent()
        assertEquals(0, rig.reloads)
        advanceTimeBy(1)
        runCurrent()
        assertEquals(1, rig.reloads)
    }

    @Test
    fun reloadNeverAnsweredFor45SecondsIsDead() = runTest {
        val rig = Rig(backgroundScope)
        rig.check.onConnected()
        runCurrent()
        rig.answer(false)
        runCurrent()
        advanceTimeBy(44_999)
        runCurrent()
        assertEquals(TunnelHealth.CHECKING, rig.shown.last())
        advanceTimeBy(1)
        runCurrent()
        assertEquals(TunnelHealth.DEAD, rig.shown.last())
        assertEquals(listOf(ChaparEvent.TUNNEL_RELOAD, ChaparEvent.TUNNEL_DEAD), rig.events)
        assertEquals(1, rig.reloads)
    }

    @Test
    fun cancelDuringCheckStopsEverything() = runTest {
        val rig = Rig(backgroundScope)
        rig.check.onConnected()
        runCurrent()
        rig.check.cancel()
        runCurrent()
        assertEquals(TunnelHealth.UNKNOWN, rig.shown.last())
        rig.check.onResult(rig.requests.last(), true)
        advanceTimeBy(120_000)
        runCurrent()
        assertEquals(TunnelHealth.UNKNOWN, rig.shown.last())
        assertEquals(1, rig.requests.size)
        assertEquals(0, rig.reloads)
    }

    @Test
    fun cancelForgetsPendingReloadAndFreshConnectRestoresAllowance() = runTest {
        val rig = Rig(backgroundScope)
        rig.check.onConnected()
        runCurrent()
        rig.answer(false)
        runCurrent()
        assertEquals(1, rig.reloads)
        rig.check.cancel()
        advanceTimeBy(60_000)
        runCurrent()
        assertEquals(TunnelHealth.UNKNOWN, rig.shown.last())
        assertEquals(1, rig.events.count { it == ChaparEvent.TUNNEL_RELOAD })
        rig.check.onConnected()
        runCurrent()
        assertEquals(2, rig.requests.size)
        rig.answer(false)
        runCurrent()
        assertEquals(2, rig.reloads)
    }

    @Test
    fun stillRunningIsSilentAndOnlyWhenOlderThanFiveMinutes() = runTest {
        val rig = Rig(backgroundScope)
        rig.check.onConnected()
        runCurrent()
        rig.answer(true)
        runCurrent()
        rig.clock += 5 * 60_000
        rig.check.onStillRunning()
        runCurrent()
        assertEquals(1, rig.requests.size)
        rig.clock += 1
        rig.check.onStillRunning()
        runCurrent()
        assertEquals(2, rig.requests.size)
        assertEquals(listOf(TunnelHealth.CHECKING, TunnelHealth.OK), rig.shown)
        rig.check.onStillRunning()
        runCurrent()
        assertEquals(2, rig.requests.size)
        rig.answer(true)
        runCurrent()
        assertEquals(listOf(TunnelHealth.CHECKING, TunnelHealth.OK), rig.shown)
    }

    @Test
    fun stillRunningWithNoPreviousSuccessChecksSilently() = runTest {
        val rig = Rig(backgroundScope)
        rig.check.onStillRunning()
        runCurrent()
        assertEquals(1, rig.requests.size)
        assertEquals(emptyList<TunnelHealth>(), rig.shown)
        rig.answer(true)
        runCurrent()
        assertEquals(listOf(TunnelHealth.OK), rig.shown)
        assertEquals(emptyList<ChaparEvent>(), rig.events)
    }

    @Test
    fun silentFailureShowsDeadOnlyAtTheEnd() = runTest {
        val rig = Rig(backgroundScope)
        rig.check.onConnected()
        runCurrent()
        rig.answer(true)
        runCurrent()
        rig.clock += 5 * 60_000 + 1
        rig.check.onStillRunning()
        runCurrent()
        rig.answer(false)
        runCurrent()
        assertEquals(1, rig.reloads)
        assertEquals(2, rig.shown.size)
        rig.check.onConnected()
        runCurrent()
        rig.answer(false)
        runCurrent()
        assertEquals(TunnelHealth.DEAD, rig.shown.last())
        assertEquals(listOf(ChaparEvent.TUNNEL_RELOAD, ChaparEvent.TUNNEL_DEAD), rig.events)
    }

    @Test
    fun resumeFromDeadChecksAgainWithoutReloadOrDuplicateEvent() = runTest {
        val rig = Rig(backgroundScope)
        rig.check.onConnected()
        runCurrent()
        rig.answer(false)
        runCurrent()
        rig.check.onConnected()
        runCurrent()
        rig.answer(false)
        runCurrent()
        assertEquals(TunnelHealth.DEAD, rig.shown.last())
        val shownBefore = rig.shown.size
        rig.check.onStillRunning()
        runCurrent()
        assertEquals(3, rig.requests.size)
        rig.answer(false)
        runCurrent()
        assertEquals(1, rig.reloads)
        assertEquals(shownBefore, rig.shown.size)
        assertEquals(1, rig.events.count { it == ChaparEvent.TUNNEL_DEAD })
        rig.check.onStillRunning()
        runCurrent()
        rig.answer(true)
        runCurrent()
        assertEquals(TunnelHealth.OK, rig.shown.last())
        assertEquals(ChaparEvent.TUNNEL_OK, rig.events.last())
    }

    @Test
    fun retryAllowsOneReloadAgain() = runTest {
        val rig = Rig(backgroundScope)
        rig.check.onConnected()
        runCurrent()
        rig.answer(false)
        runCurrent()
        rig.check.onConnected()
        runCurrent()
        rig.answer(false)
        runCurrent()
        assertEquals(TunnelHealth.DEAD, rig.shown.last())
        assertEquals(1, rig.reloads)
        rig.check.retry()
        runCurrent()
        assertEquals(TunnelHealth.CHECKING, rig.shown.last())
        assertEquals(3, rig.requests.size)
        rig.answer(false)
        runCurrent()
        assertEquals(2, rig.reloads)
        rig.check.onConnected()
        runCurrent()
        rig.answer(true)
        runCurrent()
        assertEquals(TunnelHealth.OK, rig.shown.last())
        assertEquals(ChaparEvent.TUNNEL_OK, rig.events.last())
    }
}
