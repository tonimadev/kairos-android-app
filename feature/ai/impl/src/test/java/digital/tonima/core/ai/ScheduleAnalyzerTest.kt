package digital.tonima.core.ai

import digital.tonima.kairos.core.model.Event
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class ScheduleAnalyzerTest {
    private val zone = ZoneOffset.UTC
    private val day = LocalDate.of(2026, 5, 10)

    private fun utc(
        hour: Int,
        minute: Int = 0,
    ): Long = day.atTime(hour, minute).atZone(zone).toInstant().toEpochMilli()

    @Test
    fun `merges overlapping busy intervals, detects conflicts, and aggregates categories`() {
        val e1 =
            Event(
                id = 1L,
                title = "Standup",
                startTime = utc(9, 0),
                endTime = utc(10, 0),
                category = "Work",
            )
        val e2 =
            Event(
                id = 2L,
                title = "Design Sync",
                startTime = utc(9, 30),
                endTime = utc(11, 0),
                category = "Work",
            )
        val e3 =
            Event(
                id = 3L,
                title = "Gym",
                startTime = utc(14, 0),
                endTime = utc(15, 0),
                category = "Health",
            )
        val holiday = Event(id = 4L, title = "Holiday", startTime = utc(0, 0), isAllDay = true)

        val analysis = ScheduleAnalyzer.analyze(listOf(e1, e2, e3, holiday), day, daysInclusive = 1, zone = zone)

        assertEquals(4, analysis.eventCount)
        assertEquals(1, analysis.allDayCount)
        // 09:00-11:00 (120m merged) + 14:00-15:00 (60m) = 180m
        assertEquals(180L, analysis.busyMinutes)
        assertEquals(1, analysis.conflicts.size)
        assertEquals(e1.id to e2.id, analysis.conflicts.single().let { it.first.id to it.second.id })
        assertEquals(150L, analysis.minutesByCategory["Work"])
        assertEquals(60L, analysis.minutesByCategory["Health"])
        // Free windows in 08:00..20:00: 08:00-09:00, 11:00-14:00, 15:00-20:00
        assertEquals(3, analysis.freeWindows.size)
        assertTrue(analysis.freeWindows.first().first == utc(8, 0))
    }

    @Test
    fun `daysFor maps day, week, and month timeframes`() {
        assertEquals(1, ScheduleAnalyzer.daysFor("day"))
        assertEquals(1, ScheduleAnalyzer.daysFor("TODAY"))
        assertEquals(30, ScheduleAnalyzer.daysFor("month"))
        assertEquals(7, ScheduleAnalyzer.daysFor("week"))
        assertEquals(7, ScheduleAnalyzer.daysFor("other"))
    }
}
