package digital.tonima.core.data.usecases

import app.cash.turbine.test
import digital.tonima.core.repository.AppPreferencesRepository
import digital.tonima.core.repository.RawAppPreferences
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class ObserveAppPreferencesUseCaseTest {
    private val repository = mockk<AppPreferencesRepository>()
    private lateinit var useCase: ObserveAppPreferencesUseCase

    @Before
    fun setup() {
        useCase = ObserveAppPreferencesUseCase(repository)
    }

    @Test
    fun `when repository emits raw values then usecase maps them into AppPreferences`() =
        runTest {
            val raw =
                RawAppPreferences(
                    isGlobalAlarmEnabled = true,
                    vibrateOnly = false,
                    allDayAlarmsEnabled = true,
                    allDayAlarmHour = 9,
                    alarmOffsetMinutes = 15L,
                    isLocationAlarmEnabled = false,
                    preferredTransportMode = "driving",
                    enabledCalendarIds = setOf("1"),
                    snoozeTimeMinutes = 10,
                    autostartSuggestionDismissed = false,
                    disabledEventIds = setOf("e1"),
                    disabledSeriesIds = setOf("s1"),
                    vibrateOnlyEventIds = setOf("v1"),
                    exactAlarmPermissionSkipped = false,
                    fullScreenIntentPermissionSkipped = false,
                    skipWeekendsEnabled = true,
                    autoDismissMinutes = 5,
                    isTemperatureInCelsius = true,
                    isAutoJoinEnabled = false,
                    isAutoFocusModeEnabled = false,
                    isEscalatingVolumeEnabled = true,
                    isAnnounceEventEnabled = true,
                    isNotificationDedupEnabled = true,
                    isFocusDigestEnabled = false,
                    isEventSuggestionsEnabled = true,
                    customRingtoneUri = "content://ringtone/1",
                )
            every { repository.observeAllPreferences() } returns flowOf(raw, raw)

            useCase().test {
                val prefs = awaitItem()
                assertEquals(true, prefs.isGlobalAlarmEnabled)
                assertEquals(false, prefs.vibrateOnly)
                assertEquals(true, prefs.allDayAlarmsEnabled)
                assertEquals(9, prefs.allDayAlarmHour)
                assertEquals(15L, prefs.alarmOffsetMinutes)
                assertEquals(false, prefs.isLocationAlarmEnabled)
                assertEquals("driving", prefs.preferredTransportMode)
                assertEquals(setOf("1"), prefs.enabledCalendarIds)
                assertEquals(10, prefs.snoozeTimeMinutes)
                assertEquals(false, prefs.autostartSuggestionDismissed)
                assertEquals(setOf("e1"), prefs.disabledEventIds)
                assertEquals(setOf("s1"), prefs.disabledSeriesIds)
                assertEquals(setOf("v1"), prefs.vibrateOnlyEventIds)
                assertEquals(false, prefs.exactAlarmPermissionSkipped)
                assertEquals(false, prefs.fullScreenIntentPermissionSkipped)
                assertEquals(true, prefs.skipWeekendsEnabled)
                assertEquals(5, prefs.autoDismissMinutes)
                assertEquals(true, prefs.isTemperatureInCelsius)
                assertEquals(false, prefs.isAutoJoinEnabled)
                assertEquals(false, prefs.isAutoFocusModeEnabled)
                assertEquals(true, prefs.isEscalatingVolumeEnabled)
                assertEquals(true, prefs.isAnnounceEventEnabled)
                assertEquals(true, prefs.isNotificationDedupEnabled)
                assertEquals(false, prefs.isFocusDigestEnabled)
                assertEquals(true, prefs.isEventSuggestionsEnabled)
                assertEquals("content://ringtone/1", prefs.customRingtoneUri)
                awaitComplete()
            }
        }
}
