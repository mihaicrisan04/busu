package com.mihaicrisan.busucluj.data.convex

import com.mihaicrisan.busucluj.BuildConfig
import com.mihaicrisan.busucluj.data.convex.dto.StopArrival
import com.mihaicrisan.busucluj.data.convex.dto.StopDayLine
import com.mihaicrisan.busucluj.data.convex.dto.StopPass
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.contextual

/**
 * Convex over plain HTTP for the home-screen widgets: one request per call, no
 * socket left open in a process the system woke only to redraw a widget. Twin of
 * the iOS widget extension's `ConvexHTTP`. The app itself goes through [ConvexService].
 */
object ConvexHttp {
    private const val TIMEOUT_MS = 10_000

    private val json = Json {
        ignoreUnknownKeys = true
        serializersModule = SerializersModule { contextual(Double.serializer()) }
    }

    private class Failure(message: String) : Exception(message)

    private enum class Kind { QUERY, MUTATION }

    /** Numeric args go over as doubles, like [ConvexService]: Convex numbers are float64. */
    private suspend fun call(kind: Kind, path: String, args: Map<String, Double> = emptyMap()): JsonElement? =
        withContext(Dispatchers.IO) {
            val connection = URL("${BuildConfig.CONVEX_URL}/api/${kind.name.lowercase()}").openConnection() as HttpURLConnection
            try {
                connection.requestMethod = "POST"
                connection.connectTimeout = TIMEOUT_MS
                connection.readTimeout = TIMEOUT_MS
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                val body = buildJsonObject {
                    put("path", path)
                    put("args", JsonObject(args.mapValues { JsonPrimitive(it.value) }))
                    put("format", "json")
                }
                connection.outputStream.use { it.write(body.toString().toByteArray()) }
                val code = connection.responseCode
                val stream = (if (code in 200..299) connection.inputStream else connection.errorStream) ?: throw Failure("HTTP $code")
                val text = stream.bufferedReader().use { it.readText() }
                val response = runCatching { json.parseToJsonElement(text) }.getOrNull() as? JsonObject
                    ?: throw Failure("HTTP $code: not a Convex response")
                val status = response["status"]?.jsonPrimitive?.content
                if (status != "success") throw Failure(response["errorMessage"]?.jsonPrimitive?.content ?: "status $status")
                response["value"]
            } finally {
                connection.disconnect()
            }
        }

    /** The buses heading for a stop, like the app's `queries:stopArrivals` subscription. */
    suspend fun stopArrivals(stopId: Int): List<StopArrival> =
        call(Kind.QUERY, "queries:stopArrivals", mapOf("stopId" to stopId.toDouble()))
            ?.let { json.decodeFromJsonElement<List<StopArrival>>(it) }
            .orEmpty()

    /** The next scheduled pass of every line+direction at a stop after [now]. */
    suspend fun stopTimetable(stopId: Int, now: Long): List<StopPass> =
        call(Kind.QUERY, "queries:stopTimetable", mapOf("stopId" to stopId.toDouble(), "now" to now.toDouble()))
            ?.let { json.decodeFromJsonElement<List<StopPass>>(it) }
            .orEmpty()

    /** Every scheduled pass at a stop over [now]'s service day. */
    suspend fun stopDayTimetable(stopId: Int, now: Long): List<StopDayLine> =
        call(Kind.QUERY, "queries:stopDayTimetable", mapOf("stopId" to stopId.toDouble(), "now" to now.toDouble()))
            ?.let { json.decodeFromJsonElement<List<StopDayLine>>(it) }
            .orEmpty()

    /** Arms the backend's live sync for a few minutes, as the app's heartbeat does while open. */
    suspend fun heartbeat() {
        call(Kind.MUTATION, "activity:heartbeat")
    }

    /** A heartbeat that also says whether the backend was idle, so its positions may be minutes old. */
    suspend fun wake(): Boolean =
        call(Kind.MUTATION, "activity:wake")?.jsonObject?.get("wasIdle")?.jsonPrimitive?.boolean ?: true
}
