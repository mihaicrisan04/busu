package com.mihaicrisan.busucluj.feature.status

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.design.Busu
import com.mihaicrisan.busucluj.design.DS

private const val LIFETIME_MS = 5_000L

/**
 * The map's status pill for a station that opening it just put on the lock
 * screen, with the way to take it off. TalkBack reads it as it appears. Twin of
 * iOS `LockScreenPill`.
 */
@Composable
fun LockScreenPill(stationName: String, onTurnOff: () -> Unit, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    TransientPill(lifetimeMs = LIFETIME_MS, onDismiss = onDismiss, modifier = modifier) { pill ->
        LockScreenPillLabel(stationName = stationName, onTurnOff = onTurnOff, onDismiss = onDismiss, modifier = pill)
    }
}

/** The pill itself: the flat card of [LiveStatusPill], the station under the title and "Turn off" at the end. */
@Composable
fun LockScreenPillLabel(
    stationName: String,
    onTurnOff: () -> Unit,
    modifier: Modifier = Modifier,
    onDismiss: () -> Unit = {},
) {
    val haptics = LocalHapticFeedback.current
    val close = stringResource(R.string.sheet_close)
    val accent = MaterialTheme.colorScheme.primary
    Row(
        modifier = modifier
            .background(Busu.colors.cardInterior, StatusPillShape)
            .border(1.dp, Busu.colors.cardBorder, StatusPillShape)
            .padding(start = DS.Space.card, end = DS.Space.xs),
        horizontalArrangement = Arrangement.spacedBy(DS.Space.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .weight(1f, fill = false)
                .semantics(mergeDescendants = true) {
                    liveRegion = LiveRegionMode.Polite
                    onClick(label = close) {
                        onDismiss()
                        true
                    }
                },
            horizontalArrangement = Arrangement.spacedBy(DS.Space.s),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(painterResource(R.drawable.ic_sheet_bell_active), null, Modifier.size(16.dp), tint = accent)
            Column {
                Text(
                    stringResource(R.string.sheet_on_lock_screen),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    stationName,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Box(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .clip(StatusPillShape)
                .clickable(role = Role.Button) {
                    haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                    onTurnOff()
                }
                .padding(horizontal = DS.Space.s),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                stringResource(R.string.live_turn_off),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = accent,
                maxLines = 1,
            )
        }
    }
}
