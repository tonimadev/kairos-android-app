package digital.tonima.core.service

import android.app.AlarmManager
import android.app.Application
import androidx.test.core.app.ApplicationProvider
import digital.tonima.core.receiver.AlarmReceiver
import digital.tonima.core.repository.AppPreferencesRepository
import digital.tonima.core.repository.RawAppPreferences
import digital.tonima.core.utils.WeekendDaysProvider
import digital.tonima.kairos.core.model.AlarmRule
import digital.tonima.kairos.core.model.AlarmRuleAction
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
class EventAlarmSchedulerPhase3Test {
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
    fun `vacation pause skips alarms during pause window but schedules after it`() {
        prefsFlow.value = basePrefs(pauseUntilEpochMillis = nowMs + 3_600_000L)

        scheduler.schedule(Event(id = 1L, title = "During Pause", startTime = nowMs + 1_800_000L))
        assertTrue(shadowOf(alarmManager).scheduledAlarms.isEmpty())

        scheduler.schedule(Event(id = 2L, title = "After Pause", startTime = nowMs + 7_200_000L))
        assertEquals(1, shadowOf(alarmManager).scheduledAlarms.size)
    }

    @Test
    fun `smart rules can skip alarm or override offset to custom minutes`() {
        val rules =
            listOf(
                AlarmRule(
                    id = "skip",
                    name = "Skip Optional",
                    titleContains = "optional",
                    action = AlarmRuleAction.SKIP_ALARM,
                ),
                AlarmRule(
                    id = "offset",
                    name = "Flight 45m",
                    titleContains = "flight",
                    action = AlarmRuleAction.OVERRIDE_OFFSET,
                    offsetMinutes = 45L,
                ),
            )
        prefsFlow.value = basePrefs(alarmRules = rules)

        scheduler.schedule(Event(id = 10L, title = "Optional Sync", startTime = nowMs + 7_200_000L))
        assertTrue(shadowOf(alarmManager).scheduledAlarms.isEmpty())

        val flightStart = nowMs + 7_200_000L
        scheduler.schedule(Event(id = 11L, title = "Flight to SP", startTime = flightStart))
        val scheduled = shadowOf(alarmManager).scheduledAlarms.single()
        assertEquals(flightStart - 45 * 60_000L, scheduled.triggerAtMs)
    }

    @Test
    fun `cascade pre-alerts schedule stages greater than main offset and cancel removes them`() {
        prefsFlow.value = basePrefs(alarmOffsetMinutes = 10L, cascadeOffsetsMinutes = listOf(60L, 30L, 5L))
        val eventStart = nowMs + 7_200_000L
        val event = Event(id = 20L, title = "Board Meeting", startTime = eventStart)

        scheduler.schedule(event)

        // 1 main alarm + 2 cascade stages (60m, 30m; 5m is <= 10m main offset)
        val scheduled = shadowOf(alarmManager).scheduledAlarms
        assertEquals(3, scheduled.size)
        val actions =
            scheduled.map { alarm ->
                shadowOf(alarm.operation).savedIntent.action
            }
        assertEquals(2, actions.count { it == AlarmReceiver.ACTION_CASCADE_PRE_ALERT })

        scheduler.cancel(event)
        assertTrue(shadowOf(alarmManager).scheduledAlarms.isEmpty())
    }

    private fun basePrefs(
        alarmOffsetMinutes: Long = 0L,
        alarmRules: List<AlarmRule> = emptyList(),
        cascadeOffsetsMinutes: List<Long> = emptyList(),
        pauseUntilEpochMillis: Long? = null,
    ) = RawAppPreferences(
        isGlobalAlarmEnabled = true,
        vibrateOnly = false,
        allDayAlarmsEnabled = true,
        allDayAlarmHour = 9,
        alarmOffsetMinutes = alarmOffsetMinutes,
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
        alarmRules = alarmRules,
        cascadeOffsetsMinutes = cascadeOffsetsMinutes,
        pauseUntilEpochMillis = pauseUntilEpochMillis,
    )
}
