package com.mihaicrisan.busucluj.design

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp

/** A pager's indicator: one [size] dot per page, the current one in [color], the rest faded to [restAlpha]. */
@Composable
fun PageDots(count: Int, current: Int, color: Color, size: Dp, restAlpha: Float, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(size)) {
        repeat(count) { index ->
            Box(Modifier.size(size).background(if (index == current) color else color.copy(alpha = restAlpha), CircleShape))
        }
    }
}
