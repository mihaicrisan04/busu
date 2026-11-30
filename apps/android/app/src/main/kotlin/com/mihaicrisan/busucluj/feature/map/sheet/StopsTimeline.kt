package com.mihaicrisan.busucluj.feature.map.sheet

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.data.convex.dto.ConnectingRoute
import com.mihaicrisan.busucluj.data.convex.dto.PlainStopWithTime
import com.mihaicrisan.busucluj.data.convex.dto.nearestIndex
import com.mihaicrisan.busucluj.data.model.Coordinate
import com.mihaicrisan.busucluj.design.Busu
import com.mihaicrisan.busucluj.design.BusuTheme
import com.mihaicrisan.busucluj.design.DS
import com.mihaicrisan.busucluj.design.RollingText
import com.mihaicrisan.busucluj.design.Skeleton
import com.mihaicrisan.busucluj.design.SkeletonRow
import com.mihaicrisan.busucluj.design.SkeletonText
import com.mihaicrisan.busucluj.design.TransitMode
import com.mihaicrisan.busucluj.design.transitMode
import com.mihaicrisan.busucluj.station.shortMinutes

private const val CollapsedChipCount = 4
private val RailWidth = 22.dp
private val RailLineWidth = 8.dp
private val DotCenterY = 12.dp

/**
 * The line's stops as a vertical timeline on a line-coloured rail. A live bus
 * shows only the stops still ahead of it with relative ETAs; a plain route shows
 * every stop with its scheduled time. Emitted as lazy items so a long line stays
 * cheap to re-measure while the sheet is dragged.
 */
internal fun LazyListScope.stopsTimelineSection(
    stops: List<PlainStopWithTime>,
    color: Color,
    routeId: Int,
    vehicleCoordinate: Coordinate?,
    stopRoutes: Map<Int, List<ConnectingRoute>>,
    onSelectConnectingRoute: (Int) -> Unit,
    onSelectStop: (PlainStopWithTime) -> Unit,
) {
    val nearest = vehicleCoordinate?.let { stops.nearestIndex(it) }
    val rendered = stops.indices.drop(nearest ?: 0)
    item(key = "stops-header") {
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = DS.Space.s),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SectionTitle(stringResource(R.string.sheet_stops), Modifier.weight(1f))
            Text(
                text = if (nearest != null) {
                    stringResource(R.string.sheet_stops_remaining, rendered.size)
                } else {
                    rendered.size.toString()
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    itemsIndexed(rendered, key = { _, index -> stops[index].id }) { position, index ->
        val stop = stops[index]
        StopTimelineRow(
            stop = stop,
            color = color,
            isFirst = position == 0,
            isLast = position == rendered.lastIndex,
            trailing = stopTrailingText(stops, index, nearest),
            connections = connections(stopRoutes[stop.stopId], routeId),
            onSelectConnectingRoute = onSelectConnectingRoute,
            onSelectStop = { onSelectStop(stop) },
        )
    }
}

/** The rail and stops in blocks, below the real title, while the bundle loads. */
internal fun LazyListScope.stopsSkeletonSection(count: Int = 6) {
    item(key = "stops-header") {
        SectionTitle(stringResource(R.string.sheet_stops), Modifier.padding(bottom = DS.Space.s))
    }
    items(count, key = { "stop-skeleton-$it" }) { index ->
        SkeletonRow(index, Modifier.animateItem()) {
            StopSkeletonRow(index, isFirst = index == 0, isLast = index == count - 1)
        }
    }
}

/** [StopTimelineRow]'s geometry in the skeleton tone: rail, dot, name and time. */
@Composable
private fun StopSkeletonRow(index: Int, isFirst: Boolean, isLast: Boolean) {
    val fill = Busu.colors.skeletonFill
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 46.dp)
            .drawBehind {
                // one path, so the translucent dot and rail don't darken where they overlap
                val centerX = RailWidth.toPx() / 2f
                val dotY = DotCenterY.toPx()
                val lineWidth = RailLineWidth.toPx()
                val rail = Path().apply {
                    addRect(
                        Rect(
                            left = centerX - lineWidth / 2f,
                            top = if (isFirst) dotY else 0f,
                            right = centerX + lineWidth / 2f,
                            bottom = if (isLast) dotY else size.height,
                        ),
                    )
                }
                val dot = Path().apply { addOval(Rect(Offset(centerX, dotY), RailWidth.toPx() / 2f)) }
                drawPath(Path.combine(PathOperation.Union, rail, dot), fill)
            }
            .padding(start = RailWidth + DS.Space.card, bottom = DS.Space.m),
        verticalAlignment = Alignment.Top,
    ) {
        SkeletonText(
            MaterialTheme.typography.titleMedium,
            height = 11.dp,
            modifier = Modifier.weight(1f),
            widthFraction = Skeleton.width(index),
        )
        Spacer(Modifier.width(DS.Space.s))
        SkeletonText(MaterialTheme.typography.bodyMedium, height = 10.dp, width = 36.dp)
    }
}

