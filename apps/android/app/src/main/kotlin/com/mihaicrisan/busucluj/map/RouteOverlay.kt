package com.mihaicrisan.busucluj.map

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.node.Ref
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import com.mapbox.geojson.Feature
import com.mapbox.geojson.LineString
import com.mapbox.maps.MapboxDelicateApi
import com.mapbox.maps.MapboxStyleManager
import com.mapbox.maps.extension.compose.MapboxMapComposable
import com.mapbox.maps.extension.compose.style.BooleanValue
import com.mapbox.maps.extension.compose.style.ColorValue
import com.mapbox.maps.extension.compose.style.DoubleListValue
import com.mapbox.maps.extension.compose.style.DoubleValue
import com.mapbox.maps.extension.compose.style.StyleImage
import com.mapbox.maps.extension.compose.style.layers.Filter
import com.mapbox.maps.extension.compose.style.layers.ImageValue
import com.mapbox.maps.extension.compose.style.layers.generated.LineCapValue
import com.mapbox.maps.extension.compose.style.layers.generated.LineJoinValue
import com.mapbox.maps.extension.compose.style.layers.generated.LineLayer
import com.mapbox.maps.extension.compose.style.layers.generated.LineLayerState
import com.mapbox.maps.extension.compose.style.layers.generated.SymbolLayer
import com.mapbox.maps.extension.compose.style.layers.generated.SymbolLayerState
import com.mapbox.maps.extension.compose.style.layers.generated.SymbolPlacementValue
import com.mapbox.maps.extension.compose.style.sources.GeoJSONData
import com.mapbox.maps.extension.compose.style.sources.generated.rememberGeoJsonSourceState
import com.mapbox.maps.extension.style.expressions.generated.Expression
import com.mapbox.maps.extension.style.layers.addLayerBelow
import com.mapbox.maps.extension.style.layers.generated.lineLayer
import com.mapbox.maps.extension.style.layers.generated.symbolLayer
import com.mapbox.maps.extension.style.layers.properties.generated.SymbolPlacement
import com.mapbox.maps.extension.style.sources.addSource
import com.mapbox.maps.extension.style.sources.generated.geoJsonSource
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.data.model.Coordinate
import com.mihaicrisan.busucluj.design.rememberAnimationsEnabled
import com.mihaicrisan.busucluj.design.TransitMode
import com.mihaicrisan.busucluj.design.TransitShades
import com.mihaicrisan.busucluj.design.transitMode
import com.mihaicrisan.busucluj.feature.map.StationRoute
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.hypot

/**
 * One direction's drawable polyline. `isActive` is the direction shown in the
 * sheet (drawn at full weight); the other is dimmed underneath.
 */
data class RouteShape(
    val coordinates: List<Coordinate>,
    val isActive: Boolean,
    val directionId: Int,
)

private const val TRAVELED_OPACITY = 0.8
private const val INACTIVE_OPACITY = 0.4

/**
 * The open line at three zooms, with iOS's values (`RouteLineZoom`): its width,
 * its arrows and their spacing step down together so it stays light at city
 * zoom. Mapbox eases between the steps where iOS snaps.
 */
private class LineZoom(val zoom: Double, val upcoming: Double, val traveled: Double, val inactive: Double, val arrow: Double, val spacing: Double)

private val CITY = LineZoom(zoom = 11.8, upcoming = 10.0, traveled = 4.5, inactive = 3.0, arrow = 7.0, spacing = 96.0)
private val DISTRICT = LineZoom(zoom = 12.6, upcoming = 14.0, traveled = 6.0, inactive = 3.5, arrow = 9.0, spacing = 76.0)
private val STREET = LineZoom(zoom = 13.4, upcoming = 18.0, traveled = 7.5, inactive = 4.0, arrow = 11.0, spacing = 62.0)

private fun zoomed(value: (LineZoom) -> Double) = Expression.interpolate {
    linear()
    zoom()
    listOf(CITY, DISTRICT, STREET).forEach { step ->
        stop {
            literal(step.zoom)
            literal(value(step))
        }
    }
}

