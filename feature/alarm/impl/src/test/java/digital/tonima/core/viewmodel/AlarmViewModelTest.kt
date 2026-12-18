package digital.tonima.core.viewmodel

import digital.tonima.core.analytics.Analytics
import digital.tonima.core.data.usecases.AppPreferences
import digital.tonima.core.data.usecases.GetEventChecklistUseCase
import digital.tonima.core.data.usecases.ObserveAppPreferencesUseCase
import digital.tonima.core.data.usecases.ToggleChecklistItemUseCase
import digital.tonima.core.sync.WearMessagingHelper
import digital.tonima.core.viewmodel.AlarmIntent.Init
import digital.tonima.core.viewmodel.AlarmSideEffect.SendSnoozeBroadcast
import digital.tonima.kairos.core.model.AlarmChallengeType
import digital.tonima.kairos.core.model.ChallengeDifficulty
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.JUnit4

@ExperimentalCoroutinesApi
@RunWith(JUnit4::class)
class AlarmViewModelTest {
    private val testDispatcher = StandardTestDispatcher()
    private val mockAnalytics: Analytics = mockk(relaxed = true)
    private val mockWearMessagingHelper: WearMessagingHelper = mockk(relaxed = true)
    private val mockObserveAppPreferences: ObserveAppPreferencesUseCase = mockk()
    private val mockGetEventChecklist: GetEventChecklistUseCase = mockk(relaxed = true)
    private val mockToggleChecklistItem: ToggleChecklistItemUseCase = mockk(relaxed = true)
    private val prefsFlow = MutableStateFlow(mockk<AppPreferences>(relaxed = true))

    private lateinit var viewModel: AlarmViewModel

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        every { prefsFlow.value.alarmChallengeType } returns AlarmChallengeType.NONE
        every { prefsFlow.value.challengeDifficulty } returns ChallengeDifficulty.EASY
        every { prefsFlow.value.challengeTargetCode } returns null
        every { mockObserveAppPreferences() } returns prefsFlow
        viewModel =
            AlarmViewModel(
                mockAnalytics,
                mockWearMessagingHelper,
                mockObserveAppPreferences,
                mockGetEventChecklist,
                mockToggleChecklistItem,
            )
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `init populates ui state correctly`() =
        runTest {
            viewModel.handleIntent(
                Init(
                    eventTitle = "Team Standup",
                    uniqueId = 42,
                    eventId = 100L,
                    startTime = 999L,
                    meetingUrl = "https://meet.google.com/abc",
                    eventLocation = null,
                ),
            )

            val state = viewModel.uiState.value
            assertEquals("Team Standup", state.eventTitle)
            assertEquals(42, state.uniqueId)
            assertEquals(100L, state.eventId)
            assertEquals(999L, state.startTime)
            assertEquals("https://meet.google.com/abc", state.meetingUrl)
            assertTrue(state.hasMeetingUrl)
        }

    @Test
    fun `init with no meeting url sets hasMeetingUrl false`() =
        runTest {
            viewModel.handleIntent(
                Init("Event", 1, 1L, 1L, null, null),
            )

            assertFalse(viewModel.uiState.value.hasMeetingUrl)
        }

    @Test
    fun `snooze keeps the meeting, location and end time for the next ring`() =
        runTest {
            viewModel.handleIntent(Init("Daily", 10, 50L, 800L, "https://meet/x", "Room 42", 1_800L))

            viewModel.handleIntent(AlarmIntent.Snooze)

            val snooze = viewModel.uiState.value.sideEffects.filterIsInstance<SendSnoozeBroadcast>().single()
            assertEquals("https://meet/x", snooze.meetingUrl)
            assertEquals("Room 42", snooze.eventLocation)
            assertEquals(1_800L, snooze.eventEndTime)
        }

