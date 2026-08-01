package com.mihaicrisan.busucluj.feature.schedules

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import com.mihaicrisan.busucluj.design.DS

/**
 * A live number that rolls to its new value instead of snapping — the Compose
 * stand-in for iOS's `contentTransition(.numericText())`. Counting down slides
 * the digits up, counting up slides them down.
 */
@Composable
fun RollingNumber(
    value: Int?,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    format: (Int?) -> String = { it?.toString().orEmpty() },
) {
    AnimatedContent(
        targetState = value,
        modifier = modifier,
        transitionSpec = {
            val descending = (targetState ?: Int.MAX_VALUE) < (initialState ?: Int.MAX_VALUE)
            val height = { h: Int -> if (descending) h else -h }
            slideInVertically(DS.Motion.snappy(), height) + fadeIn(DS.Motion.fade()) togetherWith
                slideOutVertically(DS.Motion.snappy()) { -height(it) } + fadeOut(DS.Motion.fade())
        },
        label = "rolling-number",
    ) { target ->
        Text(text = format(target), style = style, color = color, maxLines = 1)
    }
}
