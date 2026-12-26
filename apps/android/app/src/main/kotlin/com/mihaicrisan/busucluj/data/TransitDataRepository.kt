package com.mihaicrisan.busucluj.data

import com.mihaicrisan.busucluj.data.convex.ConvexHttp
import com.mihaicrisan.busucluj.data.convex.ConvexService
import com.mihaicrisan.busucluj.data.convex.dto.ConnectingRoute
import com.mihaicrisan.busucluj.data.convex.dto.FullLine
import com.mihaicrisan.busucluj.data.convex.dto.PlainSchedule
import com.mihaicrisan.busucluj.data.convex.dto.PlainStop
import com.mihaicrisan.busucluj.data.convex.dto.PlainStopWithTime
import com.mihaicrisan.busucluj.data.convex.dto.RouteBundle
import com.mihaicrisan.busucluj.data.convex.dto.StopDayLine
import com.mihaicrisan.busucluj.data.convex.dto.StopPass
import com.mihaicrisan.busucluj.data.convex.dto.TripShape
import com.mihaicrisan.busucluj.data.convex.dto.Vehicle
import com.mihaicrisan.busucluj.data.local.LineCache
import com.mihaicrisan.busucluj.data.local.LocalRoute
import com.mihaicrisan.busucluj.data.local.SyncManager
import com.mihaicrisan.busucluj.data.model.Coordinate
import com.mihaicrisan.busucluj.data.model.Departure
import com.mihaicrisan.busucluj.data.model.ServiceDay
import com.mihaicrisan.busucluj.data.model.StationArrivals
import com.mihaicrisan.busucluj.data.model.StationLine
import com.mihaicrisan.busucluj.devtools.DebugOverrides
import com.mihaicrisan.busucluj.telemetry.ErrorCategory
import com.mihaicrisan.busucluj.telemetry.Telemetry
import com.mihaicrisan.busucluj.telemetry.errorCategory
import dev.convex.android.WebSocketState
import io.sentry.ITransaction
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/** Reconnects shorter than this (foregrounding, a cell handover) never read as offline. */
private const val OFFLINE_GRACE_MS = 10_000L

/** Network drops shorter than this (a wifi to cell handover) never read as offline. */
private const val NETWORK_GRACE_MS = 2_000L

/** How often a station's timetable is read again, and a stop with no scheduled pass left today asks again. */
private const val TIMETABLE_RECHECK_MS = 15 * 60_000L
private const val STATION_CLOCK_MS = 10_000L

/**
 * Main data façade: live vehicles from a reconnecting Convex subscription,
 * everything else cache-first through [SyncManager].
 */
