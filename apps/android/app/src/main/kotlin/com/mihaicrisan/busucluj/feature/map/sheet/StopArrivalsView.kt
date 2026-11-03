package com.mihaicrisan.busucluj.feature.map.sheet

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mihaicrisan.busucluj.live.LiveWatch
import com.mihaicrisan.busucluj.live.LiveWatchService
import com.mihaicrisan.busucluj.notifications.rememberNotificationGate
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.data.LiveStatus
import com.mihaicrisan.busucluj.data.convex.dto.StopArrival
import com.mihaicrisan.busucluj.data.model.StationLine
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
 * The lines serving a stop, soonest first: one row per line+direction
 * ([StationLineRow]), the next live bus or the next scheduled pass when none is
 * out. Subscribes for as long as it is on screen — [linesFor] is the host's
 * `TransitDataRepository::stationLines`. Tapping a live row hands its bus back so
 * the host can move to it; touching and holding it follows that bus to [stopName]
 * on the lock screen. With a [boardTitle], turning the phone sideways shows the
 * lines as a [StationBoard] under that title.
 */
@Composable
internal fun StopArrivalsView(
    stopId: Int,
    stopName: String,
    linesFor: (Int) -> Flow<List<StationLine>?>,
    onSelectArrival: (StopArrival) -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(DS.Space.l),
    boardTitle: String? = null,
    onScrolledChange: (Boolean) -> Unit = {},
) {
    // keyed on the stop alone: a host lambda that is recreated on recomposition
    // must not tear down and re-open the subscription
    val source by rememberUpdatedState(linesFor)
    // bumped by "Try again" to re-open the subscription
    var attempt by remember { mutableIntStateOf(0) }
    val lines by produceState<List<StationLine>?>(null, stopId, attempt) {
        source(stopId).collect { value = it }
    }
    val live = LocalLiveStatus.current
    val listState = rememberLazyListState()
    val haptics = LocalHapticFeedback.current
    val context = LocalContext.current
    val watching by LiveWatchService.current.collectAsStateWithLifecycle()
    val followed = (watching as? LiveWatch.Bus)?.takeIf { it.stopId == stopId }?.vehicleId
    val whenAllowed = rememberNotificationGate()
    ReportScrolled(listState, onScrolledChange)
    if (boardTitle != null) SidewaysBoard { StationBoard(boardTitle, stopId, linesFor) }
    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxWidth(),
        contentPadding = contentPadding,
    ) {
        val loaded = lines
        when {
            loaded.isNullOrEmpty() && live.isOffline -> item(key = "arrivals-offline") {
                OfflineStatus(onRetry = { attempt++ })
            }

            loaded == null -> arrivalsSkeleton()

            loaded.isEmpty() -> item(key = "arrivals-empty") {
                if (live.status == LiveStatus.ASLEEP) AsleepStatus(live.firstDeparture) else NoArrivalsStatus()
            }

            else -> {
                items(loaded, key = { it.tripId }) { line ->
                    // rows slide as lines overtake each other and fade as they come and go
                    Column(Modifier.animateItem()) {
                        StationLineRow(
                            line = line,
                            onSelect = line.arrival?.let { arrival ->
                                {
                                    haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                    onSelectArrival(arrival)
                                }
                            },
                            isFollowed = line.arrival != null && line.arrival.vehicleId == followed,
                            onToggleFollow = line.arrival?.let { arrival ->
                                {
                                    if (arrival.vehicleId == followed) {
                                        LiveWatchService.stop(context)
                                    } else {
                                        whenAllowed { LiveWatchService.start(context, arrival.followed(stopId, stopName)) }
                                    }
                                }
                            },
                        )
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

/** [StationLineRow]'s geometry in blocks, so nothing jumps when arrivals land. */
internal fun LazyListScope.arrivalsSkeleton(count: Int = 4) {
    items(count, key = { "arrival-skeleton-$it" }) { index ->
        SkeletonRow(index, Modifier.animateItem()) {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = DS.Space.card),
                    horizontalArrangement = Arrangement.spacedBy(DS.Space.card),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SkeletonLineNumber(lineNumberStyle(26.sp), capHeight = 18.dp, index = index, Modifier.width(NumberColumn))
                    SkeletonText(
                        MaterialTheme.typography.titleMedium,
                        height = 11.dp,
                        modifier = Modifier.weight(1f),
                        widthFraction = Skeleton.width(index),
                    )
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

private val NumberColumn = 52.dp

private fun StopArrival.followed(stopId: Int, stopName: String) =
    LiveWatch.Bus(stopId, stopName, vehicleId, routeShortName, routeType, headsign)

/**
 * One line+direction at a station, board-style: the coloured line number and
 * where it's headed, then on the right the next bus big in the line colour with
 * the one after small beneath, or the next scheduled pass as a grey clock time.
 * A live row ([onSelect] set) moves to its bus; touching and holding it offers
 * to follow that bus, or to stop following it, marked with a bell.
 */
@Composable
private fun StationLineRow(
    line: StationLine,
    onSelect: (() -> Unit)?,
    isFollowed: Boolean = false,
    onToggleFollow: (() -> Unit)? = null,
) {
    val color = Busu.colors.forLine(transitModeOf(line.routeType), line.routeShortName)
    val label = line.accessibilityText()
    val haptics = LocalHapticFeedback.current
    var menu by remember { mutableStateOf(false) }
    val followLabel = stringResource(if (isFollowed) R.string.live_stop_following else R.string.live_follow)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clearAndSetSemantics {
                contentDescription = label
                if (onToggleFollow != null) {
                    customActions = listOf(CustomAccessibilityAction(followLabel) { onToggleFollow(); true })
                }
            }
            .then(
                if (onSelect != null) {
                    Modifier.combinedClickable(
                        onClick = onSelect,
                        onLongClick = onToggleFollow?.let {
                            {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                menu = true
                            }
                        },
                    )
                } else {
                    Modifier
                },
            )
            .padding(vertical = DS.Space.card),
        horizontalArrangement = Arrangement.spacedBy(DS.Space.card),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LineNumber(
            shortName = line.routeShortName,
            color = color,
            size = 26.sp,
            modifier = Modifier.width(NumberColumn),
        )
        Text(
            text = line.headsign,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (isFollowed) {
            Icon(
                painter = painterResource(R.drawable.ic_sheet_bell_active),
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(16.dp),
            )
        }
        val arrival = line.arrival
        val pass = line.scheduled
        if (onToggleFollow != null) {
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(
                    text = { Text(followLabel) },
                    onClick = {
                        menu = false
                        onToggleFollow()
                    },
                    leadingIcon = {
                        Icon(
                            painter = painterResource(if (isFollowed) R.drawable.ic_sheet_bell_active else R.drawable.ic_sheet_bell),
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                    },
                )
            }
        }
        when {
            arrival != null -> Column(horizontalAlignment = Alignment.End) {
                RollingText(shortMinutes(arrival.etaMinutes)) {
                    Text(text = it, color = color, style = lineNumberStyle(20.sp))
                }
                line.following?.let { following ->
                    RollingText(shortMinutes(following.etaMinutes)) {
                        Text(
                            text = it,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
                        )
                    }
                }
            }

            pass != null -> Text(
                text = pass.time,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun StationLine.accessibilityText(): String {
    val arrival = arrival
        ?: return stringResource(R.string.sheet_line_scheduled_description, routeShortName, headsign, scheduled?.time.orEmpty())
    val next = stringResource(R.string.sheet_arrival_content_description, routeShortName, headsign, spokenMinutes(arrival.etaMinutes))
    val following = following ?: return next
    return next + ", " + stringResource(R.string.sheet_line_then, spokenMinutes(following.etaMinutes))
}

@Composable
private fun spokenMinutes(minutes: Int): String = if (minutes <= 0) {
    stringResource(R.string.sheet_arriving_now)
} else {
    pluralStringResource(R.plurals.sheet_minutes_accessibility, minutes, minutes)
}

@PreviewLightDark
@Composable
private fun StopArrivalsPreview() {
    BusuTheme {
        StopArrivalsView(
            stopId = 1,
            stopName = "Piața Mihai Viteazu",
            linesFor = { previewLinesFlow },
            onSelectArrival = {},
            modifier = Modifier.background(Busu.colors.screen),
        )
    }
}