private const val ARROW_STROKE = 2f

/** How long a new line takes to draw in: its strokes grow over the first [GROWING]
 *  of that, and its arrows take [ARROWS_FADE] of it to fade in. */
private const val DRAW_IN_MILLIS = 1800
private const val GROWING = 0.75
private const val ARROWS_FADE = 0.15

/**
 * The selected route: the opposite direction dimmed underneath, then the active
 * direction split at the bus — everything behind it plain and slightly dimmed,
 * everything ahead full weight with travel-direction arrowheads stamped along it.
 *
 * The geometry is rebuilt only when the shapes or the split point actually
 * change, so a vehicle tick that leaves the bus on its point never touches the style. A new line grows out from
 * the bus across [visibleMeters] of map; one that closes leaves at once.
 */
@Composable
@MapboxMapComposable
@OptIn(MapboxDelicateApi::class)
internal fun RouteOverlay(shapes: List<RouteShape>, color: Color, splitIndex: Int?, visibleMeters: () -> Double?) {
    val geometry = remember(routeSignature(shapes, splitIndex)) { splitRoute(shapes, splitIndex) }

    val inactiveSource = rememberGeoJsonSourceState(sourceId = InactiveStroke.source)
    // trimming a line needs its metrics
    val traveledSource = rememberGeoJsonSourceState(sourceId = TraveledStroke.source) { lineMetrics = BooleanValue(true) }
    val upcomingSource = rememberGeoJsonSourceState(sourceId = UpcomingStroke.source) { lineMetrics = BooleanValue(true) }

    val inactive = remember(color) { routeLineState(color, InactiveStroke) }
    val traveled = remember(color) { routeLineState(color, TraveledStroke) }
    val upcoming = remember(color) { routeLineState(color, UpcomingStroke) }
    val density = LocalDensity.current.density
    val arrow = remember(density) { arrowImage(density) }
    val arrows = remember(arrow) {
        SymbolLayerState().apply {
            symbolPlacement = SymbolPlacementValue.LINE
            symbolSpacing = DoubleValue(arrowSpacing())
            iconSize = DoubleValue(arrowSize())
            iconImage = ImageValue(arrow)
            iconAllowOverlap = BooleanValue(true)
            iconIgnorePlacement = BooleanValue(true)
        }
    }

    val animated = rememberAnimationsEnabled()
    val drawIn = remember { Animatable(1f) }
    val drawnShapes = remember { Ref<Set<String>>() }
    val latestGeometry by rememberUpdatedState(geometry)
    // straight into the style: the draw-in recomposes nothing
    fun restyle() {
        val progress = drawIn.value.toDouble()
        val grown = (progress / GROWING).coerceAtMost(1.0)
        val reach = if (grown < 1) grown * (visibleMeters() ?: Double.MAX_VALUE) else Double.MAX_VALUE
        inactive.lineOpacity = DoubleValue(INACTIVE_OPACITY * grown)
        // the two parts meet at the bus: traveled ends there, upcoming starts there
        val traveledReach = (reach / latestGeometry.traveledMeters).coerceAtMost(1.0)
        val upcomingReach = (reach / latestGeometry.upcomingMeters).coerceAtMost(1.0)
        traveled.lineTrimOffset = DoubleListValue(listOf(0.0, 1 - traveledReach))
        upcoming.lineTrimOffset = DoubleListValue(listOf(upcomingReach, 1.0))
        // the arrows fade in as the strokes fill the screen: half way for a line growing
        // both ways from its bus, at the end for one growing from its first stop
        val arrowsStart = (if (latestGeometry.traveled != null) 0.5 else 1.0) * GROWING
        arrows.iconOpacity = DoubleValue(((progress - arrowsStart) / ARROWS_FADE).coerceIn(0.0, 1.0))
    }

    LaunchedEffect(geometry) {
        val before = drawnShapes.value.orEmpty()
        drawnShapes.value = geometry.shapeKeys
        // a line new to the map draws in; its other direction, or a bus moving along it, does not
        if (animated && geometry.activeKey != null && geometry.activeKey !in before) {
            drawIn.snapTo(0f)
            restyle()
        }
        inactiveSource.data = lineData(geometry.inactive)
        traveledSource.data = lineData(listOfNotNull(geometry.traveled))
        upcomingSource.data = lineData(listOfNotNull(geometry.upcoming))
        // a bus update restarts this effect: the draw-in carries on from where it was
        if (drawIn.value < 1f) {
            drawIn.animateTo(1f, tween(((1 - drawIn.value) * DRAW_IN_MILLIS).toInt(), easing = LinearEasing))
        }
    }
    LaunchedEffect(inactive, traveled, upcoming, arrows) {
        snapshotFlow { drawIn.value }.collect { restyle() }
    }

    LineLayer(sourceState = inactiveSource, layerId = InactiveStroke.layer, lineLayerState = inactive)
    LineLayer(sourceState = traveledSource, layerId = TraveledStroke.layer, lineLayerState = traveled)
    LineLayer(sourceState = upcomingSource, layerId = UpcomingStroke.layer, lineLayerState = upcoming)
    SymbolLayer(sourceState = upcomingSource, layerId = ARROWS_LAYER, symbolLayerState = arrows)
}

