package digital.tonima.core.viewmodel

import android.content.Context
import androidx.arch.core.executor.testing.InstantTaskExecutorRule
import digital.tonima.core.ai.AITool
import digital.tonima.core.ai.AIToolResult
import digital.tonima.core.ai.RiskLevel
import digital.tonima.core.ai.model.AIAgentResponse
import digital.tonima.core.ai.model.ChatMessage
import digital.tonima.core.ai.tools.ManageFocusModeTool
import digital.tonima.core.ai.tools.NotifyLateTool
import digital.tonima.core.ai.usecases.AskAiAgentUseCase
import digital.tonima.core.ai.usecases.ClearChatHistoryUseCase
import digital.tonima.core.ai.usecases.CreateConversationUseCase
import digital.tonima.core.ai.usecases.DeleteConversationUseCase
import digital.tonima.core.ai.usecases.GenerateDailyBriefingUseCase
import digital.tonima.core.ai.usecases.GetChatHistoryUseCase
import digital.tonima.core.ai.usecases.GetEventCategoriesUseCase
import digital.tonima.core.ai.usecases.GetRegisteredAiToolsUseCase
import digital.tonima.core.ai.usecases.InsertChatMessageUseCase
import digital.tonima.core.ai.usecases.ObserveChatHistoryUseCase
import digital.tonima.core.ai.usecases.ObserveConversationsUseCase
import digital.tonima.core.ai.usecases.ObserveDailyBriefingUseCase
import digital.tonima.core.ai.usecases.ProcessAiResponseUseCase
import digital.tonima.core.ai.usecases.SetEventCategoryUseCase
import digital.tonima.core.ai.usecases.SpeakTextUseCase
import digital.tonima.core.ai.usecases.UpdateWidgetUseCase
import digital.tonima.core.data.usecases.AddChecklistItemUseCase
import digital.tonima.core.data.usecases.CreateEventUseCase
import digital.tonima.core.data.usecases.GetAvailableCalendarsUseCase
import digital.tonima.core.data.usecases.GetEventsForMonthUseCase
import digital.tonima.core.data.usecases.RescheduleEventUseCase
import digital.tonima.core.data.usecases.ToggleFocusModeUseCase
import digital.tonima.core.data.usecases.UpdateAppPreferenceUseCase
import digital.tonima.core.database.entity.ConversationEntity
import digital.tonima.core.delegates.ProUserProvider
import digital.tonima.core.utils.LocalizedDateTime
import digital.tonima.kairos.core.R
import digital.tonima.kairos.core.model.DeviceCalendar
import digital.tonima.kairos.core.model.Event
import digital.tonima.kairos.core.navigation.AppNavigator
import digital.tonima.kairos.core.navigation.BaseIntent
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkObject
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.JUnit4
import java.time.format.DateTimeFormatter

@ExperimentalCoroutinesApi
@RunWith(JUnit4::class)
class AiViewModelToolRegressionTest {
    @get:Rule
    val instantExecutorRule = InstantTaskExecutorRule()

    private val testDispatcher = StandardTestDispatcher()

    private val mockProUserProvider: ProUserProvider = mockk(relaxed = true)
    private val mockAskAiAgentUseCase: AskAiAgentUseCase = mockk(relaxed = true)
    private val mockObserveDailyBriefingUseCase: ObserveDailyBriefingUseCase = mockk(relaxed = true)
    private val mockGenerateDailyBriefingUseCase: GenerateDailyBriefingUseCase = mockk(relaxed = true)
    private val mockGetRegisteredAiToolsUseCase: GetRegisteredAiToolsUseCase = mockk(relaxed = true)
    private val mockProcessAiResponseUseCase: ProcessAiResponseUseCase = mockk(relaxed = true)
    private val mockSpeakTextUseCase: SpeakTextUseCase = mockk(relaxed = true)
    private val mockUpdateWidgetUseCase: UpdateWidgetUseCase = mockk(relaxed = true)
    private val mockObserveChatHistoryUseCase: ObserveChatHistoryUseCase = mockk(relaxed = true)
    private val mockGetChatHistoryUseCase: GetChatHistoryUseCase = mockk(relaxed = true)
    private val mockInsertChatMessageUseCase: InsertChatMessageUseCase = mockk(relaxed = true)
    private val mockClearChatHistoryUseCase: ClearChatHistoryUseCase = mockk(relaxed = true)
    private val mockObserveConversationsUseCase: ObserveConversationsUseCase = mockk(relaxed = true)
    private val mockCreateConversationUseCase: CreateConversationUseCase = mockk(relaxed = true)
    private val mockDeleteConversationUseCase: DeleteConversationUseCase = mockk(relaxed = true)
    private val mockGetEventsForMonthUseCase: GetEventsForMonthUseCase = mockk(relaxed = true)
    private val mockToggleFocusModeUseCase: ToggleFocusModeUseCase = mockk(relaxed = true)
    private val mockCreateEventUseCase: CreateEventUseCase = mockk(relaxed = true)
    private val mockGetAvailableCalendarsUseCase: GetAvailableCalendarsUseCase = mockk(relaxed = true)
    private val mockRescheduleEventUseCase: RescheduleEventUseCase = mockk(relaxed = true)
    private val mockUpdateAppPreferenceUseCase: UpdateAppPreferenceUseCase = mockk(relaxed = true)
    private val mockAppNavigator: AppNavigator = mockk(relaxed = true)
    private val mockAddChecklistItemUseCase: AddChecklistItemUseCase = mockk(relaxed = true)
    private val mockSetEventCategoryUseCase: SetEventCategoryUseCase = mockk(relaxed = true)
    private val mockGetEventCategoriesUseCase: GetEventCategoriesUseCase = mockk(relaxed = true)
    private val mockContext: Context = mockk(relaxed = true)

