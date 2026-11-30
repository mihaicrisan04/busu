package com.mihaicrisan.busucluj.feature.whatsnew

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.mapbox.maps.R as MapboxR
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.data.City
import com.mihaicrisan.busucluj.data.model.Coordinate
import com.mihaicrisan.busucluj.data.model.Departure
import com.mihaicrisan.busucluj.data.model.ServiceDay
import com.mihaicrisan.busucluj.design.Busu
import com.mihaicrisan.busucluj.design.BusuIcon
import com.mihaicrisan.busucluj.design.DS
import com.mihaicrisan.busucluj.design.LineNumber
import com.mihaicrisan.busucluj.design.ListDivider
import com.mihaicrisan.busucluj.design.SheetHandle
import com.mihaicrisan.busucluj.design.Stamp
import com.mihaicrisan.busucluj.design.StampTone
import com.mihaicrisan.busucluj.design.TransitMode
import com.mihaicrisan.busucluj.design.rememberAnimationsEnabled
import com.mihaicrisan.busucluj.feature.map.sheet.DaySwitcher
import com.mihaicrisan.busucluj.feature.map.sheet.DepartureDrums
import com.mihaicrisan.busucluj.feature.map.sheet.DirectionEndpoints
import com.mihaicrisan.busucluj.feature.map.sheet.DrumColumn
import com.mihaicrisan.busucluj.feature.map.sheet.DrumJump
import com.mihaicrisan.busucluj.feature.map.sheet.RouteTitle
import com.mihaicrisan.busucluj.feature.map.sheet.SheetCornerRadius
import com.mihaicrisan.busucluj.feature.map.sheet.SheetHeader
import com.mihaicrisan.busucluj.feature.map.sheet.SheetTitle
import com.mihaicrisan.busucluj.feature.map.sheet.StationLineRowSample
import com.mihaicrisan.busucluj.feature.map.sheet.TimetableAnchor
import com.mihaicrisan.busucluj.feature.map.sheet.TimetableDirection
import com.mihaicrisan.busucluj.feature.map.sheet.text
import com.mihaicrisan.busucluj.live.LiveNotificationPreview
import com.mihaicrisan.busucluj.map.StopChip
import com.mihaicrisan.busucluj.map.VehicleChip
import com.mihaicrisan.busucluj.map.VehiclePinStyle
import com.mihaicrisan.busucluj.station.StationTimes
import com.mihaicrisan.busucluj.widget.StationWidgetPreview
import com.mihaicrisan.busucluj.widget.WidgetSamples
import com.mihaicrisan.busucluj.widget.widgetShadow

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
 * The map around [center], running on [runsOn] past the box's bottom under a
 * sheet's rounded top, with [center] in the middle of what the [covered] strip
 * along its bottom leaves; faded in once its still is drawn, credited along the top.
 */
@Composable
private fun MapStill(center: Coordinate, covered: Dp, runsOn: Dp, modifier: Modifier) {
    BoxWithConstraints(modifier) {
        val context = LocalContext.current
        val density = LocalDensity.current.density
        val dark = Busu.colors.isDark
        val size = DpSize(maxWidth, maxHeight + runsOn)
        val shot by produceState(WhatsNewMapSnapshot.cached(center, size, covered, density, dark), center, size, covered, density, dark) {
            value = WhatsNewMapSnapshot.shot(context, center, size, covered, density, dark)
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
                    .requiredSize(size)
                    .graphicsLayer { alpha = shown },
            )
            MapCredit(Modifier.fillMaxWidth().padding(horizontal = DS.Space.s, vertical = DS.Space.xs).graphicsLayer { alpha = shown })
        }
    }
}

/**
 * Item 4: line 25 opened from one of its buses, its sheet over the map: the
 * real header, day switcher and drum, resting on the next departure at 9:41.
 * On the beat it's 9:45, the 09:44 has left, and the drum rolls on to the 09:50.
 * The sheet lays out at a phone's width and shrinks into the frame, so the
 * title keeps to one line and the drum shows the rows around its resting one.
 */
@Composable
private fun BoxScope.TimetableSlice(beat: Boolean) {
    val color = Busu.colors.forLine(TransitMode.BUS, TimetableLine)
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
    BoxWithConstraints(Modifier.padding(start = TimetableSheetSide, end = TimetableSheetSide, top = TimetableSheetTop).fillMaxSize()) {
        val scale = maxWidth / TimetableSheetWidth
        Box(
            Modifier
                .wrapContentSize(Alignment.TopStart, unbounded = true)
                .requiredSize(TimetableSheetWidth, maxHeight / scale)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    transformOrigin = TransformOrigin(0f, 0f)
                }
                .shadow(TimetableSheetElevation, TimetableSheetShape)
                .background(Busu.colors.cardInterior, TimetableSheetShape),
        ) {
            TimetableSheet(color, departures, direction, now)
            SheetHandle(Modifier.align(Alignment.TopCenter).padding(top = 5.dp))
        }
    }
}

@Composable
private fun TimetableSheet(color: Color, departures: List<Departure>, direction: TimetableDirection, now: Int) {
    Column {
        SheetHeader(scrolled = false, onClose = {}, leading = { LineNumber(TimetableLine, color, size = 28.sp) }) {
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
                jump = DrumJump.SPRING,
                color = color,
                onSelect = {},
                onFling = { _, _ -> },
                onAdjust = { _, _ -> },
            )
        }
    }
}

private const val TimetableLine = "25"
/** Room above the sheet for a band of map and its credit, as on item 3. */
private val TimetableSheetTop = 28.dp
private val TimetableSheetSide = DS.Space.l

/** A common phone's width, the one the 1.3 boards are drawn at. */
private val TimetableSheetWidth = 412.dp
private val TimetableSheetElevation = 12.dp
private val TimetableSheetShape = RoundedCornerShape(topStart = SheetCornerRadius, topEnd = SheetCornerRadius)

/** Mapbox's wordmark and the map data credit, along the band's top edge, clear of the markers in its middle. */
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
