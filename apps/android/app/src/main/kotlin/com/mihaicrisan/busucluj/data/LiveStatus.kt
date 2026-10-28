package com.mihaicrisan.busucluj.data

import com.mihaicrisan.busucluj.data.convex.dto.PlainSchedule
import com.mihaicrisan.busucluj.data.model.Departure
import com.mihaicrisan.busucluj.data.model.toDepartures
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset

/** What the live map can honestly say about its buses right now. */
enum class LiveStatus {
    /** Waiting for the first vehicles. */
    LOADING,

    /** Buses on the map, or nothing worth saying. */
    RUNNING,

    /** Outside service hours and no bus is out. */
    ASLEEP,

    /** The backend has been unreachable past the reconnect grace. */
    OFFLINE;

    companion object {
        /**
         * How long an in-hours empty map keeps saying "loading" after the first
         * tick (the backend arms its vehicle sync on our heartbeat).
         */
        const val LOADING_GRACE_MS = 60_000L

        /** After-midnight runs of the previous evening sit before this. */
        private const val SERVICE_MORNING_START = 3 * 60

        fun resolve(isOffline: Boolean, hasVehicles: Boolean, firstTickAtMs: Long?, nowMs: Long): LiveStatus = when {
            isOffline -> OFFLINE
            hasVehicles -> RUNNING
            firstTickAtMs == null -> LOADING
            !isServiceHours(Instant.ofEpochMilli(nowMs)) -> ASLEEP
            nowMs - firstTickAtMs < LOADING_GRACE_MS -> LOADING
            else -> RUNNING
        }

        /**
         * Mirrors the backend's `inServiceHours` (convex/tranzy/vehicles.ts):
         * 03:00–20:00 UTC sits inside Cluj service hours in summer and winter time.
         */
        fun isServiceHours(instant: Instant): Boolean = instant.atOffset(ZoneOffset.UTC).hour in 3 until 20

        /** The service morning the next first bus belongs to: today before noon, otherwise tomorrow. */
        fun nextServiceMorning(now: LocalDateTime): LocalDate =
            if (now.hour < 12) now.toLocalDate() else now.toLocalDate().plusDays(1)

        /** The earliest departure across every line on [morning]'s timetables that is still ahead of [now]. */
        fun firstDeparture(rows: List<PlainSchedule>, morning: LocalDate, now: LocalDateTime): Departure? {
            val nowMinutes = now.hour * 60 + now.minute
            val floor = if (morning == now.toLocalDate()) maxOf(nowMinutes, SERVICE_MORNING_START) else SERVICE_MORNING_START
            return rows
                .flatMap { it.inDepartures.toDepartures() + it.outDepartures.toDepartures() }
                .filter { it.minutesOfDay >= floor }
                .minByOrNull { it.minutesOfDay }
        }
    }
}
