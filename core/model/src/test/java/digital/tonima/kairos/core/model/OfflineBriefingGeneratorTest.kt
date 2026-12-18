package digital.tonima.kairos.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineBriefingGeneratorTest {
    private val strings =
        OfflineBriefingStrings(
            noEvents = "Free day!",
            summaryFormat = "%d events (%d min).",
            firstEventFormat = "First: %s at %s.",
            conflictsFormat = "%d conflicts.",
            backToBackFormat = "%d back-to-back.",
            allDayFormat = "%d all-day.",
        )

    @Test
    fun `empty schedule returns noEvents message`() {
        assertEquals("Free day!", OfflineBriefingGenerator.build(emptyList(), strings) { "09:00" })
    }

    @Test
    fun `detects conflicts, back-to-back meetings, and all-day events`() {
        val base = 1_000_000_000L
        val events =
            listOf(
                Event(id = 1L, title = "Standup", startTime = base, endTime = base + 30 * 60_000L),
                Event(id = 2L, title = "Review", startTime = base + 15 * 60_000L, endTime = base + 60 * 60_000L),
                Event(id = 3L, title = "1:1", startTime = base + 62 * 60_000L, endTime = base + 92 * 60_000L),
                Event(id = 4L, title = "Holiday", startTime = base, isAllDay = true),
            )

        val text = OfflineBriefingGenerator.build(events, strings) { "09:00" }

        assertTrue(text.contains("3 events (105 min)."))
        assertTrue(text.contains("First: Standup at 09:00."))
        assertTrue(text.contains("1 all-day."))
        assertTrue(text.contains("1 conflicts."))
        assertTrue(text.contains("1 back-to-back."))
    }
}
