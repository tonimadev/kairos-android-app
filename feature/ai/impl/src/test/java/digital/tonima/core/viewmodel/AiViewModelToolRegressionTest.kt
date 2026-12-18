package digital.tonima.core.viewmodel

import androidx.arch.core.executor.testing.InstantTaskExecutorRule
import digital.tonima.core.ai.AITool
import digital.tonima.core.ai.AIToolResult
import digital.tonima.core.ai.RiskLevel
import digital.tonima.core.ai.model.AIAgentResponse
import digital.tonima.core.ai.model.ChatMessage
import digital.tonima.core.ai.usecases.AskAiAgentUseCase
import digital.tonima.core.ai.usecases.ClearChatHistoryUseCase
import digital.tonima.core.ai.usecases.CreateConversationUseCase
import digital.tonima.core.ai.usecases.DeleteConversationUseCase
import digital.tonima.core.ai.usecases.GenerateDailyBriefingUseCase
import digital.tonima.core.ai.usecases.GetChatHistoryUseCase
import digital.tonima.core.ai.usecases.GetRegisteredAiToolsUseCase
import digital.tonima.core.ai.usecases.InsertChatMessageUseCase
import digital.tonima.core.ai.usecases.ObserveChatHistoryUseCase
import digital.tonima.core.ai.usecases.ObserveConversationsUseCase
import digital.tonima.core.ai.usecases.ObserveDailyBriefingUseCase
import digital.tonima.core.ai.usecases.ProcessAiResponseUseCase
import digital.tonima.core.ai.usecases.SpeakTextUseCase
import digital.tonima.core.ai.usecases.UpdateWidgetUseCase
import digital.tonima.core.data.usecases.CreateEventUseCase
import digital.tonima.core.data.usecases.GetAvailableCalendarsUseCase
import digital.tonima.core.data.usecases.GetEventsForMonthUseCase
import digital.tonima.core.data.usecases.RescheduleEventUseCase
import digital.tonima.core.data.usecases.ToggleFocusModeUseCase
import digital.tonima.core.data.usecases.UpdateAppPreferenceUseCase
import digital.tonima.core.database.entity.ConversationEntity
import digital.tonima.core.delegates.ProUserProvider
import digital.tonima.kairos.core.model.DeviceCalendar
import digital.tonima.kairos.core.model.Event
import digital.tonima.kairos.core.navigation.AppNavigator
import digital.tonima.kairos.core.navigation.BaseIntent
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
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

    private val fakeChatHistory = mutableListOf<ChatMessage>()
    private val fakeChatHistoryFlow = MutableStateFlow<List<ChatMessage>>(emptyList())

    private lateinit var viewModel: AiViewModel

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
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
                appNavigator = mockAppNavigator,
            )
    }

    @After
    fun tearDown() {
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
