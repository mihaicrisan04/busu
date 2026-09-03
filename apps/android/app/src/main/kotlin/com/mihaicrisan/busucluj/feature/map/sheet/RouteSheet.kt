package com.mihaicrisan.busucluj.feature.map.sheet

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.data.convex.dto.ConnectingRoute
import com.mihaicrisan.busucluj.data.convex.dto.PlainSchedule
import com.mihaicrisan.busucluj.data.convex.dto.PlainStopWithTime
import com.mihaicrisan.busucluj.data.convex.dto.RouteBundle
import com.mihaicrisan.busucluj.data.convex.dto.StopArrival
import com.mihaicrisan.busucluj.data.convex.dto.Vehicle
import com.mihaicrisan.busucluj.data.convex.dto.nearestIndex
import com.mihaicrisan.busucluj.data.local.LocalRoute
import com.mihaicrisan.busucluj.data.model.ServiceDay
import com.mihaicrisan.busucluj.design.Busu
import com.mihaicrisan.busucluj.design.BusuTheme
import com.mihaicrisan.busucluj.design.DS
import com.mihaicrisan.busucluj.design.LineNumber
import com.mihaicrisan.busucluj.design.TransitMode
import kotlinx.coroutines.flow.Flow
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Where the route detail was opened from — it decides the section order. From the
 * map we lead with the stops (you tapped a moving bus and want to track it); from
 * the schedules tab we lead with the timetable (you came to read it).
 */
enum class RoutePresentation { Map, Schedules }

/** The line the sheet is showing — identity plus what it takes to colour it. */
@Immutable
data class RouteSheetSelection(
    val routeId: Int,
    val shortName: String,
    val routeType: Int,
)

private const val HeadsignLimit = 16

private typealias LazyListScopeBlock = LazyListScope.() -> Unit

/**
 * The shared line detail — raised by a bus tap on the map and by a route tap in the
 * schedules tab. Shows one direction at a time; a route view (no live bus) gets a
 * direction menu on the title. Tapping a stop swaps the content for that stop's
 * arrivals in place rather than pushing a screen, and reports the stop through
 * [onFocusStop] so the host can centre the map and light up its pin.
 */
