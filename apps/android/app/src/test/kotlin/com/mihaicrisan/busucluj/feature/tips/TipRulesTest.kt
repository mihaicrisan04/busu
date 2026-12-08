package com.mihaicrisan.busucluj.feature.tips

import java.time.Duration
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TipRulesTest {
    private val now = Instant.parse("2026-12-07T10:00:00Z")
    private val session = TipSession(onboarded = true)

    private fun eligible(state: TipState, session: TipSession = this.session, at: Instant = now, debug: Boolean = false) =
        TipRules.eligible(state, session, at, debug)

    private fun TipState.linesOpened(count: Int) = (1..count).fold(this) { state, _ -> TipRules.lineOpened(state) }

    @Test
    fun aFreshInstallMayOnlySeeTheTipsWithoutAThreshold() {
        assertEquals(setOf(AppTip.POSITION_AGE, AppTip.DIRECTION, AppTip.LOCK_SCREEN), eligible(TipState()))
    }

    @Test
    fun theFavoriteTipWaitsForTwoLinesAndTheStationsTipForThree() {
        assertFalse(AppTip.FAVORITE in eligible(TipState().linesOpened(1)))
        assertTrue(AppTip.FAVORITE in eligible(TipState().linesOpened(2)))
        assertFalse(AppTip.STATIONS in eligible(TipState().linesOpened(2)))
        assertTrue(AppTip.STATIONS in eligible(TipState().linesOpened(3)))
    }

    @Test
    fun theWidgetTipWaitsForAStarredStation() {
        assertFalse(AppTip.WIDGET in eligible(TipRules.favoriteAdded(TipState(), station = false)))
        assertTrue(AppTip.WIDGET in eligible(TipRules.favoriteAdded(TipState(), station = true)))
    }

    @Test
    fun doingTheActionRetiresTheTip() {
        val lines = TipState().linesOpened(3)
        assertFalse(AppTip.STATIONS in eligible(TipRules.stationOpened(lines)))
        assertFalse(AppTip.FAVORITE in eligible(TipRules.favoriteAdded(lines, station = false)))
        assertFalse(AppTip.FAVORITE in eligible(TipRules.favoriteAdded(lines, station = true)))
    }

    @Test
    fun aTipClosedOnceNeverShowsAgain() {
        val closed = TipRules.closed(TipState(), AppTip.POSITION_AGE, now, tapped = true)
        assertFalse(AppTip.POSITION_AGE in eligible(closed, at = now + Duration.ofDays(30)))
        assertTrue(AppTip.LOCK_SCREEN in eligible(closed))
    }

    @Test
    fun oneTipAtATime() {
        assertEquals(emptySet<AppTip>(), eligible(TipState(), session.copy(showing = AppTip.WIDGET)))
    }

    @Test
    fun atMostOneTipAnHour() {
        val shown = TipRules.shown(TipState(), now)
        assertEquals(emptySet<AppTip>(), eligible(shown, at = now + Duration.ofMinutes(59)))
        assertTrue(AppTip.LOCK_SCREEN in eligible(shown, at = now + Duration.ofHours(1)))
    }

    @Test
    fun debugBuildsSkipTheHour() {
        val shown = TipRules.shown(TipState(), now)
        assertTrue(AppTip.LOCK_SCREEN in eligible(shown, at = now + Duration.ofMinutes(1), debug = true))
    }

    @Test
    fun noTipsInAQuietSessionOrBeforeOnboarding() {
        val ready = TipState().linesOpened(3)
        assertEquals(emptySet<AppTip>(), eligible(ready, session.copy(quiet = true)))
        assertEquals(emptySet<AppTip>(), eligible(ready, session.copy(onboarded = false)))
        assertEquals(emptySet<AppTip>(), eligible(ready, session.copy(quiet = true), debug = true))
    }

    @Test
    fun changingDirectionRetiresTheDirectionTip() {
        assertFalse(AppTip.DIRECTION in eligible(TipRules.directionChanged(TipState())))
    }

    @Test
    fun aLineWithASwapTeachesTheDirectionUntilAVisitOpensWithItDone() {
        val fresh = TipRules.lineVisitStarted(TipState(), session)
        assertEquals(AppTip.DIRECTION, TipRules.lineActionTip(hasSwap = true, fresh))
        val nextVisit = TipRules.lineVisitStarted(TipRules.directionChanged(TipState()), fresh)
        assertEquals(AppTip.FAVORITE, TipRules.lineActionTip(hasSwap = true, nextVisit))
    }

    @Test
    fun aLineWithoutASwapTeachesTheStar() {
        val fresh = TipRules.lineVisitStarted(TipState(), session)
        assertEquals(AppTip.FAVORITE, TipRules.lineActionTip(hasSwap = false, fresh))
    }

    @Test
    fun aTipUpForItsReadTimeOrTappedRetires() {
        val shown = TipRules.shown(TipState(), now)
        assertTrue(AppTip.POSITION_AGE in TipRules.closed(shown, AppTip.POSITION_AGE, now + TipRules.READ_TIME, tapped = false).retired)
        assertTrue(AppTip.POSITION_AGE in TipRules.closed(shown, AppTip.POSITION_AGE, now + Duration.ofMillis(300), tapped = true).retired)
    }

    @Test
    fun aGlimpsedTipShowsAgainAfterTheHour() {
        val shown = TipRules.shown(TipState(), now)
        val glimpsed = TipRules.closed(shown, AppTip.POSITION_AGE, now + Duration.ofMillis(1999), tapped = false)
        assertFalse(AppTip.POSITION_AGE in glimpsed.retired)
        assertFalse(AppTip.POSITION_AGE in eligible(glimpsed, at = now + Duration.ofMinutes(59)))
        assertTrue(AppTip.POSITION_AGE in eligible(glimpsed, at = now + Duration.ofHours(1)))
    }

    @Test
    fun favouritesFromBeforeTipsRetireTheirTipsAndUnlockTheWidgetTip() {
        val lines = TipRules.riderAlreadyHas(TipState().linesOpened(3), favoriteLines = true, favoriteStations = false)
        assertFalse(AppTip.FAVORITE in eligible(lines))
        assertTrue(AppTip.STATIONS in eligible(lines))
        val stations = TipRules.riderAlreadyHas(TipState().linesOpened(3), favoriteLines = false, favoriteStations = true)
        assertFalse(AppTip.STATIONS in eligible(stations))
        assertTrue(AppTip.FAVORITE in eligible(stations))
        assertTrue(AppTip.WIDGET in eligible(stations))
    }

    @Test
    fun favouritesFromBeforeTipsCountOnce() {
        val once = TipRules.riderAlreadyHas(TipState(), favoriteLines = true, favoriteStations = true)
        assertEquals(once, TipRules.riderAlreadyHas(once, favoriteLines = true, favoriteStations = true))
        assertEquals(1, once.stationsStarred)
        val starred = TipRules.favoriteAdded(TipRules.favoriteAdded(TipState(), station = true), station = true)
        assertEquals(2, TipRules.riderAlreadyHas(starred, favoriteLines = false, favoriteStations = true).stationsStarred)
        assertEquals(TipState(), TipRules.riderAlreadyHas(TipState(), favoriteLines = false, favoriteStations = false))
    }
}
