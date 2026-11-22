package com.mihaicrisan.busucluj.design

import org.junit.Assert.assertEquals
import org.junit.Test

class TransitShadeTest {
    @Test
    fun `night lines are deepest whatever they run on`() {
        assertEquals(TransitShade.DEEP, TransitShade.forLine(TransitMode.TROLLEYBUS, "25N"))
        assertEquals(TransitShade.DEEP, TransitShade.forLine(TransitMode.BUS, "54N"))
    }

    @Test
    fun `trams are a step lighter, buses and trolleybuses share the softest`() {
        assertEquals(TransitShade.MID, TransitShade.forLine(TransitMode.TRAM, "101"))
        assertEquals(TransitShade.SOFT, TransitShade.forLine(TransitMode.TROLLEYBUS, "25"))
        assertEquals(TransitShade.SOFT, TransitShade.forLine(TransitMode.BUS, "24B"))
        assertEquals(TransitShade.SOFT, TransitShade.forLine(TransitMode.BUS, "M26"))
    }
}
