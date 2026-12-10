package com.mihaicrisan.busucluj.map

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.data.convex.dto.Vehicle
import com.mihaicrisan.busucluj.design.Busu
import com.mihaicrisan.busucluj.design.DS
import com.mihaicrisan.busucluj.design.Intern
import com.mihaicrisan.busucluj.design.TransitMode
import com.mihaicrisan.busucluj.design.iconRes
import com.mihaicrisan.busucluj.design.labelRes
import com.mihaicrisan.busucluj.design.transitMode
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.delay

/** How solo bus pins are drawn (a user setting on iOS). */
enum class VehiclePinStyle { MINIMAL, DETAILED }

/**
 * Shared dot styling, mirroring iOS's `DotStyle`: theme-aware chip surfaces plus
 * the thin "lit" rim — highlighted at the top, faint dark at the bottom. Markers
 * are the one place the flat-surface rule bends, exactly as it does on iOS: over
 * photographic map tiles a dot needs an edge to read as an object.
 */
object DotStyle {
    /** The stop chip: an 18 dp square with 5 dp corners and its glyph 3 dp in, like iOS's 18 pt pin; the station badge paints the same. */
    const val STOP_CHIP_DP = 18f
    const val STOP_CHIP_RADIUS_DP = 5f
    const val STOP_GLYPH_INSET_DP = 3f

    /** The lit rim's top and bottom, shared with the painted badges. */
    fun rimTop(dark: Boolean): Color = Color.White.copy(alpha = if (dark) 0.18f else 0.5f)

    fun rimBottom(dark: Boolean): Color = Color.Black.copy(alpha = if (dark) 0.04f else 0.10f)

    val background: Color
        @Composable @ReadOnlyComposable
        get() = if (Busu.colors.isDark) Color(0xFF333333) else Color.White

    /** Line number/glyph of a bus running the other direction than the one viewed. */
    val offDirectionContent: Color
        @Composable @ReadOnlyComposable
        get() = if (Busu.colors.isDark) Color(0xFF7A7A7A) else Color(0xFFB3B3B3)

    val countBackground: Color
        @Composable @ReadOnlyComposable
        get() = if (Busu.colors.isDark) Color(0xFF525252) else Color(0xFF8F8F8F)

    val litRim: Brush
        @Composable @ReadOnlyComposable
        get() {
            val dark = Busu.colors.isDark
            return Brush.verticalGradient(listOf(rimTop(dark), Color.White.copy(alpha = 0f), rimBottom(dark)))
        }
}

@Composable
private fun Modifier.dotChip(shape: Shape, fill: Color): Modifier =
    background(fill, shape).border(1.dp, DotStyle.litRim, shape)

/** Blend toward black — the dimmed outer ring of a selected minimal dot. */
private fun Color.darkened(amount: Float) =
    copy(red = red * (1 - amount), green = green * (1 - amount), blue = blue * (1 - amount))

private const val SELECTED_SCALE = 1.1f

/** Transparent margin so a scaled chip never draws past the annotation view's
 *  bounds — Mapbox clips overflow to a visible square. */
private val MARKER_BLEED = 5.dp

/** The age badge is one size whatever it reads, so it stays put as it counts. */
private val BADGE_WIDTH = 30.dp
private val BADGE_HEIGHT = 17.dp

/** Where the age badge sits on the bus chip's top right corner: its left edge this far in from the chip's
 *  right, its top this far above the chip's top. */
private val BADGE_INTO_CHIP = 8.dp
private val BADGE_ABOVE_CHIP = BADGE_HEIGHT - 5.dp

/**
 * A live bus. Unselected it is a neutral chip carrying the line number in the
 * line colour — grayed out when the bus runs the other direction than the
 * sheet's viewed one; selected it inverts into a solid line-coloured chip with white
 * content and grows — both animated, so a selection change reads as motion.
 */
