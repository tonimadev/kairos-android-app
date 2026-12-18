package digital.tonima.core.service

import android.app.AlarmManager
import android.app.Application
import androidx.test.core.app.ApplicationProvider
import digital.tonima.core.receiver.AlarmReceiver
import digital.tonima.core.repository.AppPreferencesRepository
import digital.tonima.core.repository.RawAppPreferences
import digital.tonima.core.utils.WeekendDaysProvider
import digital.tonima.kairos.core.model.Event
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import java.time.Clock
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
class EventAlarmSchedulerPhase4Test {
    private val app: Application = ApplicationProvider.getApplicationContext()
    private val alarmManager = app.getSystemService(AlarmManager::class.java)
    private val prefsFlow = MutableStateFlow(basePrefs())
    private val prefsRepo: AppPreferencesRepository =
        mockk(relaxed = true) {
            every { observeAllPreferences() } returns prefsFlow
        }
    private val weekendDaysProvider = WeekendDaysProvider { setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY) }
    private val nowMs = 1_700_000_000_000L

    private lateinit var scheduler: EventAlarmSchedulerImpl

    @Before
    fun setUp() {
        scheduler =
            EventAlarmSchedulerImpl(app, prefsRepo, weekendDaysProvider).apply {
                clock = Clock.fixed(Instant.ofEpochMilli(nowMs), ZoneId.systemDefault())
            }
    }

    @Test
    fun `meeting end guard schedules alert 5 minutes before endTime and cancels with event`() {
        prefsFlow.value = basePrefs(isMeetingEndGuardEnabled = true, meetingEndGuardMinutes = 5)
        val start = nowMs + 1_800_000L
        val end = start + 3_600_000L
        val event = Event(id = 30L, title = "Sprint Review", startTime = start, endTime = end)

        scheduler.schedule(event)

        val scheduled = shadowOf(alarmManager).scheduledAlarms
        assertEquals(2, scheduled.size)
        val endGuard =
            scheduled.first { shadowOf(it.operation).savedIntent.action == AlarmReceiver.ACTION_MEETING_END_GUARD }
        assertEquals(end - 5 * 60_000L, endGuard.triggerAtMs)

        scheduler.cancel(event)
        assertTrue(shadowOf(alarmManager).scheduledAlarms.isEmpty())
    }

    private fun basePrefs(
        isMeetingEndGuardEnabled: Boolean = false,
        meetingEndGuardMinutes: Int = 5,
    ) = RawAppPreferences(
        isGlobalAlarmEnabled = true,
        vibrateOnly = false,
        allDayAlarmsEnabled = true,
        allDayAlarmHour = 9,
        alarmOffsetMinutes = 0L,
        isLocationAlarmEnabled = false,
        preferredTransportMode = "driving",
        enabledCalendarIds = emptySet(),
        snoozeTimeMinutes = 10,
        autostartSuggestionDismissed = false,
        disabledEventIds = emptySet(),
        disabledSeriesIds = emptySet(),
        vibrateOnlyEventIds = emptySet(),
        exactAlarmPermissionSkipped = false,
        fullScreenIntentPermissionSkipped = false,
        skipWeekendsEnabled = false,
        autoDismissMinutes = 10,
        isTemperatureInCelsius = true,
        isAutoJoinEnabled = false,
        isAutoFocusModeEnabled = false,
        isMeetingEndGuardEnabled = isMeetingEndGuardEnabled,
        meetingEndGuardMinutes = meetingEndGuardMinutes,
    )
}
