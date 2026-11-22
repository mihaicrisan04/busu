package com.mihaicrisan.busucluj.feature.map.sheet

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.data.LiveStatus
import com.mihaicrisan.busucluj.data.convex.dto.StopArrival
import com.mihaicrisan.busucluj.design.Busu
import com.mihaicrisan.busucluj.design.BusuTheme
import com.mihaicrisan.busucluj.design.DS
import com.mihaicrisan.busucluj.design.LineNumber
import com.mihaicrisan.busucluj.design.Skeleton
import com.mihaicrisan.busucluj.design.SkeletonLineNumber
import com.mihaicrisan.busucluj.design.SkeletonRow
import com.mihaicrisan.busucluj.design.SkeletonText
import com.mihaicrisan.busucluj.design.lineNumberStyle
import com.mihaicrisan.busucluj.feature.status.AsleepStatus
import com.mihaicrisan.busucluj.feature.status.LocalLiveStatus
import com.mihaicrisan.busucluj.feature.status.NoArrivalsStatus
import com.mihaicrisan.busucluj.feature.status.OfflineStatus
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
    onScrolledChange: (Boolean) -> Unit = {},
) {
    // keyed on the stop alone: a host lambda that is recreated on recomposition
    // must not tear down and re-open the subscription
    val source by rememberUpdatedState(arrivalsFor)
    // bumped by "Try again" to re-open the subscription
    var attempt by remember { mutableIntStateOf(0) }
    val arrivals by produceState<List<StopArrival>?>(null, stopId, attempt) {
        source(stopId).collect { value = it }
    }
    val live = LocalLiveStatus.current
    val listState = rememberLazyListState()
    val haptics = LocalHapticFeedback.current
    ReportScrolled(listState, onScrolledChange)
    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxWidth(),
        contentPadding = contentPadding,
    ) {
        val loaded = arrivals
        when {
            loaded.isNullOrEmpty() && live.isOffline -> item(key = "arrivals-offline") {
                OfflineStatus(onRetry = { attempt++ })
            }

            loaded == null -> arrivalsSkeleton()

            loaded.isEmpty() -> item(key = "arrivals-empty") {
                if (live.status == LiveStatus.ASLEEP) AsleepStatus(live.firstDeparture) else NoArrivalsStatus()
            }

            else -> {
                items(loaded, key = { it.vehicleId }) { arrival ->
                    // rows slide as buses overtake each other and fade as they come and go
                    Column(Modifier.animateItem()) {
                        ArrivalRow(arrival) {
                            haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            onSelectArrival(arrival)
                        }
                        HorizontalDivider(thickness = Dp.Hairline, color = MaterialTheme.colorScheme.outline)
                    }
                }
                item(key = "arrivals-note") {
                    Text(
                        text = stringResource(R.string.sheet_estimates_note),
                        modifier = Modifier.fillMaxWidth().padding(top = DS.Space.m),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

/** [ArrivalRow]'s geometry in blocks, so nothing jumps when arrivals land. */
internal fun LazyListScope.arrivalsSkeleton(count: Int = 4) {
    items(count, key = { "arrival-skeleton-$it" }) { index ->
        SkeletonRow(index, Modifier.animateItem()) {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = DS.Space.card),
                    horizontalArrangement = Arrangement.spacedBy(DS.Space.card),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SkeletonLineNumber(lineNumberStyle(26.sp), capHeight = 18.dp, index = index, Modifier.width(52.dp))
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        SkeletonText(
                            MaterialTheme.typography.titleMedium,
                            height = 11.dp,
                            widthFraction = Skeleton.width(index),
                        )
                        SkeletonText(
                            MaterialTheme.typography.bodyMedium,
                            height = 10.dp,
                            widthFraction = Skeleton.width(index, line = 1) * 0.5f,
                        )
                    }
                    SkeletonText(
                        lineNumberStyle(20.sp),
                        height = 14.dp,
                        width = if (index % 3 == 1) 30.dp else 40.dp,
                        shape = RoundedCornerShape(5.dp),
                    )
                }
                HorizontalDivider(thickness = Dp.Hairline, color = MaterialTheme.colorScheme.outline)
            }
        }
    }
}

/** One approaching bus — line number, destination + stops away, ETA in the line's colour. */
@Composable
private fun ArrivalRow(arrival: StopArrival, onClick: () -> Unit) {
    val color = Busu.colors.forLine(transitModeOf(arrival.routeType), arrival.routeShortName)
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
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clearAndSetSemantics { contentDescription = label }
            .clickable(onClick = onClick)
            .padding(vertical = DS.Space.card),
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
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        ArrivalEta(minutes = arrival.etaMinutes, color = color)
    }
}

@Composable
private fun ArrivalEta(minutes: Int, color: Color) {
    RollingText(shortMinutes(minutes)) {
        Text(text = it, color = color, style = lineNumberStyle(20.sp))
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
