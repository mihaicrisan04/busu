package com.mihaicrisan.busucluj.feature.map.sheet

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.data.convex.dto.StopArrival
import com.mihaicrisan.busucluj.design.Busu
import com.mihaicrisan.busucluj.design.BusuTheme
import com.mihaicrisan.busucluj.design.DS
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
    arrivalsFor: (Int) -> Flow<List<StopArrival>>,
    onArrivalPicked: (StopArrival) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = DS.Space.l, end = DS.Space.m, top = DS.Space.s),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DS.Space.s),
        ) {
            Text(
                text = stationName,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            IconButton(onClick = onClose) {
                Icon(
                    painter = painterResource(R.drawable.ic_sheet_close),
                    contentDescription = stringResource(R.string.sheet_close),
                )
            }
        }
        StopArrivalsView(
            stopId = stopId,
            arrivalsFor = arrivalsFor,
            onSelectArrival = onArrivalPicked,
            contentPadding = sheetContentPadding(),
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
            arrivalsFor = { previewArrivalsFlow },
            onArrivalPicked = {},
            onClose = {},
            modifier = Modifier.background(Busu.colors.screen),
        )
    }
}
