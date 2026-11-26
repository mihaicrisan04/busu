package com.mihaicrisan.busucluj.plus

import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

/** Access while the app runs: it flips the moment the gift ends, with nothing else changing. */
class PlusAccessFlowTest {
    private val giftEndsAt = Instant.parse("2027-03-07T22:00:00Z")
    private val start = giftEndsAt - Duration.ofHours(3)

    private fun TestScope.now(): Instant = start.plusMillis(testScheduler.currentTime)

    private fun TestScope.collect(entitlement: PlusEntitlement? = null, forced: PlusForced? = null): List<PlusAccess> {
        val seen = mutableListOf<PlusAccess>()
        val flow = plusAccess(MutableStateFlow(entitlement), MutableStateFlow(forced), MutableStateFlow(giftEndsAt)) { now() }
        backgroundScope.launch { flow.collect { seen += it } }
        return seen
    }

    @Test
    fun `the gift turns free at its end without anything else changing`() = runTest {
        val seen = collect()
        runCurrent()
        assertEquals(listOf<PlusAccess>(PlusAccess.Gift(giftEndsAt)), seen)
        advanceTimeBy(Duration.ofHours(3).toMillis() - 1)
        assertEquals(listOf<PlusAccess>(PlusAccess.Gift(giftEndsAt)), seen)
        advanceTimeBy(2)
        assertEquals(listOf(PlusAccess.Gift(giftEndsAt), PlusAccess.Free), seen)
    }

    @Test
    fun `a purchase stays through the gift's end`() = runTest {
        val until = giftEndsAt + Duration.ofDays(300)
        val seen = collect(PlusEntitlement(PlusPlan.YEARLY, until.toEpochMilli(), willRenew = true, billingIssue = false))
        advanceTimeBy(Duration.ofHours(4).toMillis())
        assertEquals(listOf<PlusAccess>(PlusAccess.Subscribed(PlusPlan.YEARLY, until, renews = true, inGrace = false)), seen)
    }

    @Test
    fun `after the gift it starts free`() = runTest {
        advanceTimeBy(Duration.ofHours(5).toMillis())
        val seen = collect()
        runCurrent()
        assertEquals(listOf<PlusAccess>(PlusAccess.Free), seen)
    }
}
