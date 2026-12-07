package com.mihaicrisan.busucluj.feature.tips

import java.time.Duration
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** The in-memory store: never installed here, so nothing is saved. */
class TipStoreTest {
    @Before
    fun freshLaunch() {
        TipStore.reset()
        TipStore.endQuietSession()
        TipStore.setOnboarded(true)
    }

    @Test
    fun claimingTheTipAlreadyUpKeepsItUp() {
        assertTrue(TipStore.claim(AppTip.LOCK_SCREEN))
        assertTrue(TipStore.claim(AppTip.LOCK_SCREEN))
        assertEquals(AppTip.LOCK_SCREEN, TipStore.session.value.showing)
        assertFalse(TipStore.claim(AppTip.POSITION_AGE))
    }

    @Test
    fun closingATipThatIsNotUpChangesNothing() {
        TipStore.claim(AppTip.LOCK_SCREEN)
        TipStore.close(AppTip.POSITION_AGE)
        assertEquals(AppTip.LOCK_SCREEN, TipStore.session.value.showing)
        assertTrue(TipStore.state.value.retired.isEmpty())
    }

    @Test
    fun tappingTheTipUpRetiresIt() {
        TipStore.claim(AppTip.LOCK_SCREEN)
        TipStore.close(AppTip.LOCK_SCREEN, tapped = true)
        assertNull(TipStore.session.value.showing)
        assertEquals(setOf(AppTip.LOCK_SCREEN), TipStore.state.value.retired)
        assertFalse(TipStore.claim(AppTip.LOCK_SCREEN))
    }

    @Test
    fun aTipWhosePlaceWentAwayAtOnceGoesDownUnread() {
        val now = Instant.now()
        TipStore.claim(AppTip.LOCK_SCREEN, now)
        TipStore.close(AppTip.LOCK_SCREEN, now = now + Duration.ofSeconds(1))
        assertNull(TipStore.session.value.showing)
        assertTrue(TipStore.state.value.retired.isEmpty())
    }

    @Test
    fun aTipWhosePlaceWentAwayAfterItsReadTimeRetires() {
        val now = Instant.now()
        TipStore.claim(AppTip.LOCK_SCREEN, now)
        TipStore.close(AppTip.LOCK_SCREEN, now = now + TipRules.READ_TIME)
        assertEquals(setOf(AppTip.LOCK_SCREEN), TipStore.state.value.retired)
    }

    @Test
    fun doingTheActionTakesDownTheTipUp() {
        repeat(2) { TipStore.lineOpened() }
        assertTrue(TipStore.claim(AppTip.FAVORITE))
        TipStore.favoriteAdded(station = false)
        assertNull(TipStore.session.value.showing)
    }

    @Test
    fun resetForgetsEverythingAndTakesDownTheTipUp() {
        TipStore.lineOpened()
        TipStore.claim(AppTip.LOCK_SCREEN)
        TipStore.reset()
        assertNull(TipStore.session.value.showing)
        assertEquals(TipState(), TipStore.state.value)
        assertTrue(TipStore.claim(AppTip.LOCK_SCREEN))
    }

    @Test
    fun aQuietSessionClaimsNothing() {
        TipStore.startQuietSession()
        assertFalse(TipStore.claim(AppTip.LOCK_SCREEN))
    }

    @Test
    fun aLineVisitTeachesOneButtonThenTheStarOnTheNext() {
        TipStore.lineOpened()
        assertEquals(AppTip.DIRECTION, TipRules.lineActionTip(hasSwap = true, TipStore.session.value))
        assertTrue(TipStore.claim(AppTip.DIRECTION))
        TipStore.close(AppTip.DIRECTION, tapped = true)
        assertEquals(AppTip.DIRECTION, TipRules.lineActionTip(hasSwap = true, TipStore.session.value))
        TipStore.lineOpened()
        assertEquals(AppTip.FAVORITE, TipRules.lineActionTip(hasSwap = true, TipStore.session.value))
        assertTrue(TipStore.claim(AppTip.FAVORITE))
    }

    @Test
    fun changingDirectionTakesDownTheDirectionTip() {
        assertTrue(TipStore.claim(AppTip.DIRECTION))
        TipStore.directionChanged()
        assertNull(TipStore.session.value.showing)
        assertFalse(TipStore.mayShow(AppTip.DIRECTION))
    }

    @Test
    fun theTipUpMayKeepShowing() {
        assertTrue(TipStore.claim(AppTip.LOCK_SCREEN))
        assertTrue(TipStore.mayShow(AppTip.LOCK_SCREEN))
        assertFalse(TipStore.mayShow(AppTip.POSITION_AGE))
    }

    @Test
    fun resetForgetsTheVisitToo() {
        TipStore.directionChanged()
        TipStore.lineOpened()
        TipStore.reset()
        assertEquals(AppTip.DIRECTION, TipRules.lineActionTip(hasSwap = true, TipStore.session.value))
    }
}
