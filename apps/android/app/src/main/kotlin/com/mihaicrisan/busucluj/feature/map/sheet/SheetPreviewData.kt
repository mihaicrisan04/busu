package com.mihaicrisan.busucluj.feature.map.sheet

import com.mihaicrisan.busucluj.data.convex.dto.ConnectingRoute
import com.mihaicrisan.busucluj.data.convex.dto.PlainRoute
import com.mihaicrisan.busucluj.data.convex.dto.PlainSchedule
import com.mihaicrisan.busucluj.data.convex.dto.PlainStopWithTime
import com.mihaicrisan.busucluj.data.convex.dto.PlainTrip
import com.mihaicrisan.busucluj.data.convex.dto.RouteBundle
import com.mihaicrisan.busucluj.data.convex.dto.StopArrival
import com.mihaicrisan.busucluj.data.convex.dto.StopPass
import com.mihaicrisan.busucluj.data.convex.dto.Vehicle
import com.mihaicrisan.busucluj.data.model.StationArrivals
import com.mihaicrisan.busucluj.data.model.StationLine
import java.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/** Fake line 31 data — previews only, never referenced from a real screen. */
internal const val PreviewRouteId = 31

internal val previewSelection = RouteSheetSelection(
    routeId = PreviewRouteId,
    shortName = "31",
    routeType = 11,
)

internal val previewStops = listOf(
    previewStop(1, "Piața Unirii", "07:10", 46.7693, 23.5896),
    previewStop(2, "Piața Mihai Viteazu", "07:14", 46.7725, 23.5895),
    previewStop(3, "Bulevardul Eroilor", "07:19", 46.7702, 23.5934),
    previewStop(4, "Parcul Central", "07:24", 46.7715, 23.5825),
    previewStop(5, "Gara Cluj-Napoca", "07:31", 46.7826, 23.5876),
    previewStop(6, "Bulevardul Muncii", "07:44", 46.7799, 23.6420),
)

internal val previewStopRoutes = mapOf(
    1 to listOf(
        ConnectingRoute(101, "101", 3),
        ConnectingRoute(1, "1", 0),
        ConnectingRoute(24, "24", 3),
        ConnectingRoute(25, "25", 3),
        ConnectingRoute(9, "9", 11),
        ConnectingRoute(30, "30", 3),
    ),
    2 to listOf(ConnectingRoute(3, "3", 11), ConnectingRoute(5, "5", 3)),
    5 to listOf(ConnectingRoute(1, "1", 0), ConnectingRoute(6, "6", 3)),
)

internal val previewDirections = listOf(
    TimetableDirection(0, origin = "Piața Unirii", destination = "Bulevardul Muncii"),
    TimetableDirection(1, origin = "Bulevardul Muncii", destination = "Piața Unirii"),
)

internal val previewSchedule = listOf(
    PlainSchedule(
        id = "schedule-lv",
        routeShortName = "31",
        serviceDay = "lv",
        routeLongName = "Piața Unirii — Bulevardul Muncii",
        serviceName = "Linia 31",
        serviceStart = "01.01.2026",
        inStopName = "Piața Unirii",
        outStopName = "Bulevardul Muncii",
        inDepartures = previewDepartures(startHour = 5, endHour = 22, step = 12),
        outDepartures = previewDepartures(startHour = 5, endHour = 22, step = 15),
    ),
    PlainSchedule(
        id = "schedule-s",
        routeShortName = "31",
        serviceDay = "s",
        routeLongName = "Piața Unirii — Bulevardul Muncii",
        serviceName = "Linia 31",
        serviceStart = "01.01.2026",
        inStopName = "Piața Unirii",
        outStopName = "Bulevardul Muncii",
        inDepartures = previewDepartures(startHour = 6, endHour = 21, step = 20),
        outDepartures = previewDepartures(startHour = 6, endHour = 21, step = 20),
    ),
)

