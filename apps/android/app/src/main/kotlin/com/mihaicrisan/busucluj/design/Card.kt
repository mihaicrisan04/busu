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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Lit rim on a card-shaped surface: a top shine fading into a bottom rim, drawn
 * as a vertical-gradient inset stroke. [strong] widens the stroke to 1.5dp with
 * its own per-theme opacities (ticket tiles); [shadow] adds the per-theme lift.
 */
@Composable
fun Modifier.litCard(
    cornerRadius: Dp = DS.Radii.card,
    strong: Boolean = false,
    shadow: Boolean = false,
): Modifier {
    val rim = Busu.colors.rim
    val shape = RoundedCornerShape(cornerRadius)
    val stroke = Brush.verticalGradient(
        0f to if (strong) rim.strongTop else rim.top,
        0.5f to Color.Transparent,
        1f to if (strong) rim.strongBottom else rim.bottom,
    )
    return this
        .then(if (shadow) Modifier.shadow(5.dp, shape, ambientColor = rim.shadow, spotColor = rim.shadow) else Modifier)
        .border(if (strong) 1.5.dp else 1.dp, stroke, shape)
}

/**
 * Flat content surface: the card interior on a hairline border, no bevel frame,
 * no gradient. The optional shadow is soft and neutral.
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
