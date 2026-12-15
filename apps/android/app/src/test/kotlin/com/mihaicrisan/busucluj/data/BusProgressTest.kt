package com.mihaicrisan.busucluj.data

import com.mihaicrisan.busucluj.data.convex.dto.PlainStopWithTime
import com.mihaicrisan.busucluj.data.model.BusProgress
import com.mihaicrisan.busucluj.data.model.BusProgress.At
import com.mihaicrisan.busucluj.data.model.BusProgress.Between
import com.mihaicrisan.busucluj.data.model.Coordinate
import com.mihaicrisan.busucluj.data.model.busProgress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Which stops a live bus has left behind, on a straight north-bound line with a stop every ~445 m. Twin of iOS `BusProgressTests`. */
class BusProgressTest {
    private val stops = (0 until 4).map { stop(it, 46.77 + it * 0.004, 23.59) }

    private fun stop(index: Int, latitude: Double, longitude: Double) = PlainStopWithTime(
        id = "s$index",
        stopId = index,
        stopName = "Stop $index",
        stopLat = latitude,
        stopLon = longitude,
        sequence = index,
    )

    private fun progress(latitude: Double, longitude: Double = 23.59, after: BusProgress? = null) =
        stops.busProgress(Coordinate(latitude, longitude), previous = after)

    @Test
    fun `standing at a stop`() {
        assertEquals(At(1), progress(46.774))
        assertEquals(At(1), progress(46.7742, 23.5902))
    }

    @Test
    fun `between two stops`() {
        assertEquals(Between(1), progress(46.7755))
        assertEquals(Between(0), progress(46.7725, 23.5905))
    }

    @Test
    fun `beyond the ends`() {
        assertEquals(At(0), progress(46.76))
        assertEquals(At(3), progress(46.80))
    }

    @Test
    fun `passed count`() {
        assertEquals(2, At(2).passedCount)
        assertEquals(3, Between(2).passedCount)
    }

    @Test
    fun `no stops`() {
        assertNull(emptyList<PlainStopWithTime>().busProgress(Coordinate(46.77, 23.59)))
    }

    /** ~55 m past stop 1: outside its 40 m, inside the 60 m it takes to leave. */
    @Test
    fun `stays at a stop until clearly away`() {
        assertEquals(Between(1), progress(46.7745))
        assertEquals(At(1), progress(46.7745, after = At(1)))
        assertEquals(Between(1), progress(46.7747, after = At(1)))
    }

    @Test
    fun `a stop it left does not take it back`() {
        assertEquals(Between(1), progress(46.7742, after = Between(1)))
        assertEquals(Between(1), progress(46.7738, after = Between(1)))
    }

    @Test
    fun `a position far behind moves it back`() {
        assertEquals(Between(0), progress(46.771, after = Between(2)))
    }

    /** Out along a street and back along it: the legs 0→1 and 2→3 overlap. */
    @Test
    fun `on a street taken both ways it keeps its direction`() {
        val there = listOf(46.770 to 23.59, 46.774 to 23.59, 46.774 to 23.5905, 46.770 to 23.5905)
        val loop = there.mapIndexed { index, (lat, lon) -> stop(index, lat, lon) }
        // nearer the way out than the way back, by a few metres
        val bus = Coordinate(46.772, 23.5902)
        assertEquals(Between(0), loop.busProgress(bus))
        assertEquals(Between(2), loop.busProgress(bus, previous = Between(2)))
        assertEquals(Between(0), loop.busProgress(bus, previous = Between(0)))
        // on its way out, read a few metres nearer the way back
        val drifted = Coordinate(46.772, 23.5903)
        assertEquals(Between(2), loop.busProgress(drifted))
        assertEquals(Between(0), loop.busProgress(drifted, previous = Between(0)))
    }

    /** Stops 1 and 2 only ~55 m apart: at stop 2 the bus is still within stop 1's hold. */
    @Test
    fun `leaves a stop for the next one standing close`() {
        val close = listOf(46.770, 46.774, 46.7745, 46.778).mapIndexed { index, lat -> stop(index, lat, 23.59) }
        assertEquals(At(2), close.busProgress(Coordinate(46.7745, 23.59), previous = At(1)))
    }

    @Test
    fun `a settled answer stays the same`() {
        for (step in 0..46) {
            val latitude = 46.769 + step * 0.0003
            var previous: BusProgress? = null
            repeat(2) { previous = progress(latitude, after = previous) }
            assertEquals("at $latitude", previous, progress(latitude, after = previous))
        }
    }
}
