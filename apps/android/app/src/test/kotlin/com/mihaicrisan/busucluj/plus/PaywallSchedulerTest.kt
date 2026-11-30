package com.mihaicrisan.busucluj.plus

import java.time.Duration
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import kotlinx.serialization.json.Json
import org.junit.Test

/** The same cases as iOS `PaywallSchedulerTests`. */
class PaywallSchedulerTest {
    private val giftEndsAt = Instant.ofEpochSecond(1_800_000_000)
    private val scheduler = PaywallScheduler(giftEndsAt)
    private val paid = PlusAccess.Subscribed(PlusPlan.YEARLY, null, renews = true, inGrace = false)
    private var history = PaywallHistory()
    private val json = Json { ignoreUnknownKeys = true }

    private fun days(n: Double): Duration = Duration.ofMillis((n * 86_400_000).toLong())

    /** Opens the app at [now] and shows whatever the scheduler asks for. */
    private fun open(
        now: Instant,
        access: PlusAccess? = null,
        source: LaunchSource = LaunchSource.NORMAL,
        onboarded: Boolean = true,
        onboardedNow: Boolean = false,
    ): PaywallTrigger? {
        history = scheduler.recordOpen(history, now)
        if (onboardedNow) history = scheduler.recordOnboarded(history, now)
        val trigger = scheduler.next(history, access ?: PlusAccess.of(null, now, giftEndsAt), source, onboarded, now)
        if (trigger != null) history = scheduler.recordShown(trigger, history, now)
        return trigger
    }

    @Test
    fun `the launch sheet shows once after onboarding`() {
        val start = giftEndsAt + days(20.0)
        assertNull(open(start, onboarded = false))
        assertNull(open(start, onboardedNow = true))
        assertEquals(PaywallTrigger.LAUNCH, open(start.plusSeconds(60)))
        for (hour in 1..20) assertNull(open(start.plusSeconds(hour * 3600L)))
    }

    @Test
    fun `what's new counts as the launch sheet`() {
        history = scheduler.recordShown(PaywallTrigger.WHATS_NEW, history, giftEndsAt - days(40.0))
        assertNull(open(giftEndsAt - days(39.0)))
    }

    @Test
    fun `the gift sheets show ten days before and on the first open after`() {
        assertNull(open(giftEndsAt - days(40.0)))
        assertNull(open(giftEndsAt - days(11.0)))
        assertEquals(PaywallTrigger.GIFT_ENDING, open(giftEndsAt - days(10.0)))
        assertNull(open(giftEndsAt - days(2.0)))
        assertEquals(PaywallTrigger.GIFT_ENDED, open(giftEndsAt + days(3.0)))
        assertNull(open(giftEndsAt + days(4.0)))
    }

    @Test
    fun `a gift sheet stands in for the launch sheet`() {
        assertEquals(PaywallTrigger.GIFT_ENDING, open(giftEndsAt - days(5.0)))
        assertNotNull(history.launchShownAt)
        assertNull(open(giftEndsAt - days(4.0)))
    }

    @Test
    fun `installs after the gift never hear of it`() {
        assertNull(open(giftEndsAt + days(20.0), onboardedNow = true))
        assertEquals(PaywallTrigger.LAUNCH, open(giftEndsAt + days(21.0)))
        assertNull(history.giftEndedShownAt)
    }

    @Test
    fun `no launch sheet during the gift`() {
        assertNull(open(giftEndsAt - days(40.0), onboardedNow = true))
        for (daysLeft in 39 downTo 11) assertNull(open(giftEndsAt - days(daysLeft.toDouble())))
        assertEquals(PaywallTrigger.GIFT_ENDING, open(giftEndsAt - days(10.0)))
    }

    @Test
    fun `nothing on the open that finished onboarding`() {
        assertNull(open(giftEndsAt - days(5.0), onboardedNow = true))
        assertEquals(PaywallTrigger.GIFT_ENDING, open(giftEndsAt - days(4.0)))
    }