@Composable
fun VehicleChip(
    vehicle: Vehicle,
    style: VehiclePinStyle,
    selected: Boolean,
    offDirection: Boolean,
    modifier: Modifier = Modifier,
    /** How old the bus's position is, read out with it; the map shows it on a badge of its own. */
    age: State<Int?>? = null,
) {
    val mode = transitMode(vehicle.routeType)
    val color = Busu.colors.forLine(mode, vehicle.routeShortName)
    val neutral = DotStyle.background
    val scale by animateFloatAsState(
        targetValue = if (selected) SELECTED_SCALE else 1f,
        animationSpec = tween(DS.Motion.QuickMillis),
        label = "vehicleChipScale",
    )
    val content by animateColorAsState(
        targetValue = when {
            selected -> Color.White
            offDirection -> DotStyle.offDirectionContent
            else -> color
        },
        animationSpec = tween(DS.Motion.QuickMillis),
        label = "vehicleChipContent",
    )
    val description = stringResource(
        R.string.map_vehicle_content_description,
        stringResource(mode.labelRes),
        vehicle.routeShortName,
    )

    val resources = LocalContext.current.resources

    Box(
        modifier = modifier.clearAndSetSemantics {
            contentDescription = description
            age?.value?.let { seconds ->
                val spoken = if (seconds < 60) {
                    resources.getQuantityString(R.plurals.map_seconds_accessibility, seconds, seconds)
                } else {
                    resources.getQuantityString(R.plurals.map_minutes_accessibility, seconds / 60, seconds / 60)
                }
                stateDescription = resources.getString(R.string.map_vehicle_position_age, spoken)
            }
        },
        contentAlignment = Alignment.Center,
    ) {
        Box(modifier = Modifier.padding(MARKER_BLEED).scale(scale)) {
            when (style) {
                VehiclePinStyle.MINIMAL -> MinimalChip(vehicle.routeShortName, color, neutral, content, selected)
                VehiclePinStyle.DETAILED -> DetailedChip(vehicle.routeShortName, mode, color, neutral, content, selected)
            }
        }
    }
}

/** Whole seconds since a bus's position was measured at [timestamp], ticking; null without a readable one. */
@Composable
fun rememberPositionAge(timestamp: String?): State<Int?> =
    produceState<Int?>(initialValue = null, timestamp) {
        val fix = timestamp?.let { runCatching { Instant.parse(it) }.getOrNull() }
        if (fix == null) {
            value = null
            return@produceState
        }
        while (true) {
            val now = Instant.now()
            value = PositionAge.seconds(fix, now)
            // wake as the next whole second of age begins
            delay(1000 - Duration.between(fix, now).toMillis().mod(1000L))
        }
    }

/**
 * How old the selected bus's position is, [seconds], over its chip's top right corner: a map view of its own, so the
 * chip never changes size for it. It fades in as it appears and leaves with the selection.
 */
