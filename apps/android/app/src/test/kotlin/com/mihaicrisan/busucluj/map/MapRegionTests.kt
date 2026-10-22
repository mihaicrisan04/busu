package com.mihaicrisan.busucluj.map

import com.mihaicrisan.busucluj.data.model.Coordinate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MapRegionTests {

    @Test
    fun `cluj box accepts the city and rejects other cities`() {
        assertTrue(isInCluj(ClujCenter))
        assertTrue(isInCluj(Coordinate(46.83, 23.74)))
        assertFalse(isInCluj(Coordinate(44.4268, 26.1025))) // Bucharest
        assertFalse(isInCluj(Coordinate(46.7712, 23.51))) // just west of the box
    }

    @Test
    fun `fit region centres on the shape and leaves breathing room`() {
        val shape = listOf(
            Coordinate(46.75, 23.55),
            Coordinate(46.79, 23.65),
        )
        val region = requireNotNull(fitRegion(shape))

        assertEquals(46.77, region.center.latitude, 1e-9)
        assertEquals(23.60, region.center.longitude, 1e-9)
        // 1.3x the extent plus the fixed 0.005 margin
        assertEquals(0.04 * 1.3 + 0.005, region.latitudeSpan, 1e-9)
        assertEquals(0.10 * 1.3 + 0.005, region.longitudeSpan, 1e-9)
    }

    @Test
    fun `fit region under a sheet widens the span and drops the centre south`() {
        val shape = listOf(Coordinate(46.75, 23.55), Coordinate(46.79, 23.65))
        val region = requireNotNull(fitRegion(shape, sheetCoverage = 0.5))

        val span = (0.04 * 1.3 + 0.005) / 0.5
        assertEquals(span, region.latitudeSpan, 1e-9)
        assertEquals(46.77 - span * 0.25, region.center.latitude, 1e-9)
        assertEquals(0.10 * 1.3 + 0.005, region.longitudeSpan, 1e-9)
        // the whole shape sits in the strip the sheet leaves visible
        val visibleTop = region.center.latitude + span / 2
        val visibleBottom = visibleTop - span * 0.5
        assertTrue(visibleTop >= 46.79)
        assertTrue(visibleBottom <= 46.75)
    }

    @Test
    fun `fit region of nothing is nothing`() {
        assertNull(fitRegion(emptyList()))
    }

    @Test
    fun `region between corners keeps spans positive whichever way round they come`() {
        val region = regionBetween(Coordinate(46.79, 23.55), Coordinate(46.75, 23.65))

        assertEquals(46.77, region.center.latitude, 1e-9)
        assertEquals(23.60, region.center.longitude, 1e-9)
        assertEquals(0.04, region.latitudeSpan, 1e-9)
        assertEquals(0.10, region.longitudeSpan, 1e-9)
    }

    @Test
    fun `nearest index finds the vertex a bus sits on`() {
        val line = listOf(
            Coordinate(46.75, 23.55),
            Coordinate(46.76, 23.57),
            Coordinate(46.77, 23.59),
            Coordinate(46.78, 23.61),
        )

        assertEquals(2, nearestIndex(line, Coordinate(46.7701, 23.5902)))
        assertEquals(0, nearestIndex(line, Coordinate(46.70, 23.50)))
        assertNull(nearestIndex(emptyList(), ClujCenter))
    }

    @Test
    fun `lerp walks straight from one coordinate to the other`() {
        val from = Coordinate(46.75, 23.55)
        val to = Coordinate(46.79, 23.65)

        assertEquals(from, lerp(from, to, 0f))
        assertEquals(to, lerp(from, to, 1f))
        val half = lerp(from, to, 0.5f)
        assertEquals(46.77, half.latitude, 1e-9)
        assertEquals(23.60, half.longitude, 1e-9)
    }

    @Test
    fun `mercator y grows southward and is symmetric about the equator`() {
        assertEquals(0.5, mercatorY(0.0), 1e-12)
        assertTrue(mercatorY(46.77) < 0.5)
        assertEquals(1.0, mercatorY(46.77) + mercatorY(-46.77), 1e-12)
    }
}
