package com.mihaicrisan.busucluj.feature.schedules

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.data.model.StationLine
import com.mihaicrisan.busucluj.data.prefs.FavoriteStation
import com.mihaicrisan.busucluj.design.Busu
import com.mihaicrisan.busucluj.design.DS
import com.mihaicrisan.busucluj.design.LineNumber
import com.mihaicrisan.busucluj.design.SkeletonBlock
import com.mihaicrisan.busucluj.design.SkeletonText
import com.mihaicrisan.busucluj.feature.map.sheet.transitModeOf
import com.mihaicrisan.busucluj.feature.status.LocalLiveStatus

/**
 * A starred station on the Schedules board, laid out like the line rows around
 * it: the station, the soonest bus through it, and its countdown, in the line
 * colour when live and grey when only scheduled, "~" for a bus whose position
 * is aging or a pass that isn't the published departure. One height in every state.
 * Tapping it opens the station sheet. The screen's view model keeps the station
 * subscribed. Twin of iOS `FavoriteStationRow`.
 */
@Composable
internal fun FavoriteStationRow(
    station: FavoriteStation,
    lines: List<StationLine>?,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val next = lines?.minByOrNull { it.time.at }
    val isOffline = LocalLiveStatus.current.isOffline
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))
            .clickable(role = Role.Button, onClick = onSelect)
            .padding(horizontal = DS.Space.l, vertical = DS.Space.l),
        horizontalArrangement = Arrangement.spacedBy(DS.Space.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = station.name,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            // the bus line's height in every state, so loading, empty and live
            // rows are all the same size
            Box(contentAlignment = Alignment.CenterStart) {
                LineNumber("0", Color.Transparent, size = BusNumberSize, modifier = Modifier.alpha(0f))
                val bus: Any = next ?: when {
                    isOffline -> BusNote.Offline
                    lines == null -> BusNote.Loading
                    else -> BusNote.None
                }
                Crossfade(bus, animationSpec = DS.Motion.fade(), label = "station bus") { shown ->
                    when (shown) {
                        is StationLine -> NextBus(shown)
                        BusNote.Offline -> Note(stringResource(R.string.status_offline_title))
                        BusNote.Loading -> SkeletonText(MaterialTheme.typography.titleSmall, height = 10.dp, width = 120.dp)
                        else -> Note(stringResource(R.string.sheet_no_buses))
                    }
                }
            }
        }
        Box(contentAlignment = Alignment.CenterEnd) {
            BoardCountdown(minutes = 10, color = Color.Transparent, modifier = Modifier.alpha(0f))
            when {
                next != null -> BoardCountdown(
                    minutes = next.minutesAway,
                    approximate = next.time.isApproximate,
                    color = if (next.arrival == null) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        Busu.colors.forLine(transitModeOf(next.routeType), next.routeShortName)
                    },
                )

                lines == null && !isOffline -> SkeletonBlock(Modifier.size(width = 36.dp, height = 34.dp), RoundedCornerShape(8.dp))
            }
        }
    }
}

@Composable
private fun NextBus(line: StationLine) {
    Row(horizontalArrangement = Arrangement.spacedBy(DS.Space.s), verticalAlignment = Alignment.CenterVertically) {
        LineNumber(line.routeShortName, Busu.colors.forLine(transitModeOf(line.routeType), line.routeShortName), size = BusNumberSize)
        Text(
            text = line.headsign,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun Note(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Normal,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

private enum class BusNote { Offline, Loading, None }

private val BusNumberSize = 17.sp
