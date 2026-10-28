package com.mihaicrisan.busucluj.design

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import com.mihaicrisan.busucluj.R

/** Transit mode. Route-type ints from the feed map here at the data boundary. */
enum class TransitMode { TRAM, TROLLEYBUS, BUS }

/**
 * Cluj transit palette — every mode renders in a shade of purple (the city's
 * colour), overriding the per-route colours from the feed. Shade encodes mode
 * *and* adapts to the theme: darker purples on light, lighter on dark, with the
 * ordering preserved (tram strongest, bus softest). Hexes are the canonical set
 * from `docs/design.md`; change them here only.
 */
object TransitPalette {
    val TramLight = Color(0xFF4B2E83)
    val TrolleybusLight = Color(0xFF6D44B8)
    val BusLight = Color(0xFF9173D6)

    val TramDark = Color(0xFFA78BEA)
    val TrolleybusDark = Color(0xFFBCA6F0)
    val BusDark = Color(0xFFD0C2F7)

    fun light(mode: TransitMode) = when (mode) {
        TransitMode.TRAM -> TramLight
        TransitMode.TROLLEYBUS -> TrolleybusLight
        TransitMode.BUS -> BusLight
    }

    fun dark(mode: TransitMode) = when (mode) {
        TransitMode.TRAM -> TramDark
        TransitMode.TROLLEYBUS -> TrolleybusDark
        TransitMode.BUS -> BusDark
    }
}

/**
 * Mode glyph — trolleybus reuses the bus glyph (there is no distinct icon), the
 * purple shade tells them apart. Mirrors the iOS mapping.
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
 * The Busu colours that Material 3's scheme has no slot for: the three mode
 * purples plus the card surfaces. Resolved per theme and published through
 * [LocalBusuColors] so nothing branches on `isSystemInDarkTheme()` at use sites.
 */
@Immutable
data class BusuColors(
    val isDark: Boolean,
    val tram: Color,
    val trolleybus: Color,
    val bus: Color,
    val cardInterior: Color,
    val cardBorder: Color,
    val screen: Color,
    val favorite: Color,
    /** The Vinerea Verde leaf — iOS system green, so both apps match. */
    val vinereaVerde: Color,
    /** Tone-on-tone fill of the stamped illustrations and skeleton blocks. */
    val stampFill: Color,
    val rim: LitRim,
) {
    fun forMode(mode: TransitMode) = when (mode) {
        TransitMode.TRAM -> tram
        TransitMode.TROLLEYBUS -> trolleybus
        TransitMode.BUS -> bus
    }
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
    tram = TransitPalette.TramLight,
    trolleybus = TransitPalette.TrolleybusLight,
    bus = TransitPalette.BusLight,
    cardInterior = Color(0xFFFFFFFF),
    cardBorder = Color(0xFFEDEDED),
    screen = Color(0xFFF2F2F7),
    favorite = Color(0xFFFFCC00),
    vinereaVerde = Color(0xFF34C759),
    stampFill = Color.Black.copy(alpha = 0.06f),
    rim = LitRim(
        top = Color.White.copy(alpha = 0.5f),
        bottom = Color.Black.copy(alpha = 0.08f),
        strongTop = Color.White.copy(alpha = 0.55f),
        strongBottom = Color.Black.copy(alpha = 0.1f),
    ),
)

internal val DarkBusuColors = BusuColors(
    isDark = true,
    tram = TransitPalette.TramDark,
    trolleybus = TransitPalette.TrolleybusDark,
    bus = TransitPalette.BusDark,
    cardInterior = Color(0xFF1C1C1E),
    cardBorder = Color(0xFF0C0C0C),
    screen = Color(0xFF000000),
    favorite = Color(0xFFFFD60A),
    vinereaVerde = Color(0xFF30D158),
    stampFill = Color.White.copy(alpha = 0.07f),
    rim = LitRim(
        top = Color.White.copy(alpha = 0.18f),
        bottom = Color.Black.copy(alpha = 0.04f),
        strongTop = Color.White.copy(alpha = 0.45f),
        strongBottom = Color.Black.copy(alpha = 0.3f),
    ),
)
