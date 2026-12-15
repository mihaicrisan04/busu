package com.mihaicrisan.busucluj.devtools

import android.appwidget.AppWidgetManager
import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.data.AppGateScreen
import com.mihaicrisan.busucluj.data.AppStatus
import com.mihaicrisan.busucluj.data.LiveStatus
import com.mihaicrisan.busucluj.data.convex.dto.PlainSchedule
import com.mihaicrisan.busucluj.data.local.LocalRoute
import com.mihaicrisan.busucluj.data.model.ServiceDay
import com.mihaicrisan.busucluj.data.model.ServiceClock
import com.mihaicrisan.busucluj.design.Busu
import com.mihaicrisan.busucluj.design.BusuTheme
import com.mihaicrisan.busucluj.design.DS
import com.mihaicrisan.busucluj.design.ListSectionHeader
import com.mihaicrisan.busucluj.design.StatusStyle
import com.mihaicrisan.busucluj.feature.map.sheet.DepartureWheelSkeleton
import com.mihaicrisan.busucluj.feature.map.sheet.TimetableDirection
import com.mihaicrisan.busucluj.feature.map.sheet.arrivalsSkeleton
import com.mihaicrisan.busucluj.feature.map.sheet.stopsSkeletonSection
import com.mihaicrisan.busucluj.feature.map.sheet.timetableSection
import com.mihaicrisan.busucluj.design.transitMode
import com.mihaicrisan.busucluj.feature.schedules.ScheduleRouteRow
import com.mihaicrisan.busucluj.feature.schedules.scheduleRowsSkeleton
import com.mihaicrisan.busucluj.feature.search.lineCardsSkeleton
import com.mihaicrisan.busucluj.feature.search.stationRowsSkeleton
import com.mihaicrisan.busucluj.feature.schedules.FavoriteStationRow
import com.mihaicrisan.busucluj.data.prefs.FavoriteStation
import com.mihaicrisan.busucluj.feature.settings.BackButton
import com.mihaicrisan.busucluj.feature.status.AppGateView
import com.mihaicrisan.busucluj.feature.status.AsleepStatus
import com.mihaicrisan.busucluj.feature.status.LiveStatusPill
import com.mihaicrisan.busucluj.feature.status.LockScreenPillLabel
import com.mihaicrisan.busucluj.data.LiveStatusState
import com.mihaicrisan.busucluj.feature.status.DayOffStatus
import com.mihaicrisan.busucluj.feature.status.NoArrivalsStatus
import com.mihaicrisan.busucluj.feature.status.NoDeparturesStatus
import com.mihaicrisan.busucluj.feature.status.NoFavoritesStatus
import com.mihaicrisan.busucluj.feature.status.NoMatchStatus
import com.mihaicrisan.busucluj.feature.status.NoStationStatus
import com.mihaicrisan.busucluj.feature.status.NoTimetableStatus
import com.mihaicrisan.busucluj.feature.status.OfflineStatus
import com.mihaicrisan.busucluj.feature.status.VinereaVerdePillLabel
import com.mihaicrisan.busucluj.widget.BusuWidget
import com.mihaicrisan.busucluj.widget.GlancePreview
import com.mihaicrisan.busucluj.widget.StationView
import com.mihaicrisan.busucluj.widget.WidgetSamples
import com.mihaicrisan.busucluj.widget.widgetTap
import java.time.Instant
import kotlinx.coroutines.delay
import java.util.Locale
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.width
import com.mihaicrisan.busucluj.design.BusStrip
import com.mihaicrisan.busucluj.data.model.StationLine
import com.mihaicrisan.busucluj.station.StationTimes
import com.mihaicrisan.busucluj.data.LocalLiveStatus
import androidx.compose.material3.OutlinedButton
import androidx.compose.runtime.mutableDoubleStateOf
import com.mihaicrisan.busucluj.data.convex.dto.ConnectingRoute
import com.mihaicrisan.busucluj.data.convex.dto.PlainStopWithTime
import com.mihaicrisan.busucluj.data.model.Coordinate
import com.mihaicrisan.busucluj.feature.map.sheet.rememberTimelineBus
import com.mihaicrisan.busucluj.feature.map.sheet.stopsTimelineSection

