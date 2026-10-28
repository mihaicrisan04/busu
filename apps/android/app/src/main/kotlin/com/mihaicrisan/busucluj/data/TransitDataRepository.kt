package com.mihaicrisan.busucluj.data

import com.mihaicrisan.busucluj.data.convex.ConvexService
import com.mihaicrisan.busucluj.data.convex.dto.ConnectingRoute
import com.mihaicrisan.busucluj.data.convex.dto.PlainSchedule
import com.mihaicrisan.busucluj.data.convex.dto.PlainShapePoint
import com.mihaicrisan.busucluj.data.convex.dto.PlainStop
import com.mihaicrisan.busucluj.data.convex.dto.RouteBundle
import com.mihaicrisan.busucluj.data.convex.dto.StopArrival
import com.mihaicrisan.busucluj.data.convex.dto.Vehicle
import com.mihaicrisan.busucluj.data.local.LocalRoute
import com.mihaicrisan.busucluj.data.local.SyncManager
import com.mihaicrisan.busucluj.data.model.Coordinate
import com.mihaicrisan.busucluj.data.model.Departure
import com.mihaicrisan.busucluj.data.model.ServiceDay
import com.mihaicrisan.busucluj.devtools.DebugOverrides
import com.mihaicrisan.busucluj.telemetry.Telemetry
import dev.convex.android.WebSocketState
import io.sentry.ITransaction
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private const val RETRY_DELAY_MS = 2_000L

/** Reconnects shorter than this (foregrounding, a cell handover) never read as offline. */
private const val OFFLINE_GRACE_MS = 10_000L

/**
 * Main data façade: live vehicles from a reconnecting Convex subscription,
 * everything else cache-first through [SyncManager].
 */