    private val fakeChatHistory = mutableListOf<ChatMessage>()
    private val fakeChatHistoryFlow = MutableStateFlow<List<ChatMessage>>(emptyList())

    private lateinit var viewModel: AiViewModel

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        mockkObject(LocalizedDateTime)
        every { LocalizedDateTime.time(any()) } returns DateTimeFormatter.ofPattern("HH:mm")
        every { LocalizedDateTime.numericDateAndTime(any()) } returns DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
        fakeChatHistory.clear()
        fakeChatHistoryFlow.value = emptyList()

        every { mockProUserProvider.isProUser } returns MutableStateFlow(false)
        every { mockProUserProvider.isAiUser } returns MutableStateFlow(false)
        every { mockObserveDailyBriefingUseCase() } returns MutableStateFlow(null)
        every { mockObserveConversationsUseCase() } returns MutableStateFlow<List<ConversationEntity>>(emptyList())
        coEvery { mockCreateConversationUseCase(any()) } returns 1L
        coEvery { mockGetAvailableCalendarsUseCase() } returns
            listOf(DeviceCalendar(id = 1L, displayName = "Primary", accountName = "user", isWritable = true))
        every { mockObserveChatHistoryUseCase(any()) } returns fakeChatHistoryFlow
        coEvery { mockGetChatHistoryUseCase(any()) } answers { fakeChatHistory.toList() }
        coEvery { mockInsertChatMessageUseCase(any(), any()) } answers {
            fakeChatHistory.add(secondArg())
            fakeChatHistoryFlow.value = fakeChatHistory.toList()
            1L
        }