private const val SAMPLE_DEPARTURE = "05:12"
private val SampleMaintenance = AppStatus.Message(
    ro = "Mut serverul pe o mașină nouă. Autobuzele live revin imediat după.",
    en = "Moving the server to a new machine. Live buses are back right after.",
)
private val SampleRoute = LocalRoute(25, 0, "25", "Bucium – Piața Mihai Viteazu", 3, lastSyncedAt = 0)
private val SampleDirections = listOf(
    TimetableDirection(0, origin = "Bucium", destination = "P-ța Mihai Viteazu"),
    TimetableDirection(1, origin = "P-ța Mihai Viteazu", destination = "Bucium"),
)

/** Today's timetable for the sample line, a bus every 12 minutes from each end. */
private val SampleSchedule: List<PlainSchedule>
    get() {
        fun times(from: Int) = (from..23 * 60 step 12).map { "%02d:%02d".format(it / 60, it % 60) }
        val day = ServiceClock.now().day.raw
        return listOf(
            PlainSchedule(
                id = "25_$day",
                routeShortName = SampleRoute.shortName,
                serviceDay = day,
                routeLongName = SampleRoute.longName,
                serviceName = "",
                serviceStart = "01.11.2026",
                inStopName = "Bucium",
                outStopName = "P-ța Mihai Viteazu",
                inDepartures = times(from = 5 * 60),
                outDepartures = times(from = 5 * 60 + 25),
            ),
        )
    }

/** Every [com.mihaicrisan.busucluj.design.StatusView] the app shows, by name. */
private val States: List<Pair<String, @Composable (StatusStyle) -> Unit>> = listOf(
    "offline" to { style -> OfflineStatus(onRetry = {}, style = style) },
    "asleep" to { style -> AsleepStatus(SAMPLE_DEPARTURE, style = style) },
    "noArrivals" to { style -> NoArrivalsStatus(style = style) },
    "noMatch" to { style -> NoMatchStatus("99", style = style) },
    "noStation" to { style -> NoStationStatus("Cipa", style = style) },
    "noFavorites" to { style -> NoFavoritesStatus(style = style) },
    "noTimetable" to { style -> NoTimetableStatus(style = style) },
    "dayOff" to { style ->
        DayOffStatus(
            line = SampleRoute.shortName,
            day = ServiceDay.SUNDAY,
            runsOn = listOf(ServiceDay.WEEKDAY, ServiceDay.SATURDAY),
            onShow = {},
            style = style,
        )
    },
    "noDepartures" to { style -> NoDeparturesStatus(style = style) },
)

private enum class GalleryTheme { System, Light, Dark }

