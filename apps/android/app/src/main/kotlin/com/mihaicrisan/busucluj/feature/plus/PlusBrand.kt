package com.mihaicrisan.busucluj.feature.plus

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.data.City
import com.mihaicrisan.busucluj.design.Busu
import com.mihaicrisan.busucluj.design.DS
import com.mihaicrisan.busucluj.design.Intern
import com.mihaicrisan.busucluj.devtools.PlusDebug
import com.mihaicrisan.busucluj.plus.PlusOffer
import com.mihaicrisan.busucluj.plus.PlusStore
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The paywall's type: Intern at the sizes iOS sets, its heaviest weight standing in for black. */
internal fun plusType(size: Int, weight: FontWeight = FontWeight.ExtraBold) =
    TextStyle(fontFamily = Intern, fontWeight = weight, fontSize = size.sp)

/** "Busu+" set as one word: the plus is a letter like the others, in the same colour and weight. */
@Composable
fun PlusLockup(color: Color, modifier: Modifier = Modifier, size: Int = 18) {
    Text(stringResource(R.string.plus_name), modifier = modifier, color = color, style = plusType(size), maxLines = 1)
}

/**
 * A small purple chip, gold for Lifetime: the plan cards' badges, who an app
 * icon is for (behind a lock [icon] until it's theirs) and the gift chip.
 * [large] is the gift chip: 15 sp text with a bigger icon and padding, 13 sp otherwise.
 */
@Composable
fun PlusBadge(
    text: String,
    modifier: Modifier = Modifier,
    isGold: Boolean = false,
    icon: ImageVector? = null,
    large: Boolean = false,
) {
    val colors = PlusPalette.colors
    val ink = if (isGold) colors.goldInk else colors.accent
    Row(
        modifier = modifier
            .background(if (isGold) colors.goldChip else colors.chip, RoundedCornerShape(DS.Radii.pill))
            .padding(horizontal = if (large) 11.dp else 10.dp, vertical = if (large) 5.dp else DS.Space.xs),
        horizontalArrangement = Arrangement.spacedBy(DS.Space.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(if (large) 16.dp else 12.dp))
        }
        Text(text, color = ink, style = plusType(if (large) 15 else 13), maxLines = 1)
    }
}

/** "Busu+" on a way into something that needs it, like starting the live notification after the gift. */
@Composable
fun PlusTag(modifier: Modifier = Modifier) {
    PlusBadge(stringResource(R.string.plus_name), modifier)
}

/** The bus, drawn two ways: whole from the side over the maker line, and a band of its windows over a subscription's thank-you. */
internal enum class PlusBusArt(private val light: Int, private val dark: Int) {
    SIDE(R.drawable.plus_bus_side_light, R.drawable.plus_bus_side_dark),
    WINDOWS(R.drawable.plus_bus_windows_light, R.drawable.plus_bus_windows_dark),
    ;

    val drawable: Int
        @Composable get() = if (Busu.colors.isDark) dark else light
}

/** The store's offers now, priced in the app's language; debug builds without a RevenueCat key show the mockup prices. */
@Composable
internal fun rememberPlusOffers(store: PlusStore): List<PlusOffer> {
    val products by store.products.collectAsStateWithLifecycle()
    val locale = LocalConfiguration.current.locales[0]
    return remember(products, locale) {
        PlusOffer.offers(if (store.isEnabled) products else PlusDebug.placeholderProducts(), locale)
    }
}

/** "8 martie", "March 8"; [skeleton] `dMMM` shortens the month. */
@Composable
internal fun dayText(instant: Instant, skeleton: String = "dMMMM"): String {
    val locale = LocalConfiguration.current.locales[0]
    return remember(instant, locale, skeleton) { formatDay(instant, locale, skeleton) }
}

/**
 * "8 martie", "March 8", "8 March": [instant]'s day in Cluj, in [locale]'s order;
 * [skeleton] `dMMM` shortens the month. [pattern] turns the skeleton into the locale's pattern.
 */
internal fun formatDay(
    instant: Instant,
    locale: Locale,
    skeleton: String = "dMMMM",
    pattern: (Locale, String) -> String = DateFormat::getBestDateTimePattern,
): String = DateTimeFormatter.ofPattern(pattern(locale, skeleton), locale).withZone(City.zone).format(instant)

/** The run between `**` markers in [strong], the rest in the text's own style. */
internal fun emphasized(text: String, strong: SpanStyle): AnnotatedString = buildAnnotatedString {
    text.split("**").forEachIndexed { index, part ->
        if (index % 2 == 1) withStyle(strong) { append(part) } else append(part)
    }
}

