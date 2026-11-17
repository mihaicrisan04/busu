package com.mihaicrisan.busucluj.plus

import com.mihaicrisan.busucluj.data.City
import java.math.BigDecimal
import java.math.MathContext
import kotlin.math.abs

/**
 * What a month of Busu+ costs in Cluj bus tickets: 4,17 lei ÷ 3,50 lei is one
 * whole ticket and a fifth of the next, "≈ 1¼". Same rules and tests as iOS.
 */
data class TicketCount(
    /** Tickets the month pays in full. */
    val whole: Int,
    /** How much of one more ticket it pays, 0 when it's under a sliver. */
    val share: Double,
    /** The label's rounded number: [aboutWhole] and [aboutFraction], "1¼". */
    val aboutWhole: Int,
    val aboutFraction: Fraction,
) {
    /** The friendly fractions the label rounds to. */
    enum class Fraction(val value: Double, val glyph: String) {
        ZERO(0.0, ""),
        QUARTER(1.0 / 4, "¼"),
        THIRD(1.0 / 3, "⅓"),
        HALF(1.0 / 2, "½"),
        TWO_THIRDS(2.0 / 3, "⅔"),
        THREE_QUARTERS(3.0 / 4, "¾"),
    }

    /** The tickets drawn: the whole ones, then the partly coloured one. */
    val shares: List<Double> get() = List(whole) { 1.0 } + listOfNotNull(share.takeIf { it > 0 })

    /** "1¼", "2", "¾" */
    val glyphs: String
        get() = (if (aboutWhole > 0 || aboutFraction == Fraction.ZERO) "$aboutWhole" else "") + aboutFraction.glyph

    /** One ticket or less, for the singular label. */
    val isAboutOne: Boolean get() = aboutWhole == 0 || (aboutWhole == 1 && aboutFraction == Fraction.ZERO)

    companion object {
        private const val SLIVER = 0.05

        fun of(perMonth: BigDecimal, ticketPrice: BigDecimal = City.ticketPrice): TicketCount? {
            if (ticketPrice.signum() <= 0 || perMonth.signum() <= 0) return null
            val ratio = perMonth.divide(ticketPrice, MathContext.DECIMAL64).toDouble()
            val floor = ratio.toInt()
            val rest = ratio - floor
            val roundsUp = rest > 1 - SLIVER
            val nearest = Fraction.entries.minBy { abs(it.value - rest) }
            val aboutNextWhole = 1 - rest < abs(nearest.value - rest)
            return TicketCount(
                whole = if (roundsUp) floor + 1 else floor,
                share = if (roundsUp || rest < SLIVER) 0.0 else rest,
                aboutWhole = if (aboutNextWhole) floor + 1 else floor,
                aboutFraction = if (aboutNextWhole) Fraction.ZERO else nearest,
            )
        }
    }
}