    @Test
    fun `updaters with no onboarded date aren't blocked`() {
        assertEquals(PaywallTrigger.LAUNCH, open(giftEndsAt + days(1.0)))

        val start = (giftEndsAt - days(40.0)).toEpochMilli()
        history = PaywallHistory(firstOpenAt = start, lastOpenAt = start)
        assertEquals(PaywallTrigger.GIFT_ENDED, open(giftEndsAt + days(1.0)))
    }

    @Test
    fun `onboarding in the gift counts as being here for it`() {
        history = PaywallHistory(onboardedAt = (giftEndsAt - days(40.0)).toEpochMilli())
        assertEquals(PaywallTrigger.GIFT_ENDED, open(giftEndsAt + days(1.0)))
        assertNull(open(giftEndsAt + days(2.0)))
    }

    @Test
    fun `a first open after the gift still counts an onboarding during it`() {
        history = PaywallHistory(
            firstOpenAt = (giftEndsAt + days(1.0)).toEpochMilli(),
            onboardedAt = (giftEndsAt - days(40.0)).toEpochMilli(),
        )
        assertEquals(PaywallTrigger.GIFT_ENDED, open(giftEndsAt + days(30.0)))
        assertNotNull(history.launchShownAt)
    }

    @Test
    fun `history without the new fields decodes`() {
        val old = """{"firstOpenAt":1700000000000,"launchShownAt":1700000060000,"shownAt":[1700000060000],"periodicShownAt":[],"opensSinceShown":3}"""
        val decoded = json.decodeFromString<PaywallHistory>(old)
        assertEquals(3, decoded.opensSinceShown)
        assertEquals(1_700_000_060_000L, decoded.launchShownAt)
        assertNull(decoded.lastOpenAt)
        assertNull(decoded.onboardedAt)
    }

    @Test
    fun `history round-trips through JSON`() {
        open(giftEndsAt - days(40.0), onboardedNow = true)
        open(giftEndsAt + days(1.0))
        assertNotNull(history.onboardedAt)
        assertNotNull(history.lastOpenAt)
        assertEquals(history, json.decodeFromString<PaywallHistory>(json.encodeToString(history)))
    }

    @Test
    fun `periodic after five opens, at most every thirty days and four times a year`() {
        val after = giftEndsAt.plusSeconds(1)
        assertNull(open(giftEndsAt - days(40.0)))
        assertEquals(PaywallTrigger.GIFT_ENDED, open(after))
        val shown = mutableListOf<Instant>()
        var now = after
        while (now < after + days(365.0)) {
            now += days(0.5)
            if (open(now) == PaywallTrigger.PERIODIC) shown += now
        }
        assertEquals(4, shown.size)
        assertTrue(shown.zipWithNext().all { (a, b) -> Duration.between(a, b) >= days(30.0) })
        assertTrue(Duration.between(after, shown.first()) >= days(30.0))
    }

    @Test
    fun `periodic waits for five opens`() {
        open(giftEndsAt + days(1.0))
        assertNull(open(giftEndsAt + days(100.0)))
        for (n in 2..4) assertNull(open(giftEndsAt + days(100.0 + n)))
        assertEquals(PaywallTrigger.PERIODIC, open(giftEndsAt + days(105.0)))
    }

    @Test
    fun `never from a widget, notification or deep link`() {
        for (source in listOf(LaunchSource.WIDGET, LaunchSource.NOTIFICATION, LaunchSource.DEEP_LINK)) {
            history = PaywallHistory()
            assertNull(open(giftEndsAt - days(40.0), source = source))
            assertNull(open(giftEndsAt + days(1.0), source = source))
        }
    }

    @Test
    fun `never for someone who bought it`() {
        assertNull(open(giftEndsAt - days(40.0), access = paid))
        assertNull(open(giftEndsAt - days(5.0), access = PlusAccess.Lifetime))
        assertNull(open(giftEndsAt + days(1.0), access = paid))
    }
}