/** Live bus → ETA from its nearest stop; plain route → the scheduled clock time. */
@Composable
private fun stopTrailingText(
    stops: List<PlainStopWithTime>,
    index: Int,
    nearest: Int?,
): String {
    val base = nearest?.let { serviceMinutes(stops[it].arrivalTime) }
    val target = serviceMinutes(stops[index].arrivalTime)
    if (base == null || target == null) return clockText(stops[index].arrivalTime)
    val eta = (target - base).coerceAtLeast(0)
    return LocalResources.current.shortMinutes(eta)
}

/** Other lines at a stop — this one dropped, tram/trolley before bus, then by name. */
private fun connections(all: List<ConnectingRoute>?, routeId: Int): List<ConnectingRoute> =
    all.orEmpty()
        .filter { it.routeId != routeId }
        .sortedWith(compareBy({ it.routeType }, { it.routeShortName }))

/**
 * One stop: a bold continuous rail with a large dot painted behind the row (the
 * line runs unbroken behind the dot and caps at the first and last stop), the
 * tappable name + time, and chips for the other lines serving it.
 */
@Composable
private fun StopTimelineRow(
    stop: PlainStopWithTime,
    color: Color,
    isFirst: Boolean,
    isLast: Boolean,
    trailing: String,
    connections: List<ConnectingRoute>,
    onSelectConnectingRoute: (Int) -> Unit,
    onSelectStop: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val dotFill = Busu.colors.cardInterior
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 46.dp)
            .drawBehind {
                val centerX = RailWidth.toPx() / 2f
                val dotY = DotCenterY.toPx()
                val lineWidth = RailLineWidth.toPx()
                if (!isFirst) {
                    drawRect(
                        color = color,
                        topLeft = Offset(centerX - lineWidth / 2f, 0f),
                        size = Size(lineWidth, dotY),
                    )
                }
                if (!isLast) {
                    drawRect(
                        color = color,
                        topLeft = Offset(centerX - lineWidth / 2f, dotY),
                        size = Size(lineWidth, size.height - dotY),
                    )
                }
                val outerRadius = RailWidth.toPx() / 2f
                drawCircle(dotFill, radius = outerRadius, center = Offset(centerX, dotY))
                drawCircle(
                    color = color,
                    radius = outerRadius - 2.dp.toPx(),
                    center = Offset(centerX, dotY),
                    style = Stroke(width = 4.dp.toPx()),
                )
            }
            .padding(start = RailWidth + DS.Space.card, bottom = DS.Space.m),
        verticalArrangement = Arrangement.spacedBy(DS.Space.s),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().clickable(onClick = onSelectStop),
            verticalAlignment = Alignment.Top,
        ) {
            // the chevron hugs the name rather than the far edge, as on iOS, and
            // centres on its first line so a wrapped name doesn't drag it down
            Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.Top) {
                val nameStyle = MaterialTheme.typography.titleMedium
                val nameLayout = remember { TextLayoutHolder() }
                Text(
                    text = stop.stopName,
                    modifier = Modifier.weight(1f, fill = false).hugLines(nameLayout),
                    style = nameStyle,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    onTextLayout = { nameLayout.result = it },
                )
                Box(
                    modifier = Modifier.height(with(LocalDensity.current) { nameStyle.lineHeight.toDp() }),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_sheet_chevron_right),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
            Spacer(Modifier.width(DS.Space.s))
            RollingText(trailing) {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (connections.isNotEmpty()) {
            val shown = if (expanded) connections else connections.take(CollapsedChipCount)
            val overflow = connections.size - shown.size
            FlowRow(
                modifier = Modifier.fillMaxWidth().animateContentSize(DS.Motion.snappy()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                shown.forEach { route ->
                    ConnectingRouteChip(route) { onSelectConnectingRoute(route.routeId) }
                }
                if (overflow > 0 || expanded) {
                    MoreChip(expanded = expanded, overflow = overflow) { expanded = !expanded }
                }
            }
        }
    }
}

/** A line serving a stop — its number in the line's colour on a soft tint; tappable with [onClick]. */
@Composable
internal fun ConnectingRouteChip(route: ConnectingRoute, onClick: (() -> Unit)? = null) {
    val color = Busu.colors.forLine(transitMode(route.routeType), route.routeShortName)
    val label = stringResource(R.string.line_content_description, route.routeShortName)
    Text(
        text = route.routeShortName,
        modifier = Modifier
            .clearAndSetSemantics { contentDescription = label }
            .clip(CircleShape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .background(color.copy(alpha = 0.14f), CircleShape)
            .border(1.dp, color.copy(alpha = 0.28f), CircleShape)
            .padding(horizontal = DS.Space.s, vertical = DS.Space.xs),
        color = color,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.ExtraBold,
    )
}

/** The "+N" / "less" expander for a stop's overflowing connecting lines. */
@Composable
private fun MoreChip(expanded: Boolean, overflow: Int, onClick: () -> Unit) {
    val neutral = MaterialTheme.colorScheme.onSurfaceVariant
    val label = stringResource(
        if (expanded) R.string.sheet_show_fewer_lines else R.string.sheet_show_more_lines,
    )
    Text(
        text = if (expanded) stringResource(R.string.sheet_less) else "+$overflow",
        modifier = Modifier
            .clearAndSetSemantics { contentDescription = label }
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .background(neutral.copy(alpha = 0.16f), CircleShape)
            .border(1.dp, neutral.copy(alpha = 0.25f), CircleShape)
            .padding(horizontal = DS.Space.s, vertical = DS.Space.xs),
        color = neutral,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.ExtraBold,
    )
}

@PreviewLightDark
@Composable
private fun StopsTimelinePreview() {
    BusuTheme {
        val color = Busu.colors.forLine(TransitMode.TROLLEYBUS, "31")
        LazyColumn(
            modifier = Modifier.background(Busu.colors.screen).padding(DS.Space.l),
        ) {
            stopsTimelineSection(
                stops = previewStops,
                color = color,
                routeId = PreviewRouteId,
                vehicleCoordinate = null,
                stopRoutes = previewStopRoutes,
                onSelectConnectingRoute = {},
                onSelectStop = {},
            )
        }
    }
}

@PreviewLightDark
@Composable
private fun StopsTimelineLivePreview() {
    BusuTheme {
        val color = Busu.colors.forLine(TransitMode.TROLLEYBUS, "31")
        LazyColumn(
            modifier = Modifier.background(Busu.colors.screen).padding(DS.Space.l),
        ) {
            stopsTimelineSection(
                stops = previewStops,
                color = color,
                routeId = PreviewRouteId,
                vehicleCoordinate = previewStops[1].coordinate,
                stopRoutes = previewStopRoutes,
                onSelectConnectingRoute = {},
                onSelectStop = {},
            )
        }
    }
}