/** One stroke of the open line, its source, width and opacity, the same on the live map and on a still. */
private class RouteStroke(val source: String, val width: (LineZoom) -> Double, val opacity: Double) {
    val layer = "$source-layer"
}

private val InactiveStroke = RouteStroke("busu-route-inactive", { it.inactive }, INACTIVE_OPACITY)
private val TraveledStroke = RouteStroke("busu-route-traveled", { it.traveled }, TRAVELED_OPACITY)
private val UpcomingStroke = RouteStroke("busu-route-upcoming", { it.upcoming }, 1.0)
private const val ARROWS_LAYER = "busu-route-arrows-layer"

/** Every stroke's caps and joins. */
private val RoundEnds = Expression.literal("round")

private fun arrowSpacing() = zoomed { it.spacing }

private fun arrowSize() = zoomed { it.arrow / STREET.arrow }

private fun routeLineState(color: Color, stroke: RouteStroke) = routeLineState(color, DoubleValue(zoomed(stroke.width)), stroke.opacity)

private fun routeLineState(color: Color, width: DoubleValue, opacity: Double) = LineLayerState().apply {
    lineColor = ColorValue(color)
    lineWidth = width
    lineOpacity = DoubleValue(opacity)
    lineCap = LineCapValue(RoundEnds)
    lineJoin = LineJoinValue(RoundEnds)
}

private data class RouteGeometry(
    val inactive: List<LineString>,
    val traveled: LineString?,
    val upcoming: LineString?,
    val traveledMeters: Double,
    val upcomingMeters: Double,
    /** Every drawn direction's shape, and the active one's. */
    val shapeKeys: Set<String>,
    val activeKey: String?,
)

private const val METERS_PER_DEGREE = 111_320.0

/** Length along the ground, flat-earth: a city's lines are short enough for it. Never 0, so it can divide. */
internal fun List<Coordinate>.meters(): Double = zipWithNext { a, b ->
    val east = (b.longitude - a.longitude) * cos(Math.toRadians(a.latitude))
    hypot(east, b.latitude - a.latitude) * METERS_PER_DEGREE
}.sum().coerceAtLeast(1.0)

private fun RouteShape.key(): String {
    val first = coordinates.first()
    return "${coordinates.size}:${first.latitude}:${first.longitude}"
}

private fun routeSignature(shapes: List<RouteShape>, splitIndex: Int?) =
    shapes.joinToString(";") { shape ->
        val first = shape.coordinates.firstOrNull()
        "${shape.isActive}:${shape.coordinates.size}:${first?.latitude}:${first?.longitude}"
    } + "|$splitIndex"