@Composable
fun RouteSheet(
    selection: RouteSheetSelection,
    presentation: RoutePresentation,
    bundle: RouteBundle?,
    route: LocalRoute?,
    vehicle: Vehicle?,
    directionStops: Map<Int, List<PlainStopWithTime>>,
    stopRoutes: Map<Int, List<ConnectingRoute>>,
    schedule: List<PlainSchedule>,
    isLoading: Boolean,
    isFavorite: Boolean,
    initialDirection: Int,
    arrivalsFor: (Int) -> Flow<List<StopArrival>>,
    onToggleFavorite: () -> Unit,
    onClose: () -> Unit,
    onSelectConnectingRoute: (Int) -> Unit,
    onFocusStop: (PlainStopWithTime?) -> Unit,
    onSelectArrival: (StopArrival) -> Unit,
    onDirectionChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    var selectedStop by remember(selection.routeId) { mutableStateOf<PlainStopWithTime?>(null) }
    var currentDirection by remember(selection.routeId) { mutableIntStateOf(initialDirection) }
    var day by remember(selection.routeId) { mutableStateOf(ServiceDay.current()) }

    val mode = transitModeOf(selection.routeType)
    val color = Busu.colors.forMode(mode)
    val isLiveBus = vehicle != null
    // a live bus follows its own direction, resolved once the bundle lands; a route
    // view follows the title menu
    val displayDirection = if (isLiveBus) {
        bundle?.activeTrip?.directionId ?: initialDirection
    } else {
        currentDirection
    }
    val directions = remember(bundle, directionStops) {
        bundle?.trips?.map { it.directionId }?.distinct()?.sorted()?.takeIf { it.isNotEmpty() }
            ?: directionStops.keys.sorted()
    }
    val fallbackHeadsign = stringResource(mode.labelRes)

    LaunchedEffect(selectedStop) { onFocusStop(selectedStop) }
    // Android back grammar: back pops the in-place stop detail before anything
    // closes the sheet (the host owns that layer)
    BackHandler(enabled = selectedStop != null) { selectedStop = null }

    Column(modifier = modifier.fillMaxSize()) {
        RouteSheetHeader(
            shortName = selection.shortName,
            color = color,
            stopName = selectedStop?.stopName,
            headsign = { dir ->
                headsign(dir, bundle, directionStops, route) ?: fallbackHeadsign
            },
            directions = directions,
            displayDirection = displayDirection,
            canSwitchDirection = selectedStop == null && !isLiveBus && directions.size > 1,
            etaMinutes = etaToDestination(vehicle, directionStops[displayDirection]),
            isFavorite = isFavorite,
            showFavorite = selectedStop == null,
            onBack = { selectedStop = null },
            onToggleFavorite = onToggleFavorite,
            onClose = onClose,
            onSelectDirection = {
                currentDirection = it
                onDirectionChange(it)
            },
        )
        Crossfade(
            targetState = selectedStop to displayDirection,
            modifier = Modifier.weight(1f),
            animationSpec = DS.Motion.fade(),
            label = "route sheet content",
        ) { (stop, direction) ->
            if (stop != null) {
                StopArrivalsView(
                    stopId = stop.stopId,
                    arrivalsFor = arrivalsFor,
                    onSelectArrival = { arrival ->
                        // clearing matters when the bus is on this same line: the sheet
                        // isn't re-presented, so it has to swap back to route content here
                        selectedStop = null
                        onSelectArrival(arrival)
                    },
                    contentPadding = sheetContentPadding(),
                )
            } else {
                RouteContent(
                    selection = selection,
                    presentation = presentation,
                    mode = mode,
                    color = color,
                    direction = direction,
                    stops = directionStops[direction].orEmpty(),
                    stopRoutes = stopRoutes,
                    schedule = schedule,
                    vehicle = vehicle,
                    isLoading = isLoading,
                    day = day,
                    onDayChange = { day = it },
                    onSelectConnectingRoute = onSelectConnectingRoute,
                    onSelectStop = { selectedStop = it },
                )
            }
        }
    }
}

@Composable
private fun RouteContent(
    selection: RouteSheetSelection,
    presentation: RoutePresentation,
    mode: TransitMode,
    color: Color,
    direction: Int,
    stops: List<PlainStopWithTime>,
    stopRoutes: Map<Int, List<ConnectingRoute>>,
    schedule: List<PlainSchedule>,
    vehicle: Vehicle?,
    isLoading: Boolean,
    day: ServiceDay,
    onDayChange: (ServiceDay) -> Unit,
    onSelectConnectingRoute: (Int) -> Unit,
    onSelectStop: (PlainStopWithTime) -> Unit,
) {
    val stopsBlock: LazyListScopeBlock = {
        when {
            stops.isNotEmpty() -> stopsTimelineSection(
                stops = stops,
                color = color,
                routeId = selection.routeId,
                vehicleCoordinate = vehicle?.coordinate,
                stopRoutes = stopRoutes,
                onSelectConnectingRoute = onSelectConnectingRoute,
                onSelectStop = onSelectStop,
            )

            isLoading -> item(key = "stops-loading") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SectionTitle(stringResource(R.string.sheet_stops), Modifier.weight(1f))
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = color,
                        strokeWidth = 2.dp,
                    )
                }
            }
        }
    }
    val timetableBlock: LazyListScopeBlock = {
        if (schedule.isNotEmpty()) {
            timetableSection(
                schedule = schedule,
                directionId = direction,
                shortName = selection.shortName,
                mode = mode,
                color = color,
                day = day,
                onDayChange = onDayChange,
            )
        }
    }

    val departuresBlock: LazyListScopeBlock = {
        nextDeparturesSection(
            schedule = schedule,
            directionId = direction,
            originStopName = stops.firstOrNull()?.stopName,
            color = color,
        )
    }

    // section order follows the entry point; empty sections drop out entirely so
    // they don't leave a gap behind
    val hasStops = stops.isNotEmpty() || isLoading
    val hasTimetable = schedule.isNotEmpty()
    val blocks = buildList {
        // a live bus has already departed, so its next departures are never shown
        val today = schedule.forDay(ServiceDay.current())?.departures(direction).orEmpty()
        if (vehicle == null && today.isNotEmpty()) add(departuresBlock)
        if (presentation == RoutePresentation.Map) {
            if (hasStops) add(stopsBlock)
            if (hasTimetable) add(timetableBlock)
        } else {
            if (hasTimetable) add(timetableBlock)
            if (hasStops) add(stopsBlock)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = sheetContentPadding(),
    ) {
        blocks.forEachIndexed { index, block ->
            block()
            if (index != blocks.lastIndex) item(key = "gap-$index") { SectionGap() }
        }
        vehicle?.timestamp?.let { timestamp ->
            item(key = "last-updated") { LastUpdatedFooter(timestamp) }
        }
    }
}

