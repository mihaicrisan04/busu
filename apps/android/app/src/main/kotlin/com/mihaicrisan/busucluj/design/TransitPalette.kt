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

/** The colour family the app wears: purple, Cluj's colour, or green on Vinerea Verde Fridays. */
enum class BrandTone {
    PURPLE,
    GREEN,
    ;

    companion object {
        /** Green all of Friday in Cluj time, purple every other day. */
        fun on(now: Instant): BrandTone = if (FridayTrigger.isFriday(now)) GREEN else PURPLE
    }
}

/** One theme's mode shades: tram strongest, bus softest. */
@Immutable
data class ModeShades(val tram: Color, val trolleybus: Color, val bus: Color)

/**
 * Cluj transit palette — every mode renders in a shade of the brand tone,
 * overriding the per-route colours from the feed. Shade encodes mode *and*
 * adapts to the theme: darker shades on light, lighter on dark, with the
 * ordering preserved (tram strongest, bus softest). Each green matches its
 * purple's luminance, so contrast is the same in either tone. Hexes are the
 * canonical set from `docs/design.md`; change them here only.
 */
object TransitPalette {
    val PurpleLight = ModeShades(tram = Color(0xFF4B2E83), trolleybus = Color(0xFF6D44B8), bus = Color(0xFF9173D6))
    val PurpleDark = ModeShades(tram = Color(0xFFA78BEA), trolleybus = Color(0xFFBCA6F0), bus = Color(0xFFD0C2F7))
    val GreenLight = ModeShades(tram = Color(0xFF154931), trolleybus = Color(0xFF1F6946), bus = Color(0xFF2B9664))
    val GreenDark = ModeShades(tram = Color(0xFF33AF75), trolleybus = Color(0xFF41C889), bus = Color(0xFF83DBB2))

    fun shades(tone: BrandTone, dark: Boolean, trial: DarkGreenTrial = DarkGreenTrial.SHIPPED) = when (tone) {
        BrandTone.PURPLE -> if (dark) PurpleDark else PurpleLight
        BrandTone.GREEN -> if (dark) trial.shades ?: GreenDark else GreenLight
    }

    /** Near-black in the tone's hue, for content on the light shades. */
    fun ink(tone: BrandTone) = when (tone) {
        BrandTone.PURPLE -> Color(0xFF1B1030)
        BrandTone.GREEN -> Color(0xFF0B2217)
    }
}

/**
 * Dark-theme green candidates, switched in Settings → Developer until BUSU-74 picks
 * one. Temporary: goes once the shades are chosen. Twin of iOS `DarkGreenTrial`.
 */
enum class DarkGreenTrial(val label: String, val shades: ModeShades?) {
    SHIPPED("In the PR", null),
    TWIN("Twin", ModeShades(Color(0xFF3AB880), Color(0xFF74CA9D), Color(0xFFA1DBBB))),
    SAGE("Sage", ModeShades(Color(0xFF79AD83), Color(0xFF98C19F), Color(0xFFB8D4BC))),
    JADE("Jade", ModeShades(Color(0xFF49B49B), Color(0xFF62CAB1), Color(0xFF97DCC9))),
    MINT("Mint", ModeShades(Color(0xFF58BB93), Color(0xFF85CDAD), Color(0xFFAEDFC8))),
    EUCALYPTUS("Eucalyptus", ModeShades(Color(0xFF78AB97), Color(0xFF98BFAF), Color(0xFFB8D3C7))),
}

/**
 * Mode glyph — trolleybus reuses the bus glyph (there is no distinct icon), the
 * shade tells them apart. Mirrors the iOS mapping.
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
 * shades and their ink plus the card surfaces. Resolved per theme and published through
 * [LocalBusuColors] so nothing branches on `isSystemInDarkTheme()` at use sites.
 */
@Immutable
data class BusuColors(
    val isDark: Boolean,
    val tram: Color,
    val trolleybus: Color,
    val bus: Color,
    /** Dark text on a light mode shade. */
    val ink: Color,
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
    tram = TransitPalette.PurpleLight.tram,
    trolleybus = TransitPalette.PurpleLight.trolleybus,
    bus = TransitPalette.PurpleLight.bus,
    ink = TransitPalette.ink(BrandTone.PURPLE),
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
    tram = TransitPalette.PurpleDark.tram,
    trolleybus = TransitPalette.PurpleDark.trolleybus,
    bus = TransitPalette.PurpleDark.bus,
    ink = TransitPalette.ink(BrandTone.PURPLE),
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

/** The theme's colours in [tone]. */
internal fun busuColors(dark: Boolean, tone: BrandTone, trial: DarkGreenTrial): BusuColors {
    val shades = TransitPalette.shades(tone, dark, trial)
    return (if (dark) DarkBusuColors else LightBusuColors).copy(
        tram = shades.tram,
        trolleybus = shades.trolleybus,
        bus = shades.bus,
        ink = TransitPalette.ink(tone),
    )
}