/** The paywall's glyphs (Material Symbols paths). */
internal object PlusIcons {
    val Close = icon("M19,6.41L17.59,5 12,10.59 6.41,5 5,6.41 10.59,12 5,17.59 6.41,19 12,13.41 17.59,19 19,17.59 13.41,12z")
    val Check = icon(
        "M12,2C6.48,2 2,6.48 2,12s4.48,10 10,10 10,-4.48 10,-10S17.52,2 12,2zM10,17l-5,-5 1.41,-1.41L10,14.17l7.59,-7.59L19,8l-9,9z",
    )
    val Lock = icon(
        "M18,8h-1V6c0,-2.76 -2.24,-5 -5,-5S7,3.24 7,6v2H6c-1.1,0 -2,0.9 -2,2v10c0,1.1 0.9,2 2,2h12c1.1,0 2,-0.9 2,-2V10" +
            "c0,-1.1 -0.9,-2 -2,-2zM12,17c-1.1,0 -2,-0.9 -2,-2s0.9,-2 2,-2 2,0.9 2,2 -0.9,2 -2,2zM15.1,8H8.9V6c0,-1.71 1.39,-3.1 " +
            "3.1,-3.1 1.71,0 3.1,1.39 3.1,3.1v2z",
    )
    val Star = icon("M12,17.27L18.18,21l-1.64,-7.03L22,9.24l-7.19,-0.61L12,2 9.19,8.63 2,9.24l5.46,4.73L5.82,21z")
    val Coffee = icon(
        "M20,3H4v10c0,2.21 1.79,4 4,4h6c2.21,0 4,-1.79 4,-4v-3h2c1.11,0 2,-0.9 2,-2V5c0,-1.11 -0.89,-2 -2,-2zM20,8h-2V5h2v3z" +
            "M4,19h16v2H4z",
    )
    val Heart = icon(
        "M12,21.35l-1.45,-1.32C5.4,15.36 2,12.28 2,8.5 2,5.42 4.42,3 7.5,3c1.74,0 3.41,0.81 4.5,2.09C13.09,3.81 14.76,3 16.5,3 " +
            "19.58,3 22,5.42 22,8.5c0,3.78 -3.4,6.86 -8.55,11.54L12,21.35z",
    )
    val Gift = icon(
        "M20,6h-2.18c0.11,-0.31 0.18,-0.65 0.18,-1 0,-1.66 -1.34,-3 -3,-3 -1.05,0 -1.96,0.54 -2.5,1.35l-0.5,0.67 -0.5,-0.68" +
            "C10.96,2.54 10.05,2 9,2 7.34,2 6,3.34 6,5c0,0.35 0.07,0.69 0.18,1H4c-1.11,0 -1.99,0.89 -1.99,2L2,19c0,1.11 0.89,2 2,2" +
            "h16c1.11,0 2,-0.89 2,-2V8c0,-1.11 -0.89,-2 -2,-2zM15,4c0.55,0 1,0.45 1,1s-0.45,1 -1,1 -1,-0.45 -1,-1 0.45,-1 1,-1z" +
            "M9,4c0.55,0 1,0.45 1,1s-0.45,1 -1,1 -1,-0.45 -1,-1 0.45,-1 1,-1zM20,19H4v-2h16v2zM20,14H4V8h5.08L7,10.83 8.62,12 " +
            "11,8.76l1,-1.36 1,1.36L15.38,12 17,10.83 14.92,8H20v6z",
    )
    val ArrowUp = icon("M4,12l1.41,1.41L11,7.83V20h2V7.83l5.58,5.59L20,12l-8,-8 -8,8z")
    val Restore = icon(
        "M17.65,6.35C16.2,4.9 14.21,4 12,4c-4.42,0 -7.99,3.58 -7.99,8s3.57,8 7.99,8c3.73,0 6.84,-2.55 7.73,-6h-2.08" +
            "c-0.82,2.33 -3.04,4 -5.65,4 -3.31,0 -6,-2.69 -6,-6s2.69,-6 6,-6c1.66,0 3.14,0.69 4.22,1.78L13,11h7V4l-2.35,2.35z",
    )
    val Card = icon(
        "M20,4H4c-1.11,0 -1.99,0.89 -1.99,2L2,18c0,1.11 0.89,2 2,2h16c1.11,0 2,-0.89 2,-2V6c0,-1.11 -0.89,-2 -2,-2z" +
            "M20,18H4v-6h16v6zM20,8H4V6h16v2z",
    )
    val Flashlight = icon(
        "M6,2h12v3H6zM6,7v1l2,3v11h8V11l2,-3V7H6zM12,15.5c-0.83,0 -1.5,-0.67 -1.5,-1.5s0.67,-1.5 1.5,-1.5 1.5,0.67 1.5,1.5 " +
            "-0.67,1.5 -1.5,1.5z",
    )
    val Camera = icon(
        "M12,8.8a3.2,3.2 0,1 0,0 6.4a3.2,3.2 0,1 0,0 -6.4zM9,2L7.17,4H4c-1.1,0 -2,0.9 -2,2v12c0,1.1 0.9,2 2,2h16c1.1,0 2,-0.9 " +
            "2,-2V6c0,-1.1 -0.9,-2 -2,-2h-3.17L15,2H9zM12,17c-2.76,0 -5,-2.24 -5,-5s2.24,-5 5,-5 5,2.24 5,5 -2.24,5 -5,5z",
    )

    private fun icon(pathData: String) = ImageVector.Builder("PlusIcon", 24.dp, 24.dp, 24f, 24f)
        .addPath(PathParser().parsePathString(pathData).toNodes(), fill = SolidColor(Color.Black))
        .build()
}
