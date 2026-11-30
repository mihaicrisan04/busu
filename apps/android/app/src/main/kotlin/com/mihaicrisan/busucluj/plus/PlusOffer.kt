package com.mihaicrisan.busucluj.plus

import com.mihaicrisan.busucluj.data.City
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Currency
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/** A plan card: the store's prices, and what the yearly saves next to monthly. */
data class PlusOffer(
    val plan: PlusPlan,
    val price: String,
    /** "4,17 lei" a month, yearly only. */
    val pricePerMonth: String? = null,
    /** How much less a year costs than twelve months. */
    val savingsPercent: Int? = null,
    /** A year costs this many months, near enough to say so; null when it isn't a whole number or no saving. */
    val monthsOfMonthly: Int? = null,
    /** A month of the yearly plan in Cluj bus tickets, "≈ 1¼". */
    val ticketsPerMonth: TicketCount? = null,
) {
    companion object {
        private val ORDER = listOf(PlusPlan.YEARLY, PlusPlan.MONTHLY, PlusPlan.LIFETIME)
        private const val MICROS = 1_000_000
        private const val MICROS_DIGITS = 6
        private const val MONTHS_IN_A_YEAR = 12

        /** How far from a whole number of months a year's price may be and still read as one, like iOS. */
        private const val WHOLE_MONTHS_TOLERANCE = 0.05

        /** Yearly first, as the best value, then monthly, then Lifetime. Every price is worded for [locale]. */
        fun offers(products: List<PlusProduct>, locale: Locale): List<PlusOffer> {
            val monthly = products.firstOrNull { it.plan == PlusPlan.MONTHLY }
            return ORDER.mapNotNull { plan -> products.firstOrNull { it.plan == plan }?.let { offer(it, monthly, locale) } }
        }

        /** The least Busu+ costs a month, "4,17 lei" on the yearly plan. */
        fun cheapestMonth(offers: List<PlusOffer>): String? =
            offers.firstOrNull { it.plan == PlusPlan.YEARLY }?.pricePerMonth
                ?: offers.firstOrNull { it.plan == PlusPlan.MONTHLY }?.price

        /** Prices in the city's currency read "49,99 lei", as people say it; any other follows the locale. */
        private fun money(currencyCode: String, locale: Locale): (BigDecimal) -> String {
            val digits = fractionDigits(currencyCode)
            val isLocal = currencyCode == City.CURRENCY_CODE
            val format = if (isLocal) NumberFormat.getNumberInstance(locale) else NumberFormat.getCurrencyInstance(locale)
            if (!isLocal) format.currency = Currency.getInstance(currencyCode)
            format.minimumFractionDigits = digits
            format.maximumFractionDigits = digits
            return if (isLocal) { amount -> "${format.format(amount)} ${City.CURRENCY_NAME}" } else format::format
        }

        /** Two for lei and dollars, none for yen, three for dinars. */
        private fun fractionDigits(currencyCode: String) = Currency.getInstance(currencyCode).defaultFractionDigits.coerceAtLeast(0)

        private fun offer(product: PlusProduct, monthly: PlusProduct?, locale: Locale): PlusOffer {
            val money = money(product.currencyCode, locale)
            val price = money(BigDecimal(product.priceMicros).movePointLeft(MICROS_DIGITS))
            if (product.plan != PlusPlan.YEARLY || monthly == null || monthly.priceMicros <= 0) {
                return PlusOffer(product.plan, price)
            }
            val months = product.priceMicros.toDouble() / monthly.priceMicros
            // a year's price over twelve months, rounded to the currency's smallest coin like the store shows it
            val perMonth = BigDecimal(product.priceMicros)
                .divide(BigDecimal(MONTHS_IN_A_YEAR.toLong() * MICROS), fractionDigits(product.currencyCode), RoundingMode.HALF_UP)
            return PlusOffer(
                plan = product.plan,
                price = price,
                pricePerMonth = money(perMonth),
                savingsPercent = (100 - months / 12 * 100).roundToInt(),
                monthsOfMonthly = months.roundToInt().takeIf { it < MONTHS_IN_A_YEAR && abs(months - it) <= WHOLE_MONTHS_TOLERANCE },
                ticketsPerMonth = TicketCount.of(perMonth),
            )
        }
    }
}