@Composable
private fun SectionGap() {
    Spacer(Modifier.fillMaxWidth().height(DS.Space.l))
}

/**
 * Line number (or a back chevron while a stop is open) · direction · favourite + close.
 * The direction doubles as the switcher: tapping it drops a menu of both headsigns,
 * exactly like the iOS nav-bar title menu.
 */
@Composable
private fun RouteSheetHeader(
    shortName: String,
    color: Color,
    stopName: String?,
    headsign: (Int) -> String,
    directions: List<Int>,
    displayDirection: Int,
    canSwitchDirection: Boolean,
    etaMinutes: Int?,
    isFavorite: Boolean,
    showFavorite: Boolean,
    onBack: () -> Unit,
    onToggleFavorite: () -> Unit,
    onClose: () -> Unit,
    onSelectDirection: (Int) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = DS.Space.m, vertical = DS.Space.s),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DS.Space.s),
    ) {
        if (stopName != null) {
            IconButton(onClick = onBack) {
                Icon(
                    painter = painterResource(R.drawable.ic_sheet_chevron_left),
                    contentDescription = stringResource(R.string.sheet_back_to_line),
                )
            }
        } else {
            LineNumber(shortName = shortName, color = color, size = 28.sp)
        }

        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
            if (stopName != null) {
                Text(
                    text = stopName,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            } else {
                DirectionTitle(
                    headsign = headsign,
                    directions = directions,
                    displayDirection = displayDirection,
                    canSwitch = canSwitchDirection,
                    etaMinutes = etaMinutes,
                    color = color,
                    onSelectDirection = onSelectDirection,
                )
            }
        }

        if (showFavorite) {
            IconButton(onClick = onToggleFavorite) {
                Icon(
                    painter = painterResource(
                        if (isFavorite) R.drawable.ic_sheet_star_filled else R.drawable.ic_sheet_star,
                    ),
                    contentDescription = stringResource(
                        if (isFavorite) R.string.sheet_remove_favourite else R.string.sheet_add_favourite,
                    ),
                    tint = if (isFavorite) {
                        Busu.colors.favorite
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
        }
        IconButton(onClick = onClose) {
            Icon(
                painter = painterResource(R.drawable.ic_sheet_close),
                contentDescription = stringResource(R.string.sheet_close),
            )
        }
    }
}

@Composable
private fun DirectionTitle(
    headsign: (Int) -> String,
    directions: List<Int>,
    displayDirection: Int,
    canSwitch: Boolean,
    etaMinutes: Int?,
    color: Color,
    onSelectDirection: (Int) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(DS.Radii.pill))
                .clickable(enabled = canSwitch) { expanded = true }
                .padding(horizontal = DS.Space.xs, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_sheet_arrow_forward),
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(15.dp),
            )
            Text(
                text = headsign(displayDirection).middleTruncated(HeadsignLimit),
                color = color,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
            )
            if (canSwitch) {
                Icon(
                    painter = painterResource(R.drawable.ic_sheet_chevron_down),
                    contentDescription = stringResource(R.string.sheet_direction),
                    tint = color,
                    modifier = Modifier.size(14.dp),
                )
            }
            if (etaMinutes != null) {
                RollingNumber(etaMinutes) {
                    Text(
                        text = stringResource(R.string.sheet_min, it),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            directions.forEach { direction ->
                val selected = direction == displayDirection
                DropdownMenuItem(
                    text = {
                        Text(
                            // menu rows have room for the full headsign
                            text = headsign(direction),
                            color = if (selected) color else MaterialTheme.colorScheme.onSurface,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                        )
                    },
                    onClick = {
                        expanded = false
                        onSelectDirection(direction)
                    },
                )
            }
        }
    }
}

@Composable
private fun LastUpdatedFooter(timestamp: String) {
    val time = remember(timestamp) {
        runCatching {
            Instant.parse(timestamp).atZone(ZoneId.systemDefault())
                .format(DateTimeFormatter.ofPattern("HH:mm"))
        }.getOrNull()
    } ?: return
    Text(
        text = stringResource(R.string.sheet_updated_at, time),
        modifier = Modifier.fillMaxWidth().padding(top = DS.Space.card),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
        textAlign = TextAlign.Center,
    )
}

private fun headsign(
    direction: Int,
    bundle: RouteBundle?,
    directionStops: Map<Int, List<PlainStopWithTime>>,
    route: LocalRoute?,
): String? = bundle?.trips?.firstOrNull { it.directionId == direction }?.tripHeadsign
    ?: directionStops[direction]?.lastOrNull()?.stopName
    ?: bundle?.route?.routeLongName
    ?: route?.longName

/**
 * Live bus → minutes from its nearest stop to the last one, off the timetable
 * offsets. A plain route has no live position, so it has no ETA.
 */
private fun etaToDestination(vehicle: Vehicle?, stops: List<PlainStopWithTime>?): Int? {
    if (vehicle == null || stops.isNullOrEmpty()) return null
    val nearest = stops.nearestIndex(vehicle.coordinate) ?: return null
    val base = minutesOfDay(stops[nearest].arrivalTime) ?: return null
    val end = minutesOfDay(stops.last().arrivalTime) ?: return null
    return (end - base).coerceAtLeast(0)
}

/** Room for the gesture bar under the sheet's scrolling content. */
@Composable
internal fun sheetContentPadding(): PaddingValues {
    val navigationBars = WindowInsets.navigationBars.asPaddingValues()
    return PaddingValues(
        start = DS.Space.l,
        end = DS.Space.l,
        top = DS.Space.s,
        bottom = DS.Space.xl + navigationBars.calculateBottomPadding(),
    )
}

@PreviewLightDark
@Composable
private fun RouteSheetMapPreview() {
    BusuTheme {
        RouteSheet(
            selection = previewSelection,
            presentation = RoutePresentation.Map,
            bundle = previewBundle,
            route = null,
            vehicle = previewVehicle,
            directionStops = mapOf(0 to previewStops),
            stopRoutes = previewStopRoutes,
            schedule = previewSchedule,
            isLoading = false,
            isFavorite = true,
            initialDirection = 0,
            arrivalsFor = { previewArrivalsFlow },
            onToggleFavorite = {},
            onClose = {},
            onSelectConnectingRoute = {},
            onFocusStop = {},
            onSelectArrival = {},
            onDirectionChange = {},
            modifier = Modifier.background(Busu.colors.screen),
        )
    }
}

@PreviewLightDark
@Composable
private fun RouteSheetSchedulesPreview() {
    BusuTheme {
        RouteSheet(
            selection = previewSelection,
            presentation = RoutePresentation.Schedules,
            bundle = previewBundle,
            route = null,
            vehicle = null,
            directionStops = mapOf(0 to previewStops, 1 to previewStops.reversed()),
            stopRoutes = previewStopRoutes,
            schedule = previewSchedule,
            isLoading = false,
            isFavorite = false,
            initialDirection = 0,
            arrivalsFor = { previewArrivalsFlow },
            onToggleFavorite = {},
            onClose = {},
            onSelectConnectingRoute = {},
            onFocusStop = {},
            onSelectArrival = {},
            onDirectionChange = {},
            modifier = Modifier.background(Busu.colors.screen),
        )
    }
}

private val TransitMode.labelRes: Int
    get() = when (this) {
        TransitMode.TRAM -> R.string.mode_tram
        TransitMode.TROLLEYBUS -> R.string.mode_trolleybus
        TransitMode.BUS -> R.string.mode_bus
    }
