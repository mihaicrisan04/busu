package com.mihaicrisan.busucluj.plus

import com.mihaicrisan.busucluj.live.LiveWatch
import org.junit.Assert.assertEquals
import org.junit.Test

class PlusLinkTest {
    @Test
    fun `every slide's page key opens that slide`() {
        PlusSlide.entries.forEach { assertEquals(it, PlusLink.of(from = null, page = it.key).slide) }
    }

    @Test
    fun `the slides run from your station to the app icons`() {
        assertEquals(
            listOf(PlusSlide.STATION, PlusSlide.WIDGETS, PlusSlide.LOCK_SCREEN, PlusSlide.LIVE, PlusSlide.ICONS),
            PlusSlide.entries,
        )
        assertEquals(listOf("station", "widgets", "lockscreen", "live", "icons"), PlusSlide.entries.map { it.key })
    }

    @Test
    fun `a link without a page, or with one this version doesn't know, opens on your station`() {
        assertEquals(PlusSlide.STATION, PlusLink.of(from = null, page = null).slide)
        assertEquals(PlusSlide.STATION, PlusLink.of(from = "widget", page = "stationWatch").slide)
        assertEquals(PlusSlide.STATION, PlusLink(PaywallTrigger.SETTINGS).slide)
    }

    @Test
    fun `a link says it came from a locked widget or the live notification, anything else is a deep link`() {
        assertEquals(PaywallTrigger.WIDGET, PlusLink.of(from = "widget", page = "widgets").trigger)
        assertEquals(PaywallTrigger.LIVE, PlusLink.of(from = "live", page = "live").trigger)
        assertEquals(PaywallTrigger.DEEP_LINK, PlusLink.of(from = null, page = null).trigger)
        assertEquals(PaywallTrigger.DEEP_LINK, PlusLink.of(from = "settings", page = null).trigger)
    }

    @Test
    fun `following a bus opens the lock screen slide, watching a station the live notification one`() {
        val bus = LiveWatch.Bus(stopId = 1, stopName = "Piața Mihai Viteazu", vehicleId = "v", line = "25", routeType = 3, headsign = "Snagov Nord")
        assertEquals(PlusLink(PaywallTrigger.LIVE, PlusSlide.LOCK_SCREEN), PlusLink.live(bus))
        assertEquals(PlusLink(PaywallTrigger.LIVE, PlusSlide.LIVE), PlusLink.live(LiveWatch.Station(stopId = 1, stopName = "Piața Mihai Viteazu")))
    }
}
