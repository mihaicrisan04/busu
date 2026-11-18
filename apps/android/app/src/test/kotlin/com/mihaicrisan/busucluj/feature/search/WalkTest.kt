package com.mihaicrisan.busucluj.feature.search

import com.mihaicrisan.busucluj.data.model.Coordinate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A station on foot: the same rules as iOS `Walk`. */
class WalkTest {
    @Test
    fun minutesRoundUpAtEightyMetresAMinute() {
        assertEquals(2, Walk(81.0).minutes)
        assertEquals(2, Walk(160.0).minutes)
        assertEquals(3, Walk(220.0).minutes)
    }

    @Test
    fun aStationRightHereIsStillAMinute() {
        assertEquals(1, Walk(0.0).minutes)
        assertEquals(1, Walk(12.0).minutes)
    }

    @Test
    fun underAKilometreIsAWalkToTheNearestTenMetres() {
        assertTrue(Walk(999.0).isWalk)
        assertEquals(220, Walk(216.0).roundedMeters)
        assertEquals(140, Walk(144.9).roundedMeters)
    }

    @Test
    fun aKilometreAndMoreIsADistance() {
        assertFalse(Walk(1_000.0).isWalk)
        assertFalse(Walk(1_240.0).isWalk)
    }

    @Test
    fun measuresTheGroundBetweenTwoPoints() {
        // a thousandth of a degree of latitude is about 111 m anywhere
        val meters = Walk.between(Coordinate(46.770, 23.590), Coordinate(46.771, 23.590)).meters
        assertEquals(111.2, meters, 0.5)
        // east-west a degree shrinks with the latitude: in Cluj it's about 76 km
        val across = Walk.between(Coordinate(46.770, 23.590), Coordinate(46.770, 23.596)).meters
        assertEquals(457.0, across, 1.0)
    }
}
