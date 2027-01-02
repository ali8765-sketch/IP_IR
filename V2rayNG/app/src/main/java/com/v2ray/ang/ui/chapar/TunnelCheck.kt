package com.v2ray.ang.ui.chapar

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID

/**
 * Finds out whether the internet really answers through the VPN (D-068). "Started" from the daemon only says that
 * the core on the phone runs; with the server or its exit down, the screen would still say "Connected".
 *
 * One run: a check, on failure one automatic reload of the core, then a last check. It never stops the VPN, so
 * nothing leaves outside it, and it never polls: checks run after a start or a network change,
 * when the screen comes back after [STALE_MS], and when the user asks.
 *
 * Every call must come from the main thread; [scope] must run there too.
 */
class TunnelCheck(
    private val scope: CoroutineScope,
    /** Asks the daemon for a check; the answer arrives in [onResult] or [onCancelled] with the same id. */
    private val request: (String) -> Unit,
    private val reload: () -> Unit,
    private val record: (ChaparEvent) -> Unit,
    private val show: (TunnelHealth) -> Unit,
    /** Monotonic milliseconds. */
    private val now: () -> Long,
) {
    private enum class Answer { OK, IRAN_ONLY, FAILED, CANCELLED }

    private var health = TunnelHealth.UNKNOWN
    private var job: Job? = null
    private var reloadWait: Job? = null
    private var currentId: String? = null
    private var pending: CompletableDeferred<Answer>? = null

    /** Our own reload was sent: the next start belongs to this run. */
    private var awaitingReload = false
    private var reloadUsed = false

    /** This run follows a reload or a dead tunnel, so its success is worth a line in the report. */
    private var recovering = false
    private var lastSuccessAt: Long? = null

    /** The daemon reported a start: a new connection, a network change, or our own reload. */
    fun onConnected() {
        if (awaitingReload) {
            awaitingReload = false
            reloadWait?.cancel()
            runChecks()
        } else {
            reloadUsed = false
            begin(silent = false)
        }
    }

    /** The daemon still runs (the screen came back). Keeps the current text until the result is known. */
    fun onStillRunning() {
        if (job?.isActive == true || awaitingReload) return
        if (health != TunnelHealth.DEAD && health != TunnelHealth.IRAN_ONLY) {
            val last = lastSuccessAt
            if (last != null && now() - last <= STALE_MS) return
            reloadUsed = false
        }
        begin(silent = true)
    }

    /** "Try again". */
    fun retry() {
        reloadUsed = false
        begin(silent = false)
    }

    fun onResult(requestId: String, ok: Boolean, iranOnly: Boolean = false) = 
        answer(requestId, if (!ok) Answer.FAILED else if (iranOnly) Answer.IRAN_ONLY else Answer.OK)

    /** The daemon dropped the check because the core was being reloaded; this says nothing about the tunnel. */
    fun onCancelled(requestId: String) = answer(requestId, Answer.CANCELLED)

    /** Disconnect, sign-out, or a failed start. */
    fun cancel() {
        stopWork()
        lastSuccessAt = null
        setHealth(TunnelHealth.UNKNOWN)
    }

    private fun answer(requestId: String, answer: Answer) {
        if (requestId == currentId) pending?.complete(answer)
    }

    private fun begin(silent: Boolean) {
        recovering = health == TunnelHealth.DEAD || health == TunnelHealth.IRAN_ONLY
        stopWork()
        if (!silent) setHealth(TunnelHealth.CHECKING)
        runChecks()
    }

    private fun stopWork() {
        job?.cancel()
        reloadWait?.cancel()
        awaitingReload = false
        currentId = null
        pending = null
    }

    private fun runChecks() {
        job?.cancel()
        job = scope.launch {
            val answer = check()
            when {
                answer == Answer.OK -> {
                    lastSuccessAt = now()
                    if (recovering) record(ChaparEvent.TUNNEL_OK)
                    recovering = false
                    setHealth(TunnelHealth.OK)
                }

                // No reload: it would only cut the sites that do open, and the fault is not on this phone.
                answer == Answer.IRAN_ONLY -> {
                    if (health != TunnelHealth.IRAN_ONLY) record(ChaparEvent.TUNNEL_IRAN_ONLY)
                    setHealth(TunnelHealth.IRAN_ONLY)
                }

                reloadUsed -> dead()

                else -> {
                    reloadUsed = true
                    recovering = true
                    awaitingReload = true
                    record(ChaparEvent.TUNNEL_RELOAD)
                    reloadWait = scope.launch {
                        delay(RELOAD_WAIT_MS)
                        awaitingReload = false
                        dead()
                    }
                    reload()
                }
            }
        }
    }

    private suspend fun check(): Answer {
        repeat(MAX_REQUESTS) { attempt ->
            if (attempt > 0) delay(CANCELLED_RETRY_MS)
            val id = UUID.randomUUID().toString()
            val waiter = CompletableDeferred<Answer>()
            currentId = id
            pending = waiter
            request(id)
            when (val answer = withTimeoutOrNull(ANSWER_TIMEOUT_MS) { waiter.await() }) {
                Answer.OK, Answer.IRAN_ONLY -> return answer
                Answer.CANCELLED -> Unit // ask again
                Answer.FAILED, null -> return Answer.FAILED
            }
        }
        return Answer.FAILED
    }

    private fun dead() {
        if (health != TunnelHealth.DEAD) record(ChaparEvent.TUNNEL_DEAD)
        setHealth(TunnelHealth.DEAD)
    }

    private fun setHealth(value: TunnelHealth) {
        if (value == health) return
        health = value
        show(value)
    }

    internal companion object {
        /** The daemon needs less than that (measureTunnel: 17 seconds at most). */
        const val ANSWER_TIMEOUT_MS = 30_000L
        const val RELOAD_WAIT_MS = 45_000L
        const val CANCELLED_RETRY_MS = 2_000L
        const val MAX_REQUESTS = 3
        const val STALE_MS = 5 * 60_000L
    }
}
