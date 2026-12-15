package com.mihaicrisan.busucluj.feature.whatsnew

import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.mapbox.maps.R as MapboxR
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.data.City
import com.mihaicrisan.busucluj.data.model.Coordinate
import com.mihaicrisan.busucluj.data.model.Departure
import com.mihaicrisan.busucluj.data.model.ServiceDay
import com.mihaicrisan.busucluj.data.prefs.MapType
import com.mihaicrisan.busucluj.design.Busu
import com.mihaicrisan.busucluj.design.BusuIcon
import com.mihaicrisan.busucluj.design.DS
import com.mihaicrisan.busucluj.design.LineNumber
import com.mihaicrisan.busucluj.design.ListDivider
import com.mihaicrisan.busucluj.design.SheetHandle
import com.mihaicrisan.busucluj.design.Stamp
import com.mihaicrisan.busucluj.design.StampTone
import com.mihaicrisan.busucluj.design.rememberAnimationsEnabled
import com.mihaicrisan.busucluj.feature.map.MapControls
import com.mihaicrisan.busucluj.feature.map.MapTypePicker
import com.mihaicrisan.busucluj.feature.map.sheet.DaySwitcher
import com.mihaicrisan.busucluj.feature.map.sheet.DepartureDrums
import com.mihaicrisan.busucluj.feature.map.sheet.DirectionEndpoints
import com.mihaicrisan.busucluj.feature.map.sheet.DrumColumn
import com.mihaicrisan.busucluj.feature.map.sheet.RouteTitle
import com.mihaicrisan.busucluj.feature.map.sheet.SheetCornerRadius
import com.mihaicrisan.busucluj.feature.map.sheet.SheetHeader
import com.mihaicrisan.busucluj.feature.map.sheet.SheetTitle
import com.mihaicrisan.busucluj.feature.map.sheet.StationLineRowSample
import com.mihaicrisan.busucluj.feature.map.sheet.TimetableAnchor
import com.mihaicrisan.busucluj.feature.map.sheet.TimetableDirection
import com.mihaicrisan.busucluj.feature.map.sheet.rememberTimelineBus
import com.mihaicrisan.busucluj.feature.map.sheet.stopsTimelineSection
import com.mihaicrisan.busucluj.feature.map.sheet.text
import com.mihaicrisan.busucluj.live.LiveNotificationPreview
import com.mihaicrisan.busucluj.map.LocationTracking
import com.mihaicrisan.busucluj.map.PositionAgeBadge
import com.mihaicrisan.busucluj.map.RouteStopLabel
import com.mihaicrisan.busucluj.map.RouteStopLabelInset
import com.mihaicrisan.busucluj.map.StopChip
import com.mihaicrisan.busucluj.map.VehicleChip
import com.mihaicrisan.busucluj.map.VehiclePinStyle
import com.mihaicrisan.busucluj.map.positionAgeBadgeOffset
import com.mihaicrisan.busucluj.map.routeStopLabelWidth
import com.mihaicrisan.busucluj.map.routeStopNameStyle
import com.mihaicrisan.busucluj.station.StationTimes
import com.mihaicrisan.busucluj.widget.StationWidgetPreview
import com.mihaicrisan.busucluj.widget.WidgetSamples
import com.mihaicrisan.busucluj.widget.widgetShadow
import kotlin.math.roundToInt

/** The graphic's drawing size; the sheet scales it to its width. */
internal val GraphicCanvas = DpSize(372.dp, 276.dp)

/**
 * An item's picture, composed from the app's real views over a fixed sample
 * and scaled to the width it gets. It's a picture of the UI, so it lays out at
 * the default font size whatever the phone's: larger text would only crop it.
 * [id] is the feed's graphic id (every id in `WHATS_NEW_GRAPHICS`), null for
 * an item from before 1.3, which shows its stamped [icon]. [beat] flips the
 * sample's one number, once. Decorative: hidden from TalkBack.
 */