/**
 * Every loading, empty, night, offline and app gate state on one page, static, built from
 * the real components and copy. Each item is captioned with the name to quote
 * in feedback. Twin of iOS `StateGalleryView`.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun StateGalleryPage(onBack: () -> Unit) {
    var theme by rememberSaveable { mutableStateOf(GalleryTheme.System) }
    var language by rememberSaveable { mutableStateOf("en") }
    Scaffold(
        containerColor = Busu.colors.screen,
        topBar = {
            Column(Modifier.background(Busu.colors.screen)) {
                TopAppBar(
                    title = { Text("State gallery") },
                    navigationIcon = { BackButton(onBack) },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Busu.colors.screen),
                )
                Row(
                    modifier = Modifier.padding(horizontal = DS.Space.l, vertical = DS.Space.s),
                    horizontalArrangement = Arrangement.spacedBy(DS.Space.m),
                ) {
                    Segments(GalleryTheme.entries, theme, { it.name }, Modifier.weight(1f)) { theme = it }
                    Segments(listOf("en", "ro"), language, { it.uppercase() }) { language = it }
                }
            }
        },
    ) { padding ->
        val dark = when (theme) {
            GalleryTheme.System -> isSystemInDarkTheme()
            GalleryTheme.Light -> false
            GalleryTheme.Dark -> true
        }
        GalleryEnvironment(dark = dark, locale = Locale.forLanguageTag(language)) {
            LazyColumn(
                modifier = Modifier.fillMaxSize().background(Busu.colors.screen),
                contentPadding = PaddingValues(top = padding.calculateTopPadding(), bottom = DS.Space.xl),
                verticalArrangement = Arrangement.spacedBy(DS.Space.l),
            ) { galleryItems() }
        }
    }
}

private fun LazyListScope.galleryItems() {
    group("StatusView")
    States.forEach { (name, state) ->
        labeled("StatusView.$name · regular") { state(StatusStyle.REGULAR) }
        labeled("StatusView.$name · compact") { Box(Modifier.padding(horizontal = DS.Space.l)) { state(StatusStyle.COMPACT) } }
    }

    group("AppGateView")
    labeled("AppGateView · update required") { Gate(AppGateScreen.UpdateRequired) }
    labeled("AppGateView · maintenance, message and ETA") {
        Gate(AppGateScreen.Maintenance(SampleMaintenance, Instant.now().plusSeconds(90 * 60)))
    }
    labeled("AppGateView · maintenance, generic") { Gate(AppGateScreen.Maintenance(null, null)) }

    group("LiveStatusPill")
    labeled("LiveStatusPill · loading") { Pill(LiveStatusState(LiveStatus.LOADING)) }
    labeled("LiveStatusPill · asleep, first bus known") { Pill(LiveStatusState(LiveStatus.ASLEEP, SAMPLE_DEPARTURE)) }
    labeled("LiveStatusPill · asleep") { Pill(LiveStatusState(LiveStatus.ASLEEP)) }
    labeled("LiveStatusPill · offline") { Pill(LiveStatusState(LiveStatus.OFFLINE)) }

    group("LockScreenPill")
    labeled("LockScreenPill · a station just opened") {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            LockScreenPillLabel(stationName = "Academia de Muzică", onTurnOff = {})
        }
    }

    group("VinereaVerdePill")
    labeled("VinereaVerdePill") {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { VinereaVerdePillLabel() }
    }

    group("Skeletons")
    labeled("scheduleRowsSkeleton · Schedules") { MiniList { scheduleRowsSkeleton(count = 3) } }
    labeled("arrivalsSkeleton · station sheet") { MiniList(inset = true) { arrivalsSkeleton() } }
    // no row spacing: the rail runs unbroken from stop to stop, as in the sheet
    labeled("stopsSkeletonSection · line sheet") { MiniList(inset = true, spacing = 0.dp) { stopsSkeletonSection() } }
    labeled("lineCardsSkeleton · Search") { MiniList(inset = true) { lineCardsSkeleton(count = 3) } }

    group("Stops timeline")
    labeled("stopsTimelineSection · plain route") { SampleStopsTimeline(bus = null) }
    labeled("stopsTimelineSection · bus between stops, 3 passed folded") { SampleStopsTimeline(bus = 3.5) }
    labeled("stopsTimelineSection · bus at a stop") { SampleStopsTimeline(bus = 4.0) }
    labeled("stopsTimelineSection · one stop passed") { SampleStopsTimeline(bus = 1.5) }
    labeled("stopsTimelineSection · moving bus") { MovingBusTimeline() }

    group("Timetable")
    labeled("timetableSection · loading, two directions") { SampleTimetable(emptyList(), isLoading = true) }
    labeled("DepartureWheelSkeleton · one direction (live bus)") {
        DepartureWheelSkeleton(columns = 1, modifier = Modifier.padding(horizontal = DS.Space.l))
    }
    labeled("timetableSection · today") { SampleTimetable(SampleSchedule, isLoading = false) }

    group("Stations")
    labeled("stationRowsSkeleton · station search") { MiniList(inset = true) { stationRowsSkeleton(count = 3) } }
    labeled("FavoriteStationRow · loading") {
        FavoriteStationRow(FavoriteStation(0, "P-ța Mihai Viteazu"), lines = null, onSelect = {})
    }
    labeled("FavoriteStationRow · nothing coming") {
        FavoriteStationRow(FavoriteStation(0, "P-ța Mihai Viteazu"), lines = emptyList(), onSelect = {})
    }

    group("BusStrip")
    labeled("BusStrip · loading") { StripSample(lines = null) }
    labeled("BusStrip · offline") {
        CompositionLocalProvider(LocalLiveStatus provides LiveStatusState(LiveStatus.OFFLINE)) { StripSample(lines = null) }
    }
    labeled("BusStrip · nothing coming") { StripSample(lines = emptyList()) }
    labeled("BusStrip · live, aging, timetable") { StripSample(SampleStrip) }
    labeled("BusStrip · 200dp, trailing ones drop") { StripSample(SampleStrip, Modifier.width(200.dp)) }
    labeled("BusStrip · tap: new order, slots roll in place") {
        var reordered by remember { mutableStateOf(false) }
        StripSample(
            lines = if (reordered) SampleStripReordered else SampleStrip,
            modifier = Modifier.clickable { reordered = !reordered },
        )
    }

    group("Station widget")
    labeled("StationView · 4×2: three lines side by side") { StationWidgetSample(BusuWidget.STATION.previewSize) }
    labeled("StationView · 2×2: two lines stacked, a long number") { StationWidgetSample(SmallStationSize) }
    labeled("StationView · 2×2, nothing coming") { StationWidgetSample(SmallStationSize, hasRows = false) }
    labeled("StationView · 4×3 and up: a row per line, the buses after, a long number") { StationWidgetSample(TallStationSize) }
    labeled("StationView · rows, nothing coming") { StationWidgetSample(TallStationSize, hasRows = false) }
    labeled("StationView · no station chosen") { StationWidgetSample(BusuWidget.STATION.previewSize, station = null) }

    group("Empty in context")
    labeled("timetableSection · no timetable") { SampleTimetable(emptyList(), isLoading = false, directions = emptyList()) }
    labeled("ScheduleRouteRow · no timetable today") {
        ScheduleRouteRow(SampleRoute, summary = null, isLoaded = true, nowMinutes = 0, onSelect = {})
    }
    labeled("Favorites · no-favourites hint") {
        Column(Modifier.padding(horizontal = DS.Space.l), verticalArrangement = Arrangement.spacedBy(DS.Space.s)) {
            ListSectionHeader(stringResource(R.string.schedules_favorites))
            NoFavoritesStatus()
        }
    }
}

private fun LazyListScope.group(title: String) {
    item(key = "group-$title") {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(start = DS.Space.l, end = DS.Space.l, top = DS.Space.l),
        )
    }
}

private fun LazyListScope.labeled(name: String, content: @Composable () -> Unit) {
    item(key = name) {
        Column(verticalArrangement = Arrangement.spacedBy(DS.Space.s)) {
            Text(
                text = name,
                style = MaterialTheme.typography.labelMedium,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = DS.Space.l),
            )
            content()
        }
    }
}

@Composable
private fun StripSample(lines: List<StationLine>?, modifier: Modifier = Modifier) {
    BusStrip(lines, Modifier.padding(horizontal = DS.Space.l).then(modifier))
}

private fun sampleStripLine(line: String, routeType: Int, time: StationTimes.Time) = StationLine(
    tripId = "${line}_0",
    routeId = line.hashCode(),
    routeShortName = line,
    routeType = routeType,
    headsign = "",
    arrival = null,
    time = time,
    later = emptyList(),
    minutesAway = 0,
)

private val SampleStripNow = Instant.now()
private fun minutes(minutes: Int) = StationTimes.Time.Minutes(minutes, SampleStripNow.plusSeconds(minutes * 60L))
private fun clock(minutes: Long) = SampleStripNow.plusSeconds(minutes * 60)

/** Live, about due, aging and from the timetable, more than a narrow strip fits. */
private val SampleStrip = listOf(
    sampleStripLine("25", 3, minutes(1)),
    sampleStripLine("24B", 3, minutes(5)),
    sampleStripLine("101", 0, minutes(0)),
    sampleStripLine("6", 11, StationTimes.Time.Estimated(clock(9))),
    sampleStripLine("29S", 3, StationTimes.Time.Scheduled(clock(14), exact = false)),
    sampleStripLine("43P", 3, StationTimes.Time.Scheduled(clock(22), exact = true)),
)

