package digital.tonima.core.viewmodel

import android.content.Context
import androidx.arch.core.executor.testing.InstantTaskExecutorRule
import digital.tonima.core.data.usecases.AppPreferences
import digital.tonima.core.data.usecases.CheckPermissionsUseCase
import digital.tonima.core.data.usecases.ExportBackupUseCase
import digital.tonima.core.data.usecases.HasNotificationListenerAccessUseCase
import digital.tonima.core.data.usecases.ImportBackupUseCase
import digital.tonima.core.data.usecases.ObserveAppPreferencesUseCase
import digital.tonima.core.data.usecases.ObserveRingerModeUseCase
import digital.tonima.core.data.usecases.PermissionState
import digital.tonima.core.data.usecases.UpdateAppPreferenceUseCase
import digital.tonima.core.repository.AudioWarningState
import digital.tonima.feature.settings.bridge.SettingsNavKey
import digital.tonima.kairos.core.model.AlarmChallengeType
import digital.tonima.kairos.core.model.AlarmOffset
import digital.tonima.kairos.core.model.AlarmRule
import digital.tonima.kairos.core.model.AlarmRuleAction
import digital.tonima.kairos.core.model.ChallengeDifficulty
import digital.tonima.kairos.core.navigation.AppNavigator
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.JUnit4

@ExperimentalCoroutinesApi
@RunWith(JUnit4::class)
class SettingsViewModelTest {
    @get:Rule
    val instantExecutorRule = InstantTaskExecutorRule()

    private val testDispatcher = StandardTestDispatcher()

    private val mockObserveAppPreferencesUseCase: ObserveAppPreferencesUseCase = mockk(relaxed = true)
    private val mockUpdateAppPreferenceUseCase: UpdateAppPreferenceUseCase = mockk(relaxed = true)
    private val mockCheckPermissionsUseCase: CheckPermissionsUseCase = mockk(relaxed = true)
    private val mockObserveRingerModeUseCase: ObserveRingerModeUseCase = mockk(relaxed = true)
    private val mockHasNotificationListenerAccessUseCase: HasNotificationListenerAccessUseCase = mockk()
    private val mockExportBackupUseCase: ExportBackupUseCase = mockk(relaxed = true)
    private val mockImportBackupUseCase: ImportBackupUseCase = mockk(relaxed = true)
    private val mockAppNavigator: AppNavigator = mockk(relaxed = true)
    private val mockContext: Context = mockk(relaxed = true)

    private val appPreferencesFlow = MutableStateFlow(defaultAppPreferences())
    private val ringerModeFlow = MutableStateFlow(AudioWarningState.NORMAL)

