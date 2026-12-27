package com.mihaicrisan.busucluj.data.convex

import com.mihaicrisan.busucluj.data.convex.dto.BusStopEta
import com.mihaicrisan.busucluj.data.convex.dto.LiveFleet
import com.mihaicrisan.busucluj.data.convex.dto.PlainRoute
import com.mihaicrisan.busucluj.data.convex.dto.PlainSchedule
import com.mihaicrisan.busucluj.data.convex.dto.PlainStop
import com.mihaicrisan.busucluj.data.convex.dto.PlainStopRoutes
import com.mihaicrisan.busucluj.data.convex.dto.RouteBundle
import com.mihaicrisan.busucluj.data.convex.dto.ScheduleChanges
import com.mihaicrisan.busucluj.data.convex.dto.StopArrival
import com.mihaicrisan.busucluj.data.convex.dto.StopPass
import com.mihaicrisan.busucluj.data.convex.dto.Vehicle
import com.mihaicrisan.busucluj.data.model.ServiceDay
import dev.convex.android.InternalError
import dev.convex.android.ServerError
import dev.convex.android.WebSocketState
import kotlin.random.Random
import kotlin.reflect.typeOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

private const val HEARTBEAT_INTERVAL_MS = 60_000L

/** Waits before the 2nd and 3rd attempt of a read whose channel dropped. */
private val READ_RETRY_DELAYS_MS = listOf(500L, 2_000L)

/** Generous enough for the largest read on a slow cellular link. */
private const val READ_DEADLINE_MS = 30_000L

/** A half-up backend keeps the socket open but never answers. */
class ReadTimeoutException : Exception("no answer within ${READ_DEADLINE_MS / 1000}s")

/** A call the websocket dropped: one racing the (re)connect, or one already sent when the connection went. */
internal val Throwable.isDroppedChannel: Boolean get() = when (this) {
    is InternalError -> message == "channel closed"
    is ServerError -> message == "Connection lost while action was in flight"
    else -> false
}

/** The backend turned the call down because it doesn't know one of its arguments. */
private val ServerError.isRejectedArgument get() = message.orEmpty().contains("ArgumentValidationError")

/** The backend is older than this function. */
private val ServerError.isUnknownFunction get() = message.orEmpty().contains("Could not find public function")

/** Up to three attempts, retrying only a dropped channel; each wait is stretched by up to 25%. */
internal suspend fun <T> retryingDroppedChannel(operation: suspend () -> T): T {
    for (wait in READ_RETRY_DELAYS_MS) {
        try {
            return operation().also { currentCoroutineContext().ensureActive() }
        } catch (e: Exception) {
            if (!e.isDroppedChannel) throw e
        }
        delay((wait * Random.nextDouble(1.0, 1.25)).toLong())
    }
    return operation().also { currentCoroutineContext().ensureActive() }
}

/**
 * The SDK ends a subscription whose update it can't decode by cancelling it, with
 * the decode error as the cause. While the collector still runs that is no
 * cancellation, so it surfaces the way an action reports one: as an [InternalError].
 */
internal fun <T> Flow<T>.decodeFailuresAsErrors(): Flow<T> = catch { e ->
    val decodeError = (e as? CancellationException)?.cause
    throw if (decodeError != null && currentCoroutineContext().isActive) {
        InternalError("error handling data from FFI", decodeError)
    } else {
        e
    }
}

/** The caller moves on; the call it waited for keeps running and its reply is dropped. */
private suspend fun <T> withReadDeadline(operation: suspend () -> T): T =
    try {
        withTimeout(READ_DEADLINE_MS) { operation() }
    } catch (e: TimeoutCancellationException) {
        throw ReadTimeoutException()
    }

/**
 * Typed façade over the Convex client. Every server number is float64, so
 * numeric args go over the wire as [Double] — a Kotlin Int/Long would encode as
 * a Convex int64 and fail `v.number()` validation.
 */
