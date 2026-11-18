package com.mihaicrisan.busucluj.feature.status

import com.mihaicrisan.busucluj.data.LiveStatus
import com.mihaicrisan.busucluj.live.LiveWatch
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** How the map's transient pills leave, and which pill the status slot shows. */
@OptIn(ExperimentalCoroutinesApi::class)
class TransientPillTest {
    private val slop = 8f
    private val distance = 50f

    private fun dismisses(x: Float, y: Float, velocityY: Float = 0f) =
        releaseDismisses(Offset(x, y), velocityY, slop, distance)

    @Test
    fun aTapDismisses() {
        assertTrue(dismisses(2f, 3f))
    }

    @Test
    fun aSwipeUpPastTheDistanceDismisses() {
        assertTrue(dismisses(0f, -60f))
    }

    @Test
    fun aShortQuickFlickUpDismisses() {
        assertTrue(dismisses(0f, -20f, velocityY = -1_500f))
    }

    @Test
    fun aDragDownOrSidewaysSpringsBack() {
        assertFalse(dismisses(0f, 80f))
        assertFalse(dismisses(60f, 0f))
        assertFalse(dismisses(0f, -20f, velocityY = -300f))
    }

    @Test
    fun itLeavesAfterItsLifetime() = runTest {
        val lifetime = PillLifetime(5_000) { testScheduler.currentTime }
        var dismissed = false
        launch { lifetime.countDown { dismissed = true } }
        advanceTimeBy(4_999)
        assertFalse(dismissed)
        advanceTimeBy(2)
        assertTrue(dismissed)
    }

    @Test
    fun aTouchHoldsTheTimerAndReleaseResumesWhatWasLeft() = runTest {
        val lifetime = PillLifetime(5_000) { testScheduler.currentTime }
        var dismissed = false
        val first = launch { lifetime.countDown { dismissed = true } }
        advanceTimeBy(3_000)
        first.cancel() // a finger lands
        advanceTimeBy(10_000)
        assertFalse(dismissed)
        launch { lifetime.countDown { dismissed = true } } // and lifts
        advanceTimeBy(1_999)
        assertFalse(dismissed)
        advanceTimeBy(2)
        runCurrent()
        assertTrue(dismissed)
    }

    @Test
    fun aStationJustOnTheLockScreenGoesBeforeEveryOtherPill() {
        val station = LiveWatch.Station(42, "Memorandumului Nord")
        val offline = LiveStatusState(LiveStatus.OFFLINE)
        assertEquals(SlotContent.LockScreen(station), slotContent(station, announcing = true, state = offline))
        assertEquals(SlotContent.VinereaVerde, slotContent(null, announcing = true, state = offline))
        assertEquals(SlotContent.Live(offline), slotContent(null, announcing = false, state = offline))
        assertEquals(SlotContent.Empty, slotContent(null, announcing = false, state = LiveStatusState()))
    }
}
