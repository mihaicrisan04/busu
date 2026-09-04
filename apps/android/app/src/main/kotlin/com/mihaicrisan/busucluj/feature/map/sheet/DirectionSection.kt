package com.mihaicrisan.busucluj.feature.map.sheet

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.data.convex.dto.PlainSchedule
import com.mihaicrisan.busucluj.data.convex.dto.PlainStopWithTime
import com.mihaicrisan.busucluj.design.Busu
import com.mihaicrisan.busucluj.design.BusuTheme
import com.mihaicrisan.busucluj.design.DS
import com.mihaicrisan.busucluj.design.litCard

internal data class DirectionEndpoints(val origin: String, val destination: String)

/**
 * Where a direction boards and terminates — its first/last stop, so it always
 * agrees with the stops rail. The scraped timetable's terminal pair (direction 0
 * rides in→out, 1 out→in) covers the gap before stops load.
 */
internal fun directionEndpoints(
    direction: Int,
    stops: List<PlainStopWithTime>,
    schedule: List<PlainSchedule>,
): DirectionEndpoints? {
    if (stops.size > 1) return DirectionEndpoints(stops.first().stopName, stops.last().stopName)
    val row = schedule.firstOrNull()?.takeIf { it.inStopName.isNotEmpty() && it.outStopName.isNotEmpty() }
        ?: return null
    return if (direction == 1) {
        DirectionEndpoints(row.outStopName, row.inStopName)
    } else {
        DirectionEndpoints(row.inStopName, row.outStopName)
    }
}

/** Origin → destination card with the swap control — direction's home on the page. */
internal fun LazyListScope.directionSection(endpoints: DirectionEndpoints, color: Color, onSwap: (() -> Unit)?) {
    item(key = "direction") {
        DirectionSection(endpoints = endpoints, color = color, onSwap = onSwap)
    }
}

private val MarkerColumn = 20.dp
private val MarkerSize = 13.dp

/**
 * Titled origin → destination card for the viewed direction — a mini route
 * spine in the line colour (hollow ring at the origin, the same ring filled at
 * the terminus) with the swap control. Read at a glance: the destination is
 * the big heavy line, the origin the quieter one above it.
 */
@Composable
private fun DirectionSection(endpoints: DirectionEndpoints, color: Color, onSwap: (() -> Unit)?) {
    Column(verticalArrangement = Arrangement.spacedBy(DS.Space.s)) {
        SectionTitle(stringResource(R.string.sheet_direction))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Busu.colors.cardInterior, RoundedCornerShape(DS.Radii.card))
                .litCard()
                .padding(DS.Space.card),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Stop(name = endpoints.origin, color = color, isTerminus = false)
                Connector(color)
                Stop(name = endpoints.destination, color = color, isTerminus = true)
            }
            if (onSwap != null) {
                Spacer(Modifier.width(DS.Space.m))
                SwapDirectionButton(color = color, onClick = onSwap)
            }
        }
    }
}

@Composable
private fun Stop(name: String, color: Color, isTerminus: Boolean) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(DS.Space.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.width(MarkerColumn), contentAlignment = Alignment.Center) {
            Box(
                modifier = Modifier
                    .size(MarkerSize)
                    .background(if (isTerminus) color else Color.Transparent, CircleShape)
                    .border(if (isTerminus) 3.dp else 2.5.dp, color, CircleShape),
            )
        }
        if (isTerminus) {
            Text(
                text = name,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                autoSize = TextAutoSize.StepBased(minFontSize = 16.sp, maxFontSize = 21.sp),
            )
        } else {
            Text(
                text = name,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                autoSize = TextAutoSize.StepBased(minFontSize = 12.sp, maxFontSize = 16.sp),
            )
        }
    }
}

/** Small rounded arrow joining the two markers — reads as "travels toward". */
@Composable
private fun Connector(color: Color) {
    Box(
        modifier = Modifier.width(MarkerColumn).padding(vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_sheet_arrow_down),
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(15.dp),
        )
    }
}

/**
 * Flat circular direction-swap control. No haptic of its own: the sheet already
 * emits feedback on any direction change.
 */
@Composable
private fun SwapDirectionButton(color: Color, onClick: () -> Unit) {
    val description = stringResource(R.string.sheet_swap_direction)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.97f else 1f, DS.Motion.snappy(), label = "press")
    Box(
        modifier = Modifier
            .size(34.dp)
            .scale(scale)
            .clip(CircleShape)
            .background(color.copy(alpha = 0.14f))
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_sheet_swap_vertical),
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(18.dp),
        )
    }
}

@PreviewLightDark
@Composable
private fun DirectionSectionPreview() {
    BusuTheme {
        val color = Busu.colors.trolleybus
        LazyColumn(modifier = Modifier.background(Busu.colors.screen).padding(DS.Space.l)) {
            directionSection(
                endpoints = DirectionEndpoints("Bucium", "Piața Mihai Viteazul"),
                color = color,
                onSwap = {},
            )
        }
    }
}
