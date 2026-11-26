package com.mihaicrisan.busucluj.design

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp

/**
 * A live text that rolls to its new value on one line. When the line is too
 * narrow it shrinks down to [minScale] of its size, like iOS's `minimumScaleFactor`.
 */
@Composable
fun RollingText(text: String, style: TextStyle, color: Color, modifier: Modifier = Modifier, minScale: Float = 1f) {
    AnimatedContent(
        targetState = text,
        modifier = modifier,
        transitionSpec = {
            slideInVertically(DS.Motion.snappy()) { it } + fadeIn(DS.Motion.fade()) togetherWith
                slideOutVertically(DS.Motion.snappy()) { -it } + fadeOut(DS.Motion.fade())
        },
        label = "rolling-text",
    ) { target ->
        Text(
            text = target,
            style = style,
            color = color,
            maxLines = 1,
            softWrap = false,
            autoSize = if (minScale < 1f) TextAutoSize.StepBased(style.fontSize * minScale, style.fontSize, 1.sp) else null,
        )
    }
}
