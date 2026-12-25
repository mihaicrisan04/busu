package com.mihaicrisan.busucluj.data.local

import com.mihaicrisan.busucluj.data.convex.dto.PlainRoute
import com.mihaicrisan.busucluj.data.convex.dto.PlainSchedule
import com.mihaicrisan.busucluj.data.convex.dto.PlainShapePoint
import com.mihaicrisan.busucluj.data.convex.dto.PlainStop

fun PlainRoute.toLocal(syncedAt: Long) = LocalRoute(
    routeId = routeId,
    agencyId = agencyId,
    shortName = routeShortName,
    longName = routeLongName,
    routeType = routeType,
    routeColor = routeColor,
    routeDesc = routeDesc,
    lastSyncedAt = syncedAt,
)

fun PlainStop.toLocal(position: Int) = LocalStop(
    stopId = stopId,
    position = position,
    id = id,
    name = stopName,
    latitude = stopLat,
    longitude = stopLon,
)

fun LocalStop.toDto() = PlainStop(id = id, stopId = stopId, stopName = name, stopLat = latitude, stopLon = longitude)

fun PlainShapePoint.toLocal() = LocalShape(
    shapeId = shapeId,
    sequence = shapePtSequence,
    latitude = shapePtLat,
    longitude = shapePtLon,
    distTraveled = shapeDistTraveled,
)

fun PlainSchedule.toLocal(cachedAt: Long) = LocalSchedule(
    routeShortName = routeShortName,
    serviceDay = serviceDay,
    routeLongName = routeLongName,
    serviceName = serviceName,
    serviceStart = serviceStart,
    inStopName = inStopName,
    outStopName = outStopName,
    inDepartures = inDepartures,
    outDepartures = outDepartures,
    cachedAt = cachedAt,
    syncedAt = syncedAt,
)

/** Cached rows carry no Convex document id; synthesise the logical key instead. */
fun LocalSchedule.toDto() = PlainSchedule(
    id = "${routeShortName}_$serviceDay",
    routeShortName = routeShortName,
    serviceDay = serviceDay,
    routeLongName = routeLongName,
    serviceName = serviceName,
    serviceStart = serviceStart,
    inStopName = inStopName,
    outStopName = outStopName,
    inDepartures = inDepartures,
    outDepartures = outDepartures,
    syncedAt = syncedAt,
)
