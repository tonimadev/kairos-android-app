package digital.tonima.core.ai

import digital.tonima.core.utils.localDate
import digital.tonima.kairos.core.model.Event
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** Result of [ScheduleAnalyzer.analyze]; every value is derived from the calendar, never guessed. */
data class ScheduleAnalysis(
    val eventCount: Int,
    val allDayCount: Int,
    val busyMinutes: Long,
    val conflicts: List<Pair<Event, Event>>,
    val freeWindows: List<LongRange>,
    val minutesByCategory: Map<String, Long>,
)

/**
 * Pure calendar maths behind the `analyze_schedule` tool: how much time is booked, which events
 * overlap and where the free windows are, so the model answers from real data.
 */
object ScheduleAnalyzer {
    private const val MILLIS_PER_MINUTE = 60_000L
    private const val DEFAULT_MIN_GAP_MINUTES = 30L
    private const val DAY_START_HOUR = 8
    private const val DAY_END_HOUR = 20
    const val UNCATEGORIZED = "uncategorized"

    fun analyze(
        events: List<Event>,
        fromDate: LocalDate,
        daysInclusive: Int,
        zone: ZoneId = ZoneId.systemDefault(),
        minGapMinutes: Long = DEFAULT_MIN_GAP_MINUTES,
    ): ScheduleAnalysis {
        val lastDate = fromDate.plusDays((daysInclusive - 1).toLong())
        val inRange =
            events
                .filter { it.localDate(zone) in fromDate..lastDate }
                .distinctBy { it.id to it.startTime }
        val timed = inRange.filter { !it.isAllDay && it.endTime > it.startTime }.sortedBy { it.startTime }

        val conflicts =
            buildList {
                for (i in timed.indices) {
                    for (j in i + 1 until timed.size) {
                        if (timed[j].startTime >= timed[i].endTime) break
                        add(timed[i] to timed[j])
                    }
                }
            }

        return ScheduleAnalysis(
            eventCount = inRange.size,
            allDayCount = inRange.count { it.isAllDay },
            busyMinutes = mergedBusyMillis(timed) / MILLIS_PER_MINUTE,
            conflicts = conflicts,
            freeWindows = freeWindows(timed, fromDate, lastDate, zone, minGapMinutes),
            minutesByCategory =
                timed
                    .groupBy { it.category?.takeIf { c -> c.isNotBlank() } ?: UNCATEGORIZED }
                    .mapValues { (_, list) -> list.sumOf { it.endTime - it.startTime } / MILLIS_PER_MINUTE },
        )
    }

    private fun mergedBusyMillis(sortedTimed: List<Event>): Long {
        var total = 0L
        var currentEnd = Long.MIN_VALUE
        for (event in sortedTimed) {
            val start = maxOf(event.startTime, currentEnd)
            if (event.endTime > start) total += event.endTime - start
            currentEnd = maxOf(currentEnd, event.endTime)
        }
        return total
    }

    private fun freeWindows(
        sortedTimed: List<Event>,
        from: LocalDate,
        to: LocalDate,
        zone: ZoneId,
        minGapMinutes: Long,
    ): List<LongRange> {
        val windows = mutableListOf<LongRange>()
        var day = from
        while (!day.isAfter(to)) {
            val dayStart = day.atTime(LocalTime.of(DAY_START_HOUR, 0)).atZone(zone).toInstant().toEpochMilli()
            val dayEnd = day.atTime(LocalTime.of(DAY_END_HOUR, 0)).atZone(zone).toInstant().toEpochMilli()
            var cursor = dayStart
            sortedTimed
                .filter { it.endTime > dayStart && it.startTime < dayEnd }
                .forEach { event ->
                    if (event.startTime - cursor >= minGapMinutes * MILLIS_PER_MINUTE) {
                        windows += cursor until event.startTime
                    }
                    cursor = maxOf(cursor, event.endTime)
                }
            if (dayEnd - cursor >= minGapMinutes * MILLIS_PER_MINUTE) windows += cursor until dayEnd
            day = day.plusDays(1)
        }
        return windows
    }

    /** `day`, `week` and `month` as the tool describes them; anything else counts as a week. */
    fun daysFor(timeframe: String): Int =
        when (timeframe.trim().lowercase()) {
            "day", "today" -> 1
            "month" -> 30
            else -> 7
        }

    fun formatInstant(
        epochMillis: Long,
        zone: ZoneId = ZoneId.systemDefault(),
    ): String = Instant.ofEpochMilli(epochMillis).atZone(zone).toLocalDateTime().toString()
}