/** The same buses, starred and soonest shuffled: each slot rolls to its new line. */
private val SampleStripReordered = listOf(
    sampleStripLine("6", 11, minutes(2)),
    sampleStripLine("25", 3, minutes(12)),
    sampleStripLine("24B", 3, minutes(4)),
    sampleStripLine("29S", 3, StationTimes.Time.Estimated(clock(15))),
    sampleStripLine("101", 0, minutes(7)),
    sampleStripLine("43P", 3, StationTimes.Time.Scheduled(clock(22), exact = true)),
)

private val SampleStopNames = listOf(
    "Bucium", "Ion Meșter", "Lunii", "Observatorului", "Piața Cipariu", "Piața Avram Iancu", "Piața Mihai Viteazu",
)

/** A sample line's stops on a straight north-bound street, a stop every ~445 m. */
private val SampleStops = SampleStopNames.mapIndexed { index, name ->
    PlainStopWithTime(
        id = "sample-$index",
        stopId = index,
        stopName = name,
        stopLat = 46.75 + index * 0.004,
        stopLon = 23.6,
        arrivalTime = "22:%02d".format(10 + index * 2),
        sequence = index,
    )
}

private val SampleStopRoutes = mapOf(4 to listOf(ConnectingRoute(35, "35", 3), ConnectingRoute(101, "101", 3)))