@Composable
internal fun WhatsNewGraphic(id: String?, icon: String, beat: Boolean, modifier: Modifier = Modifier) {
    // a picture: no TalkBack node, and keyboard focus never lands on the real buttons inside it
    BoxWithConstraints(
        modifier
            .clip(RoundedCornerShape(DS.Radii.cardFrame))
            .clearAndSetSemantics {}
            .focusProperties { onEnter = { cancelFocusChange() } }
            .focusGroup(),
    ) {
        val scale = maxWidth / GraphicCanvas.width
        Box(
            Modifier
                .wrapContentSize(Alignment.TopStart, unbounded = true)
                .requiredSize(GraphicCanvas)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    transformOrigin = TransformOrigin(0f, 0f)
                },
        ) {
            AtDefaultFontSize {
                when (id) {
                    "homeScreen" -> HomeScreenSlice(beat)
                    "lockScreen" -> LockScreenSlice(beat)
                    "station" -> StationSlice(beat)
                    "timetable" -> TimetableSlice(beat)
                    "stopsTimeline" -> StopsTimelineSlice(beat)
                    "mapType" -> MapTypeSlice(beat)
                    "stopLabel" -> StopLabelSlice(beat)
                    else -> LegacyStamp(icon)
                }
            }
            // over the real views, so their drums, buttons and rows take no touch, while the swipe and the sheet still do
            Box(Modifier.matchParentSize().pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } })
        }
    }
}

/** [content] at font scale 1. The widget previews already draw at it (`GlancePreview`). */
@Composable
private fun BoxScope.AtDefaultFontSize(content: @Composable BoxScope.() -> Unit) {
    val density = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 1f)) {
        content()
    }
}

/** Item 1: a home screen with the Station widget for Unirii over the Busu icon and three empty spots. */
@Composable
private fun BoxScope.HomeScreenSlice(beat: Boolean) {
    val dark = Busu.colors.isDark
    Wallpaper(painterResource(if (dark) R.drawable.plus_wallpaper_dark else R.drawable.plus_wallpaper_light), offset = (-120).dp)
    StationWidgetPreview(
        Modifier.offset(16.dp, 20.dp).widgetShadow(),
        sample = remember(beat) { WhatsNewSamples.unirii(beat) },
        width = LauncherWidth,
    )
    Row(Modifier.offset(16.dp, 188.dp).width(LauncherWidth), horizontalArrangement = Arrangement.SpaceBetween) {
        repeat(4) { index ->
            Column(Modifier.width(64.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (index == 0) {
                    BusuIcon(LauncherIcon, cornerRadius = LauncherIcon / 2)
                    Text(
                        stringResource(R.string.notification_preview_app),
                        style = TextStyle(fontFamily = FontFamily.Default, fontSize = 12.sp, lineHeight = 16.sp),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(top = DS.Space.xs),
                    )
                } else {
                    Box(Modifier.size(LauncherIcon).background(Color.White.copy(alpha = if (dark) 0.16f else 0.55f), CircleShape))
                }
            }
        }
    }
}

private val LauncherWidth = 340.dp
private val LauncherIcon = 56.dp

/** Item 2: a lock screen at 9:41 on the dark wallpaper, the watched station's live notification over it. */
@Composable
private fun BoxScope.LockScreenSlice(beat: Boolean) {
    val resources = LocalResources.current
    Wallpaper(painterResource(R.drawable.plus_wallpaper_dark), offset = (-160).dp)
    Row(Modifier.align(Alignment.TopEnd).padding(top = DS.Space.m, end = DS.Space.l), horizontalArrangement = Arrangement.spacedBy(DS.Space.xs)) {
        Icon(WhatsNewIcons.Wifi, contentDescription = null, tint = Color.White, modifier = Modifier.size(12.dp))
        Icon(WhatsNewIcons.Battery, contentDescription = null, tint = Color.White, modifier = Modifier.size(12.dp))
    }
    Text(
        remember { StationTimes.clockTime(WidgetSamples.now, City.zone) },
        style = TextStyle(fontFamily = FontFamily.Default, fontSize = 52.sp, lineHeight = 60.sp, letterSpacing = (-0.01).em),
        color = Color.White,
        modifier = Modifier.offset(20.dp, 36.dp),
    )
    LiveNotificationPreview(
        content = remember(beat, resources) { WidgetSamples.stationWatch(resources, WhatsNewSamples.unirii(beat)) },
        action = stringResource(R.string.live_stop_watching),
        modifier = Modifier.offset(12.dp, 108.dp),
        width = 348.dp,
    )
}

/**
 * Item 3: Unirii open on the map with buses on their way, and the top of its
 * sheet over it: a still of the real map, the real markers and the real
 * station rows, whose minutes roll. The sheet takes the height its two rows
 * need and the map the rest; offline the map is the screen colour.
 */
@Composable
private fun BoxScope.StationSlice(beat: Boolean) {
    Column(Modifier.fillMaxSize().background(Busu.colors.screen)) {
        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            MapStill(WhatsNewSamples.stationCoordinate, covered = SheetCorner, runsOn = SheetCorner, Modifier.fillMaxSize())
            Row(horizontalArrangement = Arrangement.spacedBy(40.dp), verticalAlignment = Alignment.CenterVertically) {
                val (first, second) = WhatsNewSamples.vehicles
                VehicleChip(first, VehiclePinStyle.MINIMAL, selected = true, offDirection = false)
                StopChip(color = Busu.colors.mid, active = true, name = StationName)
                VehicleChip(second, VehiclePinStyle.MINIMAL, selected = true, offDirection = false)
            }
        }
        Column(
            Modifier
                .fillMaxWidth()
                .background(Busu.colors.cardInterior, RoundedCornerShape(topStart = SheetCorner, topEnd = SheetCorner))
                .padding(bottom = DS.Space.xs),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            SheetHandle(Modifier.padding(top = DS.Space.s, bottom = DS.Space.xs))
            Row(Modifier.padding(horizontal = DS.Space.l), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    StationName,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.weight(1f))
                HeaderCircle(painterResource(R.drawable.ic_sheet_more))
                Spacer(Modifier.width(DS.Space.s))
                HeaderCircle(painterResource(R.drawable.ic_sheet_close))
            }
            ListDivider(Modifier.padding(top = DS.Space.s))
            Column(Modifier.padding(horizontal = DS.Space.l)) {
                remember(beat) { WhatsNewSamples.stationLines(beat) }.forEach { StationLineRowSample(it) }
            }
        }
    }
}

