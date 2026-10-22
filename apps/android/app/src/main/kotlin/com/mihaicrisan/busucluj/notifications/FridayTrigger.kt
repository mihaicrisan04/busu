package com.mihaicrisan.busucluj.notifications

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters

/**
 * Pure gate and schedule math for the Vinerea Verde reminder (free public transport in
 * Cluj on Fridays): fire only on a Friday morning in Cluj time, and only once per Friday.
 */
object FridayTrigger {
    val zone: ZoneId = ZoneId.of("Europe/Bucharest")

    /** The 07:30 fallback delivery, used when the leave-home path never triggers. */
    val fallbackTime: LocalTime = LocalTime.of(7, 30)

    private val morningHours = 5 until 12
    private val stampFormat = DateTimeFormatter.ofPattern("yyyy-MM-dd")

    fun shouldFire(now: Instant, lastFired: String?): Boolean {
        val local = now.atZone(zone)
        if (local.dayOfWeek != DayOfWeek.FRIDAY || local.hour !in morningHours) return false
        return lastFired != dayStamp(now)
    }

    /** Once-per-Friday guard key, stamped in Cluj time. */
    fun dayStamp(instant: Instant): String = stampFormat.format(instant.atZone(zone))

    /** The first Friday 07:30 in Cluj time strictly after [now]. */
    fun nextFallback(now: Instant): Instant {
        val local = now.atZone(zone)
        val today = local.toLocalDate()
        val date = if (local.dayOfWeek == DayOfWeek.FRIDAY && local.toLocalTime() < fallbackTime) {
            today
        } else {
            today.with(TemporalAdjusters.next(DayOfWeek.FRIDAY))
        }
        return ZonedDateTime.of(date, fallbackTime, zone).toInstant()
    }

    /** When to arm the alarm: the next fallback, skipping a Friday that already fired. */
    fun nextTrigger(now: Instant, lastFired: String?): Instant {
        val next = nextFallback(now)
        return if (dayStamp(next) == lastFired) nextFallback(next) else next
    }
}
