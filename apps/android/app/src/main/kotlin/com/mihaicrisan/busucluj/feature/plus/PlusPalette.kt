package com.mihaicrisan.busucluj.feature.plus

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import com.mihaicrisan.busucluj.design.BrandTone
import com.mihaicrisan.busucluj.design.Busu
import com.mihaicrisan.busucluj.design.TransitPalette

/** One colouring of the yearly card's bus ticket. */
@Immutable
data class TicketColors(val paper: Color, val stripe: Color, val dots: Color, val print: Color, val pattern: Color)

/**
 * The Busu+ paywall's colours, the same hexes as iOS `PlusPalette`. Busu+ stays
 * purple on Vinerea Verde Fridays, like the app icon: it's the brand, not the day.
 */
@Immutable
data class PlusColors(
    /** Links, check marks and the maker line: trolleybus purple. */
    val accent: Color,
    /** The plan CTAs: tram purple, the light one in dark mode. */
    val cta: Color,
    val ctaInk: Color,
    val chip: Color,
    val goldCard: Color,
    val goldChip: Color,
    val goldInk: Color,
    val goldCta: Color,
    val goldCtaInk: Color,
    /** CTP's real orange-red stripe on paper. */
    val ticketPaid: TicketColors,
    /** The greyed-out rest of a ticket the month doesn't pay for. */
    val ticketUnpaid: TicketColors,
    /** The hairline that lifts white paper off the white card; dark mode doesn't need it. */
    val ticketEdge: Color,
)

object PlusPalette {
    /** The hero: flat tram purple in both themes. */
    val hero = TransitPalette.PurpleLight.tram

    /** The dark tint behind the lockup and the close button while they float on the hero. */
    val onHeroControl = Color.Black.copy(alpha = 0.28f)

    val colors: PlusColors
        @Composable @ReadOnlyComposable
        get() = if (Busu.colors.isDark) Dark else Light

    private val Light = PlusColors(
        accent = TransitPalette.PurpleLight.trolleybus,
        cta = TransitPalette.PurpleLight.tram,
        ctaInk = Color.White,
        chip = Color(0xFFEEE8FA),
        goldCard = Color(0xFFFBF4E3),
        goldChip = Color(0xFFF3E5C0),
        goldInk = Color(0xFF7A5612),
        goldCta = Color(0xFF8F6516),
        goldCtaInk = Color.White,
        ticketPaid = TicketColors(
            paper = Color(0xFFFFFFFF),
            stripe = Color(0xFFEE5A3A),
            dots = Color(0xFF9E2C14),
            print = Color(0xFFC7C7CC),
            pattern = Color(0xFFF8C4B4),
        ),
        ticketUnpaid = TicketColors(
            paper = Color(0xFFECECF0),
            stripe = Color(0xFFC7C7CC),
            dots = Color(0xFFA1A1A6),
            print = Color(0xFFD6D6DB),
            pattern = Color(0xFFDEDEE3),
        ),
        ticketEdge = Color(0xFF3C3C43).copy(alpha = 0.16f),
    )

    private val Dark = PlusColors(
        accent = TransitPalette.PurpleDark.trolleybus,
        cta = TransitPalette.PurpleDark.tram,
        ctaInk = TransitPalette.ink(BrandTone.PURPLE),
        chip = Color(0xFF2A2238),
        goldCard = Color(0xFF211A0E),
        goldChip = Color(0xFF3A2E17),
        goldInk = Color(0xFFE6C27A),
        goldCta = Color(0xFFC9A24A),
        goldCtaInk = Color(0xFF2E2108),
        ticketPaid = TicketColors(
            paper = Color(0xFFECEBE8),
            stripe = Color(0xFFE8573A),
            dots = Color(0xFF8E2712),
            print = Color(0xFFB8B8BE),
            pattern = Color(0xFFEBB5A5),
        ),
        ticketUnpaid = TicketColors(
            paper = Color(0xFF48484A),
            stripe = Color(0xFF636366),
            dots = Color(0xFF7C7C80),
            print = Color(0xFF5A5A5E),
            pattern = Color(0xFF58585C),
        ),
        ticketEdge = Color.Transparent,
    )
}
