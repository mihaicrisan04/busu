package com.mihaicrisan.busucluj.feature.plus

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mihaicrisan.busucluj.design.BusuIcon
import com.mihaicrisan.busucluj.design.DS
import com.mihaicrisan.busucluj.design.reveal
import com.mihaicrisan.busucluj.widget.StationWidgetPreview
import com.mihaicrisan.busucluj.widget.TerminalWidgetPreview
import com.mihaicrisan.busucluj.widget.WidgetShadowBleed
import com.mihaicrisan.busucluj.widget.widgetShadow

/** A home screen at 9:41: the Station widget for Unirii, the 25 Terminal widget and the Busu icon. Decorative. */
@Composable
fun PlusGiftHomeScreen(width: Dp, shown: Boolean = true) {
    val gap = DS.Space.card
    val square = (width - gap) / 2
    Column(Modifier.width(width).clearAndSetSemantics {}, verticalArrangement = Arrangement.spacedBy(gap)) {
        StationWidgetPreview(Modifier.reveal(shown, delayMillis = 0, bleed = WidgetShadowBleed).widgetShadow(), width = width)
        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
            TerminalWidgetPreview(Modifier.reveal(shown, delayMillis = 40, bleed = WidgetShadowBleed).widgetShadow(), width = square)
            IconGrid(Modifier.size(square).reveal(shown, delayMillis = 80))
        }
    }
}

/** Four launcher spots: the Busu icon, then three empty ones. */
@Composable
private fun IconGrid(modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.SpaceAround) {
        repeat(2) { row ->
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.SpaceAround, verticalAlignment = Alignment.CenterVertically) {
                repeat(2) { column ->
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        if (row == 0 && column == 0) {
                            BusuIcon(size = IconSize, cornerRadius = IconSize / 2)
                        } else {
                            Box(Modifier.size(IconSize).background(MaterialTheme.colorScheme.surfaceVariant, CircleShape))
                        }
                    }
                }
            }
        }
    }
}

private val IconSize = 56.dp
