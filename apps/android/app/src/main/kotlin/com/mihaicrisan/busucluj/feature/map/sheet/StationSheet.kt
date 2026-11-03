package com.mihaicrisan.busucluj.feature.map.sheet

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.mihaicrisan.busucluj.data.convex.dto.StopArrival
import com.mihaicrisan.busucluj.data.model.StationLine
import com.mihaicrisan.busucluj.design.Busu
import com.mihaicrisan.busucluj.design.BusuTheme
import com.mihaicrisan.busucluj.telemetry.AnalyticsEvent
import com.mihaicrisan.busucluj.telemetry.Telemetry
import kotlinx.coroutines.flow.Flow

/**
 * A station's live arrivals, raised by tapping a stop pin on the map.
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
    onArrivalPicked: (StopArrival) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var scrolled by remember(stopId) { mutableStateOf(false) }
    LaunchedEffect(stopId) { Telemetry.track(AnalyticsEvent.StopViewed(AnalyticsEvent.StopViewOrigin.MapStation)) }
    Column(modifier = modifier.fillMaxSize()) {
        SheetHeader(scrolled = scrolled, onClose = onClose) {
            SheetTitle(stationName, Modifier.weight(1f))
        }
        StopArrivalsView(
            stopId = stopId,
            linesFor = linesFor,
            onSelectArrival = onArrivalPicked,
            contentPadding = sheetContentPadding(),
            boardTitle = stationName,
            onScrolledChange = { scrolled = it },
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
            onArrivalPicked = {},
            onClose = {},
            modifier = Modifier.background(Busu.colors.screen),
        )
    }
}
