package com.mihaicrisan.busucluj.design

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * A small lead-in that introduces the block beneath it — "The next ⟨31⟩ leaves
 * at:". Secondary by default; emphasized runs (a [LineChip], an origin name) set
 * their own colour.
 */
@Composable
fun LeadInSubtitle(
    modifier: Modifier = Modifier,
    spacing: Dp = 5.dp,
    content: @Composable RowScope.() -> Unit,
) {
    CompositionLocalProvider(
        LocalTextStyle provides MaterialTheme.typography.bodyMedium,
        LocalContentColor provides MaterialTheme.colorScheme.onSurfaceVariant,
    ) {
        Row(
            modifier = modifier,
            horizontalArrangement = Arrangement.spacedBy(spacing),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    }
}

@PreviewLightDark
@Composable
private fun LeadInSubtitlePreview() {
    BusuTheme {
        Column(
            modifier = Modifier.background(Busu.colors.screen).padding(DS.Space.l),
            verticalArrangement = Arrangement.spacedBy(DS.Space.m),
        ) {
            LeadInSubtitle {
                Text("The next")
                LineChip(shortName = "31", mode = TransitMode.TROLLEYBUS)
                Text("leaves at:")
            }
            LeadInSubtitle {
                Text("Departs from")
                Text("Piața Unirii", style = MaterialTheme.typography.titleSmall)
                Text("in")
            }
        }
    }
}
