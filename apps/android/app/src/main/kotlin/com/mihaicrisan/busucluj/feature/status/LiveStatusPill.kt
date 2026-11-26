package com.mihaicrisan.busucluj.feature.status

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.data.LiveStatus
import com.mihaicrisan.busucluj.data.LiveStatusState
import com.mihaicrisan.busucluj.design.Busu
import com.mihaicrisan.busucluj.design.DS
import com.mihaicrisan.busucluj.design.StatusIllustration

internal val StatusPillShape = RoundedCornerShape(20.dp)

/** The map's status pills' flat card: the map controls' surface inside a hairline. */
@Composable
internal fun Modifier.statusPill(): Modifier =
    background(Busu.colors.cardInterior, StatusPillShape).border(1.dp, Busu.colors.cardBorder, StatusPillShape)

/**
 * The map's status pill for one non-running status: "Loading buses…", "Buses are
 * asleep", "Can't reach the server". Same flat card surface as the map controls.
 */
@Composable
fun LiveStatusPill(state: LiveStatusState, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .statusPill()
            .padding(horizontal = DS.Space.card, vertical = DS.Space.s)
            .semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(DS.Space.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val tint = MaterialTheme.colorScheme.onSurface
        when (state.status) {
            LiveStatus.LOADING -> CircularProgressIndicator(Modifier.size(14.dp), color = tint, strokeWidth = 2.dp)
            LiveStatus.ASLEEP -> Icon(StatusIllustration.ASLEEP.glyph, null, Modifier.size(16.dp), tint = tint)
            LiveStatus.OFFLINE -> Icon(StatusIllustration.OFFLINE.glyph, null, Modifier.size(16.dp), tint = tint)
            LiveStatus.RUNNING -> Unit
        }
        val title = when (state.status) {
            LiveStatus.LOADING -> stringResource(R.string.map_status_loading)
            LiveStatus.ASLEEP -> stringResource(R.string.status_asleep_title)
            LiveStatus.OFFLINE -> stringResource(R.string.status_offline_title)
            LiveStatus.RUNNING -> ""
        }
        val detail = when (state.status) {
            LiveStatus.ASLEEP -> state.firstDeparture?.let { stringResource(R.string.map_status_asleep_detail, it) }
            LiveStatus.OFFLINE -> stringResource(R.string.map_status_offline_detail)
            else -> null
        }
        Column {
            Text(title, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (detail != null) {
                Text(
                    detail,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