/** The sample line's timeline, with a bus [bus] stops along it (3.5: halfway from the fourth stop to the fifth). */
@Composable
private fun SampleStopsTimeline(bus: Double?) {
    val color = Busu.colors.forLine(transitMode(SampleRoute.routeType), SampleRoute.shortName)
    val timelineBus = rememberTimelineBus(
        stops = SampleStops,
        id = "sample",
        label = SampleRoute.shortName,
        coordinate = bus?.let { Coordinate(46.75 + it * 0.004, 23.6) },
        stopMinutes = emptyMap(),
    )
    MiniList(inset = true, spacing = 0.dp) {
        stopsTimelineSection(
            stops = SampleStops,
            color = color,
            routeId = SampleRoute.routeId,
            bus = timelineBus,
            stopRoutes = SampleStopRoutes,
            onSelectConnectingRoute = {},
            onSelectStop = {},
        )
    }
}

/** [SampleStopsTimeline] with buttons that move its bus a quarter of a stop. */
@Composable
private fun MovingBusTimeline() {
    var position by remember { mutableDoubleStateOf(0.0) }
    Column(verticalArrangement = Arrangement.spacedBy(DS.Space.s)) {
        Row(
            modifier = Modifier.padding(horizontal = DS.Space.l),
            horizontalArrangement = Arrangement.spacedBy(DS.Space.s),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedButton(onClick = { position = (position - 0.25).coerceAtLeast(0.0) }) { Text("Bus back") }
            OutlinedButton(onClick = { position += 0.25 }) { Text("Bus forward") }
            Text(position.toString(), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        SampleStopsTimeline(position)
    }
}

@Composable
private fun SampleTimetable(
    schedule: List<PlainSchedule>,
    isLoading: Boolean,
    directions: List<TimetableDirection> = SampleDirections,
) {
    val color = Busu.colors.forLine(transitMode(SampleRoute.routeType), SampleRoute.shortName)
    var direction by remember { mutableIntStateOf(0) }
    MiniList {
        timetableSection(
            schedule = schedule,
            isLoading = isLoading,
            directionId = direction,
            directions = directions,
            shortName = SampleRoute.shortName,
            color = color,
            day = ServiceClock.now().day,
            isFavorite = false,
            onDayChange = {},
            onToggleFavorite = {},
            onSelectDirection = { direction = it },
        )
    }
}

/** A 4×3 station widget on a Pixel: tall enough for the rows layout ([com.mihaicrisan.busucluj.widget.StationRows]). */
private val TallStationSize = DpSize(338.dp, 343.dp)
private val SmallStationSize = DpSize(158.dp, 158.dp)

/** One row of each kind: live minutes, arriving now with a long number, aging, approximate and exact timetable. */
private fun sampleStationRows(now: Instant): List<StationTimes.Row> {
    fun at(minutes: Long) = now.plusSeconds(minutes * 60)
    fun later(vararg minutes: Long) = minutes.map { StationTimes.Later(at(it), approximate = it > 20) }
    return listOf(
        StationTimes.Row("M26", 3, StationTimes.Time.Minutes(0, now), "Aeroport", later(9, 24)),
        StationTimes.Row("25", 3, StationTimes.Time.Minutes(2, at(2)), "Disp. Clăbucet", later(12, 22)),
        StationTimes.Row("35", 3, StationTimes.Time.Estimated(at(6)), "Zorilor", later(21, 36)),
        StationTimes.Row("101", 0, StationTimes.Time.Scheduled(at(14), exact = false), "Disp. Bucium", later(24, 34)),
        StationTimes.Row("9", 11, StationTimes.Time.Scheduled(at(18), exact = true), "P-ța Gării", emptyList()),
    )
}

/** The station widget drawn by its own Glance code, as the launcher shows it, redrawn each minute as the widget is. */
@Composable
private fun StationWidgetSample(size: DpSize, station: String? = WidgetSamples.UNIRII, hasRows: Boolean = true) {
    val context = LocalContext.current
    val now by produceState(Instant.now()) {
        while (true) {
            delay(60_000 - System.currentTimeMillis() % 60_000)
            value = Instant.now()
        }
    }
    val rows = remember(hasRows, now) { if (hasRows) sampleStationRows(now) else emptyList() }
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        GlancePreview(size, key = Triple(station, rows, now), modifier = Modifier.clip(RoundedCornerShape(22.dp))) {
            StationView(station, rows, now, widgetTap(context, AppWidgetManager.INVALID_APPWIDGET_ID, setup = false))
        }
    }
}

@Composable
private fun Gate(screen: AppGateScreen) {
    val shape = RoundedCornerShape(DS.Radii.card)
    AppGateView(
        screen = screen,
        onRetry = {},
        modifier = Modifier
            .padding(horizontal = DS.Space.l)
            .height(560.dp)
            .clip(shape)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape),
    )
}