/**
 * The map around [center] with [layers] on it, running on [runsOn] past the box's bottom under a sheet's rounded top,
 * with [center] in the middle of what the [covered] strip along its bottom leaves; faded in once its still is drawn,
 * credited along the [credit] edge.
 */
@Composable
private fun MapStill(
    center: Coordinate,
    covered: Dp,
    runsOn: Dp,
    modifier: Modifier,
    layers: MapStillLayers = MapStillLayers(),
    credit: Alignment.Vertical = Alignment.Top,
) {
    BoxWithConstraints(modifier) {
        val context = LocalContext.current
        val density = LocalDensity.current.density
        val key = WhatsNewMapSnapshot.Key(center, DpSize(maxWidth, maxHeight + runsOn), covered, density, Busu.colors.isDark, layers)
        val shot by produceState(WhatsNewMapSnapshot.cached(key), key) {
            value = WhatsNewMapSnapshot.shot(context, key)
        }
        val shown by animateFloatAsState(
            if (shot != null) 1f else 0f,
            if (rememberAnimationsEnabled()) tween(DS.Motion.QuickMillis) else snap(),
            label = "map",
        )
        shot?.let {
            Image(
                it,
                contentDescription = null,
                modifier = Modifier
                    .wrapContentSize(Alignment.TopStart, unbounded = true)
                    .requiredSize(key.size)
                    .graphicsLayer { alpha = shown },
            )
            MapCredit(
                Modifier
                    .align(if (credit == Alignment.Top) Alignment.TopStart else Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(horizontal = DS.Space.s, vertical = DS.Space.xs)
                    .graphicsLayer { alpha = shown },
            )
        }
    }
}

/**
 * 1.4, item 1: line 25's stops with one of its trolleybuses on the rail, the real timeline over a frozen trip from
 * Disp. Clăbucet: the first stop greyed with the three after it folded, the bus halfway past Izlazului, and the minutes
 * to the stops ahead. On the beat it reaches Calea Mănăștur, its marker rides onto the dot and the minutes roll down
 * by one. Laid out at a phone's width like item 4 and shrunk into the frame, so the stops below run off its bottom.
 */
@Composable
private fun BoxScope.StopsTimelineSlice(beat: Boolean) {
    val stops = WhatsNewSamples.line25Stops
    val bus = WhatsNewSamples.line25Bus(beat)
    val timelineBus = rememberTimelineBus(
        stops = stops,
        id = bus.id,
        label = bus.routeShortName,
        coordinate = bus.coordinate,
        stopMinutes = WhatsNewSamples.line25StopMinutes(beat),
    )
    val color = line25Color()
    Box(Modifier.fillMaxSize().background(Busu.colors.cardInterior))
    PhoneWidth(Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = DS.Space.l, end = DS.Space.l, top = DS.Space.l),
            userScrollEnabled = false,
        ) {
            stopsTimelineSection(
                stops = stops,
                color = color,
                routeId = WhatsNewSamples.line25RouteId,
                bus = timelineBus,
                stopRoutes = emptyMap(),
                onSelectConnectingRoute = {},
                onSelectStop = {},
            )
        }
    }
}

