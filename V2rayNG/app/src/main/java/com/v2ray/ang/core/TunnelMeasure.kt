package com.v2ray.ang.core

import com.v2ray.ang.dto.ConnectionTestResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull

/** So long the first site is asked alone; on a working connection it answers well within this time. */
internal const val FIRST_SITE_ALONE_MS = 5_000L

/**
 * Chapar: does the internet answer through the VPN? One foreign site is enough. When it stays silent, a second
 * foreign site and an Iranian one are asked as well: if only the Iranian one answers, the way to our server in Iran
 * works and Iran's own connection abroad is down. That is not a broken VPN: Iranian sites open (D-092).
 *
 * [measure] blocks (the core gives up after 12 seconds), returns milliseconds, and throws when there is no answer.
 */
internal suspend fun measureTunnel(
    first: String,
    second: String,
    iran: String,
    dispatcher: CoroutineDispatcher = Dispatchers.IO,
    measure: suspend (String) -> Long,
): ConnectionTestResult = coroutineScope {
    val firstSite = async(dispatcher) { attempt(first, measure) }
    withTimeoutOrNull(FIRST_SITE_ALONE_MS) { firstSite.await() }?.let { (time, _) ->
        if (time >= 0) return@coroutineScope ConnectionTestResult(time)
    }
    val secondSite = async(dispatcher) { attempt(second, measure) }
    val iranianSite = async(dispatcher) { attempt(iran, measure) }
    val (firstTime, error) = firstSite.await()
    when {
        firstTime >= 0 -> ConnectionTestResult(firstTime)
        secondSite.await().first >= 0 -> ConnectionTestResult(secondSite.await().first)
        iranianSite.await().first >= 0 -> ConnectionTestResult(iranianSite.await().first, iranOnly = true)
        else -> ConnectionTestResult(-1L, error)
    }
}

private suspend fun attempt(url: String, measure: suspend (String) -> Long): Pair<Long, String> = try {
    measure(url) to ""
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    -1L to e.message?.substringAfter("\":").orEmpty()
}
