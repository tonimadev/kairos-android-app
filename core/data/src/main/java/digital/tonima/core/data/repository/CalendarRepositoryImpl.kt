package digital.tonima.core.data.repository

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import com.google.common.collect.ImmutableList
import com.paulrybitskyi.hiltbinder.BindType
import dagger.hilt.android.qualifiers.ApplicationContext
import digital.tonima.kairos.core.model.DeviceCalendar
import digital.tonima.kairos.core.model.Event
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import logcat.logcat
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
@BindType(installIn = BindType.Component.SINGLETON, to = CalendarRepository::class)
class CalendarRepositoryImpl
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) :
    CalendarRepository {
        // Whether querying the "event_type" projection column is currently believed to work.
        // SDK_INT >= 34 is necessary but NOT sufficient: some OEM/ROM CalendarProvider
        // implementations (and some emulator images) don't expose this column even on
        // Android 14+, and requesting an unknown column makes ContentResolver.query() throw
        // IllegalArgumentException synchronously (crashing the caller), rather than simply
        // omitting it from the result like a missing *value* would. We optimistically try it
        // once and permanently fall back for this process if the provider rejects it.
        @Volatile
        private var supportsEventTypeColumn: Boolean =
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE

        private fun getEventProjection(includeEventType: Boolean): Array<String> {
            val projection =
                mutableListOf(
                    CalendarContract.Instances.EVENT_ID,
                    CalendarContract.Instances.TITLE,
                    CalendarContract.Instances.BEGIN,
                    CalendarContract.Instances.END,
                    CalendarContract.Instances.ALL_DAY,
                    CalendarContract.Instances.CALENDAR_ID,
                    CalendarContract.Instances.CALENDAR_COLOR,
                    CalendarContract.Instances.DESCRIPTION,
                    CalendarContract.Instances.EVENT_LOCATION,
                    CalendarContract.Events.RRULE,
                    CalendarContract.Events.RDATE,
                    CalendarContract.Instances.AVAILABILITY,
                    CalendarContract.Instances.SELF_ATTENDEE_STATUS,
                )
            if (includeEventType) {
                projection.add("event_type")
            }
            return projection.toTypedArray()
        }

        /**
         * Queries [CalendarContract.Instances] defensively: tries the projection including
         * "event_type" first (when believed supported), and transparently retries without it
         * if the provider rejects that column, instead of letting the caller crash.
         */
        private fun queryInstances(
            uri: Uri,
            selection: String?,
            selectionArgs: Array<String>?,
            sortOrder: String? = null,
        ): android.database.Cursor? {
            if (supportsEventTypeColumn) {
                try {
                    return context.contentResolver.query(
                        uri,
                        getEventProjection(includeEventType = true),
                        selection,
                        selectionArgs,
                        sortOrder,
                    )
                } catch (e: IllegalArgumentException) {
                    logcat {
                        "CalendarProvider rejected the 'event_type' column on this device; " +
                            "falling back permanently for this session. ${e.message}"
                    }
                    supportsEventTypeColumn = false
                }
            }
            return context.contentResolver.query(
                uri,
                getEventProjection(includeEventType = false),
                selection,
                selectionArgs,
                sortOrder,
            )
        }

        // Absent column (idx -1) means the provider has no attendee data: treat as not declined.
        private fun isDeclinedBySelf(
            cursor: android.database.Cursor,
            attendeeStatusIdx: Int,
        ): Boolean =
            attendeeStatusIdx != -1 &&
                cursor.getInt(attendeeStatusIdx) == CalendarContract.Attendees.ATTENDEE_STATUS_DECLINED

        private fun hasCalendarPermission() =
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) ==
                PackageManager.PERMISSION_GRANTED

        private fun hasWriteCalendarPermission() =
            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CALENDAR) ==
                PackageManager.PERMISSION_GRANTED

        override suspend fun getAvailableCalendars(): ImmutableList<DeviceCalendar> =
            withContext(Dispatchers.IO) {
                if (!hasCalendarPermission()) {
                    logcat { "Tentativa de aceder aos calendários sem a permissão READ_CALENDAR." }
                    return@withContext ImmutableList.of()
                }

                val calendars = mutableListOf<DeviceCalendar>()
                val projection =
                    arrayOf(
                        CalendarContract.Calendars._ID,
                        CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,
                        CalendarContract.Calendars.ACCOUNT_NAME,
                        CalendarContract.Calendars.CALENDAR_COLOR,
                        CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL,
                    )

                val selection = "${CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL} >= ?"
                val selectionArgs = arrayOf(CalendarContract.Calendars.CAL_ACCESS_READ.toString())

                val cursor =
                    context.contentResolver.query(
                        CalendarContract.Calendars.CONTENT_URI,
                        projection,
                        selection,
                        selectionArgs,
                        null,
                    )

                cursor?.use {
                    while (it.moveToNext()) {
                        val id = it.getLong(0)
                        val displayName = it.getString(1) ?: ""
                        val accountName = it.getString(2) ?: ""
                        val color = it.getInt(3)
                        val accessLevel =
                            if (it.columnCount > 4 && !it.isNull(4)) {
                                it.getInt(4)
                            } else {
                                CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR
                            }
                        val isWritable = accessLevel >= CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR
                        calendars.add(DeviceCalendar(id, displayName, accountName, color, isWritable))
                    }
                }
                return@withContext ImmutableList.copyOf(calendars)
            }

        override suspend fun getEventsForMonth(
            yearMonth: Long,
            allowedCalendarIds: ImmutableList<Long>,
        ): ImmutableList<Event> =
            withContext(Dispatchers.IO) {
                if (!hasCalendarPermission()) {
                    logcat { "Tentativa de aceder ao calendário sem a permissão READ_CALENDAR." }
                    return@withContext ImmutableList.of()
                }
                val events = mutableListOf<Event>()

                val parsedYearMonth = YearMonth.from(LocalDate.ofEpochDay(yearMonth))

                val startMillis =
                    parsedYearMonth.atDay(1)
                        .atStartOfDay(ZoneId.systemDefault())
                        .toInstant()
                        .toEpochMilli()

                val endMillis =
                    parsedYearMonth.atEndOfMonth()
                        .atTime(LocalTime.MAX)
                        .atZone(ZoneId.systemDefault())
                        .toInstant()
                        .toEpochMilli()

                val builder = CalendarContract.Instances.CONTENT_URI.buildUpon()
                ContentUris.appendId(builder, startMillis)
                ContentUris.appendId(builder, endMillis)
                val uri = builder.build()

                val selection: String?
                val selectionArgs: Array<String>?
                if (allowedCalendarIds.isNotEmpty()) {
                    val questionMarks = allowedCalendarIds.joinToString(",") { "?" }
                    selection = "${CalendarContract.Instances.CALENDAR_ID} IN ($questionMarks)"
                    selectionArgs = allowedCalendarIds.map { it.toString() }.toTypedArray()
                } else {
                    selection = null
                    selectionArgs = null
                }

                val cursor = queryInstances(uri, selection, selectionArgs)

                cursor?.use {
                    val idIdx = it.getColumnIndex(CalendarContract.Instances.EVENT_ID)
                    val titleIdx = it.getColumnIndex(CalendarContract.Instances.TITLE)
                    val beginIdx = it.getColumnIndex(CalendarContract.Instances.BEGIN)
                    val endIdx = it.getColumnIndex(CalendarContract.Instances.END)
                    val allDayIdx = it.getColumnIndex(CalendarContract.Instances.ALL_DAY)
                    val colorIdx = it.getColumnIndex(CalendarContract.Instances.CALENDAR_COLOR)
                    val descIdx = it.getColumnIndex(CalendarContract.Instances.DESCRIPTION)
                    val locIdx = it.getColumnIndex(CalendarContract.Instances.EVENT_LOCATION)
                    val rruleIdx = it.getColumnIndex(CalendarContract.Events.RRULE)
                    val rdateIdx = it.getColumnIndex(CalendarContract.Events.RDATE)
                    val availIdx = it.getColumnIndex(CalendarContract.Instances.AVAILABILITY)
                    val attendeeStatusIdx = it.getColumnIndex(CalendarContract.Instances.SELF_ATTENDEE_STATUS)
                    // Absent (unsupported/omitted) column safely yields -1 here, no exception.
                    val typeIdx = it.getColumnIndex("event_type")

                    while (it.moveToNext()) {
                        val eventId = it.getLong(idIdx)
                        val title = it.getString(titleIdx).orEmpty()
                        val begin = it.getLong(beginIdx)
                        val end = it.getLong(endIdx)
                        val isAllDay = it.getInt(allDayIdx) == 1
                        if (isAllDay) {
                            val utcYearMonth =
                                YearMonth.from(Instant.ofEpochMilli(begin).atZone(ZoneOffset.UTC).toLocalDate())
                            if (utcYearMonth != parsedYearMonth) {
                                continue
                            }
                        }
                        val color = it.getInt(colorIdx)
                        val description = it.getString(descIdx)
                        val location = it.getString(locIdx)
                        val rrule = it.getString(rruleIdx)
                        val rdate = it.getString(rdateIdx)
                        val availability = it.getInt(availIdx)
                        val eventType = if (typeIdx != -1) it.getInt(typeIdx) else 0

                        val isRecurring = !rrule.isNullOrBlank() || !rdate.isNullOrBlank()

                        // Filter out "Free" events and special Google Calendar types (Work Location, Focus Time, etc.)
                        if (availability == CalendarContract.Instances.AVAILABILITY_FREE) {
                            continue
                        }

                        // event_type values (API 34+): 2 = TYPE_WORK_LOCATION, 3 = TYPE_FOCUS_TIME
                        if (typeIdx != -1 && (eventType == 2 || eventType == 3)) {
                            continue
                        }

                        // An invitation the user declined must not ring.
                        if (isDeclinedBySelf(it, attendeeStatusIdx)) {
                            continue
                        }

                        events.add(
                            Event(
                                id = eventId,
                                title = title,
                                startTime = begin,
                                endTime = end,
                                isAllDay = isAllDay,
                                isRecurring = isRecurring,
                                calendarColor = color,
                                meetingUrl = extractMeetLink(description, location),
                                location = location,
                                availability = availability,
                                eventType = eventType,
                            ),
                        )
                    }
                }

                return@withContext ImmutableList.copyOf(
                    events.distinctBy { it.id to it.startTime }.sortedBy { it.startTime },
                )
            }

        override suspend fun getNextUpcomingEvent(allowedCalendarIds: ImmutableList<Long>): Event? =
            withContext(Dispatchers.IO) {
                if (!hasCalendarPermission()) {
                    logcat { "Tentativa de aceder ao calendário sem a permissão READ_CALENDAR." }
                    return@withContext null
                }

                val now = Instant.now()
                val startMillis = now.toEpochMilli()
                val endMillis = now.plus(30, ChronoUnit.DAYS).toEpochMilli()

                val builder = CalendarContract.Instances.CONTENT_URI.buildUpon()
                ContentUris.appendId(builder, startMillis)
                ContentUris.appendId(builder, endMillis)
                val uri = builder.build()

                val baseCondition = "${CalendarContract.Instances.END} > ?"
                val selection: String
                val selectionArgs: Array<String>
                if (allowedCalendarIds.isNotEmpty()) {
                    val questionMarks = allowedCalendarIds.joinToString(",") { "?" }
                    selection =
                        "$baseCondition AND ${CalendarContract.Instances.CALENDAR_ID} IN ($questionMarks)"
                    selectionArgs = arrayOf(now.toEpochMilli().toString()) +
                        allowedCalendarIds.map { id -> id.toString() }.toTypedArray()
                } else {
                    selection = baseCondition
                    selectionArgs = arrayOf(now.toEpochMilli().toString())
                }

                val cursor =
                    queryInstances(
                        uri = uri,
                        selection = selection,
                        selectionArgs = selectionArgs,
                        sortOrder = "${CalendarContract.Instances.BEGIN} ASC",
                    )

                var nextEvent: Event? = null
                cursor?.use {
                    val idIdx = it.getColumnIndex(CalendarContract.Instances.EVENT_ID)
                    val titleIdx = it.getColumnIndex(CalendarContract.Instances.TITLE)
                    val beginIdx = it.getColumnIndex(CalendarContract.Instances.BEGIN)
                    val endIdx = it.getColumnIndex(CalendarContract.Instances.END)
                    val allDayIdx = it.getColumnIndex(CalendarContract.Instances.ALL_DAY)
                    val colorIdx = it.getColumnIndex(CalendarContract.Instances.CALENDAR_COLOR)
                    val descIdx = it.getColumnIndex(CalendarContract.Instances.DESCRIPTION)
                    val locIdx = it.getColumnIndex(CalendarContract.Instances.EVENT_LOCATION)
                    val rruleIdx = it.getColumnIndex(CalendarContract.Events.RRULE)
                    val rdateIdx = it.getColumnIndex(CalendarContract.Events.RDATE)
                    val availIdx = it.getColumnIndex(CalendarContract.Instances.AVAILABILITY)
                    val attendeeStatusIdx = it.getColumnIndex(CalendarContract.Instances.SELF_ATTENDEE_STATUS)
                    // Absent (unsupported/omitted) column safely yields -1 here, no exception.
                    val typeIdx = it.getColumnIndex("event_type")

                    if (it.moveToFirst()) {
                        do {
                            val eventId = it.getLong(idIdx)
                            val title = it.getString(titleIdx).orEmpty()
                            val begin = it.getLong(beginIdx)
                            val end = it.getLong(endIdx)
                            val isAllDay = it.getInt(allDayIdx) == 1
                            val color = it.getInt(colorIdx)
                            val description = it.getString(descIdx)
                            val location = it.getString(locIdx)
                            val rrule = it.getString(rruleIdx)
                            val rdate = it.getString(rdateIdx)
                            val availability = it.getInt(availIdx)
                            val eventType = if (typeIdx != -1) it.getInt(typeIdx) else 0

                            val isRecurring = !rrule.isNullOrBlank() || !rdate.isNullOrBlank()

                            // Filter out "Free" events and special Google
                            // Calendar types (Work Location, Focus Time, etc.)
                            if (availability == CalendarContract.Instances.AVAILABILITY_FREE) {
                                continue
                            }
                            if (typeIdx != -1 && (eventType == 2 || eventType == 3)) {
                                continue
                            }
                            if (isDeclinedBySelf(it, attendeeStatusIdx)) {
                                continue
                            }

                            nextEvent =
                                Event(
                                    id = eventId,
                                    title = title,
                                    startTime = begin,
                                    endTime = end,
                                    isAllDay = isAllDay,
                                    isRecurring = isRecurring,
                                    calendarColor = color,
                                    meetingUrl = extractMeetLink(description, location),
                                    location = location,
                                    availability = availability,
                                    eventType = eventType,
                                )
                            break
                        } while (it.moveToNext())
                    }
                }
                return@withContext nextEvent
            }

        override suspend fun isRecurring(eventId: Long): Boolean =
            withContext(Dispatchers.IO) {
                if (!hasCalendarPermission()) {
                    logcat { "Tentativa de aceder ao calendário sem a permissão READ_CALENDAR." }
                    return@withContext false
                }

                val projection =
                    arrayOf(
                        CalendarContract.Events.RRULE,
                        CalendarContract.Events.RDATE,
                    )
                val selection = "${CalendarContract.Events._ID} = ?"
                val selectionArgs = arrayOf(eventId.toString())

                val cursor =
                    context.contentResolver.query(
                        CalendarContract.Events.CONTENT_URI,
                        projection,
                        selection,
                        selectionArgs,
                        null,
                    )

                var recurring = false
                cursor?.use {
                    if (it.moveToFirst()) {
                        val rrule = it.getString(0)
                        val rdate = it.getString(1)
                        recurring = !rrule.isNullOrBlank() || !rdate.isNullOrBlank()
                    }
                }
                return@withContext recurring
            }

        override suspend fun insertEvent(
            calendarId: Long,
            title: String,
            description: String?,
            location: String?,
            startTime: Long,
            endTime: Long,
            isAllDay: Boolean,
            rrule: String?,
        ): Long? =
            withContext(Dispatchers.IO) {
                if (!hasWriteCalendarPermission()) {
                    logcat { "Tentativa de inserir evento sem a permissão WRITE_CALENDAR." }
                    return@withContext null
                }

                val values =
                    android.content.ContentValues().apply {
                        put(CalendarContract.Events.DTSTART, startTime)
                        if (!rrule.isNullOrBlank()) {
                            put(CalendarContract.Events.RRULE, rrule)
                            val durationSeconds =
                                ((endTime - startTime) / MILLIS_PER_SECOND).coerceAtLeast(MIN_RRULE_DURATION_SECONDS)
                            put(CalendarContract.Events.DURATION, "P${durationSeconds}S")
                        } else {
                            put(CalendarContract.Events.DTEND, endTime)
                        }
                        if (isAllDay) {
                            put(CalendarContract.Events.EVENT_TIMEZONE, "UTC")
                        } else {
                            put(CalendarContract.Events.EVENT_TIMEZONE, ZoneId.systemDefault().id)
                        }
                        put(CalendarContract.Events.TITLE, title)
                        put(CalendarContract.Events.DESCRIPTION, description)
                        put(CalendarContract.Events.CALENDAR_ID, calendarId)
                        put(CalendarContract.Events.ALL_DAY, if (isAllDay) 1 else 0)
                        put(CalendarContract.Events.STATUS, CalendarContract.Events.STATUS_CONFIRMED)
                        if (location != null) {
                            put(CalendarContract.Events.EVENT_LOCATION, location)
                        }
                    }

                val uri = context.contentResolver.insert(CalendarContract.Events.CONTENT_URI, values)
                return@withContext uri?.lastPathSegment?.toLongOrNull()
            }

        override suspend fun deleteEventsForCalendar(calendarId: Long): Int =
            withContext(Dispatchers.IO) {
                if (!hasWriteCalendarPermission()) {
                    logcat { "Tentativa de remover eventos sem a permissão WRITE_CALENDAR." }
                    return@withContext 0
                }
                context.contentResolver.delete(
                    CalendarContract.Events.CONTENT_URI,
                    "${CalendarContract.Events.CALENDAR_ID} = ?",
                    arrayOf(calendarId.toString()),
                )
            }

        override suspend fun rescheduleEvent(
            eventId: Long,
            startTime: Long,
            endTime: Long,
        ): Boolean =
            withContext(Dispatchers.IO) {
                if (!hasWriteCalendarPermission()) {
                    logcat { "Tentativa de reagendar evento sem a permissão WRITE_CALENDAR." }
                    return@withContext false
                }

                val values =
                    android.content.ContentValues().apply {
                        put(CalendarContract.Events.DTSTART, startTime)
                        put(CalendarContract.Events.DTEND, endTime)
                    }
                try {
                    val uri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, eventId)
                    context.contentResolver.update(uri, values, null, null) > 0
                } catch (e: IllegalArgumentException) {
                    // The provider rejects invalid combinations (e.g. an all-day event off UTC midnight).
                    logcat { "Calendar provider rejected rescheduling event $eventId: ${e.message}" }
                    false
                }
            }

        private fun asSyncAdapter(
            uri: Uri,
            accountName: String,
            accountType: String,
        ): Uri {
            return uri.buildUpon()
                .appendQueryParameter(CalendarContract.CALLER_IS_SYNCADAPTER, "true")
                .appendQueryParameter(CalendarContract.Calendars.ACCOUNT_NAME, accountName)
                .appendQueryParameter(CalendarContract.Calendars.ACCOUNT_TYPE, accountType)
                .build()
        }

        override suspend fun createLocalCalendar(
            name: String,
            color: Int,
        ): Long? =
            withContext(Dispatchers.IO) {
                if (!hasWriteCalendarPermission()) {
                    logcat { "Tentativa de criar calendário sem a permissão WRITE_CALENDAR." }
                    return@withContext null
                }

                val accountName = "Kairos Imports"
                val accountType = CalendarContract.ACCOUNT_TYPE_LOCAL

                val values =
                    android.content.ContentValues().apply {
                        put(CalendarContract.Calendars.ACCOUNT_NAME, accountName)
                        put(CalendarContract.Calendars.ACCOUNT_TYPE, accountType)
                        put(CalendarContract.Calendars.NAME, name)
                        put(CalendarContract.Calendars.CALENDAR_DISPLAY_NAME, name)
                        put(CalendarContract.Calendars.CALENDAR_COLOR, color)
                        put(
                            CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL,
                            CalendarContract.Calendars.CAL_ACCESS_OWNER,
                        )
                        put(CalendarContract.Calendars.OWNER_ACCOUNT, accountName)
                        put(CalendarContract.Calendars.VISIBLE, 1)
                        put(CalendarContract.Calendars.SYNC_EVENTS, 1)
                    }

                val uri = asSyncAdapter(CalendarContract.Calendars.CONTENT_URI, accountName, accountType)
                val resultUri = context.contentResolver.insert(uri, values)
                return@withContext resultUri?.lastPathSegment?.toLongOrNull()
            }

        override suspend fun updateCalendar(
            calendarId: Long,
            name: String,
            color: Int,
        ): Boolean =
            withContext(Dispatchers.IO) {
                if (!hasWriteCalendarPermission()) return@withContext false

                val accountName = "Kairos Imports"
                val accountType = CalendarContract.ACCOUNT_TYPE_LOCAL

                val values =
                    android.content.ContentValues().apply {
                        put(CalendarContract.Calendars.NAME, name)
                        put(CalendarContract.Calendars.CALENDAR_DISPLAY_NAME, name)
                        put(CalendarContract.Calendars.CALENDAR_COLOR, color)
                    }

                val uri =
                    asSyncAdapter(
                        ContentUris.withAppendedId(CalendarContract.Calendars.CONTENT_URI, calendarId),
                        accountName,
                        accountType,
                    )
                val rows = context.contentResolver.update(uri, values, null, null)
                return@withContext rows > 0
            }

        override suspend fun deleteCalendar(calendarId: Long): Boolean =
            withContext(Dispatchers.IO) {
                if (!hasWriteCalendarPermission()) return@withContext false

                val accountName = "Kairos Imports"
                val accountType = CalendarContract.ACCOUNT_TYPE_LOCAL

                val uri =
                    asSyncAdapter(
                        ContentUris.withAppendedId(CalendarContract.Calendars.CONTENT_URI, calendarId),
                        accountName,
                        accountType,
                    )
                val rows = context.contentResolver.delete(uri, null, null)
                return@withContext rows > 0
            }

        private fun extractMeetLink(
            description: String?,
            location: String?,
        ): String? {
            if (description == null && location == null) return null
            val combinedText = "${description ?: ""} ${location ?: ""}"
            return MEETING_LINK_REGEX.find(combinedText)?.value
        }

        private companion object {
            private const val MILLIS_PER_SECOND = 1_000L
            private const val MIN_RRULE_DURATION_SECONDS = 1_800L

            // Built from a list rather than a multi-line raw string: the previous trimMargin()
            // pattern embedded line breaks inside the alternation, so Google Meet, Teams and
            // Webex links never matched.
            private const val URL_REST = """[^\s"'<>]+"""
            val MEETING_LINK_REGEX =
                listOf(
                    """meet\.google\.com/[a-z]{3}-[a-z]{4}-[a-z]{3}""",
                    """zoom\.us/(?:j|my)/$URL_REST""",
                    """teams\.microsoft\.com/l/meetup-join/$URL_REST""",
                    """webex\.com/(?:meet|join)/$URL_REST""",
                    """join\.skype\.com/[a-zA-Z0-9]+""",
                    """meet\.jit\.si/$URL_REST""",
                ).joinToString(separator = "|", prefix = """https?://(?:[a-zA-Z0-9-]+\.)*(?:""", postfix = ")")
                    .toRegex(RegexOption.IGNORE_CASE)
        }
    }
