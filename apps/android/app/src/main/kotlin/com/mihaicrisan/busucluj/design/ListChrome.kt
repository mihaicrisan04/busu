package com.mihaicrisan.busucluj.design

import androidx.annotation.StringRes
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Headerless list edge: rows keep drawing up to the top of the screen — under
 * the status bar — and dissolve into [color] over [height] there instead of
 * hard-clipping.
 */
fun Modifier.topFade(color: Color, height: Dp = 64.dp): Modifier = drawWithContent {
    drawContent()
    drawRect(
        brush = Brush.verticalGradient(0f to color, 1f to Color.Transparent, endY = height.toPx()),
        size = Size(size.width, height.toPx()),
    )
}

/** A list section caption ("Favorites", "All lines"), shared by Search and Schedules. */
@Composable
fun ListSectionHeader(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        modifier = modifier.semantics { heading() },
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** [ListSectionHeader] as a lazy list item, keyed `header-[key]`. */
fun LazyListScope.listSectionHeader(key: String, @StringRes titleRes: Int, modifier: Modifier = Modifier) {
    item(key = "header-$key") { ListSectionHeader(stringResource(titleRes), modifier) }
}

/** The hairline between list rows, like iOS's `Divider`. */
@Composable
fun ListDivider(modifier: Modifier = Modifier) {
    HorizontalDivider(modifier, thickness = Dp.Hairline, color = MaterialTheme.colorScheme.outline)
}
