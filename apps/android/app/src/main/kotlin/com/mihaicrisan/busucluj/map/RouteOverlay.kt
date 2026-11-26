package com.mihaicrisan.busucluj.map

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import com.mapbox.geojson.Feature
import com.mapbox.geojson.LineString
import com.mapbox.maps.MapboxDelicateApi
import com.mapbox.maps.extension.compose.MapboxMapComposable
import com.mapbox.maps.extension.compose.style.BooleanValue
import com.mapbox.maps.extension.compose.style.ColorValue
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
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.data.model.Coordinate

/**
 * One direction's drawable polyline. `isActive` is the direction shown in the
 * sheet (drawn at full weight); the other is dimmed underneath.
 */
data class RouteShape(
    val coordinates: List<Coordinate>,
    val isActive: Boolean,
    val directionId: Int,
)

private const val UPCOMING_WIDTH = 7.5
private const val INACTIVE_WIDTH = 4.0
private const val TRAVELED_OPACITY = 0.8
private const val INACTIVE_OPACITY = 0.4
private const val ARROW_SPACING = 62.0

/**
 * The selected route: the opposite direction dimmed underneath, then the active
 * direction split at the bus — everything behind it plain and slightly dimmed,
 * everything ahead full weight with travel-direction arrowheads stamped along it.
 *
 * The geometry is rebuilt only when the shapes or the split point actually
 * change, so a vehicle tick never touches the style.
 */
@Composable
@MapboxMapComposable
@OptIn(MapboxDelicateApi::class)
internal fun RouteOverlay(shapes: List<RouteShape>, color: Color, splitIndex: Int?) {
    val geometry = remember(routeSignature(shapes, splitIndex)) { splitRoute(shapes, splitIndex) }

    val inactiveSource = rememberGeoJsonSourceState(sourceId = "busu-route-inactive")
    val traveledSource = rememberGeoJsonSourceState(sourceId = "busu-route-traveled")
    val upcomingSource = rememberGeoJsonSourceState(sourceId = "busu-route-upcoming")

    LaunchedEffect(geometry) {
        inactiveSource.data = lineData(geometry.inactive)
        traveledSource.data = lineData(listOfNotNull(geometry.traveled))
        upcomingSource.data = lineData(listOfNotNull(geometry.upcoming))
    }

    LineLayer(
        sourceState = inactiveSource,
        layerId = "busu-route-inactive-layer",
        lineLayerState = remember(color) { routeLineState(color, INACTIVE_WIDTH, INACTIVE_OPACITY) },
    )
    LineLayer(
        sourceState = traveledSource,
        layerId = "busu-route-traveled-layer",
        lineLayerState = remember(color) { routeLineState(color, UPCOMING_WIDTH, TRAVELED_OPACITY) },
    )
    LineLayer(
        sourceState = upcomingSource,
        layerId = "busu-route-upcoming-layer",
        lineLayerState = remember(color) { routeLineState(color, UPCOMING_WIDTH, 1.0) },
    )

    val density = LocalDensity.current.density
    val arrow = remember(density) { arrowImage(density) }
    SymbolLayer(
        sourceState = upcomingSource,
        layerId = "busu-route-arrows-layer",
        symbolLayerState = remember(arrow) {
            SymbolLayerState().apply {
                symbolPlacement = SymbolPlacementValue.LINE
                symbolSpacing = DoubleValue(ARROW_SPACING)
                iconImage = ImageValue(arrow)
                iconAllowOverlap = BooleanValue(true)
                iconIgnorePlacement = BooleanValue(true)
            }
        },
    )
}

private fun routeLineState(color: Color, width: Double, opacity: Double) = LineLayerState().apply {
    lineColor = ColorValue(color)
    lineWidth = DoubleValue(width)
    lineOpacity = DoubleValue(opacity)
    lineCap = LineCapValue.ROUND
    lineJoin = LineJoinValue.ROUND
}

private data class RouteGeometry(
    val inactive: List<LineString>,
    val traveled: LineString?,
    val upcoming: LineString?,
)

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

    if (active == null) return RouteGeometry(inactive, null, null)
    val split = splitIndex?.takeIf { it > 0 && it < active.coordinates.size - 1 }
        ?: return RouteGeometry(inactive, null, active.coordinates.toLineString())

    return RouteGeometry(
        inactive = inactive,
        traveled = active.coordinates.subList(0, split + 1).toLineString(),
        upcoming = active.coordinates.subList(split, active.coordinates.size).toLineString(),
    )
}

