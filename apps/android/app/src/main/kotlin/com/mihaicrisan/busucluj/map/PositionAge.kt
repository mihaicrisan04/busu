package com.mihaicrisan.busucluj.map

import java.time.Duration
import java.time.Instant

/** How old a bus's position is, as its marker shows it: "8s", then "1m" from a minute on. */
object PositionAge {
    /** Whole seconds since the fix. A device clock running ahead of the feed reads 0, not a negative age. */
    fun seconds(fix: Instant, now: Instant): Int = Duration.between(fix, now).seconds.coerceAtLeast(0).toInt()

    fun text(seconds: Int): String = if (seconds < 60) "${seconds}s" else "${seconds / 60}m"
}
