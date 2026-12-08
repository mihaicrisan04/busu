package com.mihaicrisan.busucluj.feature.search

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.design.Busu
import com.mihaicrisan.busucluj.design.DS
import com.mihaicrisan.busucluj.design.Intern
import com.mihaicrisan.busucluj.design.BusuIcons

/**
 * Search's shared frame for both modes: results that dissolve at both edges,
 * and the query floating over the bottom one. Twin of iOS `SearchChrome`.
 */
internal object SearchChrome {
    val QueryFontSize = 24.sp

    /** The line query, free text on the page. */
    val QueryBarHeight = 48.dp

    /** The station query, a text field in a box. */
    val QueryBoxHeight = 60.dp

    /** The query floats over the list's bottom edge, this far above whatever is below it. */
    val QueryBarInset = DS.Space.s

    /** Rows fade in over this distance below the results' top edge, which is where the first one rests. */
    val ResultsTopInset = 40.dp

    /** How much of a row still shows as it slides under the mode switch. */
    const val TOP_FADE_FLOOR = 0.25f

    /** Rows run under the query and dissolve over this distance, reaching nothing at its middle. */
    val BottomFade = 72.dp

    /** Where the fade lands: the query's lower half plus its inset stay fully clear. */
    fun fadeTail(barHeight: Dp): Dp = barHeight / 2 + QueryBarInset

    /** Bottom padding for the results, so the last row can scroll clear of the query. */
    fun resultsBottomInset(barHeight: Dp): Dp = fadeTail(barHeight) + BottomFade + DS.Space.s
}

/**
 * Rows dim as they reach the opaque mode switch and slide under it, eased so the
 * fade has no visible starting line; at the bottom they fade out under the query
 * floating over [barHeight]. A real alpha mask rather than a colour wash, so it
 * reads the same in both themes.
 */
internal fun Modifier.searchResultsFade(barHeight: Dp): Modifier =
    graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            val top = SearchChrome.ResultsTopInset.toPx()
            val topStops = (0..6).map { step ->
                val t = step / 6f
                val eased = t * t * (3 - 2 * t)
                t to Color.Black.copy(alpha = SearchChrome.TOP_FADE_FLOOR + (1 - SearchChrome.TOP_FADE_FLOOR) * eased)
            }.toTypedArray()
            drawRect(
                brush = Brush.verticalGradient(*topStops, startY = 0f, endY = top),
                size = size.copy(height = top),
                blendMode = BlendMode.DstIn,
            )
            val fadeEnd = size.height - SearchChrome.fadeTail(barHeight).toPx()
            val fadeStart = fadeEnd - SearchChrome.BottomFade.toPx()
            drawRect(
                brush = Brush.verticalGradient(0f to Color.Black, 1f to Color.Transparent, startY = fadeStart, endY = fadeEnd),
                topLeft = Offset(0f, top),
                size = size.copy(height = size.height - top),
                blendMode = BlendMode.DstIn,
            )
        }

/**
 * Runs [onChange] once [query] changes, not when a mode comes back with the
 * query it was left with: that keeps where its list was scrolled.
 */
@Composable
internal fun OnQueryChange(query: String, onChange: suspend () -> Unit) {
    var handled by rememberSaveable { mutableStateOf(query) }
    LaunchedEffect(query) {
        if (query != handled) {
            handled = query
            onChange()
        }
    }
}

/**
 * Runs [onRetap] each time Search's tab is tapped again while open: [retaps]
 * counts those taps, and the count a page comes in with never replays.
 */
@Composable
internal fun OnRetap(retaps: Int, onRetap: () -> Unit) {
    var handled by remember { mutableIntStateOf(retaps) }
    LaunchedEffect(retaps) {
        if (retaps != handled) {
            handled = retaps
            onRetap()
        }
    }
}

/**
 * A text field in a box, set like the line query: the station search's field,
 * floating over its list, and the widget line picker's.
 */
@Composable
internal fun QueryBox(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    focus: FocusRequester = remember { FocusRequester() },
) {
    val style = TextStyle(
        fontFamily = Intern,
        fontWeight = FontWeight.SemiBold,
        fontSize = SearchChrome.QueryFontSize,
        color = MaterialTheme.colorScheme.onSurface,
    )
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(SearchChrome.QueryBoxHeight)
            .clip(RoundedCornerShape(DS.Radii.card))
            .background(Busu.colors.cardInterior)
            .padding(horizontal = DS.Space.card),
        horizontalArrangement = Arrangement.spacedBy(DS.Space.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier.weight(1f).focusRequester(focus),
            textStyle = style,
            singleLine = true,
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.None,
                autoCorrectEnabled = false,
                imeAction = ImeAction.Search,
            ),
            decorationBox = { field ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) {
                        Text(
                            text = placeholder,
                            style = style,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                    field()
                }
            },
        )
        if (query.isNotEmpty()) {
            Icon(
                imageVector = BusuIcons.ClearCircle,
                contentDescription = stringResource(R.string.search_clear),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable { onQueryChange("") }
                    .padding(DS.Space.xs)
                    .size(24.dp),
            )
        }
    }
}
