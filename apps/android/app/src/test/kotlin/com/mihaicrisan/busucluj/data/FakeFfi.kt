package com.mihaicrisan.busucluj.data

import com.mihaicrisan.busucluj.data.convex.ConvexConnection
import com.mihaicrisan.busucluj.data.convex.ConvexLink
import com.mihaicrisan.busucluj.data.convex.ConvexService
import dev.convex.android.AuthTokenProvider
import dev.convex.android.ClientException
import dev.convex.android.MobileConvexClientInterface
import dev.convex.android.NoPointer
import dev.convex.android.QuerySubscriber
import dev.convex.android.SubscriptionHandle
import dev.convex.android.WebSocketState
import dev.convex.android.WebSocketStateSubscriber
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.flowOf

/**
 * The Convex FFI boundary, scripted per function name. The real ConvexClient
 * and [ConvexService] run on top of it, so nothing native loads and every SDK
 * error shape is the one the app sees.
 */
class FakeFfi : MobileConvexClientInterface {
    private val actions = mutableMapOf<String, suspend (Map<String, String>) -> String>()
    val calls = mutableMapOf<String, Int>()
    val callArgs = mutableListOf<Pair<String, Map<String, String>>>()

    var onSubscribe: suspend (name: String, attempt: Int, QuerySubscriber) -> Unit = { _, _, _ -> }
    var subscribes = 0
    var cancelledSubscriptions = 0
    val openSubscriptions get() = subscribes - cancelledSubscriptions
    var mutations = 0
    var mutationError: Exception? = null
    var onMutation: suspend () -> Unit = {}

    var closed = 0

    var socket: WebSocketStateSubscriber? = null
    private var hasStarted = false

    /** Like the SDK, it starts connecting on its first call. */
    private fun start() {
        if (hasStarted) return
        pushSocket(WebSocketState.CONNECTING)
    }

    fun action(name: String, reply: suspend (Map<String, String>) -> String) {
        actions[name] = reply
    }

    fun calls(name: String) = calls[name] ?: 0

    fun pushSocket(state: WebSocketState) {
        hasStarted = true
        socket!!.onStateChange(state)
    }

    override suspend fun action(name: String, args: Map<String, String>): String {
        start()
        calls[name] = calls(name) + 1
        callArgs += name to args
        return actions[name]?.invoke(args) ?: "[]"
    }

    override suspend fun mutation(name: String, args: Map<String, String>): String {
        start()
        mutations++
        mutationError?.let { throw it }
        onMutation()
        return "null"
    }

    override suspend fun query(name: String, args: Map<String, String>): String = error("unused")

    override suspend fun setAuth(token: String?) = Unit

    override suspend fun setAuthCallback(provider: AuthTokenProvider?) = Unit

    override suspend fun subscribe(name: String, args: Map<String, String>, subscriber: QuerySubscriber): SubscriptionHandle {
        start()
        subscribes++
        onSubscribe(name, subscribes, subscriber)
        return object : SubscriptionHandle(NoPointer) {
            override fun cancel() {
                cancelledSubscriptions++
            }
        }
    }
}

val droppedChannel get() = ClientException.InternalException("channel closed")
val lostInFlight get() = ClientException.ServerException("Connection lost while action was in flight")

fun convexOver(ffi: FakeFfi, scope: CoroutineScope = CoroutineScope(SupervisorJob())) =
    ConvexService(isOnline = flowOf(false), scope, ConvexConnection(scope, now = { 0 }, open = { linkOver(ffi) }))

fun linkOver(ffi: FakeFfi, now: () -> Long = { 0 }) =
    ConvexLink({ _, _, socket -> ffi.also { it.socket = socket } }, now, close = { ffi.closed++ })

fun routeJson(id: Int, shortName: String = "$id") =
    """{"_id":"r$id","routeId":$id.0,"agencyId":2.0,"routeShortName":"$shortName","routeLongName":"Line $shortName","routeType":3.0}"""

fun stopJson(id: Int) = """{"_id":"s$id","stopId":$id.0,"stopName":"Stop $id","stopLat":46.77,"stopLon":23.59}"""

fun stopWithTimeJson(id: Int, sequence: Int = 0) =
    """{"_id":"s$id","stopId":$id.0,"stopName":"Stop $id","stopLat":46.77,"stopLon":23.59,"sequence":$sequence.0}"""

fun tripJson(routeId: Int, direction: Int) =
    """{"_id":"t$direction","routeId":$routeId.0,"tripId":"trip-$direction","tripHeadsign":"H$direction","directionId":$direction.0,"shapeId":"${routeId}_$direction"}"""

/** A bundle running both directions, with [stopIds] for the active (or first) one. */
fun bundleJson(routeId: Int, activeDirection: Int?, stopIds: List<Int>, shapes: List<String> = emptyList()) = """
    {"route":${routeJson(routeId)},
     "trips":[${tripJson(routeId, 0)},${tripJson(routeId, 1)}],
     ${activeDirection?.let { "\"activeTrip\":${tripJson(routeId, it)}," }.orEmpty()}
     "shapes":${shapes.joinToString(",", "[", "]")},
     "stops":[${stopIds.mapIndexed { i, id -> stopWithTimeJson(id, i) }.joinToString(",")}]}
""".trimIndent()

fun scheduleJson(shortName: String, serviceDay: String, departures: List<String> = listOf("05:30", "06:10"), syncedAt: Long = 1) =
    """{"_id":"sch-$shortName-$serviceDay","routeShortName":"$shortName","serviceDay":"$serviceDay","routeLongName":"L",
       "serviceName":"S","serviceStart":"01.09.2026","inStopName":"A","outStopName":"B",
       "inDepartures":[${departures.joinToString(",") { "\"$it\"" }}],"outDepartures":[],"syncedAt":$syncedAt.0}"""

fun stopRoutesJson(stopIds: List<Int>) =
    stopIds.joinToString(",", "[", "]") { """{"stopId":$it.0,"routes":[{"routeId":9.0,"routeShortName":"9","routeType":3.0}]}""" }

/** The stops a call asked for. */
fun Map<String, String>.stopIds() = getValue("stopIds").trim('[', ']').split(",").map { it.toDouble().toInt() }

/** One direction's polyline under [shapeId], with [points] points (none when the bundle skipped them). */
fun tripShapeJson(routeId: Int, direction: Int, shapeId: String, points: Int) =
    """{"tripId":"trip-$direction","directionId":$direction.0,"shapeId":"$shapeId","points":[${
        (0 until points).joinToString(",") {
            """{"_id":"p$shapeId-$it","shapeId":"$shapeId","shapePtLat":46.7$it,"shapePtLon":23.5$it,"shapePtSequence":$it.0}"""
        }
    }]}"""
