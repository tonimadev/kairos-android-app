package digital.tonima.core.data.repository

import com.google.common.collect.ImmutableList
import digital.tonima.kairos.core.model.DeviceCalendar
import digital.tonima.kairos.core.model.Event

interface CalendarRepository {
    suspend fun getAvailableCalendars(): ImmutableList<DeviceCalendar>

    suspend fun getEventsForMonth(
        yearMonth: Long,
        allowedCalendarIds: ImmutableList<Long> = ImmutableList.of(),
    ): ImmutableList<Event>

    suspend fun getNextUpcomingEvent(allowedCalendarIds: ImmutableList<Long> = ImmutableList.of()): Event?

    suspend fun isRecurring(eventId: Long): Boolean

    suspend fun insertEvent(
        calendarId: Long,
        title: String,
        description: String? = null,
        location: String? = null,
        startTime: Long,
        endTime: Long,
        isAllDay: Boolean = false,
        rrule: String? = null,
    ): Long?

    /** Deletes all events in the given local calendar and returns the number of deleted rows. */
    suspend fun deleteEventsForCalendar(calendarId: Long): Int

    /** Moves a single (non-recurring) event. Returns false when nothing was updated. */
    suspend fun rescheduleEvent(
        eventId: Long,
        startTime: Long,
        endTime: Long,
    ): Boolean

    suspend fun createLocalCalendar(
        name: String,
        color: Int,
    ): Long?

    suspend fun updateCalendar(
        calendarId: Long,
        name: String,
        color: Int,
    ): Boolean

    suspend fun deleteCalendar(calendarId: Long): Boolean
}