@Composable
private fun line25Color() = Busu.colors.forLine(WhatsNewSamples.line25Mode, WhatsNewSamples.line25)

/**
 * 1.4, item 2: the map with its control capsule, and the map type picker floating over it on Simple, the map all
 * round it so the picture keeps its edge on a sheet of the picker's own colour. On the beat the outline moves to
 * Traffic and the map behind fades to Mapbox's live traffic, as far as the snapshot has any there; offline the map
 * is the screen colour.
 */
@Composable
private fun BoxScope.MapTypeSlice(beat: Boolean) {
    val traffic by animateFloatAsState(
        if (beat) 1f else 0f,
        if (rememberAnimationsEnabled()) DS.Motion.fade() else snap(),
        label = "traffic",
    )
    val center = WhatsNewSamples.trafficCoordinate
    val covered = GraphicCanvas.height - MapTypePickerTop
    Box(Modifier.fillMaxSize().background(Busu.colors.screen))
    MapStill(center, covered = covered, runsOn = 0.dp, Modifier.fillMaxSize())
    MapStill(
        center,
        covered = covered,
        runsOn = 0.dp,
        Modifier.fillMaxSize().graphicsLayer { alpha = traffic },
        layers = MapStillLayers(traffic = true),
    )
    MapControls(
        LocationTracking.NONE,
        onMapType = {},
        onLocate = {},
        modifier = Modifier.align(Alignment.TopEnd).padding(top = DS.Space.xl, end = DS.Space.m),
    )
    Column(
        Modifier
            .align(Alignment.BottomCenter)
            .padding(bottom = DS.Space.m)
            .width(MapTypePickerWidth)
            .drawnAt(MapTypePickerScale)
            .shadow(SheetElevation, RoundedCornerShape(SheetCorner))
            .background(Busu.colors.screen, RoundedCornerShape(SheetCorner)),
    ) {
        SheetHandle(Modifier.align(Alignment.CenterHorizontally).padding(vertical = 10.dp))
        MapTypePicker(selected = if (beat) MapType.TRAFFIC else MapType.SIMPLE, onSelect = {}, onClose = {})
    }
}

/**
 * The picker's width and how much smaller than on a phone it draws: narrow enough to clear the capsule's column, so
 * the map shows on every side. Its top, for centring the map in what it leaves.
 */
private val MapTypePickerWidth = 244.dp
private const val MapTypePickerScale = 0.72f
private val MapTypePickerTop = 96.dp

/**
 * 1.4, item 3: line 25 open on Memorandumului, drawn as the live map draws it, its selected trolleybus with the age of
 * its position, and the tapped Memorandumului Sud: its label, flipped to the stop's left where there's room, with the
 * bus's minutes, which roll from 5 to 4 on the beat. The markers stand where the still's projection puts their
 * coordinates.
 */
