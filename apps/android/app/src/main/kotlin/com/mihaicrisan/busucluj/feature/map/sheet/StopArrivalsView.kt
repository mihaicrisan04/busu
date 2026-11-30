package com.mihaicrisan.busucluj.feature.map.sheet

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import com.mihaicrisan.busucluj.design.RollingNumber
import com.mihaicrisan.busucluj.design.RollingText
import com.mihaicrisan.busucluj.design.transitMode
import com.mihaicrisan.busucluj.live.LiveWatch
import com.mihaicrisan.busucluj.live.rememberLiveWatchToggle
import com.mihaicrisan.busucluj.feature.plus.PlusTag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewLightDark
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
import com.mihaicrisan.busucluj.design.ListDivider
import com.mihaicrisan.busucluj.design.Skeleton
import com.mihaicrisan.busucluj.design.SkeletonLineNumber
import com.mihaicrisan.busucluj.design.SkeletonRow
import com.mihaicrisan.busucluj.design.SkeletonText
import com.mihaicrisan.busucluj.design.lineNumberStyle
import com.mihaicrisan.busucluj.feature.status.AsleepStatus
import com.mihaicrisan.busucluj.data.LocalLiveStatus
import com.mihaicrisan.busucluj.feature.status.NoArrivalsStatus
import com.mihaicrisan.busucluj.feature.status.OfflineStatus
import com.mihaicrisan.busucluj.station.StationTimes
import com.mihaicrisan.busucluj.station.laterTimes
import com.mihaicrisan.busucluj.station.spokenTime
import com.mihaicrisan.busucluj.station.stationTime
import com.mihaicrisan.busucluj.station.spokenLater

/**
 * The lines serving a stop, one row per line+direction ([StationLineRow]):
 * starred lines first, then the ones with a live bus, then the timetable's, each
 * with its next live bus or its next scheduled pass when none is out; [lines]
 * null while they load. Tapping a live row hands its bus back so
 * the host can move to it; touching and holding it follows that bus to [stopName]
 * on the lock screen. With a [boardTitle], turning the phone sideways shows the
 * lines as a [StationBoard] under that title.
 */
@Composable
internal fun StopArrivalsView(
    stopId: Int,
    stopName: String,
    lines: List<StationLine>?,
    onSelectArrival: (StopArrival) -> Unit,
    /** "Try again" while offline with nothing to show. */
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(DS.Space.l),
    boardTitle: String? = null,
    onScrolledChange: (Boolean) -> Unit = {},
) {
    val live = LocalLiveStatus.current
    val listState = rememberLazyListState()
    val atTop by remember { derivedStateOf { listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0 } }
    // a list keeps its first row in view, so a line landing above it (a starred
    // one whose timetable came after the live rows) would open out of sight;
    // asked before the next layout anchors on the old row
    val firstLine = lines?.firstOrNull()?.tripId
    SideEffect { if (firstLine != null && atTop && !listState.isScrollInProgress) listState.requestScrollToItem(0) }
    val haptics = LocalHapticFeedback.current
    val watches = rememberLiveWatchToggle()
    ReportScrolled(listState, onScrolledChange)
    if (boardTitle != null) SidewaysBoard { StationBoard(boardTitle, lines.orEmpty()) }
    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxWidth(),
        contentPadding = contentPadding,
    ) {
        val loaded = lines
        when {
            loaded.isNullOrEmpty() && live.isOffline -> item(key = "arrivals-offline") {
                OfflineStatus(onRetry = onRetry)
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
                            onSelect = { arrival ->
                                haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                onSelectArrival(arrival)
                            },
                            isFollowed = line.arrival?.let { watches.isOn(it.followed(stopId, stopName)) } == true,
                            followNeedsPlus = line.arrival?.let { watches.needsPlus(it.followed(stopId, stopName)) } == true,
                            onToggleFollow = { watches.toggle(it.followed(stopId, stopName)) },
                        )
                        ListDivider()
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

/** [StationLineRow]'s geometry in blocks, so nothing jumps when arrivals land.
 *  They don't fade in: the station's sheet rising is their entrance. */
internal fun LazyListScope.arrivalsSkeleton(count: Int = 4) {
    items(count, key = { "arrival-skeleton-$it" }) { index ->
        SkeletonRow(index, Modifier.animateItem(), fadesIn = false) {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = RowPadding),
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
                    Column(horizontalAlignment = Alignment.End) {
                        SkeletonText(
                            nextStyle(scheduled = false),
                            height = 15.dp,
                            width = if (index % 3 == 1) 34.dp else 46.dp,
                            shape = RoundedCornerShape(5.dp),
                        )
                        SkeletonText(laterStyle(), height = 8.dp, width = 64.dp)
                    }
                }
                ListDivider()
            }
        }
    }
}

private val NumberColumn = 52.dp
private val RowPadding = DS.Space.s

/** How a line with nothing but its timetable fades its number and next time. */
private const val SCHEDULED_ALPHA = 0.5f

@Composable
private fun nextStyle(scheduled: Boolean): TextStyle =
    lineNumberStyle(22.sp).copy(fontWeight = if (scheduled) FontWeight.Bold else FontWeight.ExtraBold, fontFeatureSettings = "tnum")

@Composable
private fun unitStyle(): TextStyle = lineNumberStyle(15.sp).copy(fontWeight = FontWeight.Bold)

@Composable
private fun laterStyle(): TextStyle =
    MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum")

