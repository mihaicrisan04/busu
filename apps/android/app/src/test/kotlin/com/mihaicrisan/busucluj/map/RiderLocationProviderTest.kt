package com.mihaicrisan.busucluj.map

import com.mapbox.geojson.Point
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RiderLocationProviderTest {
    private val phone = FakePhoneLocation()
    private val dot = FakeDot()
    private val provider = RiderLocationProvider(phone)
    private val home = Point.fromLngLat(23.6236, 46.7712)
    private val away = Point.fromLngLat(23.6300, 46.7750)

    @Test
    fun `the phone isn't asked until location is allowed, then at once`() {
        provider.registerLocationConsumer(dot)
        assertTrue(phone.listeners.isEmpty())

        provider.isAllowed = true
        phone.fix(home)
        assertEquals(listOf(home), dot.places)

        provider.isAllowed = false
        assertTrue(phone.listeners.isEmpty())
    }

    @Test
    fun `allowed before the map is ready, it starts with the map`() {
        provider.isAllowed = true
        provider.registerLocationConsumer(dot)
        phone.fix(home)
        assertEquals(listOf(home), dot.places)
    }

    @Test
    fun `location allowed again listens once`() {
        provider.registerLocationConsumer(dot)
        repeat(3) { provider.isAllowed = true }
        assertEquals(1, phone.listeners.size)
    }

    @Test
    fun `under a cover the dot rests, then jumps to the latest place`() {
        provider.isAllowed = true
        provider.registerLocationConsumer(dot)
        phone.fix(home)
        phone.turn(10.0)

        provider.isMapCovered = true
        phone.fix(Point.fromLngLat(23.6250, 46.7720))
        phone.fix(away)
        phone.turn(50.0)
        phone.turn(90.0)
        phone.accuracy(5.0)
        assertEquals(listOf(home), dot.places)
        assertEquals(listOf(10.0), dot.bearings)
        assertTrue(dot.accuracies.isEmpty())

        provider.isMapCovered = false
        assertEquals(listOf(home, away), dot.places)
        assertEquals(listOf(false, true), dot.jumped)
        assertEquals(listOf(10.0, 90.0), dot.bearings)
    }

    @Test
    fun `location allowed under a cover shows the dot as it lifts`() {
        provider.isMapCovered = true
        provider.registerLocationConsumer(dot)
        provider.isAllowed = true
        phone.fix(home)
        assertTrue(dot.places.isEmpty())

        provider.isMapCovered = false
        assertEquals(listOf(home), dot.places)
    }

    @Test
    fun `a cover lifting twice doesn't bring back an old place`() {
        provider.isAllowed = true
        provider.registerLocationConsumer(dot)
        provider.isMapCovered = true
        phone.fix(home)
        provider.isMapCovered = false
        phone.fix(away)
        provider.isMapCovered = true
        provider.isMapCovered = false
        assertEquals(listOf(home, away), dot.places)
    }

    @Test
    fun `the map stopping lets go of the phone, and starting again picks it up`() {
        provider.isAllowed = true
        provider.registerLocationConsumer(dot)
        provider.unRegisterLocationConsumer(dot)
        assertTrue(phone.listeners.isEmpty())

        provider.registerLocationConsumer(dot)
        phone.fix(home)
        assertEquals(listOf(home), dot.places)
    }

    @Test
    fun `a broken compass reading never reaches the map`() {
        provider.isAllowed = true
        provider.registerLocationConsumer(dot)
        phone.turn(Double.NaN)
        phone.turn(10.0)
        provider.isMapCovered = true
        phone.turn(Double.NaN)
        provider.isMapCovered = false
        phone.turn(20.0)
        assertEquals(listOf(10.0, 20.0), dot.bearings)
    }
}
