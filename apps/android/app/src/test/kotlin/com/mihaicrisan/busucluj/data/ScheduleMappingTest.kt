package com.mihaicrisan.busucluj.data

import com.mihaicrisan.busucluj.data.convex.dto.PlainSchedule
import com.mihaicrisan.busucluj.data.local.toDto
import com.mihaicrisan.busucluj.data.local.toLocal
import com.mihaicrisan.busucluj.data.model.ServiceDay
import com.mihaicrisan.busucluj.data.model.toDepartures
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class ScheduleMappingTest {
    private val row = PlainSchedule(
        id = "jh7abc",
        routeShortName = "25",
        serviceDay = "lv",
        routeLongName = "Bucium - Gara",
        serviceName = "Luni-Vineri",
        serviceStart = "01.09.2025",
        inStopName = "Bucium",
        outStopName = "Gara",
        inDepartures = listOf("06:10", "05:40"),
        outDepartures = listOf("07:00"),
    )

    @Test
    fun `round trip through the cache preserves every field but the document id`() {
        val restored = row.toLocal(cachedAt = 1_700_000_000_000L).toDto()
        assertEquals(row.copy(id = "25_lv"), restored)
    }

    @Test
    fun `departures are parsed and sorted`() {
        assertEquals(listOf(340, 370), row.inDepartures.toDepartures().map { it.minutesOfDay })
        assertEquals("05:40", row.inDepartures.toDepartures().first().text)
    }

    @Test
    fun `malformed departures are dropped`() {
        assertEquals(1, listOf("06:10", "oops", "7").toDepartures().size)
    }

    @Test
    fun `scrambled cached cells keep only the leading minute digits`() {
        assertEquals(listOf("15:52"), listOf("15:5200").toDepartures().map { it.text })
    }

    @Test
    fun `out of range hours and minutes are dropped`() {
        assertEquals(emptyList<String>(), listOf("25:00", "12:60", "-1:10").toDepartures().map { it.text })
    }

    @Test
    fun `direction 1 reads the out column and falls back when it is empty`() {
        assertEquals(listOf("07:00"), row.departures(1).map { it.text })
        assertEquals(
            listOf("05:40", "06:10"),
            row.copy(outDepartures = emptyList()).departures(1).map { it.text },
        )
    }

    @Test
    fun `service day maps the weekend`() {
        assertEquals(ServiceDay.SUNDAY, ServiceDay.current(LocalDate.of(2026, 8, 2)))
        assertEquals(ServiceDay.SATURDAY, ServiceDay.current(LocalDate.of(2026, 8, 1)))
        assertEquals(ServiceDay.WEEKDAY, ServiceDay.current(LocalDate.of(2026, 7, 31)))
    }
}
