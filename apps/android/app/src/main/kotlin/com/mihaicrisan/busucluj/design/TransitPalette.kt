package com.mihaicrisan.busucluj.design

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.notifications.FridayTrigger
import java.time.Instant

/** Transit mode. Route-type ints from the feed map here at the data boundary. */
enum class TransitMode { TRAM, TROLLEYBUS, BUS }

/** GTFS route types as Tranzy publishes them for Cluj: 0 tram, 11 trolleybus, everything else a bus. */
fun transitMode(routeType: Int): TransitMode = when (routeType) {
    0 -> TransitMode.TRAM
    11 -> TransitMode.TROLLEYBUS
    else -> TransitMode.BUS
}

/** The GTFS route type Tranzy gives the mode: [transitMode]'s inverse. */
val TransitMode.routeType: Int
    get() = when (this) {
        TransitMode.TRAM -> 0
        TransitMode.TROLLEYBUS -> 11
        TransitMode.BUS -> 3
    }

/** The colour family the app wears: purple, Cluj's colour, or green on Vinerea Verde Fridays. */
enum class BrandTone {
    PURPLE,
    GREEN,
    ;

    companion object {
        /** Green all of Friday in Cluj time, purple every other day. */
        fun on(now: Instant): BrandTone = if (FridayTrigger.isFriday(now)) GREEN else PURPLE

        /**
         * The tone worn: today's (or the Developer pin standing in for it), purple
         * whatever the day when the Friday green is off.
         */
        fun resolve(forced: BrandTone?, greenOnFridays: Boolean, today: BrandTone): BrandTone =
            if (greenOnFridays) forced ?: today else PURPLE
    }
}

/** The three shades of the brand tone, deepest to softest. The brand accent is [MID]. */
enum class TransitShade {
    DEEP,
    MID,
    SOFT,
    ;

    companion object {
        private val NightLine = Regex("""\dN$""", RegexOption.IGNORE_CASE)

        /**
         * Night lines (CTP suffixes them with N: 5N, 25N, 54N) wear the deepest
         * shade whatever they run on, trams a step lighter, buses and
         * trolleybuses share the softest. Twin of iOS `TransitShade.forLine`.
         */
        fun forLine(mode: TransitMode, shortName: String): TransitShade =
            if (NightLine.containsMatchIn(shortName)) DEEP else forMode(mode)

        /** A mode's shade where no line is named: trams mid, the rest soft. */
        fun forMode(mode: TransitMode): TransitShade = if (mode == TransitMode.TRAM) MID else SOFT
    }
}

/** One theme's three shades, deepest to softest. */
@Immutable
data class TransitShades(val deep: Color, val mid: Color, val soft: Color) {
    fun forLine(mode: TransitMode, shortName: String) = of(TransitShade.forLine(mode, shortName))

    fun forMode(mode: TransitMode) = of(TransitShade.forMode(mode))

    fun of(shade: TransitShade) = when (shade) {
        TransitShade.DEEP -> deep
        TransitShade.MID -> mid
        TransitShade.SOFT -> soft
    }
}

/**
 * Cluj transit palette — every line renders in a shade of the brand tone,
 * overriding the per-route colours from the feed. The set flips by theme:
 * darker shades on light, lighter on dark, ordering preserved. Each green
 * matches its purple's luminance, so contrast is the same in either tone.
 * Hexes are the canonical set from `docs/design.md`; change them here only.
 */
object TransitPalette {
    val PurpleLight = TransitShades(deep = Color(0xFF4B2E83), mid = Color(0xFF6D44B8), soft = Color(0xFF9173D6))
    val PurpleDark = TransitShades(deep = Color(0xFFA78BEA), mid = Color(0xFFBCA6F0), soft = Color(0xFFD0C2F7))
    val GreenLight = TransitShades(deep = Color(0xFF154931), mid = Color(0xFF1F6946), soft = Color(0xFF2B9664))
    val GreenDark = TransitShades(deep = Color(0xFF33AF75), mid = Color(0xFF41C889), soft = Color(0xFF83DBB2))

    fun shades(tone: BrandTone, dark: Boolean) = when (tone) {
        BrandTone.PURPLE -> if (dark) PurpleDark else PurpleLight
        BrandTone.GREEN -> if (dark) GreenDark else GreenLight
    }

    /** Near-black in the tone's hue, for content on the light shades. */
    fun ink(tone: BrandTone) = when (tone) {
        BrandTone.PURPLE -> Color(0xFF1B1030)
        BrandTone.GREEN -> Color(0xFF0B2217)
    }
}