    @Test
    fun `snooze logs analytics and emits side effects`() =
        runTest {
            viewModel.handleIntent(
                Init("Daily", 10, 50L, 800L, null, null),
            )

            viewModel.handleIntent(AlarmIntent.Snooze)

            val effects = viewModel.uiState.value.sideEffects
            assertTrue(effects.any { it is SendSnoozeBroadcast })
            val snooze = effects.first { it is SendSnoozeBroadcast } as SendSnoozeBroadcast
            assertEquals("Daily", snooze.eventTitle)
            assertEquals(10, snooze.uniqueId)
            assertEquals(50L, snooze.eventId)
            assertEquals(800L, snooze.startTime)

            assertTrue(effects.any { it is AlarmSideEffect.FinishScreen })

            verify {
                mockAnalytics.logEvent(
                    Analytics.EVENT_ALARM_SNOOZE,
                    match { it[Analytics.PARAM_SOURCE] == Analytics.SOURCE_ACTIVITY },
                )
            }
            assertFalse(viewModel.didUserStopAlarm)
        }

    @Test
    fun `stop logs analytics and emits finish`() =
        runTest {
            viewModel.handleIntent(
                Init("Meeting", 5, 20L, 500L, null, null),
            )

            viewModel.handleIntent(AlarmIntent.Stop)

            val effects = viewModel.uiState.value.sideEffects
            assertTrue(effects.any { it is AlarmSideEffect.FinishScreen })

            verify {
                mockAnalytics.logEvent(
                    Analytics.EVENT_ALARM_STOP,
                    match { it[Analytics.PARAM_SOURCE] == Analytics.SOURCE_ACTIVITY },
                )
            }
            assertTrue(viewModel.didUserStopAlarm)
        }

    @Test
    fun `joinMeeting logs both analytics events and emits url and finish`() =
        runTest {
            viewModel.handleIntent(
                Init(
                    "Sprint Review",
                    7,
                    30L,
                    600L,
                    "https://meet.google.com/xyz",
                    null,
                ),
            )

            viewModel.handleIntent(AlarmIntent.JoinMeeting)

            val effects = viewModel.uiState.value.sideEffects
            assertTrue(effects.any { it is AlarmSideEffect.OpenMeetingUrl })
            assertEquals(
                "https://meet.google.com/xyz",
                (effects.first { it is AlarmSideEffect.OpenMeetingUrl } as AlarmSideEffect.OpenMeetingUrl).url,
            )

            assertTrue(effects.any { it is AlarmSideEffect.FinishScreen })

            verify {
                mockAnalytics.logEvent(
                    Analytics.EVENT_ALARM_STOP,
                    match { it["action"] == "join_meeting" },
                )
            }
            verify {
                mockAnalytics.logEvent(Analytics.EVENT_JOIN_MEETING, any())
            }
            assertTrue(viewModel.didUserStopAlarm)
        }

    @Test
    fun `joinMeeting without meeting url does not emit OpenMeetingUrl`() =
        runTest {
            viewModel.handleIntent(
                Init("Event", 1, 1L, 1L, null, null),
            )

            viewModel.handleIntent(AlarmIntent.JoinMeeting)

            val effects = viewModel.uiState.value.sideEffects
            assertTrue(effects.any { it is AlarmSideEffect.FinishScreen })
            assertFalse(effects.any { it is AlarmSideEffect.OpenMeetingUrl })
        }

    @Test
    fun `opening the map stops the alarm, dismisses the watch and shows the place`() =
        runTest {
            viewModel.handleIntent(Init("Dentista", 9, 30L, 600L, null, "Av. Paulista, 1000"))

            viewModel.handleIntent(AlarmIntent.OpenMap)
            testDispatcher.scheduler.advanceUntilIdle()

            val effects = viewModel.uiState.value.sideEffects
            assertTrue(effects.contains(AlarmSideEffect.OpenMapUrl("Av. Paulista, 1000")))
            assertTrue(effects.contains(AlarmSideEffect.FinishScreen))
            assertTrue(viewModel.didUserStopAlarm)
            verify { mockAnalytics.logEvent(Analytics.EVENT_ALARM_STOP, match { it["action"] == "open_map" }) }
            coVerify { mockWearMessagingHelper.sendDismissAlarm(9) }
        }

