package com.mihaicrisan.busucluj.feature.status

import com.mihaicrisan.busucluj.data.LiveStatus
import com.mihaicrisan.busucluj.data.LiveStatusState
import com.mihaicrisan.busucluj.live.LiveWatch
import org.junit.Assert.assertEquals
import org.junit.Test

/** Which pill the map's status slot shows. */
class MapStatusSlotTest {
    @Test
    fun aStationJustOnTheLockScreenGoesBeforeEveryOtherPill() {
        val station = LiveWatch.Station(42, "Memorandumului Nord")
        val offline = LiveStatusState(LiveStatus.OFFLINE)
        assertEquals(SlotContent.LockScreen(station), slotContent(station, announcing = true, state = offline))
        assertEquals(SlotContent.VinereaVerde, slotContent(null, announcing = true, state = offline))
        assertEquals(SlotContent.Live(offline), slotContent(null, announcing = false, state = offline))
        assertEquals(SlotContent.Empty, slotContent(null, announcing = false, state = LiveStatusState()))
    }
}