@Composable
private fun BoxScope.StopLabelSlice(beat: Boolean) {
    val color = line25Color()
    val stop = WhatsNewSamples.memorandumuluiStop
    val center = WhatsNewMapSnapshot.center(placing = stop.coordinate, at = StopLabelStop, size = GraphicCanvas, covered = 0.dp)
    fun at(point: Coordinate) = WhatsNewMapSnapshot.position(center, point, size = GraphicCanvas, covered = 0.dp)
    Box(Modifier.fillMaxSize().background(Busu.colors.screen))
    MapStill(
        center,
        covered = 0.dp,
        runsOn = 0.dp,
        Modifier.fillMaxSize(),
        layers = MapStillLayers(route = StillRoute(WhatsNewSamples.memorandumuluiShape, WhatsNewSamples.memorandumuluiSplit, color)),
    )
    WhatsNewSamples.line25Stops.forEach {
        StopChip(color = color, active = false, name = it.stopName, modifier = Modifier.anchoredAt(at(it.coordinate), Alignment.Center))
    }
    val bus = WhatsNewSamples.memorandumuluiBus
    var chipSize by remember { mutableStateOf(IntSize.Zero) }
    val busAt = at(bus.coordinate)
    VehicleChip(
        bus,
        VehiclePinStyle.MINIMAL,
        selected = true,
        offDirection = false,
        modifier = Modifier.anchoredAt(busAt, Alignment.BottomCenter).onSizeChanged { chipSize = it },
    )
    if (chipSize != IntSize.Zero) {
        val badge = with(LocalDensity.current) { positionAgeBadgeOffset(chipSize).let { DpOffset(it.x.toDp(), -it.y.toDp()) } }
        PositionAgeBadge(bus, WhatsNewSamples.positionAge, Modifier.anchoredAt(busAt + badge, Alignment.TopStart))
    }
    val style = routeStopNameStyle()
    val measurer = rememberTextMeasurer()
    val resources = LocalResources.current
    val density = LocalDensity.current
    val frame = remember(stop.stopName, resources, style, density) { routeStopLabelWidth(stop.stopName, resources, measurer, style, density) }
    val visible = remember { MutableTransitionState(true) }
    RouteStopLabel(
        name = stop.stopName,
        minutes = WhatsNewSamples.memorandumuluiMinutes(beat),
        color = color,
        flipped = true,
        frame = frame,
        visible = visible,
        onOpen = {},
        modifier = Modifier.anchoredAt(at(stop.coordinate) + DpOffset(RouteStopLabelInset, 0.dp), Alignment.CenterEnd),
    )
}

/** Where the tapped stop sits on the canvas: right of centre, its label reaching left over the line, as on iOS. */
private val StopLabelStop = DpOffset(292.dp, 104.dp)

/** Places the content with its [anchor] point on [point], measured from the parent's top left, as the live map anchors its markers. */
private fun Modifier.anchoredAt(point: DpOffset, anchor: Alignment): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
    layout(placeable.width, placeable.height) {
        val inside = anchor.align(IntSize.Zero, IntSize(placeable.width, placeable.height), layoutDirection)
        placeable.place(point.x.roundToPx() - inside.x, point.y.roundToPx() - inside.y)
    }
}

/** [content] laid out at a common phone's width and shrunk into the box, as the 1.3 boards draw sheets. */
@Composable
private fun PhoneWidth(modifier: Modifier, content: @Composable BoxScope.() -> Unit) {
    BoxWithConstraints(modifier) {
        Box(Modifier.fillMaxSize().drawnAt(maxWidth / PhoneLayoutWidth), content = content)
    }
}

/** Lays the content out [scale] times smaller than it then shows, so it keeps a phone's proportions in a smaller space. */
private fun Modifier.drawnAt(scale: Float): Modifier = layout { measurable, constraints ->
    fun Int.unscaled() = if (this == Constraints.Infinity) this else (this / scale).roundToInt()
    val placeable = measurable.measure(
        Constraints(
            minWidth = constraints.minWidth.unscaled(),
            maxWidth = constraints.maxWidth.unscaled(),
            minHeight = constraints.minHeight.unscaled(),
            maxHeight = constraints.maxHeight.unscaled(),
        ),
    )
    layout((placeable.width * scale).roundToInt(), (placeable.height * scale).roundToInt()) {
        placeable.placeWithLayer(0, 0) {
            scaleX = scale
            scaleY = scale
            transformOrigin = TransformOrigin(0f, 0f)
        }
    }
}

/**
 * Item 4: line 25 opened from one of its buses, its sheet over the map: the
 * real header, day switcher and drum, resting on the next departure at 9:41.
 * On the beat it's 9:45, the 09:44 has left, and the drum rolls on to the 09:50.
 * The sheet lays out at a phone's width ([PhoneWidth]) and shrinks into the frame, so the
 * title keeps to one line and the drum shows the rows around its resting one.
 */
