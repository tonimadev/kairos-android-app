package digital.tonima.core.utils

import digital.tonima.core.viewmodel.uimodel.EventUiModel
import digital.tonima.kairos.core.model.Event
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * Resolves the calendar date of an event, using UTC for all-day events (which Android
 * CalendarContract stores at 00:00:00Z) and [localZone] for timed events.
 */
fun eventLocalDate(
    startTime: Long,
    isAllDay: Boolean,
    localZone: ZoneId = ZoneId.systemDefault(),
): LocalDate {
    val zone = if (isAllDay) ZoneOffset.UTC else localZone
    return Instant.ofEpochMilli(startTime).atZone(zone).toLocalDate()
}

fun Event.localDate(localZone: ZoneId = ZoneId.systemDefault()): LocalDate =
    eventLocalDate(startTime, isAllDay, localZone)

fun EventUiModel.localDate(localZone: ZoneId = ZoneId.systemDefault()): LocalDate =
    eventLocalDate(startTime, isAllDay, localZone)