internal val previewBundle = RouteBundle(
    route = PlainRoute(
        id = "route-31",
        routeId = PreviewRouteId,
        agencyId = 1,
        routeShortName = "31",
        routeLongName = "Piața Unirii — Bulevardul Muncii",
        routeType = 11,
    ),
    trips = listOf(
        previewTrip("trip-0", 0, "Bulevardul Muncii"),
        previewTrip("trip-1", 1, "Piața Unirii"),
    ),
    activeTrip = previewTrip("trip-0", 0, "Bulevardul Muncii"),
    shapes = emptyList(),
    stops = previewStops,
)

internal val previewVehicle = Vehicle(
    id = "vehicle-1",
    label = "31-104",
    latitude = 46.7725,
    longitude = 23.5895,
    timestamp = "2026-08-01T07:12:00Z",
    routeId = PreviewRouteId,
    routeShortName = "31",
    routeType = 11,
)

/** A busy station: live rows with buses after them, an aging bus, and a line with only its timetable. */
internal val previewLinesFlow: Flow<List<StationLine>?> = flowOf(
    StationLine.merge(
        live = StationArrivals(
            listOf(
                previewArrival("vehicle-1", 31, "31", 11, "Bulevardul Muncii", 0, 0),
                previewArrival("vehicle-2", 25, "25", 3, "Cartier Bună Ziua", 4, 2),
                previewArrival("vehicle-4", 25, "25", 3, "Cartier Bună Ziua", 13, 7, tripOf = "vehicle-2"),
                previewArrival("vehicle-3", 1, "1", 0, "Gara Cluj-Napoca", 11, 6, positionAgeMinutes = 5),
            ),
            fetchedAt = Instant.now(),
        ),
        timetable = listOf(9, 24, 41).map { previewPass(9, "9", 11, "Piața Unirii", it) } +
            listOf(22, 34).map { previewPass(25, "25", 3, "Cartier Bună Ziua", it, tripOf = "vehicle-2") },
        now = Instant.now(),
    ),
)

private fun previewStop(
    stopId: Int,
    name: String,
    arrival: String,
    latitude: Double,
    longitude: Double,
) = PlainStopWithTime(
    id = "stop-$stopId",
    stopId = stopId,
    stopName = name,
    stopLat = latitude,
    stopLon = longitude,
    arrivalTime = arrival,
    sequence = stopId,
)

private fun previewTrip(tripId: String, directionId: Int, headsign: String) = PlainTrip(
    id = tripId,
    routeId = PreviewRouteId,
    tripId = tripId,
    tripHeadsign = headsign,
    directionId = directionId,
    shapeId = "shape-$directionId",
)

private fun previewArrival(
    vehicleId: String,
    routeId: Int,
    shortName: String,
    routeType: Int,
    headsign: String,
    etaMinutes: Int,
    stopsAway: Int,
    tripOf: String = vehicleId,
    positionAgeMinutes: Long = 0,
) = StopArrival(
    vehicleId = vehicleId,
    routeId = routeId,
    routeShortName = shortName,
    routeType = routeType,
    tripId = "trip-$tripOf",
    headsign = headsign,
    etaMinutes = etaMinutes,
    stopsAway = stopsAway,
    positionAt = (System.currentTimeMillis() - positionAgeMinutes * 60_000).toDouble(),
)

private fun previewPass(
    routeId: Int,
    shortName: String,
    routeType: Int,
    headsign: String,
    inMinutes: Int,
    tripOf: String = "pass-$routeId",
) = StopPass(
    routeId = routeId,
    routeShortName = shortName,
    routeType = routeType,
    tripId = "trip-$tripOf",
    directionId = 0,
    headsign = headsign,
    at = (System.currentTimeMillis() + inMinutes * 60_000L).toDouble(),
)

private fun previewDepartures(startHour: Int, endHour: Int, step: Int): List<String> =
    (startHour * 60 until endHour * 60 step step).map { "%02d:%02d".format(it / 60, it % 60) }