@Composable
private fun BoxScope.TimetableSlice(beat: Boolean) {
    val color = line25Color()
    val now = WhatsNewSamples.timetableNow(beat)
    val departures = WhatsNewSamples.timetableDepartures
    val direction = WhatsNewSamples.timetableDirection
    Box(Modifier.fillMaxSize().background(Busu.colors.screen))
    MapStill(
        WhatsNewSamples.timetableMapCenter,
        covered = GraphicCanvas.height - TimetableSheetTop,
        runsOn = 0.dp,
        modifier = Modifier.fillMaxSize(),
    )
    PhoneWidth(Modifier.padding(start = TimetableSheetSide, end = TimetableSheetSide, top = TimetableSheetTop).fillMaxSize()) {
        Box(Modifier.fillMaxSize().shadow(SheetElevation, TimetableSheetShape).background(Busu.colors.cardInterior, TimetableSheetShape)) {
            TimetableSheet(color, departures, direction, now)
            SheetHandle(Modifier.align(Alignment.TopCenter).padding(top = 5.dp))
        }
    }
}

@Composable
private fun TimetableSheet(color: Color, departures: List<Departure>, direction: TimetableDirection, now: Int) {
    Column {
        SheetHeader(scrolled = false, onClose = {}, leading = { LineNumber(WhatsNewSamples.line25, color, size = 28.sp) }) {
            SheetTitle(
                RouteTitle.Endpoints(DirectionEndpoints(direction.origin, direction.destination)).text(),
                modifier = Modifier.weight(1f),
                color = color,
            )
        }
        Column(Modifier.padding(horizontal = DS.Space.l).padding(top = DS.Space.s)) {
            DaySwitcher(day = ServiceDay.WEEKDAY, onDayChange = {})
            Spacer(Modifier.height(DS.Space.l))
            DepartureDrums(
                columns = listOf(DrumColumn(direction, departures, TimetableAnchor.nextIndex(departures, now))),
                day = ServiceDay.WEEKDAY,
                dayLabel = stringResource(R.string.sheet_day_weekday),
                dimBefore = now,
                isOff = false,
                selected = direction.id,
                color = color,
                onSelect = {},
                onFling = { _, _ -> },
                onAdjust = { _, _ -> },
            )
        }
    }
}

/** Room above the sheet for a band of map and its credit, as on item 3. */
private val TimetableSheetTop = 28.dp
private val TimetableSheetSide = DS.Space.l

/** A common phone's width, the one the 1.3 boards are drawn at. */
private val PhoneLayoutWidth = 412.dp
/** A sheet's lift over the map, so it keeps an edge where its colour meets a pale map. */
private val SheetElevation = 12.dp
private val TimetableSheetShape = RoundedCornerShape(topStart = SheetCornerRadius, topEnd = SheetCornerRadius)

/** Mapbox's wordmark and the map data credit, along one edge of the band, clear of the markers in its middle. */
@Composable
private fun MapCredit(modifier: Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Image(painterResource(MapboxR.drawable.mapbox_logo_icon), contentDescription = null, modifier = Modifier.width(56.dp))
        Spacer(Modifier.weight(1f))
        Text(
            "© Mapbox © OpenStreetMap",
            style = TextStyle(fontFamily = FontFamily.Default, fontSize = 8.sp, lineHeight = 10.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private val SheetCorner = 28.dp
private val StationName = WidgetSamples.unirii().name

/** The sheet header's round buttons as they look, without their taps. */
@Composable
private fun HeaderCircle(glyph: Painter) {
    Box(
        Modifier.size(40.dp).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(glyph, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
    }
}

/** An item from before 1.3: its glyph, stamped large. */
@Composable
private fun BoxScope.LegacyStamp(icon: String) {
    Box(Modifier.fillMaxSize().background(Busu.colors.cardInterior))
    Stamp(Modifier.align(Alignment.Center), tone = StampTone.PURPLE) {
        Icon(WhatsNewIcons.forId(icon), contentDescription = null, modifier = Modifier.size(96.dp))
    }
}

/** The paywall's wallpaper, so no system wallpaper ships with the app, drawn phone-tall and shifted up by [offset]. */
@Composable
private fun Wallpaper(painter: Painter, offset: Dp) {
    Image(
        painter,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier
            .wrapContentSize(Alignment.TopStart, unbounded = true)
            .requiredSize(GraphicCanvas.width, 808.dp)
            .offset(y = offset),
    )
}
