package com.mihaicrisan.busucluj.feature.schedules

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import com.mihaicrisan.busucluj.data.model.StationLine
import com.mihaicrisan.busucluj.data.prefs.FavoriteStation
import com.mihaicrisan.busucluj.design.BusStrip
import com.mihaicrisan.busucluj.design.DS

/**
 * A starred station on the Schedules board: its name, then its next buses on
 * one line ([BusStrip]), starred lines first. Tapping it opens the station on
 * the map. The board's view model keeps the [lines]. Twin of iOS `FavoriteStationRow`.
 */
@Composable
internal fun FavoriteStationRow(
    station: FavoriteStation,
    lines: List<StationLine>?,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))
            .clickable(role = Role.Button, onClick = onSelect)
            .padding(horizontal = DS.Space.l, vertical = DS.Space.l),
        verticalArrangement = Arrangement.spacedBy(DS.Space.xs),
    ) {
        Text(
            text = station.name,
            style = MaterialTheme.typography.titleLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        BusStrip(lines, size = 22.sp)
    }
}
