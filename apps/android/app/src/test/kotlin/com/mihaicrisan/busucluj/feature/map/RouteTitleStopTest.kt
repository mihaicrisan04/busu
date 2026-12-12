package com.mihaicrisan.busucluj.feature.map

import com.mihaicrisan.busucluj.feature.map.sheet.routeTitleStop
import org.junit.Assert.assertEquals
import org.junit.Test

/** Stop names as the route title shows them. */
class RouteTitleStopTest {
    @Test
    fun cleansTheName() {
        mapOf(
            "Florești Cetate Plecare" to "Florești Cetate",
            "VIVO Sosire" to "VIVO",
            "M-Complex Baciu Sos" to "M\u2011Complex Baciu",
            "M-Biserica Vâlcele Sos." to "M\u2011Biserica Vâlcele",
            "DEPOU_Tram" to "DEPOU Tram",
            "N. Balcescu  S" to "N. Balcescu S",
            "P-ța M. Viteazul Sud" to "P\u2011ța M. Viteazul Sud",
            "M-Floresti Cetate Pl." to "M\u2011Floresti Cetate",
            "M-Biserica Mera Pl" to "M\u2011Biserica Mera",
            "VIVO Sosire " to "VIVO",
        ).forEach { (raw, shown) -> assertEquals(raw, shown, routeTitleStop(raw)) }
    }

    @Test
    fun leavesOtherNamesAlone() {
        listOf("Disp. Bucium", "Guhring N", "M - Savadisla01", "Sosire Est", "Floresti-Cetate", "Florești-Cetate")
            .forEach { assertEquals(it, routeTitleStop(it)) }
    }
}
