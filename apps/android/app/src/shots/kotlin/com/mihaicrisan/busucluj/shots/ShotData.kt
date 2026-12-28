package com.mihaicrisan.busucluj.shots

import com.mihaicrisan.busucluj.data.City
import com.mihaicrisan.busucluj.data.convex.dto.ConnectingRoute
import com.mihaicrisan.busucluj.data.convex.dto.PlainSchedule
import com.mihaicrisan.busucluj.data.convex.dto.PlainStopWithTime
import com.mihaicrisan.busucluj.data.convex.dto.StopArrival
import com.mihaicrisan.busucluj.data.convex.dto.StopPass
import com.mihaicrisan.busucluj.data.convex.dto.Vehicle
import com.mihaicrisan.busucluj.data.local.LocalRoute
import com.mihaicrisan.busucluj.data.model.StationArrivals
import com.mihaicrisan.busucluj.data.model.StationLine
import java.time.Instant
import java.time.LocalDateTime

/** The made-up city the shots draw: line 25 and its neighbours, on a Tuesday morning. The same one iOS draws. */
object ShotData {
    val now: Instant = LocalDateTime.of(2026, 12, 15, 10, 24).atZone(City.zone).toInstant()

    // lines

    val line = route(25, "25", "Bucium - Unirii", TROLLEYBUS)

    val lines = listOf(
        route(5, "5", "P-ța Gării - Aeroport", TROLLEYBUS),
        route(9, "9", "Bucium - P-ța Gării", BUS),
        route(24, "24", "Bucium - Vivo Center", BUS),
        line,
        route(250, "25N", "Bucium - Unirii", BUS),
        route(35, "35", "Zorilor - P-ța Gării", BUS),
        route(102, "102", "Bucium - B-dul Muncii", TRAM),
        route(126, "M26", "Cluj-Napoca - Florești", BUS),
    )

    val favoriteLines = lines.filter { it.shortName == "25" || it.shortName == "102" }

    private fun route(id: Int, shortName: String, longName: String, type: Int) =
        LocalRoute(routeId = id, agencyId = 2, shortName = shortName, longName = longName, routeType = type, lastSyncedAt = 0)

    // the line sheet

    private val stopNames = listOf(
        "Bucium", "Grigore Alexandrescu", "Cluj Arena", "Sala Sporturilor", "Piața Mihai Viteazu",
        "Memorandumului", "Regionala CFR", "Clinicilor", "Unirii",
    )

    /** Line 25's stops each way, two minutes apart on a straight street. */
    val stops: Map<Int, List<PlainStopWithTime>> = mapOf(0 to ride(stopNames), 1 to ride(stopNames.reversed()))

    private fun ride(names: List<String>) = names.mapIndexed { index, name ->
        PlainStopWithTime(
            id = "$name-$index",
            stopId = index,
            stopName = name,
            stopLat = latitude(atStop = index.toDouble()),
            stopLon = LONGITUDE,
            arrivalTime = "10:%02d".format(16 + index * 2),
            sequence = index,
        )
    }

    private fun latitude(atStop: Double) = 46.75 + atStop * 0.004

    val connections: Map<Int, List<ConnectingRoute>> = mapOf(
        4 to listOf(ConnectingRoute(24, "24", BUS), ConnectingRoute(35, "35", BUS), ConnectingRoute(102, "102", TRAM)),
        7 to listOf(ConnectingRoute(9, "9", BUS)),
    )

    /** Out on line 25, halfway between its fourth and fifth stops. */
    val bus = Vehicle(
        id = "bus-25",
        latitude = latitude(atStop = 3.5),
        longitude = LONGITUDE,
        timestamp = "2026-12-15T08:23:40Z",
        routeId = line.routeId,
        tripId = "25_0",
        routeShortName = line.shortName,
        routeType = line.routeType,
    )

    val busMinutes = mapOf(4 to 1, 5 to 3, 6 to 6, 7 to 8, 8 to 11)

    val schedule: List<PlainSchedule> = listOf("lv" to 8, "s" to 15, "d" to 20).map { (day, every) ->
        PlainSchedule(
            id = "25_$day",
            routeShortName = "25",
            serviceDay = day,
            routeLongName = "Bucium - Unirii",
            serviceName = "",
            serviceStart = "01.11.2026",
            inStopName = "Bucium",
            outStopName = "Unirii",
            inDepartures = departures(from = 5 * 60, every),
            outDepartures = departures(from = 5 * 60 + 25, every),
        )
    }

    private fun departures(from: Int, every: Int) = (from until 23 * 60 step every).map { "%02d:%02d".format(it / 60, it % 60) }

    // the station sheet

    const val STATION = "Piața Mihai Viteazu"

    /** Two fresh buses, one seen a while ago, and two lines with only a timetable. */
    val arrivals: List<StationLine> = StationLine.merge(
        live = StationArrivals(
            listOf(
                arrival("25", TROLLEYBUS, "Unirii", 1),
                arrival("25", TROLLEYBUS, "Unirii", 9),
                arrival("35", BUS, "P-ța Gării", 6),
                arrival("24", BUS, "Vivo Center", 12, seenMinutesAgo = 4),
            ),
            fetchedAt = now,
        ),
        timetable = listOf(17, 25).map { pass("25", TROLLEYBUS, "Unirii", it) } +
            listOf(16, 26).map { pass("35", BUS, "P-ța Gării", it) } +
            listOf(8, 20, 32).map { pass("102", TRAM, "B-dul Muncii", it, exact = true) } +
            listOf(14, 34, 54).map { pass("9", BUS, "Disp. Bucium", it) },
        now = now,
        starred = favoriteLines.map { it.routeId }.toSet(),
    )

    private fun arrival(line: String, type: Int, headsign: String, minutes: Int, seenMinutesAgo: Long = 0) = StopArrival(
        vehicleId = "$line-$minutes",
        routeId = line.toInt(),
        routeShortName = line,
        routeType = type,
        tripId = "${line}_0",
        headsign = headsign,
        etaMinutes = minutes,
        stopsAway = minutes,
        positionAt = minutesFromNow(-seenMinutesAgo),
    )

    private fun pass(line: String, type: Int, headsign: String, minutes: Int, exact: Boolean = false) = StopPass(
        routeId = line.toInt(),
        routeShortName = line,
        routeType = type,
        tripId = "${line}_0",
        directionId = 0,
        headsign = headsign,
        at = minutesFromNow(minutes.toLong()),
        exact = exact,
    )

    private fun minutesFromNow(minutes: Long) = now.plusSeconds(minutes * 60).toEpochMilli().toDouble()
}

private const val TRAM = 0
private const val BUS = 3
private const val TROLLEYBUS = 11
private const val LONGITUDE = 23.6
