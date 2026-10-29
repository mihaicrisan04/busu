package com.mihaicrisan.busucluj.feature.status

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mihaicrisan.busucluj.data.LiveStatus
import com.mihaicrisan.busucluj.data.TransitDataRepository
import com.mihaicrisan.busucluj.devtools.DebugOverrides
import kotlinx.coroutines.delay

/** Re-resolve this often so the loading grace and service hours lapse without a vehicle tick. */
private const val STATUS_REFRESH_MS = 15_000L

/** The app-wide live status — the map pill and every list's empty state read it. */
@Immutable
data class LiveStatusState(
    val status: LiveStatus = LiveStatus.RUNNING,
    /** "HH:MM" of the next service morning's first bus, while [LiveStatus.ASLEEP]. */
    val firstDeparture: String? = null,
) {
    val isOffline: Boolean get() = status == LiveStatus.OFFLINE
}

val LocalLiveStatus = compositionLocalOf { LiveStatusState() }

@Composable
fun rememberLiveStatus(repository: TransitDataRepository): LiveStatusState {
    val offline by repository.isOffline.collectAsStateWithLifecycle()
    val vehicles by repository.vehicles.collectAsStateWithLifecycle()
    val firstTick by repository.firstVehicleTickAt.collectAsStateWithLifecycle()
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            delay(STATUS_REFRESH_MS)
            value = System.currentTimeMillis()
        }
    }
    val override by DebugOverrides.state.collectAsStateWithLifecycle()
    val status = override.forcedStatus ?: LiveStatus.resolve(offline, vehicles.isNotEmpty(), firstTick, now)
    // a recovery asks again while asleep, in case the first lookup failed
    val recoveryToken by repository.recoveryToken.collectAsStateWithLifecycle()
    val firstDeparture by produceState<String?>(null, status == LiveStatus.ASLEEP, recoveryToken) {
        if (status == LiveStatus.ASLEEP) value = repository.firstMorningDeparture()?.text
    }
    return LiveStatusState(status, firstDeparture)
}
