package com.mihaicrisan.busucluj.station

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.LifecycleStartEffect
import com.mihaicrisan.busucluj.data.model.StationLine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlin.time.Duration

/**
 * The live lines of a list's stations (Schedules' starred ones, Search's
 * nearby, starred and first matches), held by the screen's view model rather
 * than its rows: a lazy row scrolling in and out would otherwise drop its
 * buses and open and close its station's subscription every time. A change to
 * the list starts and stops only the stations that came and went. One
 * [FollowStations] per feed, with every station the screen shows live, as a
 * second one would replace the first's list. Call it from the main thread.
 * Twin of iOS `LiveStationsFeed`.
 */
class LiveStationsFeed(
    private val scope: CoroutineScope,
    private val source: (stopId: Int) -> Flow<List<StationLine>?>,
) {
    private val lines = mutableMapOf<Int, MutableStateFlow<List<StationLine>?>>()
    private val subscriptions = mutableMapOf<Int, Job>()

    /** Stations that left the list: their rows keep the buses while they fade out. */
    private val stale = mutableSetOf<Int>()

    /** The station's lines, null until they load; it fills once followed. The same flow on every call. */
    fun flow(stopId: Int): StateFlow<List<StationLine>?> = state(stopId)

    /**
     * Subscribes the stations new to the list [delay] from now, so ones typed
     * past never do, and drops the ones no longer in it.
     */
    fun follow(stopIds: Collection<Int>, delay: Duration = Duration.ZERO) {
        val wanted = stopIds.toSet()
        (subscriptions.keys - wanted).forEach { subscriptions.remove(it)?.cancel() }
        stale += lines.keys - wanted
        (wanted - subscriptions.keys).forEach { stopId ->
            val state = state(stopId)
            // a station that comes back to the list loads afresh instead of showing old buses
            if (stale.remove(stopId)) state.value = null
            subscriptions[stopId] = scope.launch {
                delay(delay)
                source(stopId).collect { if (it != null || state.value == null) state.value = it }
            }
        }
    }

    /** Off screen: every subscription ends, the buses stay for coming back. */
    fun stop() {
        subscriptions.values.forEach(Job::cancel)
        subscriptions.clear()
    }

    private fun state(stopId: Int) = lines.getOrPut(stopId) { MutableStateFlow(null) }
}

/**
 * Keeps [feed] following [stopIds] while this screen is on screen and the app
 * in the foreground. A hidden screen's list still changes (a station starred
 * on the map): it follows that once it's back.
 */
@Composable
fun FollowStations(feed: LiveStationsFeed, stopIds: List<Int>, delay: Duration = Duration.ZERO) {
    var onScreen by remember { mutableStateOf(false) }
    LifecycleStartEffect(feed) {
        onScreen = true
        onStopOrDispose {
            onScreen = false
            feed.stop()
        }
    }
    LaunchedEffect(feed, onScreen, stopIds, delay) {
        if (onScreen) feed.follow(stopIds, delay)
    }
}