class TransitDataRepository(
    private val convex: ConvexService,
    private val sync: SyncManager,
    private val lines: LineCache,
    private val scope: CoroutineScope,
    /** The phone has a usable network ([NetworkMonitor]). */
    private val hasNetwork: StateFlow<Boolean>,
    private val report: (Throwable, String) -> Unit = Telemetry::report,
    /** The starred lines' route ids: they lead a station's rows. */
    private val starredRouteIds: Flow<Set<Int>> = flowOf(emptySet()),
    /** A stop's passes over the service day of the given epoch millisecond. */
    private val dayTimetable: suspend (stopId: Int, now: Long) -> List<StopDayLine> = ConvexHttp::stopDayTimetable,
) {
    private val _vehicles = MutableStateFlow<List<Vehicle>>(emptyList())
    val vehicles: StateFlow<List<Vehicle>> = _vehicles.asStateFlow()

    /** Any bus on the map: the live status reads this rather than every tick of [vehicles]. */
    private val _hasVehicles = MutableStateFlow(false)
    val hasVehicles: StateFlow<Boolean> = _hasVehicles.asStateFlow()

    private val _routes = MutableStateFlow<List<LocalRoute>>(emptyList())
    val routes: StateFlow<List<LocalRoute>> = _routes.asStateFlow()

    @Volatile private var routesById: Map<Int, LocalRoute> = emptyMap()

    /** All physical stops, fetched once per session — backs the map's station
     *  layer. Static reference data; an in-memory cache is enough. */
    private val _allStops = MutableStateFlow<List<PlainStop>>(emptyList())
    val allStops: StateFlow<List<PlainStop>> = _allStops.asStateFlow()

    private val stopsLoad = SharedLoad(scope)
    private val routesLoad = SharedLoad(scope)
    val routesState: StateFlow<LoadState> = routesLoad.state

    /** Bumped by every recovery pass; open screens rerun whatever load of theirs failed. */
    private val _recoveryToken = MutableStateFlow(0)
    val recoveryToken: StateFlow<Int> = _recoveryToken.asStateFlow()

    /** When the vehicle subscription first answered this session (epoch ms). */
    private val _firstVehicleTickAt = MutableStateFlow<Long?>(null)
    val firstVehicleTickAt: StateFlow<Long?> = _firstVehicleTickAt.asStateFlow()

    /** The network has been gone past [NETWORK_GRACE_MS], or the backend unreachable past
     *  [OFFLINE_GRACE_MS] (the network is up but the server isn't). */
    val isOffline: StateFlow<Boolean> = combine(
        hasNetwork.map { !it }.heldFor(NETWORK_GRACE_MS),
        convex.webSocketState.map { it != WebSocketState.CONNECTED }.heldFor(OFFLINE_GRACE_MS),
    ) { networkDown, socketDown -> networkDown || socketDown }
        .stateIn(scope, SharingStarted.Eagerly, false)

    private var vehicleJob: Job? = null
    private var connectionJob: Job? = null
    private var firstBusesTiming: ITransaction? = null

    private val _isStarted = MutableStateFlow(false)

    /** The app is in front, between [start] and [stop]: screens follow live data only meanwhile. */
    val isStarted: StateFlow<Boolean> = _isStarted.asStateFlow()

    /** The activity started: live data runs until [stop], and whatever failed loads again. */
    fun start() {
        _isStarted.value = true
        if (vehicleJob?.isActive != true) {
            firstBusesTiming = Telemetry.startTiming("first buses on map", operation = "ui.load")
            vehicleJob = scope.launch { collectVehicles() }
        }
        if (connectionJob?.isActive != true) connectionJob = scope.launch { recoverOnReconnect() }
        scope.launch { recover() }
    }

    fun stop() {
        _isStarted.value = false
        vehicleJob?.cancel()
        vehicleJob = null
        connectionJob?.cancel()
        connectionJob = null
    }

    /**
     * A reconnect (after a backend restart, a dead zone) or the network coming back reruns
     * whatever failed meanwhile; after a short blip the socket may never have dropped. A read
     * sent while the old socket was silently dead can still time out after the reconnect, and
     * the first pass joins it; once it settles, one more pass asks again.
     */
    private suspend fun recoverOnReconnect() {
        merge(
            convex.webSocketState.drop(1).filter { it == WebSocketState.CONNECTED },
            hasNetwork.drop(1).filter { it },
        ).collect {
            recover()
            if (stopsLoad.state.value == LoadState.FAILED || routesLoad.state.value == LoadState.FAILED) recover()
        }
    }

    /** Runs on start, on reconnect and from the try-again buttons: retries the
     *  reference data that failed or went stale, joining loads in flight. */
    suspend fun recover() {
        _recoveryToken.update { it + 1 }
        coroutineScope {
            launch { loadAllStops() }
            loadRoutes()
        }
    }

    private suspend fun collectVehicles() {
        convex.liveVehicles().resubscribing("vehicles.subscribe").collect { vehicles ->
            _vehicles.value = vehicles
            _hasVehicles.value = vehicles.isNotEmpty()
            if (_firstVehicleTickAt.value == null) _firstVehicleTickAt.value = System.currentTimeMillis()
            if (vehicles.isNotEmpty()) {
                firstBusesTiming?.finish()
                firstBusesTiming = null
            }
        }
    }

    private val stationArrivals = ConcurrentHashMap<Int, SharedFlow<StationArrivals>>()

    /**
     * A stop's live arrivals as they land, resubscribed on failure like the
     * vehicle stream. One subscription per stop however many screens (and the
     * lock screen's watch) read it, stopped with its last reader, its last list
     * dropped then so nobody reads a stale one.
     */
    fun arrivals(stopId: Int): SharedFlow<StationArrivals> = stationArrivals.computeIfAbsent(stopId) {
        convex.stopArrivals(stopId).resubscribing("stop.arrivals")
            .map { StationArrivals(it, Instant.now()) }
            .shareIn(scope, SharingStarted.WhileSubscribed(stopTimeoutMillis = 0, replayExpirationMillis = 0), replay = 1)
    }

    /** Minutes until a live bus reaches each stop still ahead of it, by stop id, resubscribed on failure. */
    fun busStopMinutes(vehicleId: String): Flow<Map<Int, Int>> =
        convex.busStopEtas(vehicleId).resubscribing("map.busStopEtas")
            .map { etas -> etas.associate { it.stopId to it.etaMinutes } }

    /**
     * A station's lines, one per line+direction ([StationLine.merge]), starred
     * lines first: the live arrivals over the day's timetable, which gives lines
     * with no bus out their next pass and every line the buses after its next
     * one. Re-merged on [stationClock] so a row ages from minutes to "~22:58" to
     * the timetable, and passes that went by drop out, with no new data. null
     * until loaded: live buses show as soon as they land, an empty list waits
     * for the timetable too, so the empty state never flashes before scheduled
     * rows. Collect it for as long as the station is on screen.
     */
    fun stationLines(stopId: Int): Flow<List<StationLine>?> = combine(
        arrivals(stopId).map<_, StationArrivals?> { it }.onStart { emit(null) },
        timetable(stopId).map<_, List<StopPass>?> { it }.onStart { emit(null) },
        stationClock(),
        starredRouteIds,
        DebugOverrides.state,
    ) { live, timetable, now, starred, override ->
        when {
            override.holdsArrivals || live == null || (timetable == null && live.buses.isEmpty()) -> null
            override.hidesArrivals -> emptyList()
            else -> StationLine.merge(live, timetable.orEmpty(), now, starred)
        }
    }.distinctUntilChanged()

    private val stationTimetables = ConcurrentHashMap<Int, SharedFlow<List<StopPass>>>()

    /** [stopTimetable] read once however many screens show the station (its sheet, the map's lines). */
    private fun timetable(stopId: Int): SharedFlow<List<StopPass>> = stationTimetables.computeIfAbsent(stopId) {
        stopTimetable(stopId).shareIn(scope, SharingStarted.WhileSubscribed(stopTimeoutMillis = 0, replayExpirationMillis = 0), replay = 1)
    }

    /** Each station's last timetable read, for the next time it shows. */
    private val timetableAnswers = ConcurrentHashMap<Int, List<StopPass>>()

    private val timetableRetries = MutableSharedFlow<Int>(extraBufferCapacity = 8)

    /** "Try again" on a station: its timetable is read again now, rather than
     *  when its shared read next would. */
    fun retryStation(stopId: Int) {
        timetableRetries.tryEmit(stopId)
    }

    /** [ms], or until the station is asked to [retryStation]. */
    private suspend fun waitForNextRead(stopId: Int, ms: Long) {
        withTimeoutOrNull(ms) { timetableRetries.first { it == stopId } }
    }

    /** The buses heading for a station, for the map; null until its feed first answers. */
    fun stationVehicleIds(stopId: Int): Flow<Set<String>?> = combine(
        arrivals(stopId).map<_, StationArrivals?> { it }.onStart { emit(null) },
        DebugOverrides.state,
    ) { live, override ->
        when {
            override.holdsArrivals || live == null -> null
            override.hidesArrivals -> emptySet()
            else -> live.buses.mapTo(mutableSetOf()) { it.vehicleId }
        }
    }.distinctUntilChanged()

    /**
     * The stop's passes today: the next per line+direction with its ids, filled
     * in from the day's timetable ([StopPass.day]). Read again every
     * [TIMETABLE_RECHECK_MS], or once the soonest pass of a line the day's
     * timetable lacks goes by, as that line has nothing after it. A station shown
     * again starts on its last answer, so its live buses come back merged with it
     * rather than alone until the read lands ([StationLine.merge] drops the passes
     * that went by). A failed read keeps the last answer (empty at first, so the
     * sheet can settle) and retries with [Resubscribe]'s backoff. [retryStation]
     * skips any wait.
     */
    private fun stopTimetable(stopId: Int): Flow<List<StopPass>> = flow {
        val retry = Resubscribe()
        val dayRetry = Resubscribe()
        var last = timetableAnswers[stopId]?.also { emit(it) }.orEmpty()
        while (true) {
            val (next, day) = try {
                coroutineScope {
                    val day = async { stopDayTimetable(stopId, dayRetry) }
                    convex.getStopTimetable(stopId) to day.await()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                emit(last)
                if (retry.failed()) report(e, "stop.timetable")
                waitForNextRead(stopId, retry.delayMs)
                retry.waited()
                continue
            }
            retry.received()
            last = StopPass.day(day, next)
            timetableAnswers[stopId] = last
            emit(last)
            val soonestAlone = next.filter { pass -> day.none { it.serves(pass) } }.minOfOrNull { it.at }
            waitForNextRead(
                stopId,
                soonestAlone?.let { (it - System.currentTimeMillis() + 60_000).toLong().coerceIn(60_000, TIMETABLE_RECHECK_MS) }
                    ?: TIMETABLE_RECHECK_MS,
            )
        }
    }

    /** Without the day's timetable each line still has its next pass. A dropped connection is
     *  reported from the third in a row, like the live reads, so a blip stays quiet (offline or in
     *  the background [Telemetry] drops it anyway); anything else (a server error, a reply it can't decode) at once. */
    private suspend fun stopDayTimetable(stopId: Int, retry: Resubscribe): List<StopDayLine> = try {
        dayTimetable(stopId, System.currentTimeMillis()).also { retry.received() }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        if (errorCategory(e) != ErrorCategory.TRANSPORT || retry.failed()) report(e, "stop.dayTimetable")
        emptyList()
    }

    /** Now, then every 10 s like iOS, so a position turning two minutes old reads "~22:58" within one tick. */
    private fun stationClock(): Flow<Instant> = flow {
        while (true) {
            emit(Instant.now())
            delay(STATION_CLOCK_MS)
        }
    }

    /** Successful updates; a query error is reported and the stream stays open,
     *  a dropped subscription is retried with [Resubscribe]'s backoff, which only
     *  a successful update starts over. */
    private fun <T> Flow<Result<T>>.resubscribing(context: String): Flow<T> = flow {
        val resubscribe = Resubscribe()
        emitAll(
            this@resubscribing
                .onEach { result -> if (result.isSuccess) resubscribe.received() }
                .mapNotNull { result -> result.onFailure { report(it, context) }.getOrNull() }
                .retryWhen { cause, _ ->
                    if (resubscribe.failed()) report(cause, context)
                    delay(resubscribe.delayMs)
                    resubscribe.waited()
                    true
                },
        )
    }

    /** true only once it has held for [ms], false until then and straight away. */
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun Flow<Boolean>.heldFor(ms: Long): Flow<Boolean> = transformLatest { value ->
        if (value) delay(ms)
        emit(value)
    }.onStart { emit(false) }

    /** [block]'s result, or null once its failure is reported as [context]; cancellation still cancels. */
    private inline fun <T> attempt(context: String, block: () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        report(e, context)
        null
    }

    // routes

    /** Cached routes go out first, so a slow or offline sync never hides them.
     *  The network refresh then runs at most once per routes TTL. */
    private suspend fun loadRoutes() = routesLoad.run {
        if (_routes.value.isEmpty()) refreshLocalRoutes()
        if (sync.areRoutesFresh()) return@run true
        attempt("sync.routes") {
            sync.storeRoutes(convex.getAllRoutes())
            refreshLocalRoutes()
        } != null
    }

    private suspend fun refreshLocalRoutes() {
        val fetched = sync.getAllRoutes()
        _routes.value = fetched
        routesById = fetched.associateBy { it.routeId }
    }

    fun route(routeId: Int): LocalRoute? = routesById[routeId]

    private suspend fun loadAllStops() {
        if (stopsLoad.state.value == LoadState.LOADED) return
        stopsLoad.run { attempt("stops.fetchAll") { _allStops.value = convex.getAllStops() } != null }
    }

    /** null when the fetch failed (or the line has no bundle), so callers retry it on recovery.
     *  Without [includeStops] its stops may be empty: for drawing the line alone. */
    suspend fun fetchRouteBundle(
        routeId: Int,
        tripId: String? = null,
        includeShapes: Boolean = true,
        includeStops: Boolean = true,
    ): RouteBundle? = attempt("route.bundle") { convex.getRouteBundle(routeId, tripId, includeShapes, includeStops) }

    // full lines

    /** The line as it was last opened, to show while the current one loads and when it can't. */
    suspend fun savedLine(routeId: Int): FullLine? = lines.read(routeId)

    /** Saves the line for its next opening, and its route for the stations it
     *  serves: a changed route keeps its shape id. */
    suspend fun save(line: FullLine) {
        if (!line.hasEveryPart) return
        lines.write(line)
        withShapes(line.bundle)
    }

    /**
     * Every direction of the line at once. [onFirst] gets the direction [tripId]
     * runs, with every direction's route, as soon as it's in. null when a part
     * failed.
     */
    suspend fun fetchLine(routeId: Int, tripId: String?, onFirst: (RouteBundle) -> Unit): FullLine? = coroutineScope {
        // trip ids are "{routeId}_{direction}"; a wrong guess only costs asking again below
        val otherTripId = "${routeId}_${if (tripId == "${routeId}_1") 0 else 1}"
        val guess = async { fetchRouteBundle(routeId, otherTripId, includeShapes = false) }
        val bundle = fetchRouteBundle(routeId, tripId, includeShapes = true)
        if (bundle == null) {
            guess.cancel()
            return@coroutineScope null
        }
        onFirst(bundle)

        val directionStops = mutableMapOf<Int, List<PlainStopWithTime>>()
        fun add(answer: RouteBundle?) {
            // other trips: the line changed between the two answers
            if (answer == null || answer.trips != bundle.trips) return
            answer.activeTrip?.let { directionStops[it.directionId] = answer.stops }
        }
        add(bundle)
        if (bundle.trips.all { it.directionId in directionStops }) {
            guess.cancel()
        } else {
            add(guess.await() ?: return@coroutineScope null)
        }
        for (trip in bundle.trips) {
            if (trip.directionId !in directionStops) add(fetchRouteBundle(routeId, trip.tripId, includeShapes = false))
        }
        if (bundle.trips.all { it.directionId in directionStops }) FullLine(bundle, directionStops) else null
    }

    // schedules

    /** The line's last fetched timetable, to show while the current one loads and when it can't. */
    suspend fun cachedRouteSchedule(routeShortName: String): List<PlainSchedule> =
        sync.getCachedSchedule(routeShortName)

    /**
     * The line's current day-split timetable, cached for later. CTP changes
     * timetables without notice, so this always asks the backend; an empty result
     * (no published timetable) replaces the cache too. null when the fetch failed,
     * so callers keep what they show and retry.
     */
    suspend fun fetchRouteSchedule(routeShortName: String): List<PlainSchedule>? {
        val rows = attempt("route.schedule") { convex.getRouteSchedule(routeShortName) } ?: return null
        sync.cacheSchedule(routeShortName, rows)
        return rows
    }

    /**
     * One service day's rows for every line in a single call — backs the
     * schedules tab. No cache layer of its own: the tab falls back to the
     * per-line schedule cache when this fails (null, e.g. offline).
     */
    suspend fun fetchDaySchedules(serviceDay: String): List<PlainSchedule>? =
        attempt("schedules.day") { convex.getDaySchedules(serviceDay) }

    /** Memo for [firstMorningDeparture], per service morning. */
    private var firstDepartureCache: Pair<LocalDate, Departure>? = null

    /**
     * The first scheduled bus of the next service morning across every line: the
     * day's full timetable when the backend answers, else whatever lines are
     * cached locally. Only the full timetable's answer is kept, so a guess from
     * the cache is asked again on recovery.
     */
    suspend fun firstMorningDeparture(now: LocalDateTime = LocalDateTime.now(City.zone)): Departure? {
        val morning = LiveStatus.nextServiceMorning(now)
        firstDepartureCache?.takeIf { it.first == morning }?.let { return it.second }
        val serviceDay = ServiceDay.of(morning).raw
        val day = fetchDaySchedules(serviceDay).orEmpty()
        val departure = LiveStatus.firstDeparture(day.ifEmpty { sync.getCachedSchedules(serviceDay) }, morning, now)
        if (departure != null && day.isNotEmpty()) firstDepartureCache = morning to departure
        return departure
    }

    // stop → routes

    /** Lines serving each stop, route-agnostic and static — cached in memory and
     *  reused across line details (stops are shared between routes). Only the
     *  uncached ids hit the network; the result is the requested subset, or null
     *  when that lookup failed. */
    private val stopRoutesCache = mutableMapOf<Int, List<ConnectingRoute>>()
    private val stopRoutesMutex = Mutex()

    suspend fun fetchStopRoutes(stopIds: List<Int>): Map<Int, List<ConnectingRoute>>? =
        stopRoutesMutex.withLock {
            val missing = stopIds.filter { it !in stopRoutesCache }
            if (missing.isNotEmpty()) {
                attempt("stops.routes") {
                    convex.getStopRoutes(missing).forEach { stopRoutesCache[it.stopId] = it.routes }
                } ?: return@withLock null
            }
            stopIds.mapNotNull { id -> stopRoutesCache[id]?.let { id to it } }.toMap()
        }

    // shapes

    /**
     * A line's bundle with each direction's polyline. The heavy points are skipped
     * while the shape cache has both directions fresh, probed by the
     * "{routeId}_{direction}" ids shapes follow; a wrong guess (points skipped but
     * not cached either) asks once more with them. null when the bundle failed.
     */
    suspend fun fetchRouteWithShapes(
        routeId: Int,
        tripId: String? = null,
        includeStops: Boolean = true,
    ): RouteWithShapes? {
        val skipsPoints = sync.areShapesFresh(listOf("${routeId}_0", "${routeId}_1"))
        val bundle = fetchRouteBundle(routeId, tripId, includeShapes = !skipsPoints, includeStops) ?: return null
        val route = withShapes(bundle)
        if (!skipsPoints || route.coordinates.values.none { it.isEmpty() }) return route
        return fetchRouteBundle(routeId, tripId, includeShapes = true, includeStops)?.let { withShapes(it) } ?: route.copy(shapesFailed = true)
    }

    private suspend fun withShapes(bundle: RouteBundle) =
        RouteWithShapes(bundle, bundle.shapes.associate { it.shapeId to shapeCoordinates(it) })

    /** A direction's polyline: from the bundle's points, caching them, or from
     *  the cache when the bundle skipped them (empty when it has none either). */
    private suspend fun shapeCoordinates(shape: TripShape): List<Coordinate> {
        val coordinates = shape.coordinates()
        if (coordinates.isEmpty()) return sync.getCachedShape(shape.shapeId)
        sync.cacheShape(shape.shapeId, coordinates)
        return coordinates
    }
}

/** A line's bundle with its polylines by shape id. [shapesFailed]: some had no
 *  points, cached or fetched, and are worth asking for again. */
data class RouteWithShapes(
    val bundle: RouteBundle,
    val coordinates: Map<String, List<Coordinate>>,
    val shapesFailed: Boolean = false,
)