private fun splitRoute(shapes: List<RouteShape>, splitIndex: Int?): RouteGeometry {
    val active = shapes.firstOrNull { it.isActive && it.coordinates.isNotEmpty() }
    val inactive = shapes
        .filter { !it.isActive && it.coordinates.isNotEmpty() }
        .map { it.coordinates.toLineString() }

    val keys = shapes.filter { it.coordinates.isNotEmpty() }.map { it.key() }.toSet()
    if (active == null) return RouteGeometry(inactive, null, null, 1.0, 1.0, keys, null)
    val split = splitIndex?.takeIf { it > 0 && it < active.coordinates.size - 1 } ?: 0
    val traveled = active.coordinates.subList(0, split + 1)
    val upcoming = active.coordinates.subList(split, active.coordinates.size)

    return RouteGeometry(
        inactive = inactive,
        traveled = traveled.takeIf { split > 0 }?.toLineString(),
        upcoming = upcoming.toLineString(),
        traveledMeters = traveled.meters(),
        upcomingMeters = upcoming.meters(),
        shapeKeys = keys,
        activeKey = active.key(),
    )
}

private fun List<Coordinate>.toLineString() = LineString.fromLngLats(map { it.toPoint() })

private fun lineData(lines: List<LineString>) =
    GeoJSONData(lines.map { Feature.fromGeometry(it) })

private fun arrowImage(density: Float): StyleImage = arrowBitmap(density).asStyleImage(ARROW_IMAGE, density)

/**
 * The open line as [RouteOverlay] leaves it once drawn in, added straight to a map still's style under [belowLayer]:
 * plain and dimmed up to [splitIndex], where the bus is, full weight with its chevrons after it.
 */
internal fun MapboxStyleManager.addRouteLine(coordinates: List<Coordinate>, splitIndex: Int, color: Color, density: Float, belowLayer: String) {
    val geometry = splitRoute(listOf(RouteShape(coordinates, isActive = true, directionId = 0)), splitIndex)
    fun add(stroke: RouteStroke, line: LineString?) {
        if (line == null) return
        addSource(geoJsonSource(stroke.source) { geometry(line) })
        addLayerBelow(
            lineLayer(stroke.layer, stroke.source) {
                lineColor(color.toArgb())
                lineWidth(zoomed(stroke.width))
                lineOpacity(stroke.opacity)
                lineCap(RoundEnds)
                lineJoin(RoundEnds)
            },
            belowLayer,
        )
    }
    add(TraveledStroke, geometry.traveled)
    add(UpcomingStroke, geometry.upcoming)
    addStyleImage(ARROW_IMAGE, density, arrowBitmap(density).toMapboxImage(), false, emptyList(), emptyList(), null)
    addLayerBelow(
        symbolLayer(ARROWS_LAYER, UpcomingStroke.source) {
            symbolPlacement(SymbolPlacement.LINE)
            symbolSpacing(arrowSpacing())
            iconSize(arrowSize())
            iconImage(ARROW_IMAGE)
            iconAllowOverlap(true)
            iconIgnorePlacement(true)
        },
        belowLayer,
    )
}

/** A white chevron pointing along +x, at its street size; line-placed symbols
 *  rotate it to the travel direction. Drawn in code so it tracks the display density. */
private fun arrowBitmap(density: Float): Bitmap {
    val stroke = ARROW_STROKE * density
    val height = STREET.arrow.toFloat() * density
    val size = (height + stroke * 2).toInt()
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        style = Paint.Style.STROKE
        strokeWidth = stroke
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    val middle = size / 2f
    Canvas(bitmap).drawPath(
        Path().apply {
            moveTo(middle - height / 4, middle - height / 2)
            lineTo(middle + height / 4, middle)
            lineTo(middle - height / 4, middle + height / 2)
        },
        paint,
    )
    return bitmap
}

private const val ARROW_IMAGE = "busu-route-chevron"

private const val STATION_ROUTE_WIDTH = 3.0

