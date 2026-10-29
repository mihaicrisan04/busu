package com.mihaicrisan.busucluj.data

import com.mihaicrisan.busucluj.data.model.Departure
import com.mihaicrisan.busucluj.data.model.ServiceDay
import dev.convex.android.ClientException
import java.time.LocalDateTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The asleep status's "first bus at HH:MM". */
class FirstDepartureRecoveryTest {
    private val day = "actions:getDaySchedules"
    private val lateEvening = LocalDateTime.of(2026, 10, 28, 23, 30)
    private val morning = ServiceDay.current(lateEvening.toLocalDate().plusDays(1)).raw

    @Test
    fun `a failed lookup is asked again, and a full answer is kept for the morning`() = runTest {
        val backend = FakeBackend(backgroundScope)
        backend.ffi.action(day) { throw ClientException.ServerException("down") }
        assertNull(backend.repository.firstMorningDeparture(lateEvening))

        backend.ffi.action(day) { "[${scheduleJson("1", morning, listOf("05:20"))}]" }
        assertEquals(Departure(5, 20), backend.repository.firstMorningDeparture(lateEvening))

        backend.ffi.action(day) { throw ClientException.ServerException("down") }
        assertEquals(Departure(5, 20), backend.repository.firstMorningDeparture(lateEvening))
        assertEquals(2, backend.ffi.calls(day))
    }

    @Test
    fun `a guess from the cached lines is asked again`() = runTest {
        val backend = FakeBackend(backgroundScope)
        backend.scheduleDao.rows = listOf(localSchedule("1", morning, cachedAt = 0, departures = listOf("06:00")))
        backend.ffi.action(day) { throw ClientException.ServerException("down") }
        assertEquals(Departure(6, 0), backend.repository.firstMorningDeparture(lateEvening))

        backend.ffi.action(day) { "[${scheduleJson("2", morning, listOf("05:10"))}]" }
        assertEquals(Departure(5, 10), backend.repository.firstMorningDeparture(lateEvening))
    }
}