private fun List<Coordinate>.toLineString() = LineString.fromLngLats(map { it.toPoint() })

private fun lineData(lines: List<LineString>) =
    GeoJSONData(lines.map { Feature.fromGeometry(it) })

/** Filled arrowhead pointing along +x; line-placed symbols rotate it to the
 *  travel direction. Drawn in code so it tracks the display density. */
private fun arrowImage(density: Float): StyleImage {
    val size = (12 * density).toInt().coerceAtLeast(8)
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.argb(230, 255, 255, 255)
        style = Paint.Style.FILL
    }
    val w = size.toFloat()
    Canvas(bitmap).drawPath(
        Path().apply {
            moveTo(w * 0.2f, w * 0.12f)
            lineTo(w * 0.85f, w * 0.5f)
            lineTo(w * 0.2f, w * 0.88f)
            close()
        },
        paint,
    )
    return bitmap.asStyleImage("busu-route-arrow", density)
}

private const val SELECTED_STATION_SCALE = 1.4

/**
 * The city-wide stop layer — neutral badges with a white transit glyph, and
 * groups of close stations as a wider badge carrying their count, only drawn
 * zoomed in with no route selected. [markers] come from the station
 * [MarkerHost], which glides stations into and out of their groups; their
 * positions, fades and pops are fed into the style every frame they move, so
 * hundreds of stops still cost a handful of style images instead of hundreds of
 * view annotations. The engine owns density, so nothing here collides away.
 * The focused station is a layer of its own so it draws larger and on top.
 */
@Composable
@MapboxMapComposable
@OptIn(MapboxDelicateApi::class)
internal fun StationBadges(markers: List<MapMarker<StationItem>>, selectedStopId: Int?, fill: Color, dark: Boolean) {
    val source = rememberGeoJsonSourceState(sourceId = "busu-stations")
    val selectedSource = rememberGeoJsonSourceState(sourceId = "busu-station-selected")

    val context = LocalContext.current
    val density = LocalDensity.current.density
    // the id carries the theme: the style caches images by id, so a light badge
    // would otherwise survive the switch to dark
    val badge = remember(context, density, dark, fill) {
        stationBadge(
            context = context,
            imageId = "busu-station-badge-${if (dark) "dark" else "light"}",
            fill = fill,
            glyphRes = R.drawable.ic_stop,
            dark = dark,
            density = density,
        )
    }

    val latestMarkers by rememberUpdatedState(markers)
    val latestSelected by rememberUpdatedState(selectedStopId)
    LaunchedEffect(source, selectedSource) {
        snapshotFlow { latestMarkers.map { it.feature(latestSelected) } to latestSelected }.collect { (features, selected) ->
            source.data = GeoJSONData(features.filterNotNull())
            selectedSource.data = GeoJSONData(
                latestMarkers.filter { it.item?.stop?.stopId == selected && selected != null }
                    .map { Feature.fromGeometry(it.position.toPoint()) },
            )
        }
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
    SymbolLayer(
        sourceState = selectedSource,
        layerId = "busu-station-selected-layer",
        symbolLayerState = remember(badge) {
            SymbolLayerState().apply {
                iconImage = ImageValue(badge)
                iconSize = DoubleValue(SELECTED_STATION_SCALE)
                iconAllowOverlap = BooleanValue(true)
                iconIgnorePlacement = BooleanValue(true)
            }
        },
    )
}

private const val KIND = "kind"
private const val STATION = "station"
private const val COUNT = "count"
private const val OPACITY = "opacity"
private const val SCALE = "scale"

/** A station's or group's feature as it stands this frame; the open station draws in its own layer. */
private fun MapMarker<StationItem>.feature(selectedStopId: Int?): Feature? {
    if (selectedStopId != null && item?.stop?.stopId == selectedStopId) return null
    return Feature.fromGeometry(position.toPoint()).apply {
        if (isCluster) addNumberProperty(COUNT, members.size) else addStringProperty(KIND, STATION)
        addNumberProperty(OPACITY, opacity)
        addNumberProperty(SCALE, bubbleScale)
    }
}

private fun stationLayerState(image: StyleImage, filter: Expression) = SymbolLayerState().apply {
    this.filter = Filter(filter)
    iconImage = ImageValue(image)
    iconSize = DoubleValue(Expression.get(SCALE))
    iconOpacity = DoubleValue(Expression.get(OPACITY))
    iconAllowOverlap = BooleanValue(true)
    iconIgnorePlacement = BooleanValue(true)
}