private fun StopArrival.followed(stopId: Int, stopName: String) =
    LiveWatch.Bus(stopId, stopName, vehicleId, routeShortName, routeType, headsign)

/**
 * One line+direction at a station, board-style: the coloured line number and
 * where it's headed, then on the right [StationTimesColumn]. A line with nothing
 * but its timetable keeps the shape, its number and time paler.
 * A live row moves to its bus; touching and holding it offers to follow that
 * bus, or to stop following it, marked with a bell.
 */
@Composable
private fun StationLineRow(
    line: StationLine,
    onSelect: (StopArrival) -> Unit,
    isFollowed: Boolean,
    followNeedsPlus: Boolean,
    onToggleFollow: (StopArrival) -> Unit,
    interactive: Boolean = true,
) {
    val color = Busu.colors.forLine(transitMode(line.routeType), line.routeShortName)
    val label = line.accessibilityText()
    val haptics = LocalHapticFeedback.current
    var menu by remember { mutableStateOf(false) }
    val followLabel = stringResource(if (isFollowed) R.string.live_stop_following else R.string.live_follow)
    val arrival = line.arrival
    val touchable = arrival.takeIf { interactive }
    Box {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clearAndSetSemantics {
                    contentDescription = label
                    if (touchable != null) {
                        customActions = listOf(CustomAccessibilityAction(followLabel) { onToggleFollow(touchable); true })
                    }
                }
                .then(
                    if (touchable != null) {
                        Modifier.combinedClickable(
                            onClick = { onSelect(touchable) },
                            onLongClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                menu = true
                            },
                        )
                    } else {
                        Modifier
                    },
                )
                .padding(vertical = RowPadding),
            horizontalArrangement = Arrangement.spacedBy(DS.Space.card),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val tint = if (arrival == null) color.copy(alpha = SCHEDULED_ALPHA) else color
            LineNumber(
                shortName = line.routeShortName,
                color = tint,
                size = 26.sp,
                modifier = Modifier.width(NumberColumn),
            )
            Text(
                text = line.headsign,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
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
            StationTimesColumn(time = line.time, later = line.later, color = tint)
        }
        if (touchable != null) {
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(
                    text = { Text(followLabel) },
                    onClick = {
                        menu = false
                        onToggleFollow(touchable)
                    },
                    leadingIcon = {
                        Icon(
                            painter = painterResource(if (isFollowed) R.drawable.ic_sheet_bell_active else R.drawable.ic_sheet_bell),
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                    },
                    trailingIcon = if (followNeedsPlus) {
                        { PlusTag() }
                    } else {
                        null
                    },
                )
            }
        }
    }
}

/** One station row with sample data: the real row, no taps, no long-press, hidden from TalkBack. */
@Composable
internal fun StationLineRowSample(line: StationLine) {
    Box(Modifier.clearAndSetSemantics {}) {
        StationLineRow(
            line,
            onSelect = {},
            isFollowed = false,
            followNeedsPlus = false,
            onToggleFollow = {},
            interactive = false,
        )
    }
}

/**
 * A row's times: the next bus big in the line colour ("5 min" with a small unit,
 * "now", "~22:58"), over the two buses after it small and grey as clock times
 * ("~9:49 · 9:56"). The second line always holds its height, so a row doesn't
 * jump when its later buses come or go. Twin of iOS `StationTimesColumn`.
 */
@Composable
private fun StationTimesColumn(time: StationTimes.Time, later: List<StationTimes.Later>, color: Color) {
    val resources = LocalResources.current
    val scheduled = time is StationTimes.Time.Scheduled
    Column(horizontalAlignment = Alignment.End) {
        if (time is StationTimes.Time.Minutes && time.minutes > 0) {
            // one text, so the unit sits on the number's baseline: aligning two texts
            // by baseline breaks while the number rolls
            val unit = stringResource(R.string.sheet_minutes_unit_short)
            val unitSpan = unitStyle().toSpanStyle()
            RollingNumber(time.minutes) { minutes ->
                Text(
                    text = buildAnnotatedString {
                        append("$minutes\u2009")
                        withStyle(unitSpan) { append(unit) }
                    },
                    color = color,
                    style = nextStyle(scheduled),
                    maxLines = 1,
                )
            }
        } else {
            RollingText(resources.stationTime(time)) {
                Text(text = it, color = color, style = nextStyle(scheduled), maxLines = 1)
            }
        }
        RollingText(resources.laterTimes(later).ifEmpty { " " }) {
            Text(
                text = it,
                style = laterStyle(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun StationLine.accessibilityText(): String {
    val resources = LocalResources.current
    val next = if (arrival == null) {
        stringResource(
            if (time.isApproximate) R.string.sheet_line_scheduled_approximate_description else R.string.sheet_line_scheduled_description,
            routeShortName,
            headsign,
            StationTimes.clockTime(time.at),
        )
    } else {
        stringResource(R.string.sheet_arrival_content_description, routeShortName, headsign, resources.spokenTime(time))
    }
    if (later.isEmpty()) return next
    return next + ", " + stringResource(R.string.sheet_line_then, later.joinToString(", ") { resources.spokenLater(it) })
}

@PreviewLightDark
@Composable
private fun StopArrivalsPreview() {
    BusuTheme {
        StopArrivalsView(
            stopId = 1,
            stopName = "Piața Mihai Viteazu",
            lines = previewLines,
            onSelectArrival = {},
            onRetry = {},
            modifier = Modifier.background(Busu.colors.screen),
        )
    }
}