        viewModel =
            AiViewModel(
                proUserProvider = mockProUserProvider,
                askAiAgentUseCase = mockAskAiAgentUseCase,
                observeDailyBriefingUseCase = mockObserveDailyBriefingUseCase,
                generateDailyBriefingUseCase = mockGenerateDailyBriefingUseCase,
                getRegisteredAiToolsUseCase = mockGetRegisteredAiToolsUseCase,
                processAiResponseUseCase = mockProcessAiResponseUseCase,
                speakTextUseCase = mockSpeakTextUseCase,
                updateWidgetUseCase = mockUpdateWidgetUseCase,
                observeChatHistoryUseCase = mockObserveChatHistoryUseCase,
                getChatHistoryUseCase = mockGetChatHistoryUseCase,
                insertChatMessageUseCase = mockInsertChatMessageUseCase,
                clearChatHistoryUseCase = mockClearChatHistoryUseCase,
                observeConversationsUseCase = mockObserveConversationsUseCase,
                createConversationUseCase = mockCreateConversationUseCase,
                deleteConversationUseCase = mockDeleteConversationUseCase,
                getEventsForMonthUseCase = mockGetEventsForMonthUseCase,
                toggleFocusModeUseCase = mockToggleFocusModeUseCase,
                createEventUseCase = mockCreateEventUseCase,
                getAvailableCalendarsUseCase = mockGetAvailableCalendarsUseCase,
                rescheduleEventUseCase = mockRescheduleEventUseCase,
                updateAppPreferenceUseCase = mockUpdateAppPreferenceUseCase,
                addChecklistItemUseCase = mockAddChecklistItemUseCase,
                setEventCategoryUseCase = mockSetEventCategoryUseCase,
                getEventCategoriesUseCase = mockGetEventCategoriesUseCase,
                appNavigator = mockAppNavigator,
                appContext = mockContext,
            )
    }

    @After
    fun tearDown() {
        unmockkObject(LocalizedDateTime)
        Dispatchers.resetMain()
    }

    @Test
    fun `RejectPendingAction inserts rejected_by_user FunctionResponse`() =
        runTest {
            callTool(
                RiskLevel.CRITICAL,
                "create_event",
                EventIntent.CreateEvent(1L, "Meeting", null, null, 1000L, 2000L, false),
            )

            viewModel.handleIntent(AiIntent.RejectPendingAction)
            runCurrent()

            assertNull(viewModel.uiState.value.pendingAIAction)
            assertTrue(
                fakeChatHistory.any {
                    it is ChatMessage.FunctionResponse &&
                        it.name == "create_event" &&
                        it.response["status"] == "rejected_by_user"
                },
            )
        }

    @Test
    fun `ToggleGlobalAlarms tool invokes updateAppPreferenceUseCase`() =
        runTest {
            callTool(RiskLevel.SAFE, "toggle_global_alarms", SettingsIntent.ToggleGlobalAlarms(false))

            coVerify { mockUpdateAppPreferenceUseCase.setGlobalAlarmEnabled(false) }
        }

    @Test
    fun `SearchQueryChanged tool returns matching events in FunctionResponse`() =
        runTest {
            coEvery { mockGetEventsForMonthUseCase(any()) } returns
                listOf(
                    Event(id = 10L, title = "Dentist Checkup", startTime = 1000L, endTime = 2000L),
                    Event(id = 11L, title = "Team Lunch", startTime = 3000L, endTime = 4000L),
                )

            callTool(RiskLevel.SAFE, "search_events", EventIntent.SearchQueryChanged("dentist"))

            val response =
                fakeChatHistory.filterIsInstance<ChatMessage.FunctionResponse>().last {
                    it.name == "search_events"
                }
            assertEquals(1, response.response["count"])
            assertTrue((response.response["events"] as String).contains("Dentist Checkup"))
        }

    @Test
    fun `recursive tool calls stop at MAX_TOOL_CALL_DEPTH`() =
        runTest {
            val safeTool =
                mockk<AITool>(relaxed = true) {
                    every { riskLevel } returns RiskLevel.SAFE
                    every { name } returns "toggle_global_alarms"
                }
            coEvery {
                mockProcessAiResponseUseCase("toggle_global_alarms", any())
            } returns AIToolResult.Success(safeTool, SettingsIntent.ToggleGlobalAlarms(true))
            every { mockAskAiAgentUseCase(any(), any(), any(), any(), any()) } returns
                flowOf(AIAgentResponse.FunctionCall("toggle_global_alarms", emptyMap()))

            viewModel.handleIntent(AiIntent.AskAi("Loop forever", "en"))
            runCurrent()

            coVerify(exactly = 5) { mockAskAiAgentUseCase(any(), any(), any(), any(), any()) }
        }

    @Test
    fun `ManageFocusModeTool EventIntent ToggleFocusMode is handled instead of falling into unhandled`() =
        runTest {
            every { mockToggleFocusModeUseCase(true) } returns Result.success(Unit)
            val tool = ManageFocusModeTool()
            val intent = tool.parseArguments(mapOf("enabled" to true))!!

            callTool(tool.riskLevel, tool.name, intent)

            verify { mockToggleFocusModeUseCase(true) }
            val response = fakeChatHistory.filterIsInstance<ChatMessage.FunctionResponse>().last()
            assertEquals("success", response.response["status"])
        }

    @Test
    fun `NotifyLateTool EventIntent NotifyRunningLate is handled and emits snackbar`() =
        runTest {
            val tool = NotifyLateTool()
            val intent = tool.parseArguments(mapOf("event_id" to "7", "message" to "5 min late"))!!

            callTool(tool.riskLevel, tool.name, intent)

            assertTrue(viewModel.uiState.value.effect is AiSideEffect.ShowSnackbar)
            val response = fakeChatHistory.filterIsInstance<ChatMessage.FunctionResponse>().last()
            assertEquals("success", response.response["status"])
        }

    @Test
    fun `PauseAlarms sets and clears vacation pause preference`() =
        runTest {
            callTool(RiskLevel.MODERATE, "pause_alarms", AiIntent.PauseAlarms(4))
            coVerify { mockUpdateAppPreferenceUseCase.setPauseUntilEpochMillis(match { it > 0L }) }

            callTool(RiskLevel.MODERATE, "pause_alarms", AiIntent.PauseAlarms(0))
            coVerify { mockUpdateAppPreferenceUseCase.setPauseUntilEpochMillis(null) }
        }

    @Test
    fun `AddChecklistItem persists item through AddChecklistItemUseCase`() =
        runTest {
            coEvery { mockAddChecklistItemUseCase(42L, "Bring passport") } returns 10L

            callTool(RiskLevel.MODERATE, "add_checklist_item", AiIntent.AddChecklistItem("42", "Bring passport"))

            coVerify { mockAddChecklistItemUseCase(42L, "Bring passport") }
            val response = fakeChatHistory.filterIsInstance<ChatMessage.FunctionResponse>().last()
            assertEquals("success", response.response["status"])
        }

    @Test
    fun `RejectPendingAction records rejection and resumes model turn`() =
        runTest {
            val tool =
                mockk<AITool>(relaxed = true) {
                    every { riskLevel } returns RiskLevel.CRITICAL
                    every { name } returns "create_focus_block"
                }
            coEvery { mockProcessAiResponseUseCase("create_focus_block", any()) } returns
                AIToolResult.Success(tool, AiIntent.CreateFocusBlock(1_000L, 2_000L))
            every { mockAskAiAgentUseCase(any(), any(), any(), any(), any(), any()) } returnsMany
                listOf(
                    flowOf(AIAgentResponse.FunctionCall("create_focus_block", emptyMap())),
                    flowOf(AIAgentResponse.Text("Okay, cancelled.")),
                )

            viewModel.handleIntent(AiIntent.AskAi("Block focus", "en"))
            runCurrent()
            viewModel.handleIntent(AiIntent.RejectPendingAction)
            runCurrent()

            assertTrue(
                fakeChatHistory.any {
                    it is ChatMessage.FunctionResponse && it.response["status"] == "rejected_by_user"
                },
            )
            coVerify(exactly = 2) { mockAskAiAgentUseCase(any(), any(), any(), any(), any(), any()) }
        }

    @Test
    fun `StopGeneration cancels active stream and clears asking state`() =
        runTest {
            every { mockAskAiAgentUseCase(any(), any(), any(), any(), any(), any()) } returns
                flow {
                    emit(AIAgentResponse.Text("Partial"))
                    delay(10_000L)
                }

            viewModel.handleIntent(AiIntent.AskAi("Hello", "en"))
            runCurrent()
            assertTrue(viewModel.uiState.value.isAskingAi)

            viewModel.handleIntent(AiIntent.StopGeneration)
            runCurrent()

            assertEquals(false, viewModel.uiState.value.isAskingAi)
            assertNull(viewModel.uiState.value.streamingText)
        }

    @Test
    fun `RescheduleEvent and CreateFocusBlock emit specific confirmation prompts`() =
        runTest {
            val rescheduleTool =
                mockk<AITool>(relaxed = true) {
                    every { riskLevel } returns RiskLevel.CRITICAL
                    every { name } returns "reschedule_event"
                }
            coEvery { mockProcessAiResponseUseCase("reschedule_event", any()) } returns
                AIToolResult.Success(rescheduleTool, AiIntent.RescheduleEvent("5", 10_000L, 20_000L))
            every { mockAskAiAgentUseCase(any(), any(), any(), any(), any(), any()) } returns
                flowOf(AIAgentResponse.FunctionCall("reschedule_event", emptyMap()))

            viewModel.handleIntent(AiIntent.AskAi("Move event", "en"))
            runCurrent()

            val confirm = viewModel.uiState.value.effect as AiSideEffect.RequireUserConfirmation
            assertEquals(
                R.string.ai_agent_reschedule_confirmation,
                (confirm.message as UiText.StringResource).resId,
            )

            viewModel.handleIntent(AiIntent.ConsumeEffect)
            val focusTool =
                mockk<AITool>(relaxed = true) {
                    every { riskLevel } returns RiskLevel.CRITICAL
                    every { name } returns "suggest_focus_blocks"
                }
            coEvery { mockProcessAiResponseUseCase("suggest_focus_blocks", any()) } returns
                AIToolResult.Success(focusTool, AiIntent.CreateFocusBlock(10_000L, 20_000L))
            every { mockAskAiAgentUseCase(any(), any(), any(), any(), any(), any()) } returns
                flowOf(AIAgentResponse.FunctionCall("suggest_focus_blocks", emptyMap()))

            viewModel.handleIntent(AiIntent.AskAi("Add focus", "en"))
            runCurrent()

            val focusConfirm = viewModel.uiState.value.effect as AiSideEffect.RequireUserConfirmation
            assertEquals(
                R.string.ai_agent_focus_block_confirmation,
                (focusConfirm.message as UiText.StringResource).resId,
            )
        }

    private fun TestScope.callTool(
        riskLevel: RiskLevel,
        toolName: String,
        intent: BaseIntent,
    ) {
        val tool =
            mockk<AITool>(relaxed = true) {
                every { this@mockk.riskLevel } returns riskLevel
                every { name } returns toolName
            }
        coEvery { mockProcessAiResponseUseCase(toolName, any()) } returns AIToolResult.Success(tool, intent)
        every { mockAskAiAgentUseCase(any(), any(), any(), any(), any()) } returnsMany
            listOf(
                flowOf(AIAgentResponse.FunctionCall(toolName, emptyMap())),
                flowOf(AIAgentResponse.Text("Pronto.")),
            )
        viewModel.handleIntent(AiIntent.AskAi("Use $toolName", "pt"))
        runCurrent()
    }
}
