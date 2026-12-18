package digital.tonima.core.utils

import digital.tonima.kairos.core.model.Event
import logcat.LogPriority
import logcat.logcat
import java.text.ParseException
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

data class IcsParsedEvent(
    val event: Event,
    val description: String? = null,
    val rrule: String? = null,
    val uid: String? = null,
)

object IcsParser {
    fun parseIcs(content: String): List<Event> = parseIcsWithMetadata(content).map { it.event }

    fun parseIcsWithMetadata(content: String): List<IcsParsedEvent> {
        val events = mutableListOf<IcsParsedEvent>()
        // unfold lines (ICS can wrap lines with CRLF + space)
        val unfoldedContent = content.replace(Regex("\\r?\\n[ \t]"), "")
        val lines = unfoldedContent.lines()

        var inEvent = false
        var inAlarm = false
        var current = MutableEventState()

        for (line in lines) {
            val trimmedLine = line.trim()
            when {
                trimmedLine == "BEGIN:VEVENT" -> {
                    inEvent = true
                    inAlarm = false
                    current = MutableEventState()
                }
                trimmedLine == "END:VEVENT" -> {
                    if (inEvent) {
                        current.toParsedEvent(events.size)?.let { events.add(it) }
                    }
                    inEvent = false
                    inAlarm = false
                }
                inEvent && trimmedLine == "BEGIN:VALARM" -> inAlarm = true
                inEvent && trimmedLine == "END:VALARM" -> inAlarm = false
                inEvent && !inAlarm -> applyField(trimmedLine, current)
            }
        }

        return events
    }

    private fun applyField(
        trimmedLine: String,
        current: MutableEventState,
    ) {
        val splitIndex = findPropertySeparatorIndex(trimmedLine)
        if (splitIndex == -1) return

        val keyPart = trimmedLine.substring(0, splitIndex)
        val valuePart = trimmedLine.substring(splitIndex + 1)
        val propName = keyPart.substringBefore(';')

        when (propName) {
            "SUMMARY" -> current.title = valuePart
            "DTSTART" -> {
                val (time, allDay) = parseTime(valuePart, extractTzid(keyPart))
                current.startTime = time
                if (allDay) current.isAllDay = true
            }
            "DTEND" -> current.endTime = parseTime(valuePart, extractTzid(keyPart)).first
            "DURATION" -> current.durationMs = parseDurationMillis(valuePart)
            "LOCATION" -> current.location = valuePart
            "DESCRIPTION" -> current.description = valuePart
            "RRULE" -> current.rrule = valuePart
            "UID" -> current.uid = valuePart
        }
    }

    private fun findPropertySeparatorIndex(line: String): Int {
        var inQuotes = false
        for (i in line.indices) {
            when (line[i]) {
                '"' -> inQuotes = !inQuotes
                ':' -> if (!inQuotes) return i
            }
        }
        return -1
    }

    private fun extractTzid(keyPart: String): String? =
        keyPart
            .split(";")
            .drop(1)
            .firstOrNull { it.startsWith("TZID=") }
            ?.substringAfter("TZID=")

    private fun parseTime(
        value: String,
        tzid: String?,
    ): Pair<Long, Boolean> =
        try {
            when {
                value.endsWith("Z") -> Pair(utcDateFormat().parse(value)?.time ?: 0L, false)
                value.length == 8 -> Pair(allDayDateFormat().parse(value)?.time ?: 0L, true)
                else -> Pair(localDateFormat(tzid).parse(value)?.time ?: 0L, false)
            }
        } catch (e: ParseException) {
            // Malformed date in the user's file: fall back to an unset time for this field.
            logcat(LogPriority.WARN) { "ICS: unparseable date '$value': ${e.message}" }
            Pair(0L, false)
        }

    private fun utcDateFormat(): SimpleDateFormat =
        SimpleDateFormat("yyyyMMdd'T'HHmmss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }

    private fun allDayDateFormat(): SimpleDateFormat =
        SimpleDateFormat("yyyyMMdd", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }

    private fun parseDurationMillis(value: String): Long? {
        val match =
            Regex("^P(?:(\\d+)W)?(?:(\\d+)D)?(?:T(?:(\\d+)H)?(?:(\\d+)M)?(?:(\\d+)S)?)?$")
                .matchEntire(value.trim()) ?: return null
        val weeks = match.groupValues[1].toLongOrNull() ?: 0L
        val days = match.groupValues[2].toLongOrNull() ?: 0L
        val hours = match.groupValues[3].toLongOrNull() ?: 0L
        val minutes = match.groupValues[4].toLongOrNull() ?: 0L
        val seconds = match.groupValues[5].toLongOrNull() ?: 0L
        val totalSeconds = (((weeks * 7 + days) * 24 + hours) * 60 + minutes) * 60 + seconds
        return if (totalSeconds > 0L) totalSeconds * MILLIS_PER_SECOND else null
    }

    private fun localDateFormat(tzid: String?): SimpleDateFormat =
        SimpleDateFormat("yyyyMMdd'T'HHmmss", Locale.US).apply {
            timeZone = tzid?.let { TimeZone.getTimeZone(it) } ?: TimeZone.getDefault()
        }

    private class MutableEventState {
        var title = ""
        var startTime = 0L
        var endTime = 0L
        var durationMs: Long? = null
        var location: String? = null
        var description: String? = null
        var rrule: String? = null
        var isAllDay = false
        var uid = ""

        fun toParsedEvent(eventIndex: Int): IcsParsedEvent? {
            if (title.isEmpty() || startTime == 0L) return null
            val resolvedEndTime =
                when {
                    endTime > startTime -> endTime
                    durationMs != null -> startTime + (durationMs ?: 0L)
                    isAllDay -> startTime + DEFAULT_ALL_DAY_DURATION_MS
                    else -> startTime + DEFAULT_TIMED_DURATION_MS
                }
            val id =
                if (uid.isNotEmpty()) {
                    abs(uid.hashCode().toLong())
                } else {
                    System.currentTimeMillis() + eventIndex
                }
            val normalizedRrule =
                rrule
                    ?.trim()
                    ?.removePrefix("RRULE:")
                    ?.takeIf { it.contains("FREQ=", ignoreCase = true) }
            val event =
                Event(
                    id = id,
                    title = unescapeIcsText(title),
                    startTime = startTime,
                    endTime = resolvedEndTime,
                    isAllDay = isAllDay,
                    isRecurring = normalizedRrule != null,
                    location = location?.let(::unescapeIcsText),
                )
            return IcsParsedEvent(
                event = event,
                description = description?.let(::unescapeIcsText),
                rrule = normalizedRrule,
                uid = uid.takeIf { it.isNotBlank() },
            )
        }

        private fun unescapeIcsText(raw: String): String =
            raw
                .replace("\\n", "\n")
                .replace("\\N", "\n")
                .replace("\\,", ",")
                .replace("\\;", ";")
                .replace("\\\\", "\\")
    }

    private const val MILLIS_PER_SECOND = 1_000L
    private const val DEFAULT_TIMED_DURATION_MS = 3_600_000L
    private const val DEFAULT_ALL_DAY_DURATION_MS = 86_400_000L
}
