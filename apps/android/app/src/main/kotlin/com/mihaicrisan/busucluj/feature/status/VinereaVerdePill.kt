package com.mihaicrisan.busucluj.feature.status

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.design.Busu
import com.mihaicrisan.busucluj.design.DS
import com.mihaicrisan.busucluj.feature.schedules.BusuIcons
import com.mihaicrisan.busucluj.feature.settings.SettingsIcons

private const val LIFETIME_MS = 5_000L

/**
 * The Friday announcement in the map's status slot: rides are free today. It
 * leaves like any [TransientPill]. Twin of iOS `VinereaVerdePill`.
 */
@Composable
fun VinereaVerdePill(onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    TransientPill(lifetimeMs = LIFETIME_MS, onDismiss = onDismiss, modifier = modifier) { pill ->
        VinereaVerdePillLabel(modifier = pill, onDismiss = onDismiss)
    }
}

/** The pill itself: the same flat card as [LiveStatusPill], with a close glyph. The whole pill is the tap target. */
@Composable
fun VinereaVerdePillLabel(modifier: Modifier = Modifier, onDismiss: () -> Unit = {}) {
    val close = stringResource(R.string.sheet_close)
    Row(
        modifier = modifier
            .background(Busu.colors.cardInterior, StatusPillShape)
            .border(1.dp, Busu.colors.cardBorder, StatusPillShape)
            .padding(start = DS.Space.card, top = DS.Space.s, bottom = DS.Space.s)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                liveRegion = LiveRegionMode.Polite
                onClick(label = close) {
                    onDismiss()
                    true
                }
            },
        horizontalArrangement = Arrangement.spacedBy(DS.Space.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(SettingsIcons.Leaf, null, Modifier.size(16.dp), tint = Busu.colors.vinereaVerde)
        Column(Modifier.weight(1f, fill = false)) {
            Text(
                stringResource(R.string.settings_vinerea_verde_row),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                stringResource(R.string.map_vinerea_verde_detail),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Box(Modifier.width(32.dp), contentAlignment = Alignment.Center) {
            Icon(BusuIcons.Close, close, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
