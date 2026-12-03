package com.mihaicrisan.busucluj.plus

import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The same cases as iOS `PlusAccessTests`. */
class PlusAccessTest {
    private val giftEndsAt = Instant.ofEpochSecond(1_800_000_000)
    private fun days(n: Long) = Duration.ofDays(n)

    private fun access(entitlement: PlusEntitlement?, at: Instant) = PlusAccess.of(entitlement, at, giftEndsAt)

    private fun yearly(until: Instant, renews: Boolean = true, billingIssue: Boolean = false) =
        PlusEntitlement(PlusPlan.YEARLY, until.toEpochMilli(), renews, billingIssue)

    @Test
    fun `everyone has the gift until it ends`() {
        assertEquals(PlusAccess.Gift(giftEndsAt), access(null, giftEndsAt.minusMillis(1)))
        assertEquals(PlusAccess.Free, access(null, giftEndsAt))
        assertFalse(access(null, giftEndsAt).isEntitled)
        assertFalse(access(null, giftEndsAt.minusMillis(1)).hasPurchase)
    }

    @Test
    fun `a purchase shows through the gift`() {
        val until = giftEndsAt + days(300)
        val during = access(yearly(until), giftEndsAt - days(10))
        assertEquals(PlusAccess.Subscribed(PlusPlan.YEARLY, until, renews = true, inGrace = false), during)
        assertTrue(during.hasPurchase)
        assertEquals("yearly", during.analyticsValue)
    }

    @Test
    fun `a lapsed subscription falls back to the gift, then free`() {
        assertEquals(PlusAccess.Gift(giftEndsAt), access(yearly(giftEndsAt - days(20), renews = false), giftEndsAt - days(10)))
        assertEquals(PlusAccess.Free, access(yearly(giftEndsAt + days(5)), giftEndsAt + days(6)))
    }

    @Test
    fun `billing grace keeps access`() {
        val until = giftEndsAt + days(16)
        assertEquals(
            PlusAccess.Subscribed(PlusPlan.YEARLY, until, renews = false, inGrace = true),
            access(yearly(until, renews = false, billingIssue = true), giftEndsAt + days(1)),
        )
    }

    @Test
    fun `lifetime never ends`() {
        val lifetime = PlusEntitlement(PlusPlan.LIFETIME, null, willRenew = false, billingIssue = false)
        assertEquals(PlusAccess.Lifetime, access(lifetime, giftEndsAt + days(3650)))
        assertEquals("lifetime", access(lifetime, giftEndsAt).analyticsValue)
    }

    @Test
    fun `analytics values`() {
        assertEquals("gift", access(null, giftEndsAt.minusMillis(1)).analyticsValue)
        assertEquals("free", access(null, giftEndsAt).analyticsValue)
        val monthly = PlusEntitlement(PlusPlan.MONTHLY, (giftEndsAt + days(1)).toEpochMilli(), willRenew = true, billingIssue = false)
        assertEquals("monthly", access(monthly, giftEndsAt).analyticsValue)
    }

    @Test
    fun `the shipping gift ends at midnight in Cluj on a Tuesday`() {
        val local = Plus.SHIPPING_GIFT_ENDS_AT.atZone(ZoneId.of("Europe/Bucharest"))
        assertEquals(0, local.hour)
        assertEquals(0, local.minute)
        assertEquals(DayOfWeek.TUESDAY, local.dayOfWeek)
    }

    @Test
    fun `the shipping gift lasts through 8 March in Cluj`() {
        val shipped = { at: String -> PlusAccess.of(null, Instant.parse(at), Plus.SHIPPING_GIFT_ENDS_AT) }
        assertEquals(PlusAccess.Gift(Plus.SHIPPING_GIFT_ENDS_AT), shipped("2027-03-08T23:59:00+02:00"))
        assertEquals(PlusAccess.Free, shipped("2027-03-09T00:00:00+02:00"))
    }
}
