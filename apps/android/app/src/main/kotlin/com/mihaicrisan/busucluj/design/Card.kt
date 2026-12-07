package com.mihaicrisan.busucluj.design

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Lit rim on a card-shaped surface: a top shine fading into a bottom rim, drawn
 * as a vertical-gradient inset stroke over the caller's fill. [strong] widens
 * the stroke to 1.5dp with its own per-theme opacities (ticket tiles).
 */
@Composable
fun Modifier.litCard(cornerRadius: Dp = DS.Radii.card, strong: Boolean = false): Modifier {
    val rim = Busu.colors.rim
    val stroke = remember(rim, strong) {
        Brush.verticalGradient(
            0f to if (strong) rim.strongTop else rim.top,
            0.5f to Color.White.copy(alpha = 0f),
            1f to if (strong) rim.strongBottom else rim.bottom,
        )
    }
    return border(if (strong) 1.5.dp else 1.dp, stroke, RoundedCornerShape(cornerRadius))
}

/** A tap without the ripple, for surfaces that show a press their own way or not at all (map markers, drums). */
fun Modifier.noRippleClickable(enabled: Boolean = true, onClickLabel: String? = null, onClick: () -> Unit): Modifier =
    clickable(interactionSource = null, indication = null, enabled = enabled, onClickLabel = onClickLabel, onClick = onClick)

/**
 * A tappable list row as a lit card: the card interior under a [litCard] rim,
 * [modifier] (the click, its semantics) inside the rim, then the padded row.
 */
@Composable
fun ListCard(modifier: Modifier = Modifier, spacing: Dp = DS.Space.card, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(DS.Radii.card))
            .background(Busu.colors.cardInterior)
            .litCard()
            .then(modifier)
            .padding(horizontal = DS.Space.card, vertical = DS.Space.m),
        horizontalArrangement = Arrangement.spacedBy(spacing),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/** The size of [ListChevron], for a skeleton that keeps its slot. */
val ListChevronSize = 16.dp

/** A [ListCard]'s trailing chevron. */
@Composable
fun ListChevron() {
    Icon(
        imageVector = BusuIcons.ChevronRight,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.outline,
        modifier = Modifier.size(ListChevronSize),
    )
}