/** How much of the mode colour a station's lines keep over the map, as iOS's 0.3 alpha. */
private const val STATION_ROUTE_STRENGTH = 0.3f

/** The classic styles' land, which a station's lines are pre-mixed over. */
private val MapLandLight = Color(0xFFF7F7F7)
private val MapLandDark = Color(0xFF292929)

/**
 * An open station's lines, thin and pale, one layer per mode under everything
 * else we draw. Opaque in a shade pre-mixed with the map rather than translucent:
 * a translucent layer would darken every street its lines share.
 */
@Composable
@MapboxMapComposable
internal fun StationRoutes(routes: List<StationRoute>, colors: TransitShades, dark: Boolean) {
    val land = if (dark) MapLandDark else MapLandLight
    TransitMode.entries.forEach { mode ->
        key(mode) {
            val source = rememberGeoJsonSourceState(sourceId = "busu-station-routes-${mode.name.lowercase()}")
            val lines = remember(routes) { routes.filter { transitMode(it.routeType) == mode } }
            LaunchedEffect(lines) { source.data = lineData(lines.map { it.coordinates.toLineString() }) }
            val color = lerp(land, colors.forMode(mode), STATION_ROUTE_STRENGTH)
            LineLayer(
                sourceState = source,
                layerId = "busu-station-routes-${mode.name.lowercase()}-layer",
                lineLayerState = remember(color) { routeLineState(color, DoubleValue(STATION_ROUTE_WIDTH), 1.0) },
            )
        }
    }
}

private const val SELECTED_STATION_SCALE = 1.4f

/** How long the open station takes to turn purple, and back to grey. */
private const val OPEN_FADE_MILLIS = 300

/**
 * The city-wide stop layer — neutral badges with a white transit glyph, and
 * groups of close stations as a wider badge carrying their count, only drawn
 * zoomed in with no route selected. [markers] come from the station
 * [MarkerHost], which glides stations into and out of their groups; their
 * positions, fades and pops are fed into the style every frame they move, so
 * hundreds of stops still cost a handful of style images instead of hundreds of
 * view annotations. The engine owns density, so nothing here collides away.
 * The open station draws in layers of its own, larger, on top and in [openFill].
 */
@Composable
@MapboxMapComposable
@OptIn(MapboxDelicateApi::class)
internal fun StationBadges(markers: List<MapMarker<StationItem>>, selectedStopId: Int?, fill: Color, openFill: Color, dark: Boolean) {
    val source = rememberGeoJsonSourceState(sourceId = "busu-stations")
    val openSource = rememberGeoJsonSourceState(sourceId = "busu-station-open")

    val context = LocalContext.current
    val density = LocalDensity.current.density
    // the ids carry the colours, so theme and tone: the style caches images by
    // id, so a light badge would otherwise survive the switch to dark
    val badge = remember(context, density, dark, fill) { stationImage(context, "busu-station-badge", fill, dark, density) }
    val openBadge = remember(context, density, dark, openFill) { stationImage(context, "busu-station-badge-open", openFill, dark, density) }
    val openness = rememberOpenness(selectedStopId)

    val latestMarkers by rememberUpdatedState(markers)
    // two flows, so a fading pin re-sends only itself, not the whole city
    LaunchedEffect(source) {
        snapshotFlow { latestMarkers.filter { it.stopId !in openness }.map { it.feature() } }
            .collect { source.data = GeoJSONData(it) }
    }
    LaunchedEffect(openSource) {
        snapshotFlow { latestMarkers.mapNotNull { marker -> openness[marker.stopId]?.let { marker.openFeature(it.value) } } }
            .collect { openSource.data = GeoJSONData(it) }
    }

    SymbolLayer(
        sourceState = source,
        layerId = "busu-stations-layer",
        symbolLayerState = remember(badge) { stationLayerState(badge, Expression.eq(Expression.get(KIND), Expression.literal(STATION))) },
    )
    // one layer per group size on screen, each with its own rasterized count
    val counts = markers.filter { it.isCluster }.map { it.members.size }.distinct().sorted()
    counts.forEach { count ->
        key(count) {
            val group = remember(context, density, dark, fill, count) { stationGroupBadge(context, count, fill, dark, density) }
            SymbolLayer(
                sourceState = source,
                layerId = "busu-station-group-$count-layer",
                symbolLayerState = remember(group) {
                    stationLayerState(group, Expression.eq(Expression.get(COUNT), Expression.literal(count.toLong())))
                },
            )
        }
    }
    // the grey badge under the open one, so the open colour fades in over it
    SymbolLayer(
        sourceState = openSource,
        layerId = "busu-station-open-base-layer",
        symbolLayerState = remember(badge) { stationLayerState(badge, opacity = OPACITY) },
    )
    SymbolLayer(
        sourceState = openSource,
        layerId = "busu-station-open-layer",
        symbolLayerState = remember(openBadge) { stationLayerState(openBadge, opacity = OPEN_OPACITY) },
    )
}

