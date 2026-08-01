package com.mihaicrisan.busucluj.feature.map.sheet

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.data.convex.dto.StopArrival
import com.mihaicrisan.busucluj.design.Busu
import com.mihaicrisan.busucluj.design.BusuTheme
import com.mihaicrisan.busucluj.design.DS
import com.mihaicrisan.busucluj.design.LineNumber
import com.mihaicrisan.busucluj.design.Nunito
import kotlinx.coroutines.flow.Flow

/**
 * Live, ETA-ordered list of the buses approaching a stop. Subscribes for as long as
 * it is on screen — [arrivalsFor] is the host's `TransitDataRepository::stopArrivals`.
 * Tapping a row hands the arrival back so the host can move to that actual bus.
 */
@Composable
internal fun StopArrivalsView(
    stopId: Int,
    arrivalsFor: (Int) -> Flow<List<StopArrival>>,
    onSelectArrival: (StopArrival) -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(DS.Space.l),
) {
    // keyed on the stop alone: a host lambda that is recreated on recomposition
    // must not tear down and re-open the subscription
    val source by rememberUpdatedState(arrivalsFor)
    val arrivals by produceState<List<StopArrival>?>(null, stopId) {
        source(stopId).collect { value = it }
    }
    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(DS.Space.m),
    ) {
        val loaded = arrivals
        when {
            loaded == null -> item(key = "arrivals-loading") {
                Box(Modifier.fillMaxWidth().padding(top = DS.Space.xl), Alignment.Center) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            }

            loaded.isEmpty() -> item(key = "arrivals-empty") { NoArrivals() }

            else -> {
                items(loaded, key = { it.vehicleId }) { arrival ->
                    ArrivalRow(arrival) { onSelectArrival(arrival) }
                }
                item(key = "arrivals-note") {
                    Text(
                        text = stringResource(R.string.sheet_estimates_note),
                        modifier = Modifier.fillMaxWidth().padding(top = DS.Space.xs),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

@Composable
private fun NoArrivals() {
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = DS.Space.xl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(DS.Space.s),
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_mode_bus),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
            modifier = Modifier.size(28.dp),
        )
        Text(
            text = stringResource(R.string.sheet_no_buses),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** One approaching bus — line number, destination + stops away, ETA in the line's colour. */
@Composable
private fun ArrivalRow(arrival: StopArrival, onClick: () -> Unit) {
    val color = Busu.colors.forMode(transitModeOf(arrival.routeType))
    val etaLabel = if (arrival.etaMinutes <= 0) {
        stringResource(R.string.sheet_arriving_now)
    } else {
        pluralStringResource(
            R.plurals.sheet_minutes_accessibility,
            arrival.etaMinutes,
            arrival.etaMinutes,
        )
    }
    val label = stringResource(
        R.string.sheet_arrival_content_description,
        arrival.routeShortName,
        arrival.headsign,
        etaLabel,
    )
    val shape = RoundedCornerShape(DS.Radii.card)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clearAndSetSemantics { contentDescription = label }
            .clip(shape)
            .clickable(onClick = onClick)
            .background(Busu.colors.cardInterior, shape)
            .border(1.dp, Busu.colors.cardBorder, shape)
            .padding(horizontal = DS.Space.card, vertical = DS.Space.m),
        horizontalArrangement = Arrangement.spacedBy(DS.Space.card),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LineNumber(
            shortName = arrival.routeShortName,
            color = color,
            size = 26.sp,
            modifier = Modifier.width(52.dp),
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = arrival.headsign,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = if (arrival.stopsAway == 0) {
                    stringResource(R.string.sheet_at_the_stop)
                } else {
                    pluralStringResource(
                        R.plurals.sheet_stops_away,
                        arrival.stopsAway,
                        arrival.stopsAway,
                    )
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        ArrivalEta(minutes = arrival.etaMinutes, color = color)
    }
}

@Composable
private fun ArrivalEta(minutes: Int, color: Color) {
    if (minutes <= 0) {
        Text(
            text = stringResource(R.string.sheet_now),
            color = color,
            fontFamily = Nunito,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 17.sp,
        )
        return
    }
    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        RollingNumber(minutes) {
            Text(
                text = it.toString(),
                color = color,
                fontFamily = Nunito,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 22.sp,
            )
        }
        Text(
            text = stringResource(R.string.sheet_min_unit),
            modifier = Modifier.padding(bottom = 2.dp),
            color = color,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@PreviewLightDark
@Composable
private fun StopArrivalsPreview() {
    BusuTheme {
        StopArrivalsView(
            stopId = 1,
            arrivalsFor = { previewArrivalsFlow },
            onSelectArrival = {},
            modifier = Modifier.background(Busu.colors.screen),
        )
    }
}
