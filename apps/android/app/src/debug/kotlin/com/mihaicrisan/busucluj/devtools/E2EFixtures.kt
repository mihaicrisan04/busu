package com.mihaicrisan.busucluj.devtools

import android.content.Context
import android.content.Intent
import com.mihaicrisan.busucluj.telemetry.Telemetry
import dev.convex.android.AuthTokenProvider
import dev.convex.android.ClientException
import dev.convex.android.ConvexClient
import dev.convex.android.MobileConvexClientInterface
import dev.convex.android.NoPointer
import dev.convex.android.QuerySubscriber
import dev.convex.android.SubscriptionHandle
import dev.convex.android.WebSocketState
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

private const val LAUNCH_EXTRA = "e2eFixtures"
private const val FIXTURE_ASSET = "backend.json"

/**
 * E2E fixture mode: a launch with the `e2eFixtures` extra answers every Convex
 * call from `e2e/fixtures/backend.json` and sends nothing to telemetry. The flag
 * holds for the process; iOS runs the same mode from the same file.
 */
object E2EFixtures {
    var isOn = false
        private set
    private var graphIsBuilt = false

    /** Reads the launch intent; call it before the app graph is first touched. */
    fun readLaunch(intent: Intent) {
        val asked = intent.getBooleanExtra(LAUNCH_EXTRA, false) || intent.getStringExtra(LAUNCH_EXTRA) == "true"
        if (isOn || !asked) return
        check(!graphIsBuilt) { "the app graph was built before the launch intent was read: this run would be on the live backend" }
        isOn = true
        Telemetry.mute()
    }

    /** The client the app runs on in fixture mode; null in a normal launch. */
    fun convexClient(context: Context): ConvexClient? {
        graphIsBuilt = true
        return if (isOn) fixtureConvexClient(context.assets.open(FIXTURE_ASSET).bufferedReader().use { it.readText() }) else null
    }
}

/** A real [ConvexClient] over the fixture file's [json], its socket reading connected. */
fun fixtureConvexClient(json: String): ConvexClient {
    val ffi = FixtureFfi(json)
    return ConvexClient("https://fixtures.invalid") { _, _, socket ->
        socket?.onStateChange(WebSocketState.CONNECTED)
        ffi
    }
}

/**
 * The Convex FFI boundary answered from a fixture file: one JSON object, each
 * key a call (`function` or `function?arg=value&arg=value`), each value the
 * answer as Convex sends it on the wire. The real client decodes on top of it.
 */
class FixtureFfi(json: String) : MobileConvexClientInterface {
    private class Fixture(val function: String, val args: Map<String, String>, val answer: String)

    private val fixtures = Json.parseToJsonElement(json).jsonObject.map { (call, answer) ->
        val args = call.substringAfter('?', "").split('&').filter { it.isNotEmpty() }
            .associate { it.substringBefore('=') to it.substringAfter('=') }
        Fixture(call.substringBefore('?'), args, answer.toString())
    }

    /** Of the fixtures whose listed args all equal the call's, the one listing the most; null when none match. */
    fun answer(function: String, args: Map<String, String>): String? {
        val call = args.mapValues { canonical(it.value) }
        return fixtures
            .filter { it.function == function && it.args.all { (name, value) -> call[name] == value } }
            .maxByOrNull { it.args.size }
            ?.answer
    }

    /** A JSON-encoded arg as a fixture key spells it: `14.0` is `14`; lists and null key nothing. */
    private fun canonical(encoded: String): String? {
        val value = Json.parseToJsonElement(encoded) as? JsonPrimitive
        return when {
            value == null || value is JsonNull -> null
            value.isString -> value.content
            else -> value.content.toBigDecimalOrNull()?.stripTrailingZeros()?.toPlainString() ?: value.content
        }
    }

    private fun missing(name: String, args: Map<String, String>) = "no fixture for $name $args"

    override suspend fun action(name: String, args: Map<String, String>): String =
        answer(name, args) ?: throw ClientException.ServerException(missing(name, args))

    override suspend fun query(name: String, args: Map<String, String>): String = action(name, args)

    override suspend fun mutation(name: String, args: Map<String, String>): String = "null"

    override suspend fun setAuth(token: String?) = Unit

    override suspend fun setAuthCallback(provider: AuthTokenProvider?) = Unit

    /** Pushes the fixture once; the subscription then stays open. */
    override suspend fun subscribe(name: String, args: Map<String, String>, subscriber: QuerySubscriber): SubscriptionHandle {
        answer(name, args)?.let(subscriber::onUpdate) ?: subscriber.onError(missing(name, args), null)
        return object : SubscriptionHandle(NoPointer) {
            override fun cancel() = Unit
        }
    }
}
