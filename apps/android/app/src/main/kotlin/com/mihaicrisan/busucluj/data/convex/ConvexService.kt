package com.mihaicrisan.busucluj.data.convex

import com.mihaicrisan.busucluj.BuildConfig
import com.mihaicrisan.busucluj.data.convex.dto.PlainRoute
import com.mihaicrisan.busucluj.data.convex.dto.PlainSchedule
import com.mihaicrisan.busucluj.data.convex.dto.PlainStop
import com.mihaicrisan.busucluj.data.convex.dto.PlainStopRoutes
import com.mihaicrisan.busucluj.data.convex.dto.RouteBundle
import com.mihaicrisan.busucluj.data.convex.dto.StopArrival
import com.mihaicrisan.busucluj.data.convex.dto.UserPreferencesDto
import com.mihaicrisan.busucluj.data.convex.dto.Vehicle
import dev.convex.android.ConvexClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private const val HEARTBEAT_INTERVAL_MS = 60_000L

/**
 * Typed façade over the Convex client. Every server number is float64, so
 * numeric args go over the wire as [Double] — a Kotlin Int/Long would encode as
 * a Convex int64 and fail `v.number()` validation.
 */
class ConvexService(deploymentUrl: String = BuildConfig.CONVEX_URL) {
    private val client = ConvexClient(deploymentUrl)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var heartbeatJob: Job? = null

    // subscriptions

    fun liveVehicles(): Flow<Result<List<Vehicle>>> =
        client.subscribe("queries:liveVehicles")

    fun stopArrivals(stopId: Int): Flow<Result<List<StopArrival>>> =
        client.subscribe("queries:stopArrivals", mapOf("stopId" to stopId.toDouble()))

    /** `userPreferences:get` is a query; the Kotlin client reads queries by subscribing. */
    fun userPreferences(deviceId: String): Flow<Result<UserPreferencesDto>> =
        client.subscribe("userPreferences:get", mapOf("deviceId" to deviceId))

    suspend fun getUserPreferences(deviceId: String): UserPreferencesDto =
        userPreferences(deviceId).first().getOrThrow()

    // actions

    suspend fun getAllRoutes(): List<PlainRoute> =
        client.action<List<PlainRoute>>("actions:getAllRoutes")

    suspend fun getAllStops(): List<PlainStop> =
        client.action<List<PlainStop>>("actions:getAllStops")

    suspend fun getRouteBundle(
        routeId: Int,
        tripId: String? = null,
        includeShapes: Boolean = true,
    ): RouteBundle? = client.action<RouteBundle?>(
        "actions:getRouteBundle",
        buildMap {
            put("routeId", routeId.toDouble())
            tripId?.let { put("tripId", it) }
            put("includeShapes", includeShapes)
        },
    )

    suspend fun getRouteSchedule(routeShortName: String): List<PlainSchedule> =
        client.action<List<PlainSchedule>>(
            "actions:getRouteSchedule",
            mapOf("routeShortName" to routeShortName),
        )

    suspend fun getDaySchedules(serviceDay: String): List<PlainSchedule> =
        client.action<List<PlainSchedule>>(
            "actions:getDaySchedules",
            mapOf("serviceDay" to serviceDay),
        )

    suspend fun getStopRoutes(stopIds: List<Int>): List<PlainStopRoutes> =
        client.action<List<PlainStopRoutes>>(
            "actions:getStopRoutes",
            mapOf("stopIds" to stopIds.map(Int::toDouble)),
        )

    // mutations

    suspend fun setUserPreferences(deviceId: String, detailedBusMarkers: Boolean? = null) {
        client.mutation<String>(
            "userPreferences:set",
            buildMap {
                put("deviceId", deviceId)
                detailedBusMarkers?.let { put("detailedBusMarkers", it) }
            },
        )
    }

    /**
     * The backend's realtime sync crons are armed by activity:heartbeat and
     * disarm ~5min after the last one; fire on foreground, repeat while active.
     */
    fun startHeartbeat() {
        if (heartbeatJob?.isActive == true) return
        heartbeatJob = scope.launch {
            while (isActive) {
                runCatching { client.mutation<String?>("activity:heartbeat") }
                delay(HEARTBEAT_INTERVAL_MS)
            }
        }
    }

    fun stopHeartbeat() {
        heartbeatJob?.cancel()
        heartbeatJob = null
    }
}
