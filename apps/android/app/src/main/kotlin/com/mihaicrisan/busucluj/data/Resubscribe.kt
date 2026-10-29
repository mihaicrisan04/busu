package com.mihaicrisan.busucluj.data

import kotlin.math.min

/**
 * Paces a subscription loop: waits 2s after a failure, doubling to 30s, and
 * starts over once an update arrives. A lone drop resubscribes on its own, so
 * only a failure that keeps repeating is worth reporting; the reporter sends
 * each category once, so a later failure of another kind still surfaces.
 */
class Resubscribe {
    var delayMs = FIRST_DELAY_MS
        private set
    private var failures = 0

    fun received() {
        delayMs = FIRST_DELAY_MS
        failures = 0
    }

    /** Records a failure; true from the third in a row on. */
    fun failed(): Boolean = ++failures >= REPORT_AFTER

    fun waited() {
        delayMs = min(delayMs * 2, MAX_DELAY_MS)
    }

    companion object {
        const val REPORT_AFTER = 3
        const val FIRST_DELAY_MS = 2_000L
        const val MAX_DELAY_MS = 30_000L
    }
}
