package com.mihaicrisan.busucluj.design

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mihaicrisan.busucluj.R

/**
 * The route identity: the line's short name as a large coloured extra-bold
 * number. The loudest thing on any surface it appears in. A long name ("M31",
 * "39L") in a fixed column shrinks to fit rather than cutting off.
 */
@Composable
fun LineNumber(
    shortName: String,
    color: Color,
    modifier: Modifier = Modifier,
    size: TextUnit = 34.sp,
) {
    Text(
        text = shortName,
        modifier = modifier,
        color = color,
        style = lineNumberStyle(size),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        autoSize = TextAutoSize.StepBased(minFontSize = size * 0.6f, maxFontSize = size),
    )
}

/** [LineNumber]'s text style, for anything that has to line up with it. */
@Composable
@ReadOnlyComposable
fun lineNumberStyle(size: TextUnit = 34.sp): TextStyle =
    LocalTextStyle.current.merge(fontFamily = Intern, fontWeight = FontWeight.ExtraBold, fontSize = size)

/**
 * Compact inline line identity — mode glyph + line number on a tinted, lit pill. Used
 * in lead-in subtitles and connection lists. Trolleybus shares the bus glyph.
 */
@Composable
fun LineChip(
    shortName: String,
    mode: TransitMode,
    modifier: Modifier = Modifier,
    color: Color = Busu.colors.forLine(mode, shortName),
) {
    val label = stringResource(R.string.line_content_description, shortName)
    Row(
        modifier = modifier
            .clearAndSetSemantics { contentDescription = label }
            .background(color.copy(alpha = 0.14f), RoundedCornerShape(DS.Radii.pill))
            .litCard(DS.Radii.pill)
            .padding(horizontal = DS.Space.s, vertical = 3.dp),
        horizontalArrangement = Arrangement.spacedBy(DS.Space.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(mode.iconRes),
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(13.dp),
        )
        Text(
            text = shortName,
            color = color,
            fontFamily = Intern,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 15.sp,
            maxLines = 1,
        )
    }
}

@PreviewLightDark
@Composable
private fun LineNumberPreview() {
    BusuTheme {
        Row(
            modifier = Modifier.background(Busu.colors.screen).padding(DS.Space.l),
            horizontalArrangement = Arrangement.spacedBy(DS.Space.l),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            listOf(TransitMode.TRAM to "101", TransitMode.TROLLEYBUS to "25", TransitMode.TROLLEYBUS to "25N").forEach { (mode, line) ->
                LineNumber(shortName = line, color = Busu.colors.forLine(mode, line))
            }
        }
    }
}

@PreviewLightDark
@Composable
private fun LineChipPreview() {
    BusuTheme {
        Column(
            modifier = Modifier.background(Busu.colors.screen).padding(DS.Space.l),
            verticalArrangement = Arrangement.spacedBy(DS.Space.s),
        ) {
            LineChip(shortName = "101", mode = TransitMode.TRAM)
            LineChip(shortName = "3", mode = TransitMode.TROLLEYBUS)
            LineChip(shortName = "24B", mode = TransitMode.BUS)
        }
    }
}
