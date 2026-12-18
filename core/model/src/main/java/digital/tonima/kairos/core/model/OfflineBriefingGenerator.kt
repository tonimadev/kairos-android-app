package digital.tonima.kairos.core.model

data class OfflineBriefingStrings(
    val noEvents: String,
    val summaryFormat: String,
    val firstEventFormat: String,
    val conflictsFormat: String,
    val backToBackFormat: String,
    val allDayFormat: String,
)

object OfflineBriefingGenerator {
    private const val BACK_TO_BACK_GAP_MS = 5 * 60_000L
    private const val MILLIS_PER_MINUTE = 60_000L
    private const val DEFAULT_TIMED_MINUTES = 30

    fun build(
        events: List<Event>,
        strings: OfflineBriefingStrings,
        formatTime: (Long) -> String,
    ): String {
        if (events.isEmpty()) return strings.noEvents

        val timed = events.filter { !it.isAllDay }.sortedBy { it.startTime }
        val allDayCount = events.count { it.isAllDay }
        val totalMinutes =
            timed.sumOf { event ->
                val duration =
                    if (event.endTime > event.startTime) {
                        ((event.endTime - event.startTime) / MILLIS_PER_MINUTE).toInt()
                    } else {
                        DEFAULT_TIMED_MINUTES
                    }
                duration
            }

        var conflicts = 0
        var backToBack = 0
        for (i in 0 until timed.size - 1) {
            val current = timed[i]
            val next = timed[i + 1]
            val currentEnd =
                if (current.endTime > current.startTime) {
                    current.endTime
                } else {
                    current.startTime + DEFAULT_TIMED_MINUTES * MILLIS_PER_MINUTE
                }
            when {
                next.startTime < currentEnd -> conflicts++
                next.startTime - currentEnd <= BACK_TO_BACK_GAP_MS -> backToBack++
            }
        }

        val parts = mutableListOf<String>()
        parts.add(String.format(strings.summaryFormat, timed.size, totalMinutes))
        timed.firstOrNull()?.let { first ->
            parts.add(String.format(strings.firstEventFormat, first.title, formatTime(first.startTime)))
        }
        if (allDayCount > 0) {
            parts.add(String.format(strings.allDayFormat, allDayCount))
        }
        if (conflicts > 0) {
            parts.add(String.format(strings.conflictsFormat, conflicts))
        }
        if (backToBack > 0) {
            parts.add(String.format(strings.backToBackFormat, backToBack))
        }
        return parts.joinToString(" ")
    }
}