    @Test
    fun `opening the map without a location only closes the alarm`() =
        runTest {
            viewModel.handleIntent(Init("Call", 9, 30L, 600L, null, null))

            viewModel.handleIntent(AlarmIntent.OpenMap)

            assertEquals(listOf(AlarmSideEffect.FinishScreen), viewModel.uiState.value.sideEffects.toList())
        }

    @Test
    fun `a consumed side effect is removed`() =
        runTest {
            viewModel.handleIntent(Init("Call", 9, 30L, 600L, null, null))
            viewModel.handleIntent(AlarmIntent.Stop)

            viewModel.onSideEffectConsumed(AlarmSideEffect.FinishScreen)

            assertTrue(viewModel.uiState.value.sideEffects.none { it is AlarmSideEffect.FinishScreen })
        }

    @Test
    fun `MATH challenge blocks Stop until solved`() =
        runTest {
            viewModel.handleIntent(Init("Standup", 1, 10L, 100L, null, null, challengeTypeName = "MATH"))
            testDispatcher.scheduler.advanceUntilIdle()

            assertFalse(viewModel.uiState.value.challengeSolved)
            viewModel.handleIntent(AlarmIntent.Stop)
            assertFalse(viewModel.didUserStopAlarm)

            val parts = viewModel.uiState.value.mathQuestion.removeSuffix(" = ?").split(" + ")
            val answer = parts[0].toInt() + parts[1].toInt()
            viewModel.handleIntent(AlarmIntent.UpdateMathInput("${answer + 1}"))
            viewModel.handleIntent(AlarmIntent.SubmitMathAnswer)
            assertTrue(viewModel.uiState.value.mathError)
            assertFalse(viewModel.didUserStopAlarm)

            viewModel.handleIntent(AlarmIntent.UpdateMathInput("$answer"))
            viewModel.handleIntent(AlarmIntent.SubmitMathAnswer)
            testDispatcher.scheduler.advanceUntilIdle()

            assertTrue(viewModel.uiState.value.challengeSolved)
            assertTrue(viewModel.didUserStopAlarm)
        }

    @Test
    fun `SHAKE challenge stops alarm once required shakes reached`() =
        runTest {
            viewModel.handleIntent(Init("Standup", 2, 11L, 100L, null, null, challengeTypeName = "SHAKE"))
            testDispatcher.scheduler.advanceUntilIdle()

            val required = viewModel.uiState.value.shakesRequired
            repeat(required - 1) {
                viewModel.handleIntent(AlarmIntent.ShakeDetected)
                assertFalse(viewModel.uiState.value.challengeSolved)
            }
            viewModel.handleIntent(AlarmIntent.ShakeDetected)
            testDispatcher.scheduler.advanceUntilIdle()

            assertTrue(viewModel.uiState.value.challengeSolved)
            assertTrue(viewModel.didUserStopAlarm)
        }

    @Test
    fun `QR_OR_NFC challenge validates expected tag or code`() =
        runTest {
            every { prefsFlow.value.challengeTargetCode } returns "TAG-42"
            viewModel.handleIntent(Init("Standup", 3, 12L, 100L, null, null, challengeTypeName = "QR_OR_NFC"))
            testDispatcher.scheduler.advanceUntilIdle()

            viewModel.handleIntent(AlarmIntent.SubmitTagOrCode("WRONG"))
            assertTrue(viewModel.uiState.value.codeError)
            assertFalse(viewModel.didUserStopAlarm)

            viewModel.handleIntent(AlarmIntent.SubmitTagOrCode("tag-42"))
            testDispatcher.scheduler.advanceUntilIdle()

            assertTrue(viewModel.uiState.value.challengeSolved)
            assertTrue(viewModel.didUserStopAlarm)
        }
}