@Composable
private fun Pill(state: LiveStatusState) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { LiveStatusPill(state) }
}

/** A list-only section (lazy items) rendered on its own, at the inset its screen gives it. */
@Composable
private fun MiniList(
    inset: Boolean = false,
    spacing: Dp = if (inset) DS.Space.s else 0.dp,
    content: LazyListScope.() -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxWidth().heightIn(max = 720.dp),
        contentPadding = PaddingValues(horizontal = if (inset) DS.Space.l else 0.dp),
        verticalArrangement = Arrangement.spacedBy(spacing),
        userScrollEnabled = false,
        content = content,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T> Segments(
    options: List<T>,
    selected: T,
    label: (T) -> String,
    modifier: Modifier = Modifier,
    onSelect: (T) -> Unit,
) {
    SingleChoiceSegmentedButtonRow(modifier) {
        options.forEachIndexed { index, option ->
            SegmentedButton(
                selected = option == selected,
                onClick = { onSelect(option) },
                shape = SegmentedButtonDefaults.itemShape(index, options.size),
                label = { Text(label(option)) },
            )
        }
    }
}

/** The gallery's own theme and language, without touching the app's. */
@Composable
private fun GalleryEnvironment(dark: Boolean, locale: Locale, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val base = LocalConfiguration.current
    val configuration = remember(base, locale) { Configuration(base).apply { setLocale(locale) } }
    val localized = remember(context, configuration) { context.createConfigurationContext(configuration) }
    CompositionLocalProvider(LocalContext provides localized, LocalConfiguration provides configuration) {
        BusuTheme(darkTheme = dark, content = content)
    }
}
