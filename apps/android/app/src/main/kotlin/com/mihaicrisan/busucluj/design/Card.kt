package com.mihaicrisan.busucluj.design

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Flat content surface: the card interior on a hairline border, no bevel frame,
 * no gradient, no lit edge. The optional shadow is soft and neutral.
 */
@Composable
fun BusuCard(
    modifier: Modifier = Modifier,
    padding: Dp = DS.Space.card,
    shadow: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(DS.Radii.card)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(if (shadow) Modifier.shadow(6.dp, shape) else Modifier)
            .background(Busu.colors.cardInterior, shape)
            .border(1.dp, Busu.colors.cardBorder, shape)
            .padding(padding),
        content = content,
    )
}

@PreviewLightDark
@Composable
private fun BusuCardPreview() {
    BusuTheme {
        Column(
            modifier = Modifier.background(Busu.colors.screen).padding(DS.Space.l),
            verticalArrangement = Arrangement.spacedBy(DS.Space.l),
        ) {
            BusuCard {
                Text("Next departures", style = MaterialTheme.typography.titleMedium)
                Text("Piața Unirii — 4 min", style = MaterialTheme.typography.bodyMedium)
            }
            BusuCard(shadow = true) {
                Text("With shadow", style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}
