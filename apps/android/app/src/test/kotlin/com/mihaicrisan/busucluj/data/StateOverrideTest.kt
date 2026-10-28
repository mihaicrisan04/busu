package com.mihaicrisan.busucluj.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StateOverrideTest {
    @Test
    fun `no override touches nothing`() {
        val none = StateOverride()
        assertNull(none.forcedStatus)
        assertFalse(none.holdsArrivals || none.hidesArrivals || none.hidesVehicles || none.withholdsLines)
    }

    @Test
    fun `hold loading forces the loading pill`() {
        val hold = StateOverride(holdLoading = true)
        assertEquals(LiveStatus.LOADING, hold.forcedStatus)
        assertTrue(hold.holdsArrivals && hold.hidesVehicles && hold.withholdsLines)
    }

    @Test
    fun `forced status wins over hold loading`() {
        assertEquals(LiveStatus.ASLEEP, StateOverride(LiveStatus.ASLEEP, holdLoading = true).forcedStatus)
    }

    @Test
    fun `offline empties arrivals and lines`() {
        val offline = StateOverride(LiveStatus.OFFLINE)
        assertTrue(offline.hidesArrivals && offline.withholdsLines)
        assertFalse(offline.holdsArrivals)
    }

    @Test
    fun `night keeps the lines`() {
        val night = StateOverride(LiveStatus.ASLEEP)
        assertTrue(night.hidesArrivals && night.hidesVehicles)
        assertFalse(night.withholdsLines)
    }

    @Test
    fun `force empty leaves live status alone`() {
        val empty = StateOverride(forceEmpty = true)
        assertTrue(empty.hidesArrivals)
        assertNull(empty.forcedStatus)
        assertFalse(empty.hidesVehicles)
    }
}
