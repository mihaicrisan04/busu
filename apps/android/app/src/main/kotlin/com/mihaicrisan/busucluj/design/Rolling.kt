package com.mihaicrisan.busucluj.design

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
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
        transitionSpec = { roll(descending = (targetState ?: Int.MAX_VALUE) < (initialState ?: Int.MAX_VALUE)) },
        label = "rolling number",
    ) { content(it) }
}

/** The same roll for a value that carries its unit ("4 min", "12:35"), always in from below. */
@Composable
internal fun RollingText(
    text: String,
    modifier: Modifier = Modifier,
    clipsSize: Boolean = false,
    content: @Composable (String) -> Unit,
) {
    AnimatedContent(
        targetState = text,
        modifier = modifier,
        transitionSpec = { roll(descending = true, clipsSize) },
        label = "rolling text",
    ) { content(it) }
}

/** The new value slides in from below when [descending] (above otherwise) as the old one leaves the other way. */
private fun AnimatedContentTransitionScope<*>.roll(descending: Boolean, clipsSize: Boolean = false): ContentTransform {
    val enter = slideInVertically(DS.Motion.snappy()) { if (descending) it else -it } + fadeIn(DS.Motion.fade())
    val exit = slideOutVertically(DS.Motion.snappy()) { if (descending) -it else it } + fadeOut(DS.Motion.fade())
    return (enter togetherWith exit).using(SizeTransform(clip = clipsSize))
}
