package com.mihaicrisan.busucluj.design

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp

/**
 * Inline neutral station-name pill for lead-in sentences — the station sibling
 * of [LineChip] (same shape and scale, surface fill instead of a line tint).
 */
@Composable
fun StationPill(name: String, modifier: Modifier = Modifier) {
    Text(
        text = name,
        modifier = modifier
            .background(Busu.colors.cardInterior, RoundedCornerShape(DS.Radii.pill))
            .litCard(cornerRadius = DS.Radii.pill)
            .padding(horizontal = DS.Space.s, vertical = 3.dp),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
    )
}

@PreviewLightDark
@Composable
private fun StationPillPreview() {
    BusuTheme {
        LeadInSubtitle(modifier = Modifier.background(Busu.colors.screen).padding(DS.Space.l)) {
            Text("Departs from")
            StationPill(name = "Piața Unirii")
        }
    }
}
