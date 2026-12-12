package com.mihaicrisan.busucluj.data

import com.mihaicrisan.busucluj.data.convex.dto.PlainStop
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** A station's "Open in Google Maps" pins its coordinates, and hides until it has them. */
class GoogleMapsLinkTest {
    @Test
    fun pinsTheStopsCoordinates() {
        val stop = PlainStop(id = "", stopId = 7, stopName = "Memorandumului", stopLat = 46.770439, stopLon = 23.591423)
        assertEquals("https://www.google.com/maps/search/?api=1&query=46.770439,23.591423", stop.googleMapsUrl)
    }

    @Test
    fun noLinkForAnUnlocatedStop() {
        assertNull(PlainStop.unlocated(7, "Memorandumului").googleMapsUrl)
    }
}
