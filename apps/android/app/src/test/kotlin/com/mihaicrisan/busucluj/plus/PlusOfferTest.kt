package com.mihaicrisan.busucluj.plus

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlusOfferTest {
    private val monthly = PlusProduct(PlusPlan.MONTHLY, 9_990_000, "USD")
    private val yearly = PlusProduct(PlusPlan.YEARLY, 49_990_000, "USD")
    private val lifetime = PlusProduct(PlusPlan.LIFETIME, 249_990_000, "USD")

    private fun offers(vararg products: PlusProduct, locale: Locale = Locale.US) = PlusOffer.offers(products.toList(), locale)

    @Test
    fun `yearly comes first, then monthly, then lifetime`() {
        assertEquals(listOf(PlusPlan.YEARLY, PlusPlan.MONTHLY, PlusPlan.LIFETIME), offers(monthly, lifetime, yearly).map { it.plan })
    }

    @Test
    fun `the yearly plan is twelve months for the price of five`() {
        val offer = offers(monthly, yearly).first()
        assertEquals(5, offer.monthsOfMonthly)
        assertEquals(58, offer.savingsPercent)
        assertEquals("$49.99", offer.price)
        assertEquals("$4.17", offer.pricePerMonth)
        assertEquals("1¼", offer.ticketsPerMonth?.glyphs)
    }

    @Test
    fun `a month of the yearly plan rounds half up to the cent, the same as iOS`() {
        fun perMonth(yearlyMicros: Long) = offers(monthly, PlusProduct(PlusPlan.YEARLY, yearlyMicros, "USD")).first().pricePerMonth
        assertEquals("$6.67", perMonth(79_990_000))
        assertEquals("$4.17", perMonth(49_990_000))
    }

    @Test
    fun `without a monthly price the yearly plan claims no saving`() {
        val offer = offers(yearly).single()
        assertNull(offer.monthsOfMonthly)
        assertNull(offer.savingsPercent)
        assertNull(offer.ticketsPerMonth)
    }

    @Test
    fun `a year that costs twelve months or more is not twelve months for the price of fewer`() {
        val sameAsMonthly = PlusProduct(PlusPlan.YEARLY, 12 * monthly.priceMicros, "USD")
        val dearer = PlusProduct(PlusPlan.YEARLY, 13 * monthly.priceMicros, "USD")
        assertNull(offers(monthly, sameAsMonthly).first().monthsOfMonthly)
        assertNull(offers(monthly, dearer).first().monthsOfMonthly)
        assertEquals(11, offers(monthly, PlusProduct(PlusPlan.YEARLY, 11 * monthly.priceMicros, "USD")).first().monthsOfMonthly)
    }

    @Test
    fun `a year that isn't close to a whole number of months doesn't claim one`() {
        val betweenFiveAndSix = PlusProduct(PlusPlan.YEARLY, 54_000_000, "USD")
        val offer = offers(monthly, betweenFiveAndSix).first()
        assertNull(offer.monthsOfMonthly)
        assertEquals(55, offer.savingsPercent)
    }

    @Test
    fun `monthly and lifetime carry only their price`() {
        val offers = offers(monthly, yearly, lifetime)
        assertEquals(PlusOffer(PlusPlan.MONTHLY, "$9.99"), offers[1])
        assertEquals(PlusOffer(PlusPlan.LIFETIME, "$249.99"), offers[2])
    }

    @Test
    fun `the price and its month are worded for the same language, whichever the app is in`() {
        val german = offers(monthly, yearly, locale = Locale.GERMANY).first()
        assertTrue(german.price, german.price.startsWith("49,99"))
        assertTrue(german.pricePerMonth, german.pricePerMonth!!.startsWith("4,17"))
        assertEquals(german.price.substringAfter("49,99"), german.pricePerMonth!!.substringAfter("4,17"))
    }

    @Test
    fun `the cheapest month is the yearly plan's, then the monthly price`() {
        assertEquals("$4.17", PlusOffer.cheapestMonth(offers(monthly, yearly, lifetime)))
        assertEquals("$9.99", PlusOffer.cheapestMonth(offers(monthly, lifetime)))
        assertNull(PlusOffer.cheapestMonth(offers(lifetime)))
    }

    @Test
    fun `prices in lei say lei, in Romanian and in English`() {
        val inLei = arrayOf(PlusProduct(PlusPlan.MONTHLY, 9_990_000, "RON"), PlusProduct(PlusPlan.YEARLY, 49_990_000, "RON"))
        val romanian = offers(*inLei, locale = Locale.forLanguageTag("ro-RO")).first()
        assertEquals("49,99 lei", romanian.price)
        assertEquals("4,17 lei", romanian.pricePerMonth)
        assertEquals("49.99 lei", offers(*inLei, locale = Locale.US).first().price)
    }

    @Test
    fun `yen have no decimals and dinars have three`() {
        val yen = offers(PlusProduct(PlusPlan.MONTHLY, 1_000_000_000, "JPY"), PlusProduct(PlusPlan.YEARLY, 5_000_000_000, "JPY")).first()
        assertEquals("¥5,000", yen.price)
        assertEquals("¥417", yen.pricePerMonth)
        val dinars = offers(PlusProduct(PlusPlan.LIFETIME, 1_995_000, "KWD")).single()
        assertTrue(dinars.price, dinars.price.contains("1.995"))
    }
}
