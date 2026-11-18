package com.mihaicrisan.busucluj.design

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * Every live number rolls: the outgoing value slides away and the incoming one
 * slides in from the direction it is travelling (down when counting down). Null,
 * nothing left to count, rolls as the highest. The Compose stand-in for iOS's
 * `contentTransition(.numericText())`.
 */
@Composable
internal fun RollingNumber(
    value: Int?,
    modifier: Modifier = Modifier,
    content: @Composable (Int?) -> Unit,
) {
    AnimatedContent(
        targetState = value,
        modifier = modifier,
        transitionSpec = {
            val descending = (targetState ?: Int.MAX_VALUE) < (initialState ?: Int.MAX_VALUE)
            val enter = slideInVertically(DS.Motion.snappy()) { if (descending) it else -it } +
                fadeIn(DS.Motion.fade())
            val exit = slideOutVertically(DS.Motion.snappy()) { if (descending) -it else it } +
                fadeOut(DS.Motion.fade())
            (enter togetherWith exit).using(SizeTransform(clip = false))
        },
        label = "rolling number",
    ) { content(it) }
}

/** The same roll for a value that carries its unit ("4 min", "12:35"). */
@Composable
internal fun RollingText(
    text: String,
    modifier: Modifier = Modifier,
    content: @Composable (String) -> Unit,
) {
    AnimatedContent(
        targetState = text,
        modifier = modifier,
        transitionSpec = {
            val enter = slideInVertically(DS.Motion.snappy()) { it } + fadeIn(DS.Motion.fade())
            val exit = slideOutVertically(DS.Motion.snappy()) { -it } + fadeOut(DS.Motion.fade())
            (enter togetherWith exit).using(SizeTransform(clip = false))
        },
        label = "rolling text",
    ) { content(it) }
}
