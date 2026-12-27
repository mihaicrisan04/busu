package com.mihaicrisan.busucluj.data.convex.dto

import com.mihaicrisan.busucluj.data.model.Departure
import com.mihaicrisan.busucluj.data.model.toDepartures
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * One service day's departure timetable for a line, from
 * `actions:getRouteSchedule` (originally scraped from ctpcj.ro).
 * `inDepartures` / `outDepartures` are two independent per-terminal lists of
 * "HH:MM" departures. Cached per line in Room, like shapes.
 */
@Serializable
data class PlainSchedule(
    @SerialName("_id") val id: String,
    val routeShortName: String,
    val serviceDay: String, // "lv" | "s" | "d"
    val routeLongName: String,
    val serviceName: String,
    val serviceStart: String, // valid-from, "DD.MM.YYYY"
    val inStopName: String,
    val outStopName: String,
    val inDepartures: List<String>,
    val outDepartures: List<String>,
    /** The version the backend served: a changed row never keeps its value. null for a row cached before it was kept. */
    val syncedAt: Double? = null,
) {
    /** The backend's `scheduleKey`. */
    val key: String get() = "$routeShortName:$serviceDay"

    /**
     * Departures for a direction: the backend orients timetables so 0 is `in`
     * and 1 is `out`. Unless [fallingBack] is off, an empty column falls back
     * to the other one.
     */
    fun departures(directionId: Int, fallingBack: Boolean = true): List<Departure> {
        val outbound = directionId == 1
        val primary = if (outbound) outDepartures else inDepartures
        val fallback = if (outbound) inDepartures else outDepartures
        return (if (primary.isEmpty() && fallingBack) fallback else primary).toDepartures()
    }
}

/** `actions:getChangedSchedules`: what differs from a saved copy of every line's timetables. */
@Serializable
data class ScheduleChanges(val changed: List<PlainSchedule>, val removed: List<String>)
