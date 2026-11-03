package com.mihaicrisan.busucluj.feature.map.sheet

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mihaicrisan.busucluj.R
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.mihaicrisan.busucluj.data.convex.dto.StopArrival
import com.mihaicrisan.busucluj.data.model.StationLine
import com.mihaicrisan.busucluj.design.Busu
import com.mihaicrisan.busucluj.design.BusuTheme
import com.mihaicrisan.busucluj.design.CircleButton
import com.mihaicrisan.busucluj.design.FavoriteStarButton
import com.mihaicrisan.busucluj.live.LiveWatch
import com.mihaicrisan.busucluj.live.LiveWatchService
import com.mihaicrisan.busucluj.notifications.rememberNotificationGate
import com.mihaicrisan.busucluj.telemetry.AnalyticsEvent
import com.mihaicrisan.busucluj.telemetry.Telemetry
import kotlinx.coroutines.flow.Flow

/**
 * A station's lines, raised by tapping a stop pin on the map, a starred station
 * or a station search result. The header carries the station's star and the
 * bell that keeps it live on the lock screen.
 *
 * Picking an arrival only reports it — the host must stash it (iOS calls this
 * `pendingArrival`) and select the vehicle *after* this sheet has finished
 * dismissing, otherwise the route sheet and this one fight over the presentation.
 * The host resolves `arrival.vehicleId` against the live vehicles and falls back to
 * `arrival.routeId` when that bus has just vanished from the feed.
 */
@Composable
fun StationSheet(
    stationName: String,
    stopId: Int,
    linesFor: (Int) -> Flow<List<StationLine>?>,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    onArrivalPicked: (StopArrival) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    origin: AnalyticsEvent.StopViewOrigin = AnalyticsEvent.StopViewOrigin.MapStation,
) {
    var scrolled by remember(stopId) { mutableStateOf(false) }
    LaunchedEffect(stopId) { Telemetry.track(AnalyticsEvent.StopViewed(origin)) }
    Column(modifier = modifier.fillMaxSize()) {
        SheetHeader(
            scrolled = scrolled,
            onClose = onClose,
            actions = {
                WatchStationButton(
                    stopId = stopId,
                    stationName = stationName,
                    modifier = Modifier.align(Alignment.Top),
                )
                FavoriteStarButton(
                    isFavorite = isFavorite,
                    outline = MaterialTheme.colorScheme.onSurfaceVariant,
                    onToggle = onToggleFavorite,
                    modifier = Modifier.align(Alignment.Top),
                )
            },
        ) {
            SheetTitle(stationName, Modifier.weight(1f))
        }
        StopArrivalsView(
            stopId = stopId,
            stopName = stationName,
            linesFor = linesFor,
            onSelectArrival = onArrivalPicked,
            contentPadding = sheetContentPadding(),
            boardTitle = stationName,
            onScrolledChange = { scrolled = it },
        )
    }
}

/** Starts watching this station on the lock screen, or stops whatever is watched here. */
@Composable
private fun WatchStationButton(stopId: Int, stationName: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val watching by LiveWatchService.current.collectAsStateWithLifecycle()
    val active = watching?.stopId == stopId
    val whenAllowed = rememberNotificationGate()
    CircleButton(
        onClick = {
            if (active) {
                LiveWatchService.stop(context)
            } else {
                whenAllowed { LiveWatchService.start(context, LiveWatch.Station(stopId, stationName)) }
            }
        },
        contentDescription = stringResource(if (active) R.string.live_stop_watching else R.string.live_watch_station),
        contentColor = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    ) {
        Icon(
            painter = painterResource(if (active) R.drawable.ic_sheet_bell_active else R.drawable.ic_sheet_bell),
            contentDescription = null,
            modifier = Modifier.size(20.dp),
        )
    }
}

@PreviewLightDark
@Composable
private fun StationSheetPreview() {
    BusuTheme {
        StationSheet(
            stationName = "Piața Mihai Viteazu",
            stopId = 1,
            linesFor = { previewLinesFlow },
            isFavorite = true,
            onToggleFavorite = {},
            onArrivalPicked = {},
            onClose = {},
            modifier = Modifier.background(Busu.colors.screen),
        )
    }
}
