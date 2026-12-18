package digital.tonima.core.usecases

import android.content.Context
import com.google.common.collect.ImmutableList
import digital.tonima.core.data.repository.CalendarRepository
import digital.tonima.core.repository.AppPreferencesRepository
import digital.tonima.kairos.core.R
import digital.tonima.kairos.core.model.Event
import digital.tonima.kairos.core.model.InsightsPeriod
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.JUnit4
import java.time.Clock
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

@ExperimentalCoroutinesApi
@RunWith(JUnit4::class)
class GetMeetingTimeStatsUseCaseImplTest {
    private lateinit var mockCalendarRepository: CalendarRepository
    private lateinit var mockAppPreferencesRepository: AppPreferencesRepository
    private lateinit var mockContext: Context
    private lateinit var useCase: GetMeetingTimeStatsUseCaseImpl

    private val zone = ZoneId.systemDefault()

    @Before
    fun setup() {
        mockCalendarRepository = mockk()
        mockAppPreferencesRepository = mockk()
        mockContext = mockk()
        every { mockAppPreferencesRepository.getEnabledCalendarIds() } returns flowOf(emptySet())
        every { mockContext.getString(R.string.insights_morning) } returns "Morning"
        every { mockContext.getString(R.string.insights_afternoon) } returns "Afternoon"
        every { mockContext.getString(R.string.insights_evening) } returns "Evening"
        every { mockContext.getString(R.string.insights_week_format, any()) } answers {
            "W${secondArg<Array<Any>>().first()}"
        }
        useCase = GetMeetingTimeStatsUseCaseImpl(mockCalendarRepository, mockAppPreferencesRepository, mockContext)
    }

    private fun toEpochMillis(
        date: LocalDate,
        time: LocalTime = LocalTime.of(10, 0),
    ): Long = ZonedDateTime.of(date, time, zone).toInstant().toEpochMilli()

    @Test
    fun `week stats include meeting from the previous month when the week starts there`() =
        runTest {
            // Pick a "now" that is the first day of a month, so Monday of that week
            // necessarily falls in the previous month.
            val now = LocalDate.of(2024, 5, 1) // Wednesday May 1st 2024
            val fixedClock = Clock.fixed(now.atStartOfDay(zone).toInstant(), zone)
            useCase.clock = fixedClock

            val mondayOfWeek = now.minusDays(now.dayOfWeek.value.toLong() - 1) // April 29th 2024
            check(mondayOfWeek.month != now.month) { "test premise requires week to span two months" }

            val eventInPreviousMonth =
                Event(
                    id = 1L,
                    title = "Prev month meeting",
                    startTime = toEpochMillis(mondayOfWeek),
                    endTime = toEpochMillis(mondayOfWeek, LocalTime.of(11, 0)),
                    meetingUrl = "https://meet.example.com/a",
                )

            coEvery {
                mockCalendarRepository.getEventsForMonth(
                    YearMonth.from(now).atDay(1).toEpochDay(),
                    ImmutableList.of(),
                )
            } returns ImmutableList.of()

            coEvery {
                mockCalendarRepository.getEventsForMonth(
                    YearMonth.from(mondayOfWeek).atDay(1).toEpochDay(),
                    ImmutableList.of(),
                )
            } returns ImmutableList.of(eventInPreviousMonth)

            val result = useCase(InsightsPeriod.WEEK)

            val mondayLabel = mondayOfWeek.format(DateTimeFormatter.ofPattern("EEE"))
            val mondayHours = result.first { it.first == mondayLabel }.second
            assertEquals(1f, mondayHours, 0.001f)
        }

    @Test
    fun `day stats bucket events into morning, afternoon and evening`() =
        runTest {
            val now = LocalDate.of(2024, 6, 10)
            val fixedClock = Clock.fixed(now.atStartOfDay(zone).toInstant(), zone)
            useCase.clock = fixedClock

            val morningEvent =
                Event(
                    id = 1L,
                    title = "Morning meeting",
                    startTime = toEpochMillis(now, LocalTime.of(9, 0)),
                    endTime = toEpochMillis(now, LocalTime.of(9, 30)),
                    meetingUrl = "https://meet.example.com/a",
                )
            val eveningEvent =
                Event(
                    id = 2L,
                    title = "Evening meeting",
                    startTime = toEpochMillis(now, LocalTime.of(19, 0)),
                    endTime = toEpochMillis(now, LocalTime.of(20, 0)),
                    meetingUrl = "https://meet.example.com/b",
                )

            coEvery {
                mockCalendarRepository.getEventsForMonth(
                    YearMonth.from(now).atDay(1).toEpochDay(),
                    ImmutableList.of(),
                )
            } returns ImmutableList.of(morningEvent, eveningEvent)

            val result = useCase(InsightsPeriod.DAY)

            assertEquals(0.5f, result.first { it.first == "Morning" }.second, 0.001f)
            assertEquals(0f, result.first { it.first == "Afternoon" }.second, 0.001f)
            assertEquals(1f, result.first { it.first == "Evening" }.second, 0.001f)
        }