    private lateinit var viewModel: SettingsViewModel

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)

        every { mockObserveAppPreferencesUseCase() } returns appPreferencesFlow
        every { mockObserveRingerModeUseCase() } returns ringerModeFlow
        every { mockHasNotificationListenerAccessUseCase() } returns false
        every { mockCheckPermissionsUseCase() } returns
            PermissionState(
                hasCalendarPermission = true,
                hasPostNotificationsPermission = true,
                hasExactAlarmPermission = true,
                hasFullScreenIntentPermission = true,
                hasLocationPermission = false,
                hasBackgroundLocationPermission = false,
            )

        viewModel =
            SettingsViewModel(
                mockObserveAppPreferencesUseCase,
                mockUpdateAppPreferenceUseCase,
                mockCheckPermissionsUseCase,
                mockObserveRingerModeUseCase,
                mockHasNotificationListenerAccessUseCase,
                mockExportBackupUseCase,
                mockImportBackupUseCase,
                mockAppNavigator,
                mockContext,
            )
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun defaultAppPreferences() =
        AppPreferences(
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
            autoDismissMinutes = 5,
            isTemperatureInCelsius = true,
            isAutoJoinEnabled = false,
            isAutoFocusModeEnabled = false,
        )

    @Test
    fun `checkPermissions updates all permission flags in UI state`() =
        runTest {
            every { mockCheckPermissionsUseCase() } returns
                PermissionState(
                    hasCalendarPermission = false,
                    hasPostNotificationsPermission = false,
                    hasExactAlarmPermission = true,
                    hasFullScreenIntentPermission = true,
                    hasLocationPermission = false,
                    hasBackgroundLocationPermission = false,
                )

            viewModel.handleIntent(SettingsIntent.CheckPermissions)
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertFalse(state.hasCalendarPermission)
            assertFalse(state.hasPostNotificationsPermission)
            assertTrue(state.hasExactAlarmPermission)
            assertTrue(state.hasFullScreenIntentPermission)
        }

    @Test
    fun `dismissAutostartSuggestion sets dismissed flag in preferences`() =
        runTest {
            coEvery { mockUpdateAppPreferenceUseCase.setAutostartSuggestionDismissed(true) } just Runs

            viewModel.handleIntent(SettingsIntent.DismissAutostartSuggestion)
            advanceUntilIdle()

            coVerify { mockUpdateAppPreferenceUseCase.setAutostartSuggestionDismissed(true) }
        }

    @Test
    fun `onAlarmsToggle sets global alarm enabled status in preferences`() =
        runTest {
            coEvery { mockUpdateAppPreferenceUseCase.setGlobalAlarmEnabled(any()) } just Runs

            viewModel.handleIntent(SettingsIntent.ToggleGlobalAlarms(false))
            advanceUntilIdle()
            coVerify { mockUpdateAppPreferenceUseCase.setGlobalAlarmEnabled(false) }
        }

    @Test
    fun `onVibrateOnlyChanged persists preference`() =
        runTest {
            coEvery { mockUpdateAppPreferenceUseCase.setVibrateOnly(any()) } just Runs

            viewModel.handleIntent(SettingsIntent.ToggleVibrateOnly(true))
            advanceUntilIdle()
            coVerify { mockUpdateAppPreferenceUseCase.setVibrateOnly(true) }
        }

    @Test
    fun `onAlarmOffsetChanged calls use case`() =
        runTest {
            coEvery { mockUpdateAppPreferenceUseCase.setAlarmOffsetMinutes(any()) } just Runs
            viewModel.handleIntent(SettingsIntent.UpdateAlarmOffset(AlarmOffset.FIFTEEN_MINUTES))
            advanceUntilIdle()
            coVerify { mockUpdateAppPreferenceUseCase.setAlarmOffsetMinutes(15L) }
        }

    @Test
    fun `SkipExactAlarmPermission sets skipped flag and updates UI state`() =
        runTest {
            coEvery { mockUpdateAppPreferenceUseCase.setExactAlarmPermissionSkipped(true) } just Runs

            viewModel.handleIntent(SettingsIntent.SkipExactAlarmPermission)
            advanceUntilIdle()

            coVerify { mockUpdateAppPreferenceUseCase.setExactAlarmPermissionSkipped(true) }
            assertTrue(viewModel.uiState.value.hasExactAlarmPermission)
        }

    @Test
    fun `every preference intent is persisted`() =
        runTest {
            listOf(
                SettingsIntent.ToggleAllDayAlarms(false),
                SettingsIntent.UpdateAllDayAlarmHour(7),
                SettingsIntent.UpdateSnoozeTime(15),
                SettingsIntent.ToggleSkipWeekends(true),
                SettingsIntent.UpdateAutoDismissMinutes(3),
                SettingsIntent.ToggleLocationAlarm(true),
                SettingsIntent.ToggleAutoJoin(true),
                SettingsIntent.ToggleAutoFocusMode(true),
                SettingsIntent.ToggleEscalatingVolume(true),
                SettingsIntent.ToggleAnnounceEvent(true),
                SettingsIntent.ChangeTransportMode("walking"),
                SettingsIntent.ToggleTemperatureUnit(false),
            ).forEach { viewModel.handleIntent(it) }
            advanceUntilIdle()

            coVerify { mockUpdateAppPreferenceUseCase.setAllDayAlarmsEnabled(false) }
            coVerify { mockUpdateAppPreferenceUseCase.setAllDayAlarmHour(7) }
            coVerify { mockUpdateAppPreferenceUseCase.setSnoozeTimeMinutes(15) }
            coVerify { mockUpdateAppPreferenceUseCase.setSkipWeekendsEnabled(true) }
            coVerify { mockUpdateAppPreferenceUseCase.setAutoDismissMinutes(3) }
            coVerify { mockUpdateAppPreferenceUseCase.setLocationAlarmEnabled(true) }
            coVerify { mockUpdateAppPreferenceUseCase.setAutoJoinEnabled(true) }
            coVerify { mockUpdateAppPreferenceUseCase.setAutoFocusModeEnabled(true) }
            coVerify { mockUpdateAppPreferenceUseCase.setEscalatingVolumeEnabled(true) }
            coVerify { mockUpdateAppPreferenceUseCase.setAnnounceEventEnabled(true) }
            coVerify { mockUpdateAppPreferenceUseCase.setPreferredTransportMode("walking") }
            coVerify { mockUpdateAppPreferenceUseCase.setTemperatureInCelsius(false) }
        }

    @Test
    fun `settings screen opens and closes through the navigator`() =
        runTest {
            viewModel.handleIntent(SettingsIntent.OpenSettings)
            viewModel.handleIntent(SettingsIntent.CloseSettings)
            advanceUntilIdle()

            verify { mockAppNavigator.navigateTo(SettingsNavKey.Root) }
            verify { mockAppNavigator.popBackStack() }
        }

    @Test
    fun `a chosen ringtone is shown and effects can be consumed`() =
        runTest {
            viewModel.handleIntent(SettingsIntent.UpdateCustomRingtoneUri("content://tone"))
            viewModel.handleIntent(SettingsIntent.ConsumeEffect)
            advanceUntilIdle()

            assertEquals("content://tone", viewModel.uiState.value.customRingtoneUri)
            assertNull(viewModel.uiState.value.effect)
        }

    @Test
    fun `a previously skipped full screen permission counts as granted`() =
        runTest {
            every { mockCheckPermissionsUseCase() } returns
                PermissionState(
                    hasCalendarPermission = true,
                    hasPostNotificationsPermission = true,
                    hasExactAlarmPermission = true,
                    hasFullScreenIntentPermission = false,
                    hasLocationPermission = false,
                    hasBackgroundLocationPermission = false,
                )
            appPreferencesFlow.value = defaultAppPreferences().copy(fullScreenIntentPermissionSkipped = true)
            advanceUntilIdle()

            viewModel.handleIntent(SettingsIntent.SkipFullScreenIntentPermission)
            advanceUntilIdle()

            coVerify { mockUpdateAppPreferenceUseCase.setFullScreenIntentPermissionSkipped(true) }
            assertTrue(viewModel.uiState.value.hasFullScreenIntentPermission)
        }

    @Test
    fun `the ringer mode is shown as an audio warning`() =
        runTest {
            ringerModeFlow.value = AudioWarningState.SILENT
            advanceUntilIdle()

            assertEquals(AudioWarningState.SILENT, viewModel.uiState.value.audioWarning)
        }

    @Test
    fun `notification features are off by default and follow the stored preferences`() =
        runTest {
            advanceUntilIdle()
            assertFalse(viewModel.uiState.value.isNotificationDedupEnabled)
            assertFalse(viewModel.uiState.value.isFocusDigestEnabled)
            assertFalse(viewModel.uiState.value.isEventSuggestionsEnabled)

            appPreferencesFlow.value =
                defaultAppPreferences().copy(
                    isNotificationDedupEnabled = true,
                    isFocusDigestEnabled = true,
                    isEventSuggestionsEnabled = true,
                )
            advanceUntilIdle()

            assertTrue(viewModel.uiState.value.isNotificationDedupEnabled)
            assertTrue(viewModel.uiState.value.isFocusDigestEnabled)
            assertTrue(viewModel.uiState.value.isEventSuggestionsEnabled)
        }

    @Test
    fun `notification feature toggles are written to the preferences`() =
        runTest {
            viewModel.handleIntent(SettingsIntent.ToggleNotificationDedup(true))
            viewModel.handleIntent(SettingsIntent.ToggleFocusDigest(true))
            viewModel.handleIntent(SettingsIntent.ToggleEventSuggestions(false))
            advanceUntilIdle()

            coVerify { mockUpdateAppPreferenceUseCase.setNotificationDedupEnabled(true) }
            coVerify { mockUpdateAppPreferenceUseCase.setFocusDigestEnabled(true) }
            coVerify { mockUpdateAppPreferenceUseCase.setEventSuggestionsEnabled(false) }
        }

    @Test
    fun `checking permissions refreshes the notification access state`() =
        runTest {
            advanceUntilIdle()
            assertFalse(viewModel.uiState.value.hasNotificationListenerAccess)

            every { mockHasNotificationListenerAccessUseCase() } returns true
            viewModel.handleIntent(SettingsIntent.CheckPermissions)
            advanceUntilIdle()

            assertTrue(viewModel.uiState.value.hasNotificationListenerAccess)
        }

    @Test
    fun `custom ringtone uri is persisted and observed from preferences`() =
        runTest {
            viewModel.handleIntent(SettingsIntent.UpdateCustomRingtoneUri("content://media/tone/7"))
            advanceUntilIdle()

            coVerify { mockUpdateAppPreferenceUseCase.setCustomRingtoneUri("content://media/tone/7") }
            assertEquals("content://media/tone/7", viewModel.uiState.value.customRingtoneUri)

            appPreferencesFlow.value = defaultAppPreferences().copy(customRingtoneUri = "content://media/tone/9")
            advanceUntilIdle()

            assertEquals("content://media/tone/9", viewModel.uiState.value.customRingtoneUri)
        }

    @Test
    fun `skipped exact alarm permission from preferences updates hasExactAlarmPermission`() =
        runTest {
            every { mockCheckPermissionsUseCase() } returns
                PermissionState(
                    hasCalendarPermission = true,
                    hasPostNotificationsPermission = true,
                    hasExactAlarmPermission = false,
                    hasFullScreenIntentPermission = false,
                    hasLocationPermission = false,
                    hasBackgroundLocationPermission = false,
                )
            appPreferencesFlow.value =
                defaultAppPreferences().copy(
                    exactAlarmPermissionSkipped = true,
                    fullScreenIntentPermissionSkipped = true,
                )
            advanceUntilIdle()

            assertTrue(viewModel.uiState.value.hasExactAlarmPermission)
            assertTrue(viewModel.uiState.value.hasFullScreenIntentPermission)
        }

    @Test
    fun `vacation pause, cascade offsets, rules CRUD, and challenge preferences update repository`() =
        runTest {
            val rule =
                AlarmRule(
                    id = "r1",
                    name = "Skip standup",
                    titleContains = "standup",
                    action = AlarmRuleAction.SKIP_ALARM,
                )
            viewModel.handleIntent(SettingsIntent.UpdatePauseUntil(9_999_999L))
            viewModel.handleIntent(SettingsIntent.UpdateCascadeOffsets(listOf(60L, 15L)))
            viewModel.handleIntent(SettingsIntent.AddAlarmRule(rule))
            viewModel.handleIntent(SettingsIntent.UpdateAlarmChallengeType(AlarmChallengeType.MATH))
            viewModel.handleIntent(SettingsIntent.UpdateChallengeDifficulty(ChallengeDifficulty.HARD))
            viewModel.handleIntent(SettingsIntent.UpdateChallengeTargetCode("NFC-123"))
            advanceUntilIdle()

            coVerify { mockUpdateAppPreferenceUseCase.setPauseUntilEpochMillis(9_999_999L) }
            coVerify { mockUpdateAppPreferenceUseCase.setCascadeOffsetsMinutes(listOf(60L, 15L)) }
            coVerify { mockUpdateAppPreferenceUseCase.setAlarmRules(listOf(rule)) }
            coVerify { mockUpdateAppPreferenceUseCase.setAlarmChallengeType(AlarmChallengeType.MATH) }
            coVerify { mockUpdateAppPreferenceUseCase.setChallengeDifficulty(ChallengeDifficulty.HARD) }
            coVerify { mockUpdateAppPreferenceUseCase.setChallengeTargetCode("NFC-123") }

            appPreferencesFlow.value = defaultAppPreferences().copy(alarmRules = listOf(rule))
            advanceUntilIdle()
            viewModel.handleIntent(SettingsIntent.ToggleAlarmRule("r1", false))
            advanceUntilIdle()
            coVerify { mockUpdateAppPreferenceUseCase.setAlarmRules(listOf(rule.copy(enabled = false))) }

            viewModel.handleIntent(SettingsIntent.DeleteAlarmRule("r1"))
            advanceUntilIdle()
            coVerify { mockUpdateAppPreferenceUseCase.setAlarmRules(emptyList()) }
        }

    @Test
    fun `phase 4 toggles persist live countdown, end guard, wear wrist-only, and automation`() =
        runTest {
            viewModel.handleIntent(SettingsIntent.ToggleLiveCountdown(true))
            viewModel.handleIntent(SettingsIntent.ToggleMeetingEndGuard(true))
            viewModel.handleIntent(SettingsIntent.ToggleWearWristOnlyAlarm(true))
            viewModel.handleIntent(SettingsIntent.ToggleAutomationIntents(true))
            advanceUntilIdle()

            coVerify { mockUpdateAppPreferenceUseCase.setLiveCountdownEnabled(true) }
            coVerify { mockUpdateAppPreferenceUseCase.setMeetingEndGuardEnabled(true) }
            coVerify { mockUpdateAppPreferenceUseCase.setWearWristOnlyAlarmEnabled(true) }
            coVerify { mockUpdateAppPreferenceUseCase.setAutomationIntentsEnabled(true) }
        }
}
