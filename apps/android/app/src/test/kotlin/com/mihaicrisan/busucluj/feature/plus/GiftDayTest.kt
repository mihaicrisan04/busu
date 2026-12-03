package com.mihaicrisan.busucluj.feature.plus

import com.mihaicrisan.busucluj.plus.Plus
import java.util.Locale
import java.util.TimeZone
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

/**
 * The gift ends at 00:00 on 9 March in Cluj, 8 March 22:00 UTC, so its last day is 8 March:
 * every phone reads 8 March.
 * The word order comes from a stand-in for Android's pattern lookup, so these cover the
 * zone and the month names, not the order.
 */
class GiftDayTest {
    private val deviceZone = TimeZone.getDefault()

    /** Stands in for Android's `DateFormat.getBestDateTimePattern`, which a JVM test can't call. */
    private fun pattern(locale: Locale, skeleton: String): String {
        val month = if (skeleton == "dMMM") "MMM" else "MMMM"
        return if (locale == Locale.US) "$month d" else "d $month"
    }

    private fun day(locale: Locale, skeleton: String = "dMMMM") =
        formatDay(Plus.giftLastDay(Plus.SHIPPING_GIFT_ENDS_AT), locale, skeleton, ::pattern)

    @Before
    fun phoneInUtc() = TimeZone.setDefault(TimeZone.getTimeZone("UTC"))

    @After
    fun restoreZone() = TimeZone.setDefault(deviceZone)

    @Test
    fun aUtcPhoneReadsClujsDayInAmericanEnglish() = assertEquals("March 8", day(Locale.US))

    @Test
    fun aUtcPhoneReadsClujsDayInBritishEnglish() = assertEquals("8 March", day(Locale.UK))

    @Test
    fun aUtcPhoneReadsClujsDayInRomanian() = assertEquals("8 martie", day(Locale.forLanguageTag("ro")))

    @Test
    fun theShortMonthStillReadsClujsDay() = assertEquals("Mar 8", day(Locale.US, "dMMM"))

    @Test
    fun aPhoneWestOfUtcStillReads8March() {
        TimeZone.setDefault(TimeZone.getTimeZone("America/Los_Angeles"))
        assertEquals("8 March", day(Locale.UK))
    }
}