    @Test
    fun `events without a meeting url are excluded from stats`() =
        runTest {
            val now = LocalDate.of(2024, 6, 10)
            val fixedClock = Clock.fixed(now.atStartOfDay(zone).toInstant(), zone)
            useCase.clock = fixedClock

            val nonMeetingEvent =
                Event(
                    id = 1L,
                    title = "Focus block",
                    startTime = toEpochMillis(now, LocalTime.of(9, 0)),
                    endTime = toEpochMillis(now, LocalTime.of(10, 0)),
                    meetingUrl = null,
                )

            coEvery {
                mockCalendarRepository.getEventsForMonth(
                    YearMonth.from(now).atDay(1).toEpochDay(),
                    ImmutableList.of(),
                )
            } returns ImmutableList.of(nonMeetingEvent)

            val result = useCase(InsightsPeriod.DAY)

            assertEquals(0f, result.sumOf { it.second.toDouble() }.toFloat(), 0.001f)
        }

    @Test
    fun `month stats bucket meetings by week and skip other months`() =
        runTest {
            val now = LocalDate.of(2024, 6, 10)
            useCase.clock = Clock.fixed(now.atStartOfDay(zone).toInstant(), zone)

            fun meeting(
                id: Long,
                day: Int,
                minutes: Long,
                month: Int = 6,
            ): Event {
                val date = LocalDate.of(2024, month, day)
                return Event(
                    id = id,
                    title = "Meeting $id",
                    startTime = toEpochMillis(date),
                    endTime = toEpochMillis(date, LocalTime.of(10, 0).plusMinutes(minutes)),
                    meetingUrl = "https://meet.example.com/$id",
                )
            }

            coEvery {
                mockCalendarRepository.getEventsForMonth(
                    YearMonth.from(now).atDay(1).toEpochDay(),
                    ImmutableList.of(),
                )
            } returns
                ImmutableList.of(
                    meeting(1L, day = 3, minutes = 60),
                    meeting(2L, day = 12, minutes = 30),
                    meeting(3L, day = 20, minutes = 90),
                    meeting(4L, day = 28, minutes = 120),
                    meeting(5L, day = 28, minutes = 60, month = 7),
                )

            val result = useCase(InsightsPeriod.MONTH)

            assertEquals(listOf("W1", "W2", "W3", "W4+"), result.map { it.first })
            assertEquals(listOf(1f, 0.5f, 1.5f, 2f), result.map { it.second })
        }

    @Test
    fun `afternoon meetings count towards the afternoon bucket`() =
        runTest {
            val now = LocalDate.of(2024, 6, 10)
            useCase.clock = Clock.fixed(now.atStartOfDay(zone).toInstant(), zone)
            val afternoon =
                Event(
                    id = 1L,
                    title = "Sync",
                    startTime = toEpochMillis(now, LocalTime.of(14, 0)),
                    endTime = toEpochMillis(now, LocalTime.of(15, 0)),
                    meetingUrl = "https://meet.example.com/a",
                )
            coEvery { mockCalendarRepository.getEventsForMonth(any(), any()) } returns ImmutableList.of(afternoon)

            val result = useCase(InsightsPeriod.DAY)

            assertEquals(1f, result.first { it.first == "Afternoon" }.second, 0.001f)
        }

    @Test
    fun `only the enabled calendars are queried`() =
        runTest {
            val now = LocalDate.of(2024, 6, 10)
            useCase.clock = Clock.fixed(now.atStartOfDay(zone).toInstant(), zone)
            every { mockAppPreferencesRepository.getEnabledCalendarIds() } returns flowOf(setOf("3", "oops"))
            coEvery { mockCalendarRepository.getEventsForMonth(any(), ImmutableList.of(3L)) } returns
                ImmutableList.of()

            val result = useCase(InsightsPeriod.DAY)

            assertEquals(0f, result.sumOf { it.second.toDouble() }.toFloat(), 0.001f)
        }

    @Test
    fun `recurring occurrences with same event id on different days are all counted`() =
        runTest {
            val mon = LocalDate.of(2024, 6, 10)
            val tue = LocalDate.of(2024, 6, 11)
            useCase.clock = Clock.fixed(mon.atStartOfDay(zone).toInstant(), zone)

            val monStandup =
                Event(
                    id = 55L,
                    title = "Daily Standup",
                    startTime = toEpochMillis(mon, LocalTime.of(9, 0)),
                    endTime = toEpochMillis(mon, LocalTime.of(9, 30)),
                    isRecurring = true,
                    meetingUrl = "https://meet.example.com/standup",
                )
            val tueStandup =
                monStandup.copy(
                    startTime = toEpochMillis(tue, LocalTime.of(9, 0)),
                    endTime = toEpochMillis(tue, LocalTime.of(9, 30)),
                )
            coEvery { mockCalendarRepository.getEventsForMonth(any(), any()) } returns
                ImmutableList.of(monStandup, tueStandup)

            val result = useCase(InsightsPeriod.WEEK)

            assertEquals(0.5f, result[0].second, 0.001f)
            assertEquals(0.5f, result[1].second, 0.001f)
        }
}