@Composable
fun PositionAgeBadge(vehicle: Vehicle, seconds: Int, modifier: Modifier = Modifier) {
    val color = Busu.colors.forLine(transitMode(vehicle.routeType), vehicle.routeShortName)
    val appearing = remember { MutableTransitionState(false).apply { targetState = true } }
    AnimatedVisibility(
        visibleState = appearing,
        // the chip reads the age out
        modifier = modifier.clearAndSetSemantics {},
        enter = fadeIn(tween(DS.Motion.QuickMillis)),
    ) {
        Box(
            modifier = Modifier
                .width(BADGE_WIDTH)
                .heightIn(min = BADGE_HEIGHT)
                .background(DotStyle.background, CircleShape)
                .border(0.5.dp, Color.Black.copy(alpha = 0.14f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            MarkerLabel(PositionAge.text(seconds), color, 11.sp)
        }
    }
}

/** From a bus chip's anchor, its bottom centre, to the age badge's top left, in pixels, for a [VehicleChip]
 *  measured at [chipSize]. */
fun Density.positionAgeBadgeOffset(chipSize: IntSize): Offset = Offset(
    x = chipSize.width / 2f - (MARKER_BLEED + BADGE_INTO_CHIP).toPx(),
    y = chipSize.height - MARKER_BLEED.toPx() + BADGE_ABOVE_CHIP.toPx(),
)

/** Circle with the line number; when selected the ring darkens around a
 *  full-colour core — iOS's "container in container" look. */
@Composable
private fun MinimalChip(
    shortName: String,
    color: Color,
    neutral: Color,
    contentColor: Color,
    selected: Boolean,
) {
    val outer by animateColorAsState(
        targetValue = if (selected) color.darkened(0.14f) else neutral,
        animationSpec = tween(DS.Motion.QuickMillis),
        label = "minimalChipOuter",
    )
    val inner by animateColorAsState(
        targetValue = if (selected) color else neutral,
        animationSpec = tween(DS.Motion.QuickMillis),
        label = "minimalChipInner",
    )
    Box(
        modifier = Modifier.requiredSize(36.dp).dotChip(CircleShape, outer),
        contentAlignment = Alignment.Center,
    ) {
        Box(modifier = Modifier.requiredSize(30.dp).background(inner, CircleShape))
        MarkerLabel(shortName, contentColor, 13.sp)
    }
}

/** Rounded rect with a mode glyph beside the number. */
@Composable
private fun DetailedChip(
    shortName: String,
    mode: TransitMode,
    color: Color,
    neutral: Color,
    contentColor: Color,
    selected: Boolean,
) {
    val shape = RoundedCornerShape(DS.Radii.pill)
    val fill by animateColorAsState(
        targetValue = if (selected) color else neutral,
        animationSpec = tween(DS.Motion.QuickMillis),
        label = "detailedChipFill",
    )
    Row(
        modifier = Modifier.height(30.dp).dotChip(shape, fill).padding(horizontal = DS.Space.s),
        horizontalArrangement = Arrangement.spacedBy(DS.Space.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(mode.iconRes),
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(16.dp),
        )
        MarkerLabel(shortName, contentColor, 13.sp)
    }
}

@Composable
private fun MarkerLabel(text: String, color: Color, size: TextUnit) {
    Text(
        text = text,
        color = color,
        fontFamily = Intern,
        fontWeight = FontWeight.ExtraBold,
        fontSize = size,
        maxLines = 1,
    )
}

private fun Modifier.semanticLabel(label: String) =
    clearAndSetSemantics { contentDescription = label }

/**
 * A cluster of buses: their line numbers as overlapping bubbles. Two and three
 * members get hand-placed arrangements; beyond that a loose 2x2 grid whose last
 * slot becomes a "+N" badge. Grayed per bubble, so direction survives stacking
 * in a mixed cluster.
 */
@Composable
fun ClusterBubbles(
    members: List<Vehicle>,
    activeTripIds: Set<String>,
    modifier: Modifier = Modifier,
) {
    val description = stringResource(R.string.map_cluster_content_description, members.size)
    // iOS's arrangements overhang their frame by a couple of points (the pair's
    // -2 offsets, the grid's jitter); the bleed keeps that overhang drawn
    val frame = modifier.semanticLabel(description).padding(MARKER_BLEED)
    when (members.size) {
        2 -> Box(frame.requiredSize(52.dp, 36.dp)) {
            Bubble(members[0], activeTripIds, 28.dp, (-2).dp, 2.dp)
            Bubble(members[1], activeTripIds, 28.dp, 24.dp, (-2).dp)
        }
        3 -> Box(frame.requiredSize(56.dp, 48.dp)) {
            Bubble(members[0], activeTripIds, 26.dp, 15.dp, 0.dp)
            Bubble(members[1], activeTripIds, 26.dp, 0.dp, 20.dp)
            Bubble(members[2], activeTripIds, 26.dp, 30.dp, 18.dp)
        }
        else -> Box(frame.requiredSize(60.dp)) { ClusterGrid(members, activeTripIds) }
    }
}

/** Bubble slots for the 2x2 grid, with iOS's slight per-slot jitter baked in. */
private val GridSlots = listOf(
    5.dp to 7.dp,
    35.dp to 5.dp,
    6.dp to 36.dp,
    34.dp to 34.dp,
)

@Composable
private fun BoxScope.ClusterGrid(members: List<Vehicle>, activeTripIds: Set<String>) {
    val total = members.size
    val dots = if (total <= 4) total else 3
    members.take(dots).forEachIndexed { index, member ->
        Bubble(member, activeTripIds, 26.dp, GridSlots[index].first, GridSlots[index].second)
    }
    if (total > 4) {
        val remaining = total - 3
        Box(
            modifier = Modifier
                .offset(GridSlots[3].first, GridSlots[3].second)
                .requiredSize(26.dp)
                .dotChip(CircleShape, DotStyle.countBackground),
            contentAlignment = Alignment.Center,
        ) {
            MarkerLabel("+$remaining", Color.White, if (remaining >= 100) 8.sp else 10.sp)
        }
    }
}

@Composable
private fun Bubble(vehicle: Vehicle, activeTripIds: Set<String>, size: Dp, x: Dp, y: Dp) {
    val color = Busu.colors.forLine(transitMode(vehicle.routeType), vehicle.routeShortName)
    val content = if (vehicle.runsOtherDirection(activeTripIds)) DotStyle.offDirectionContent else color
    Box(
        modifier = Modifier
            .offset(x, y)
            .requiredSize(size)
            .dotChip(CircleShape, DotStyle.background),
        contentAlignment = Alignment.Center,
    ) {
        MarkerLabel(vehicle.routeShortName, content, 11.sp)
    }
}

private const val ACTIVE_STOP_SCALE = 1.4f

private val STOP_CHIP_SIZE = DotStyle.STOP_CHIP_DP.dp
private val STOP_GLYPH_SIZE = (DotStyle.STOP_CHIP_DP - 2 * DotStyle.STOP_GLYPH_INSET_DP).dp

/**
 * A stop on the selected route: a chip in the route colour carrying the white
 * stop glyph, the same badge the city-wide station layer wears. The focused one
 * scales up, mirroring the active pin on iOS.
 */
@Composable
fun StopChip(
    color: Color,
    active: Boolean,
    name: String,
    modifier: Modifier = Modifier,
) {
    val scale by animateFloatAsState(
        targetValue = if (active) ACTIVE_STOP_SCALE else 1f,
        animationSpec = tween(DS.Motion.QuickMillis),
        label = "stopChipScale",
    )
    Box(modifier = modifier.semanticLabel(name), contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .padding(MARKER_BLEED)
                .scale(scale)
                .requiredSize(STOP_CHIP_SIZE)
                .dotChip(RoundedCornerShape(DotStyle.STOP_CHIP_RADIUS_DP.dp), color),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_stop),
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.requiredSize(STOP_GLYPH_SIZE),
            )
        }
    }
}

/** Whether this bus runs the other direction than the one the route sheet is
 *  showing. Never true while the direction is unknown (empty set) or the bus
 *  reports no trip. */
internal fun Vehicle.runsOtherDirection(activeTripIds: Set<String>): Boolean {
    val trip = tripId ?: return false
    return activeTripIds.isNotEmpty() && trip !in activeTripIds
}

/** Clearance from a stop's coordinate to the bottom of its callout: half the chip plus a gap. */
val StopCalloutClearance = STOP_CHIP_SIZE / 2 + 6.dp

/** A route stop's name over its scheduled time, floating above the stop. */
@Composable
fun StopCallout(name: String, time: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.widthIn(max = 220.dp),
        shape = RoundedCornerShape(DS.Radii.pill),
        color = Busu.colors.cardInterior,
        shadowElevation = 4.dp,
    ) {
        Column(Modifier.padding(horizontal = DS.Space.m, vertical = DS.Space.s)) {
            Text(
                text = name,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (time.isNotEmpty()) {
                Text(
                    text = time,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