class ConvexService(
    private val isOnline: Flow<Boolean>,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    private val connection: ConvexConnection = ConvexConnection(scope),
) {
    private var heartbeatJob: Job? = null
    private val heartbeatHolders = mutableSetOf<HeartbeatHolder>()
    private val inFlight = InFlightReads(scope)

    /** The live socket state; it starts out CONNECTING. */
    val webSocketState: Flow<WebSocketState> get() = connection.state

    // subscriptions

    private inline fun <reified T> live(name: String, args: Map<String, Any?>? = null): Flow<Result<T>> =
        connection.stream { it.subscribe<T>(name, args).decodeFailuresAsErrors() }

    fun liveVehicles(): Flow<Result<List<Vehicle>>> = live("queries:liveVehicles")

    fun liveFleet(): Flow<Result<LiveFleet>> = live("queries:liveFleet")

    fun stopArrivals(stopId: Int): Flow<Result<List<StopArrival>>> =
        live("queries:stopArrivals", mapOf("stopId" to stopId.toDouble()))

    fun busStopEtas(vehicleId: String): Flow<Result<List<BusStopEta>>> =
        live("queries:busStopEtas", mapOf("vehicleId" to vehicleId))

    // actions

    /** Every action below is a read-only `runQuery` wrapper, so a call that lost
     *  its channel is safe to repeat. Mutations never come through here. */
    private suspend inline fun <reified T> read(name: String, args: Map<String, Any?>? = null): T {
        val key = ReadKey(name, args.orEmpty(), typeOf<T>())
        return retryingDroppedChannel {
            val call = inFlight.call(key) { connection.repeatable { it.action<T>(name, args) } }
            withReadDeadline { call.await() }
        }
    }

    suspend fun getAllRoutes(): List<PlainRoute> = read("actions:getAllRoutes")

    suspend fun getAllStops(): List<PlainStop> = read("actions:getAllStops")

    suspend fun getRouteBundle(
        routeId: Int,
        tripId: String? = null,
        includeShapes: Boolean = true,
        includeStops: Boolean = true,
    ): RouteBundle? {
        val args = buildMap {
            put("routeId", routeId.toDouble())
            tripId?.let { put("tripId", it) }
            put("includeShapes", includeShapes)
        }
        return try {
            read("actions:getRouteBundle", args + mapOf("encodedShapes" to true, "includeStops" to includeStops))
        } catch (e: ServerError) {
            if (!e.isRejectedArgument) throw e
            read("actions:getRouteBundle", args) // a backend older than the app
        }
    }

    suspend fun getRouteSchedule(routeShortName: String): List<PlainSchedule> =
        read("actions:getRouteSchedule", mapOf("routeShortName" to routeShortName))

    suspend fun getDaySchedules(serviceDay: String): List<PlainSchedule> =
        read("actions:getDaySchedules", mapOf("serviceDay" to serviceDay))

    /**
     * What changed since [saved] was served, for every line and service day; an empty
     * copy gets everything. So does a backend that doesn't have the function yet.
     */
    suspend fun getChangedSchedules(saved: List<PlainSchedule>): ScheduleChanges {
        val versions = saved.filter { it.syncedAt != null }.groupBy({ it.syncedAt }, { it.key })
        val have = versions.map { (syncedAt, keys) -> mapOf("syncedAt" to syncedAt, "keys" to keys) }
        return try {
            read("actions:getChangedSchedules", mapOf("have" to have))
        } catch (e: ServerError) {
            if (!e.isUnknownFunction) throw e
            val rows = coroutineScope { ServiceDay.entries.map { async { getDaySchedules(it.raw) } }.awaitAll() }.flatten()
            ScheduleChanges(changed = rows, removed = saved.map { it.key } - rows.map { it.key }.toSet())
        }
    }

    suspend fun getStopTimetable(stopId: Int): List<StopPass> =
        read("actions:getStopTimetable", mapOf("stopId" to stopId.toDouble()))

    suspend fun getStopRoutes(stopIds: List<Int>): List<PlainStopRoutes> =
        read("actions:getStopRoutes", mapOf("stopIds" to stopIds.map(Int::toDouble)))

    /** Each row is a stop id, then the ids of the lines serving it; null from a backend that doesn't have the function yet. */
    suspend fun getStopRouteIds(stopIds: List<Int>): List<List<Int>>? = try {
        read<List<List<Double>>>("actions:getStopRouteIds", mapOf("stopIds" to stopIds.map(Int::toDouble)))
            .map { row -> row.map(Double::toInt) }
    } catch (e: ServerError) {
        if (!e.isUnknownFunction) throw e
        null
    }

    // mutations

    /**
     * The backend's realtime sync crons are armed by activity:heartbeat and
     * disarm ~5min after the last one; fire as soon as anyone needs live data,
     * repeat until nobody does. A connection found down by then is replaced
     * rather than waited for, and one that gets stuck meanwhile is rescued.
     */
    @Synchronized
    fun startHeartbeat(holder: HeartbeatHolder) {
        heartbeatHolders += holder
        connection.reconnectIfDown()
        if (heartbeatJob?.isActive == true) return
        heartbeatJob = scope.launch {
            launch { connection.rescueWhenStuck(isOnline) }
            while (isActive) {
                runCatching { connection.repeatable { it.mutation<String?>("activity:heartbeat") } }
                delay(HEARTBEAT_INTERVAL_MS)
            }
        }
    }

    @Synchronized
    fun stopHeartbeat(holder: HeartbeatHolder) {
        heartbeatHolders -= holder
        if (heartbeatHolders.isNotEmpty()) return
        heartbeatJob?.cancel()
        heartbeatJob = null
    }
}

/** Who keeps the backend's live sync armed: the app on screen, a watch on the lock screen. */
enum class HeartbeatHolder { APP, LIVE_WATCH }