/** How far each station is into its open look, 0 grey to 1 [openFill]: the open
 *  one fades in, the one it replaced fades back out and then leaves the map. A
 *  map coming back with a station open shows it open, without the fade. */
@Composable
private fun rememberOpenness(selectedStopId: Int?): Map<Int, Animatable<Float, AnimationVector1D>> {
    val fades = remember {
        mutableStateMapOf<Int, Animatable<Float, AnimationVector1D>>().apply {
            if (selectedStopId != null) put(selectedStopId, Animatable(1f))
        }
    }
    LaunchedEffect(selectedStopId) {
        if (selectedStopId != null) fades.getOrPut(selectedStopId) { Animatable(0f) }
        fades.toList().forEach { (stopId, fade) ->
            launch {
                val open = stopId == selectedStopId
                fade.animateTo(if (open) 1f else 0f, tween(OPEN_FADE_MILLIS))
                if (!open) fades.remove(stopId)
            }
        }
    }
    return fades
}

private const val KIND = "kind"
private const val STATION = "station"
private const val COUNT = "count"
private const val OPACITY = "opacity"
private const val OPEN_OPACITY = "open-opacity"
private const val SCALE = "scale"

private val MapMarker<StationItem>.stopId: Int? get() = item?.stop?.stopId

/** A station's or group's feature as it stands this frame. */
private fun MapMarker<StationItem>.feature(): Feature = Feature.fromGeometry(position.toPoint()).apply {
    if (isCluster) addNumberProperty(COUNT, members.size) else addStringProperty(KIND, STATION)
    addNumberProperty(OPACITY, opacity)
    addNumberProperty(SCALE, bubbleScale)
}

/** The open station, or one fading back, [openness] of the way to its open look. */
private fun MapMarker<StationItem>.openFeature(openness: Float): Feature = Feature.fromGeometry(position.toPoint()).apply {
    addNumberProperty(OPACITY, opacity)
    addNumberProperty(OPEN_OPACITY, opacity * openness)
    addNumberProperty(SCALE, bubbleScale * (1 + (SELECTED_STATION_SCALE - 1) * openness))
}

/** A station badge whose image id carries the theme and colour. */
private fun stationImage(context: Context, name: String, fill: Color, dark: Boolean, density: Float) = stationBadge(
    context = context,
    imageId = "$name-${if (dark) "dark" else "light"}-${fill.toArgb()}",
    fill = fill,
    glyphRes = R.drawable.ic_stop,
    dark = dark,
    density = density,
)

private fun stationLayerState(image: StyleImage, filter: Expression? = null, opacity: String = OPACITY) = SymbolLayerState().apply {
    filter?.let { this.filter = Filter(it) }
    iconImage = ImageValue(image)
    iconSize = DoubleValue(Expression.get(SCALE))
    iconOpacity = DoubleValue(Expression.get(opacity))
    iconAllowOverlap = BooleanValue(true)
    iconIgnorePlacement = BooleanValue(true)
}
