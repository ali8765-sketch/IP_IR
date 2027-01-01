package com.v2ray.ang.ui.chapar

import java.util.Locale

/** What the card shows: bytes per second now, and bytes since the VPN was started. */
data class TrafficView(
    val downPerSecond: Long = 0,
    val upPerSecond: Long = 0,
    val downTotal: Long = 0,
    val upTotal: Long = 0,
)

/** Turns the daemon's growing counters into speeds. Pure, so it runs as a JVM test. */
class TrafficMeter {
    private var lastUp = 0L
    private var lastDown = 0L
    private var lastAt: Long? = null

    /** Null when the sample follows the last one so closely that a speed would be noise. */
    fun update(up: Long, down: Long, nowMs: Long): TrafficView? {
        val elapsed = lastAt?.let { nowMs - it }
        if (elapsed != null && elapsed < MIN_GAP_MS) return null
        // The first sample, one after a pause, or counters of a new start: totals only, a speed would be wrong.
        val comparable = elapsed != null && elapsed <= MAX_GAP_MS && up >= lastUp && down >= lastDown
        val view = TrafficView(
            downPerSecond = if (comparable) (down - lastDown) * 1000 / elapsed!! else 0,
            upPerSecond = if (comparable) (up - lastUp) * 1000 / elapsed!! else 0,
            downTotal = down,
            upTotal = up,
        )
        lastUp = up
        lastDown = down
        lastAt = nowMs
        return view
    }

    fun reset() {
        lastAt = null
    }

    private companion object {
        const val MIN_GAP_MS = 300L
        const val MAX_GAP_MS = 5_000L
    }
}

enum class ByteUnit { KB, MB, GB }

/** A size as a number and a unit, in the digits of the screen's language. */
data class ByteText(val number: String, val unit: ByteUnit) {
    companion object {
        fun of(bytes: Long, locale: Locale): ByteText {
            var value = bytes.coerceAtLeast(0) / 1024.0
            var unit = ByteUnit.KB
            // 999.5 and more would print as "1000": the next unit is easier to read.
            while (value >= 999.5 && unit != ByteUnit.GB) {
                value /= 1024
                unit = ByteUnit.entries[unit.ordinal + 1]
            }
            // KB needs no decimals; from 99.95 on, one decimal would print as "100.0".
            val pattern = if (unit == ByteUnit.KB || value >= 99.95) "%.0f" else "%.1f"
            return ByteText(String.format(locale, pattern, value), unit)
        }
    }
}
