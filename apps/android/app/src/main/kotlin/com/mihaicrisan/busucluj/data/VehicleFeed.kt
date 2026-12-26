package com.mihaicrisan.busucluj.data

import android.content.SharedPreferences
import androidx.core.content.edit
import com.mihaicrisan.busucluj.data.convex.ConvexService
import com.mihaicrisan.busucluj.data.convex.dto.LiveFleet
import com.mihaicrisan.busucluj.data.convex.dto.Vehicle
import com.mihaicrisan.busucluj.data.convex.isDroppedChannel
import dev.convex.android.ClientException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.transformWhile

private const val FLEET_SEEN_KEY = "liveFleetSeen"

/**
 * The map's buses, from queries:liveFleet once this phone has seen the backend answer it
 * and from queries:liveVehicles until then. Trying the newer query first would hold up the
 * first buses on a backend older than the app: its refusal takes a round trip, and the
 * second try then waits behind whatever else the launch downloads.
 */
class VehicleFeed(private val convex: ConvexService, private val prefs: SharedPreferences) {
    private var fleetSeen: Boolean
        get() = prefs.getBoolean(FLEET_SEEN_KEY, false)
        set(value) = prefs.edit { putBoolean(FLEET_SEEN_KEY, value) }

    /** Any failure of the newer query but a dropped connection is passed on, then the older
     *  one takes over at once, and the next launch starts there. */
    fun updates(): Flow<Result<List<Vehicle>>> = flow {
        if (fleetSeen) {
            emitAll(
                fleet().transformWhile { result ->
                    emit(result)
                    result.isSuccess
                },
            )
            fleetSeen = false
        }
        emitAll(convex.liveVehicles())
    }

    /** Asks the newer query once, for the next start. Call it when the first buses are in,
     *  so it never competes with them. */
    suspend fun learn() {
        if (fleetSeen) return
        val answer = fleet().catch { /* dropped: the next launch asks again */ }.firstOrNull()
        if (answer?.isSuccess == true) fleetSeen = true
    }

    /** Throws when the connection is what failed; an answer that can't be read is a failed result. */
    private fun fleet(): Flow<Result<List<Vehicle>>> = convex.liveFleet()
        .map { it.map(LiveFleet::toVehicles) }
        // the SDK throws a plain ClientException when it can't set a subscription up
        .catch { e -> if (e is ClientException || e.isDroppedChannel) throw e else emit(Result.failure(e)) }
}