/**
 * Mode glyph — trolleybus reuses the bus glyph (there is no distinct icon).
 * Mirrors the iOS mapping.
 */
@get:DrawableRes
val TransitMode.iconRes: Int
    get() = if (this == TransitMode.TRAM) R.drawable.ic_mode_tram else R.drawable.ic_mode_bus

/** "Bus", "Trolleybus" or "Tram". */
@get:StringRes
val TransitMode.labelRes: Int
    get() = when (this) {
        TransitMode.TRAM -> R.string.mode_tram
        TransitMode.TROLLEYBUS -> R.string.mode_trolleybus
        TransitMode.BUS -> R.string.mode_bus
    }

/**
 * The Busu colours that Material 3's scheme has no slot for: the three transit
 * shades and their ink plus the card surfaces. Resolved per theme and published through
 * [LocalBusuColors] so nothing branches on `isSystemInDarkTheme()` at use sites.
 */
@Immutable
data class BusuColors(
    val isDark: Boolean,
    val shades: TransitShades,
    /** Dark text on a light shade. */
    val ink: Color,
    val cardInterior: Color,
    val cardBorder: Color,
    val screen: Color,
    val favorite: Color,
    /** The Vinerea Verde leaf — iOS system green, so both apps match. */
    val vinereaVerde: Color,
    /** Tone-on-tone fill of the stamped illustrations. */
    val stampFill: Color,
    /** Flat fill of the loading skeleton blocks, fainter than the stamp. */
    val skeletonFill: Color,
    /** The rail behind a live bus on a line's stops: iOS `systemGray4`. */
    val railTravelled: Color,
    val rim: LitRim,
) {
    val deep: Color get() = shades.deep

    /** The brand accent: tints, links, selected states. */
    val mid: Color get() = shades.mid
    val soft: Color get() = shades.soft

    fun forLine(mode: TransitMode, shortName: String) = shades.forLine(mode, shortName)
}

/**
 * Lit-card rim: a white shine along the top edge fading into a dark rim at the
 * bottom. Dark theme keeps the standard rim faint (the surface swallows subtlety)
 * and pushes the strong one harder; light does the reverse.
 */
@Immutable
data class LitRim(
    val top: Color,
    val bottom: Color,
    val strongTop: Color,
    val strongBottom: Color,
)

internal val LightBusuColors = BusuColors(
    isDark = false,
    shades = TransitPalette.PurpleLight,
    ink = TransitPalette.ink(BrandTone.PURPLE),
    cardInterior = Color(0xFFFFFFFF),
    cardBorder = Color(0xFFEDEDED),
    screen = Color(0xFFF2F2F7),
    favorite = Color(0xFFFFCC00),
    vinereaVerde = Color(0xFF34C759),
    stampFill = Color.Black.copy(alpha = 0.2f),
    skeletonFill = Color.Black.copy(alpha = 0.06f),
    railTravelled = Color(0xFFD1D1D6),
    rim = LitRim(
        top = Color.White.copy(alpha = 0.5f),
        bottom = Color.Black.copy(alpha = 0.08f),
        strongTop = Color.White.copy(alpha = 0.55f),
        strongBottom = Color.Black.copy(alpha = 0.1f),
    ),
)

internal val DarkBusuColors = BusuColors(
    isDark = true,
    shades = TransitPalette.PurpleDark,
    ink = TransitPalette.ink(BrandTone.PURPLE),
    cardInterior = Color(0xFF1C1C1E),
    cardBorder = Color(0xFF0C0C0C),
    screen = Color(0xFF000000),
    favorite = Color(0xFFFFD60A),
    vinereaVerde = Color(0xFF30D158),
    stampFill = Color.White.copy(alpha = 0.22f),
    skeletonFill = Color.White.copy(alpha = 0.07f),
    railTravelled = Color(0xFF3A3A3C),
    rim = LitRim(
        top = Color.White.copy(alpha = 0.18f),
        bottom = Color.Black.copy(alpha = 0.04f),
        strongTop = Color.White.copy(alpha = 0.45f),
        strongBottom = Color.Black.copy(alpha = 0.3f),
    ),
)

/** The theme's colours in [tone]. */
internal fun busuColors(dark: Boolean, tone: BrandTone): BusuColors {
    return (if (dark) DarkBusuColors else LightBusuColors).copy(
        shades = TransitPalette.shades(tone, dark),
        ink = TransitPalette.ink(tone),
    )
}