class TransitDataRepository(
    private val convex: ConvexService,
    private val sync: SyncManager,
    private val scope: CoroutineScope,
) {
    private val _vehicles = MutableStateFlow<List<Vehicle>>(emptyList())
    val vehicles: StateFlow<List<Vehicle>> = _vehicles.asStateFlow()

    private val _routes = MutableStateFlow<List<LocalRoute>>(emptyList())
    val routes: StateFlow<List<LocalRoute>> = _routes.asStateFlow()

    private val _routeMap = MutableStateFlow<Map<Int, LocalRoute>>(emptyMap())
    val routeMap: StateFlow<Map<Int, LocalRoute>> = _routeMap.asStateFlow()

    /** All physical stops, fetched once per session — backs the map's station
     *  layer. Static reference data; an in-memory cache is enough. */
    private val _allStops = MutableStateFlow<List<PlainStop>>(emptyList())
    val allStops: StateFlow<List<PlainStop>> = _allStops.asStateFlow()

    /** When the vehicle subscription first answered this session (epoch ms). */
    private val _firstVehicleTickAt = MutableStateFlow<Long?>(null)
    val firstVehicleTickAt: StateFlow<Long?> = _firstVehicleTickAt.asStateFlow()

    /** The backend has stayed unreachable past [OFFLINE_GRACE_MS]. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val isOffline: StateFlow<Boolean> = convex.webSocketState
        .transformLatest { state ->
            if (state == WebSocketState.CONNECTED) {
                emit(false)
            } else {
                delay(OFFLINE_GRACE_MS)
                emit(true)
            }
        }
        .stateIn(scope, SharingStarted.Eagerly, false)

    private var vehicleJob: Job? = null
    private var firstBusesTiming: ITransaction? = null

    fun start() {
        if (vehicleJob?.isActive != true) {
            firstBusesTiming = Telemetry.startTiming("first buses on map", operation = "ui.load")
            vehicleJob = scope.launch { collectVehicles() }
        }
        scope.launch { syncRoutes() }
        scope.launch { loadAllStops() }
    }

    suspend fun syncRoutes() {
        sync.syncRoutesIfNeeded()
        refreshLocalRoutes()
    }

    fun stop() {
        vehicleJob?.cancel()
        vehicleJob = null
    }

    private suspend fun collectVehicles() {
        while (currentCoroutineContext().isActive) {
            try {
                convex.liveVehicles().collect { result ->
                    result
                        .onSuccess { vehicles ->
                            _vehicles.value = vehicles
                            if (_firstVehicleTickAt.value == null) _firstVehicleTickAt.value = System.currentTimeMillis()
                            if (vehicles.isNotEmpty()) {
                                firstBusesTiming?.finish()
                                firstBusesTiming = null
                            }
                        }
                        .onFailure { Telemetry.report(it, "vehicles.subscribe") }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Telemetry.report(e, "vehicles.subscribe")
            }
            delay(RETRY_DELAY_MS)
        }
    }

    /** Live, ETA-ordered arrivals at a stop. Reconnects on failure like the
     *  vehicle stream; collect it for as long as the stop sheet is open. */
    fun stopArrivals(stopId: Int): Flow<List<StopArrival>> =
        convex.stopArrivals(stopId)
            .mapNotNull { result ->
                result.exceptionOrNull()?.let { Telemetry.report(it, "stop.arrivals") }
                result.getOrNull()
            }
            .retryWhen { cause, _ ->
                Telemetry.report(cause, "stop.arrivals")
                delay(RETRY_DELAY_MS)
                true
            }
            .combine(DebugOverrides.state) { arrivals, override ->
                when {
                    override.holdsArrivals -> null
                    override.hidesArrivals -> emptyList()
                    else -> arrivals
                }
            }
            .filterNotNull()

    // routes

    suspend fun refreshLocalRoutes() {
        val fetched = sync.getAllRoutes()
        _routes.value = fetched
        _routeMap.value = fetched.associateBy { it.routeId }
    }

    fun route(routeId: Int): LocalRoute? = _routeMap.value[routeId]

    suspend fun loadAllStops() {
        if (_allStops.value.isNotEmpty()) return
        try {
            _allStops.value = convex.getAllStops()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Telemetry.report(e, "stops.fetchAll")
        }
    }

    suspend fun fetchRouteBundle(
        routeId: Int,
        tripId: String? = null,
        includeShapes: Boolean = true,
    ): RouteBundle? = try {
        convex.getRouteBundle(routeId, tripId, includeShapes)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Telemetry.report(e, "route.bundle")
        null
    }

    // schedules

    /**
     * Day-split timetable for a line. Cache-first with a weekly TTL; on a network
     * failure or empty result, falls back to whatever is cached (possibly stale,
     * possibly empty for lines CTP doesn't publish).
     */
    suspend fun fetchRouteSchedule(routeShortName: String): List<PlainSchedule> {
        if (sync.isScheduleFresh(routeShortName)) return sync.getCachedSchedule(routeShortName)
        val rows = try {
            convex.getRouteSchedule(routeShortName)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Telemetry.report(e, "route.schedule")
            return sync.getCachedSchedule(routeShortName)
        }
        if (rows.isEmpty()) return sync.getCachedSchedule(routeShortName)
        sync.cacheSchedule(routeShortName, rows)
        return rows
    }

    /**
     * One service day's rows for every line in a single call — backs the
     * schedules tab. No cache layer of its own: the tab falls back to the
     * per-line schedule cache when this fails (offline).
     */
    suspend fun fetchDaySchedules(serviceDay: String): List<PlainSchedule> = try {
        convex.getDaySchedules(serviceDay)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Telemetry.report(e, "schedules.day")
        emptyList()
    }

    /** Memo for [firstMorningDeparture], per service morning. */
    private var firstDepartureCache: Pair<LocalDate, Departure>? = null

    /**
     * The first scheduled bus of the next service morning across every line: the
     * day's full timetable when the backend answers, else whatever lines are
     * cached locally.
     */
    suspend fun firstMorningDeparture(now: LocalDateTime = LocalDateTime.now()): Departure? {
        val morning = LiveStatus.nextServiceMorning(now)
        firstDepartureCache?.takeIf { it.first == morning }?.let { return it.second }
        val serviceDay = ServiceDay.current(morning).raw
        val rows = fetchDaySchedules(serviceDay).ifEmpty { sync.getCachedSchedules(serviceDay) }
        return LiveStatus.firstDeparture(rows, morning, now)?.also { firstDepartureCache = morning to it }
    }

    // stop → routes

    /** Lines serving each stop, route-agnostic and static — cached in memory and
     *  reused across line details (stops are shared between routes). Only the
     *  uncached ids hit the network; the result is the requested subset. */
    private val stopRoutesCache = mutableMapOf<Int, List<ConnectingRoute>>()
    private val stopRoutesMutex = Mutex()

    suspend fun fetchStopRoutes(stopIds: List<Int>): Map<Int, List<ConnectingRoute>> =
        stopRoutesMutex.withLock {
            val missing = stopIds.filter { it !in stopRoutesCache }
            if (missing.isNotEmpty()) {
                try {
                    convex.getStopRoutes(missing).forEach {
                        stopRoutesCache[it.stopId] = it.routes
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Telemetry.report(e, "stops.routes")
                }
            }
            stopIds.mapNotNull { id -> stopRoutesCache[id]?.let { id to it } }.toMap()
        }

    // shapes

    suspend fun areShapesFresh(shapeIds: List<String>): Boolean = sync.areShapesFresh(shapeIds)

    suspend fun getCachedShape(shapeId: String): List<Coordinate> = sync.getCachedShape(shapeId)

    suspend fun cacheShape(shapeId: String, points: List<PlainShapePoint>): List<Coordinate> =
        sync.cacheShape(shapeId, points)
}
