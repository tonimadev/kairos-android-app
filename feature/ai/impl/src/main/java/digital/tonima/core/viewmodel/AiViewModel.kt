package digital.tonima.core.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import digital.tonima.core.ai.AITool
import digital.tonima.core.ai.AIToolResult.InvalidArguments
import digital.tonima.core.ai.AIToolResult.Success
import digital.tonima.core.ai.AIToolResult.ToolNotFound
import digital.tonima.core.ai.RiskLevel
import digital.tonima.core.ai.ScheduleAnalyzer
import digital.tonima.core.ai.model.AIAgentResponse
import digital.tonima.core.ai.model.AiAttachment
import digital.tonima.core.ai.model.ChatMessage
import digital.tonima.core.ai.model.ChatMessage.FunctionResponse
import digital.tonima.core.ai.model.ChatMessage.Text
import digital.tonima.core.ai.usecases.AskAiAgentUseCase
import digital.tonima.core.ai.usecases.BriefingResult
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
import digital.tonima.core.data.usecases.RescheduleResult
import digital.tonima.core.data.usecases.ToggleFocusModeUseCase
import digital.tonima.core.data.usecases.UpdateAppPreferenceUseCase
import digital.tonima.core.delegates.ProUserProvider
import digital.tonima.core.service.AlarmSchedulingWorker
import digital.tonima.core.utils.LocalizedDateTime
import digital.tonima.core.utils.localDate
import digital.tonima.core.viewmodel.AiIntent.AddChecklistItem
import digital.tonima.core.viewmodel.AiIntent.AnalyzeSchedule
import digital.tonima.core.viewmodel.AiIntent.ApprovePendingAction
import digital.tonima.core.viewmodel.AiIntent.AskAi
import digital.tonima.core.viewmodel.AiIntent.CategorizeEvent
import digital.tonima.core.viewmodel.AiIntent.ClearAiResponse
import digital.tonima.core.viewmodel.AiIntent.ClearVoiceEventData
import digital.tonima.core.viewmodel.AiIntent.CloseChatDetail
import digital.tonima.core.viewmodel.AiIntent.CloseChatHistoryScreen
import digital.tonima.core.viewmodel.AiIntent.ConsumeEffect
import digital.tonima.core.viewmodel.AiIntent.CreateFocusBlock
import digital.tonima.core.viewmodel.AiIntent.CreateNewChat
import digital.tonima.core.viewmodel.AiIntent.DeleteChat
import digital.tonima.core.viewmodel.AiIntent.DismissAiSuggestionsDialog
import digital.tonima.core.viewmodel.AiIntent.GenerateDailyBriefing
import digital.tonima.core.viewmodel.AiIntent.NotifyRunningLate
import digital.tonima.core.viewmodel.AiIntent.OpenChatDetail
import digital.tonima.core.viewmodel.AiIntent.OpenChatHistoryScreen
import digital.tonima.core.viewmodel.AiIntent.PauseAlarms
import digital.tonima.core.viewmodel.AiIntent.RejectPendingAction
import digital.tonima.core.viewmodel.AiIntent.RescheduleEvent
import digital.tonima.core.viewmodel.AiIntent.ShowAiSuggestionsDialog
import digital.tonima.core.viewmodel.AiIntent.SpeakAiResponse
import digital.tonima.core.viewmodel.AiIntent.StopGeneration
import digital.tonima.core.viewmodel.AiIntent.StopSpeaking
import digital.tonima.core.viewmodel.AiIntent.ToggleFocusMode
import digital.tonima.core.viewmodel.AiSideEffect.AIToolError
import digital.tonima.core.viewmodel.AiSideEffect.CalendarEventCreated
import digital.tonima.core.viewmodel.AiSideEffect.CalendarEventUpdated
import digital.tonima.core.viewmodel.AiSideEffect.RequireUserConfirmation
import digital.tonima.core.viewmodel.AiSideEffect.ShowSnackbar
import digital.tonima.core.viewmodel.SettingsIntent.ToggleGlobalAlarms
import digital.tonima.core.viewmodel.UiText.StringResource
import digital.tonima.feature.ai.bridge.AiNavKey
import digital.tonima.kairos.core.R
import digital.tonima.kairos.core.R.string.ai_agent_create_event_confirmation
import digital.tonima.kairos.core.R.string.ai_agent_create_event_with_location_confirmation
import digital.tonima.kairos.core.R.string.ai_agent_invalid_args
import digital.tonima.kairos.core.R.string.ai_agent_snackbar_executed
import digital.tonima.kairos.core.R.string.ai_agent_tool_not_found
import digital.tonima.kairos.core.model.Event
import digital.tonima.kairos.core.navigation.AppNavigator
import digital.tonima.kairos.core.navigation.BaseIntent
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import logcat.logcat
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth.now
import java.time.ZoneId
import java.util.Locale.getDefault
import javax.inject.Inject

@HiltViewModel
@Suppress("LongParameterList")
class AiViewModel
    @Inject
    constructor(
        proUserProvider: ProUserProvider,
        private val askAiAgentUseCase: AskAiAgentUseCase,
        private val observeDailyBriefingUseCase: ObserveDailyBriefingUseCase,
        private val generateDailyBriefingUseCase: GenerateDailyBriefingUseCase,
        private val getRegisteredAiToolsUseCase: GetRegisteredAiToolsUseCase,
        private val processAiResponseUseCase: ProcessAiResponseUseCase,
        private val speakTextUseCase: SpeakTextUseCase,
        private val updateWidgetUseCase: UpdateWidgetUseCase,
        private val observeChatHistoryUseCase: ObserveChatHistoryUseCase,
        private val getChatHistoryUseCase: GetChatHistoryUseCase,
        private val insertChatMessageUseCase: InsertChatMessageUseCase,
        private val clearChatHistoryUseCase: ClearChatHistoryUseCase,
        private val observeConversationsUseCase: ObserveConversationsUseCase,
        private val createConversationUseCase: CreateConversationUseCase,
        private val deleteConversationUseCase: DeleteConversationUseCase,
        private val getEventsForMonthUseCase: GetEventsForMonthUseCase,
        private val toggleFocusModeUseCase: ToggleFocusModeUseCase,
        private val createEventUseCase: CreateEventUseCase,
        private val getAvailableCalendarsUseCase: GetAvailableCalendarsUseCase,
        private val rescheduleEventUseCase: RescheduleEventUseCase,
        private val updateAppPreferenceUseCase: UpdateAppPreferenceUseCase,
        private val addChecklistItemUseCase: AddChecklistItemUseCase,
        private val setEventCategoryUseCase: SetEventCategoryUseCase,
        private val getEventCategoriesUseCase: GetEventCategoriesUseCase,
        private val appNavigator: AppNavigator,
        @ApplicationContext private val appContext: Context,
    ) : ViewModel(), ProUserProvider by proUserProvider {
        private val _uiState = MutableStateFlow(AiUiState())
        val uiState = _uiState.asStateFlow()

        val effect = uiState.map { it.effect }.distinctUntilChanged()

        private var chatHistoryJob: Job? = null
        private var askAiJob: Job? = null
        private var pendingToolCall: PendingToolCall? = null

        init {
            observeDailyBriefing()
            observeConversations()
        }

        fun handleIntent(intent: AiIntent) {
            viewModelScope.launch {
                when (intent) {
                    is ConsumeEffect -> _uiState.update { it.copy(effect = null) }
                    is AskAi -> askAi(intent.question, intent.language, attachment = intent.attachment)
                    StopGeneration -> askAiJob?.cancel()
                    is GenerateDailyBriefing -> generateDailyBriefing(intent.language)
                    SpeakAiResponse -> speakAiResponse()
                    StopSpeaking -> stopSpeaking()
                    ClearAiResponse -> clearAiResponse()
                    ClearVoiceEventData -> _uiState.update { it.copy(voiceEventData = null) }
                    OpenChatHistoryScreen -> appNavigator.navigateTo(AiNavKey.ChatHistory)
                    CloseChatHistoryScreen -> {
                        _uiState.update {
                            it.copy(selectedConversationId = null)
                        }
                        askAiJob?.cancel()
                        chatHistoryJob?.cancel()
                        appNavigator.popBackStack()
                    }
                    is OpenChatDetail -> {
                        askAiJob?.cancel()
                        _uiState.update { it.copy(selectedConversationId = intent.conversationId) }
                        observeChatHistory(intent.conversationId)
                        appNavigator.navigateTo(AiNavKey.ChatDetail(intent.conversationId))
                    }
                    CloseChatDetail -> {
                        _uiState.update { it.copy(selectedConversationId = null) }
                        askAiJob?.cancel()
                        chatHistoryJob?.cancel()
                        appNavigator.popBackStack()
                    }
                    is CreateNewChat -> {
                        askAiJob?.cancel()
                        val id = createConversationUseCase(intent.title)
                        _uiState.update { it.copy(selectedConversationId = id) }
                        observeChatHistory(id)
                        appNavigator.navigateTo(AiNavKey.ChatDetail(id))
                        if (!intent.initialQuestion.isNullOrBlank()) {
                            askAi(intent.initialQuestion, intent.language)
                        }
                    }
                    is DeleteChat -> {
                        deleteConversationUseCase(intent.conversationId)
                        if (_uiState.value.selectedConversationId == intent.conversationId) {
                            handleIntent(CloseChatDetail)
                        }
                    }
                    ApprovePendingAction -> executePendingAction()
                    RejectPendingAction -> rejectPendingAction()
                    is NotifyRunningLate -> handleNotifyRunningLate(intent.message)
                    is ToggleFocusMode -> handleToggleFocusMode(intent.enabled)
                    is PauseAlarms -> handleMappedIntent(intent)
                    is AddChecklistItem -> handleMappedIntent(intent)
                    is CreateFocusBlock -> handleCreateFocusBlock(intent)
                    ShowAiSuggestionsDialog ->
                        _uiState.update {
                            it.copy(showAiSuggestionsDialog = true)
                        }
                    DismissAiSuggestionsDialog ->
                        _uiState.update {
                            it.copy(showAiSuggestionsDialog = false)
                        }
                    is AnalyzeSchedule -> handleMappedIntent(intent)
                    is CategorizeEvent -> handleMappedIntent(intent)
                    is RescheduleEvent -> handleMappedIntent(intent)
                }
            }
        }

        private fun observeDailyBriefing() {
            observeDailyBriefingUseCase().onEach { briefing ->
                _uiState.update { it.copy(dailyBriefing = briefing) }
            }.launchIn(viewModelScope)
        }

        private fun observeConversations() {
            observeConversationsUseCase().onEach { list ->
                _uiState.update { it.copy(conversations = list) }
            }.launchIn(viewModelScope)
        }

        private fun observeChatHistory(conversationId: Long) {
            chatHistoryJob?.cancel()
            chatHistoryJob =
                observeChatHistoryUseCase(conversationId).onEach { messages ->
                    _uiState.update { it.copy(chatHistory = messages) }
                }.launchIn(viewModelScope)
        }

        override fun onCleared() {
            super.onCleared()
            speakTextUseCase.stop()
        }

        private fun askAi(
            question: String?,
            language: String = getDefault().language,
            depth: Int = 0,
            attachment: AiAttachment? = null,
        ) {
            if (depth == 0 && askAiJob?.isActive == true) return
            askAiJob =
                viewModelScope.launch {
                    try {
                        runAskAi(question, language, depth, attachment)
                    } finally {
                        // Also runs when the answer is cancelled or fails: never leave the UI "asking".
                        _uiState.update { it.copy(isAskingAi = false, streamingText = null) }
                    }
                }
        }

        private suspend fun runAskAi(
            question: String?,
            language: String,
            depth: Int,
            attachment: AiAttachment? = null,
        ) {
            var convId = _uiState.value.selectedConversationId
            if (convId == null) {
                convId = createConversationUseCase(conversationTitle(question))
                _uiState.update { it.copy(selectedConversationId = convId) }
                observeChatHistory(convId)
            }

            val currentHistory = getChatHistoryUseCase(convId)

            if (!question.isNullOrBlank()) {
                val stored =
                    if (attachment != null) {
                        "${appContext.getString(R.string.chat_image_attached)}\n$question"
                    } else {
                        question
                    }
                insertChatMessageUseCase(convId, Text(ChatMessage.Role.USER, stored))
            }

            _uiState.update {
                it.copy(
                    isAskingAi = true,
                    aiResponse = null,
                    lastAiQuestion = question ?: it.lastAiQuestion,
                )
            }

            var finalResponse: AIAgentResponse = AIAgentResponse.Empty
            val functionCalls = mutableListOf<AIAgentResponse.FunctionCall>()
            askAiAgentUseCase(
                loadContextEvents(),
                question,
                language,
                getRegisteredAiToolsUseCase(),
                currentHistory,
                attachment,
            ).collect { response ->
                when (response) {
                    is AIAgentResponse.Text -> {
                        finalResponse = response
                        _uiState.update { it.copy(streamingText = response.content) }
                    }
                    // The model may request several tools in one turn; every one of them is answered.
                    is AIAgentResponse.FunctionCall -> functionCalls += response
                    else -> finalResponse = response
                }
            }

            if (functionCalls.isNotEmpty()) {
                handleFunctionCalls(convId, functionCalls, language, depth)
                return
            }
            when (val response = finalResponse) {
                is AIAgentResponse.Text -> {
                    insertChatMessageUseCase(convId, Text(ChatMessage.Role.ASSISTANT, response.content))
                    processAiResponse(response.content)
                }
                is AIAgentResponse.Error -> _uiState.update { it.copy(effect = AIToolError(response.message)) }
                is AIAgentResponse.FunctionCall, is AIAgentResponse.Empty -> Unit
            }
        }

        private fun conversationTitle(question: String?): String =
            question?.trim()?.takeIf { it.isNotEmpty() }?.take(MAX_TITLE_LENGTH)
                ?: appContext.getString(R.string.new_conversation_title)

        /**
         * Events the model can see: the current and the next month, so that the last days of a
         * month still show the following week.
         */
        private suspend fun loadContextEvents(): List<Event> {
            val month = now()
            return (
                getEventsForMonthUseCase(month.atDay(1).toEpochDay()) +
                    getEventsForMonthUseCase(month.plusMonths(1).atDay(1).toEpochDay())
            ).distinctBy { it.id to it.startTime }
        }

        private suspend fun handleFunctionCalls(
            convId: Long,
            calls: List<AIAgentResponse.FunctionCall>,
            language: String,
            depth: Int,
        ) {
            calls.forEachIndexed { index, call ->
                insertChatMessageUseCase(convId, ChatMessage.FunctionCall(call.name, call.args.toMap()))
                val waitingForUser =
                    onAIFunctionCalled(
                        convId = convId,
                        toolName = call.name,
                        args = call.args,
                        language = language,
                        depth = depth,
                        resumeModel = index == calls.lastIndex,
                    )
                if (waitingForUser) return
            }
        }

        private fun processAiResponse(response: String) {
            val trimmedResponse = response.trim()
            val hasJsonStart = trimmedResponse.contains("\"title\":") && trimmedResponse.contains("{")

            if (hasJsonStart) {
                parseVoiceEventData(trimmedResponse)?.let { voiceEventData ->
                    _uiState.update { it.copy(voiceEventData = voiceEventData) }
                    // In EventViewModel this triggered ShowCreateEventDialog.
                    // We'll let the UI observe voiceEventData.
                    return
                }
            }
            _uiState.update { it.copy(aiResponse = response) }
            speak(response)
        }

        private fun parseVoiceEventData(jsonStr: String): VoiceEventData? =
            try {
                val startIdx = jsonStr.indexOf('{')
                val endIdx = jsonStr.lastIndexOf('}')
                if (startIdx == -1 || endIdx <= startIdx) return null
                val obj = Json.parseToJsonElement(jsonStr.substring(startIdx, endIdx + 1)).jsonObject
                val title = obj["title"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return null
                VoiceEventData(
                    title = title,
                    description = obj["description"]?.jsonPrimitive?.contentOrNull,
                    location = obj["location"]?.jsonPrimitive?.contentOrNull,
                    startTime = obj["startTime"]?.jsonPrimitive?.longOrNull,
                    endTime = obj["endTime"]?.jsonPrimitive?.longOrNull,
                    isAllDay = obj["isAllDay"]?.jsonPrimitive?.booleanOrNull ?: false,
                )
            } catch (_: IllegalArgumentException) {
                null
            }

        private fun speak(text: String) {
            _uiState.update { it.copy(isSpeaking = true) }
            speakTextUseCase(text) { _uiState.update { it.copy(isSpeaking = false) } }
        }

        private fun speakAiResponse() {
            _uiState.value.aiResponse?.let { speak(it) }
        }

        private fun stopSpeaking() {
            speakTextUseCase.stop()
            _uiState.update { it.copy(isSpeaking = false) }
        }

        private fun clearAiResponse() {
            viewModelScope.launch {
                val convId = _uiState.value.selectedConversationId
                if (convId != null) {
                    clearChatHistoryUseCase(convId)
                }
                _uiState.update {
                    it.copy(
                        aiResponse = null,
                        chatHistory = emptyList(),
                        lastAiQuestion = null,
                    )
                }
                stopSpeaking()
            }
        }

        private fun generateDailyBriefing(language: String) {
            // This needs events. In original it used events from uiState.
            // We'll fetch them here.
            viewModelScope.launch {
                _uiState.update { it.copy(isGeneratingBriefing = true) }
                val today = LocalDate.now()
                val eventsToday =
                    getEventsForMonthUseCase(now().atDay(1).toEpochDay())
                        .filter { it.localDate() == today }
                when (val result = generateDailyBriefingUseCase(eventsToday, language)) {
                    is BriefingResult.Success -> updateWidgetUseCase.updateDailyBriefingWidget()
                    is BriefingResult.Cached -> Unit
                    is BriefingResult.Error -> {
                        _uiState.update { it.copy(effect = AIToolError(result.message)) }
                    }
                }
                _uiState.update { it.copy(isGeneratingBriefing = false) }
            }
        }

        /** @return true when the turn is paused waiting for the user to confirm a critical action. */
        private suspend fun onAIFunctionCalled(
            convId: Long,
            toolName: String,
            args: Map<String, Any?>,
            language: String,
            depth: Int,
            resumeModel: Boolean,
        ): Boolean {
            when (val result = processAiResponseUseCase(toolName, args)) {
                is Success -> {
                    if (result.tool.riskLevel == RiskLevel.CRITICAL) {
                        pendingToolCall =
                            PendingToolCall(
                                convId = convId,
                                toolName = toolName,
                                language = language,
                                depth = depth,
                                intent = result.intent,
                            )
                        val message = formatConfirmationMessage(result.tool, result.intent)
                        _uiState.update {
                            it.copy(
                                pendingAIAction = result.intent,
                                effect =
                                    RequireUserConfirmation(
                                        title = StringResource(R.string.ai_agent_confirmation_title),
                                        message = message,
                                    ),
                            )
                        }
                        return true
                    }
                    val toolResponse = routeSafeOrModerate(result)
                    insertChatMessageUseCase(convId, FunctionResponse(toolName, toolResponse))
                }
                is ToolNotFound -> {
                    insertChatMessageUseCase(convId, FunctionResponse(toolName, mapOf("error" to "Tool not found")))
                    _uiState.update {
                        it.copy(effect = AIToolError(StringResource(ai_agent_tool_not_found, listOf(result.toolName))))
                    }
                }
                is InvalidArguments -> {
                    insertChatMessageUseCase(convId, FunctionResponse(toolName, mapOf("error" to "Invalid arguments")))
                    _uiState.update {
                        it.copy(effect = AIToolError(StringResource(ai_agent_invalid_args, listOf(result.toolName))))
                    }
                }
            }
            if (resumeModel && depth + 1 < MAX_TOOL_CALL_DEPTH) {
                runAskAi(null, language, depth + 1)
            }
            return false
        }

        private suspend fun routeSafeOrModerate(result: Success): Map<String, Any?> {
            val effectBefore = _uiState.value.effect
            val toolResponse = handleMappedIntent(result.intent)
            val effectAfter = _uiState.value.effect
            if (result.tool.riskLevel == RiskLevel.MODERATE &&
                (effectAfter === effectBefore || effectAfter is ShowSnackbar)
            ) {
                _uiState.update {
                    it.copy(
                        effect =
                            ShowSnackbar(
                                StringResource(
                                    ai_agent_snackbar_executed,
                                    listOf(result.tool.name),
                                ),
                            ),
                    )
                }
            }
            return toolResponse
        }

        private suspend fun handleMappedIntent(intent: BaseIntent): Map<String, Any?> {
            // This handles any BaseIntent generated by the AI agent tools.
            return when (intent) {
                is NotifyRunningLate -> {
                    handleNotifyRunningLate(intent.message)
                    mapOf("status" to "success", "message" to intent.message)
                }
                is EventIntent.NotifyRunningLate -> {
                    handleNotifyRunningLate(intent.message)
                    mapOf("status" to "success", "message" to intent.message)
                }
                is ToggleFocusMode -> {
                    val success = handleToggleFocusMode(intent.enabled)
                    mapOf("status" to if (success) "success" else "error")
                }
                is EventIntent.ToggleFocusMode -> {
                    val success = handleToggleFocusMode(intent.enabled)
                    mapOf("status" to if (success) "success" else "error")
                }
                is PauseAlarms -> handlePauseAlarms(intent)
                is AddChecklistItem -> handleAddChecklistItem(intent)
                is CreateFocusBlock -> handleCreateFocusBlock(intent)
                is AnalyzeSchedule -> handleAnalyzeSchedule(intent)
                is CategorizeEvent -> handleCategorizeEvent(intent)
                is RescheduleEvent -> handleRescheduleEvent(intent)
                is EventIntent.CreateEvent -> {
                    val calendars = getAvailableCalendarsUseCase()
                    val calendarId =
                        calendars.firstOrNull { it.id == intent.calendarId && it.isWritable }?.id
                            ?: calendars.firstOrNull { it.isWritable }?.id
                    if (calendarId == null) {
                        onCalendarEventCreated(null)
                        return mapOf("status" to "error", "message" to "No writable calendar available")
                    }
                    val eventId =
                        createEventUseCase(
                            calendarId = calendarId,
                            title = intent.title,
                            description = intent.description,
                            location = intent.location,
                            startTime = intent.startTime,
                            endTime = intent.endTime,
                            isAllDay = intent.isAllDay,
                        )
                    onCalendarEventCreated(eventId)
                    if (eventId != null) {
                        mapOf("status" to "success", "eventId" to eventId)
                    } else {
                        mapOf("status" to "error", "message" to "Failed to create event")
                    }
                }
                is EventIntent.SearchQueryChanged -> {
                    val events = loadContextEvents()
                    val query = intent.query.trim()
                    val matches =
                        events.filter { event ->
                            query.isEmpty() ||
                                event.title.contains(query, ignoreCase = true) ||
                                event.location?.contains(query, ignoreCase = true) == true
                        }
                    mapOf(
                        "status" to "success",
                        "count" to matches.size,
                        "events" to
                            matches.take(10).joinToString("; ") { event ->
                                "${event.id}: ${event.title} (${event.startTime}-${event.endTime})"
                            },
                    )
                }
                is ToggleGlobalAlarms -> {
                    updateAppPreferenceUseCase.setGlobalAlarmEnabled(intent.enabled)
                    enqueueAlarmReschedule()
                    mapOf("status" to "success", "enabled" to intent.enabled)
                }
                else -> {
                    logcat { "AI Agent generated unhandled intent: ${intent::class.simpleName}" }
                    mapOf("status" to "unhandled")
                }
            }
        }

        private fun executePendingAction() {
            val pending = pendingToolCall
            val fallbackIntent = _uiState.value.pendingAIAction
            if (pending == null && fallbackIntent == null) return
            pendingToolCall = null
            _uiState.update { it.copy(pendingAIAction = null) }
            viewModelScope.launch {
                val intent = pending?.intent ?: fallbackIntent ?: return@launch
                val responseMap = handleMappedIntent(intent)
                if (pending != null) {
                    insertChatMessageUseCase(pending.convId, FunctionResponse(pending.toolName, responseMap))
                    if (pending.depth + 1 < MAX_TOOL_CALL_DEPTH) {
                        askAi(null, pending.language, pending.depth + 1)
                    }
                }
            }
        }

        private fun rejectPendingAction() {
            val pending = pendingToolCall
            pendingToolCall = null
            _uiState.update { it.copy(pendingAIAction = null) }
            if (pending != null) {
                viewModelScope.launch {
                    insertChatMessageUseCase(
                        pending.convId,
                        FunctionResponse(pending.toolName, mapOf("status" to "rejected_by_user")),
                    )
                    // Hand the turn back so the model acknowledges the refusal instead of going silent.
                    if (pending.depth + 1 < MAX_TOOL_CALL_DEPTH) {
                        askAi(null, pending.language, pending.depth + 1)
                    }
                }
            }
        }

        private fun handleNotifyRunningLate(message: String) {
            _uiState.update {
                it.copy(
                    effect =
                        ShowSnackbar(
                            StringResource(
                                R.string.ai_suggested_late_notification,
                                listOf(message),
                            ),
                        ),
                )
            }
        }

        private fun handleToggleFocusMode(enabled: Boolean): Boolean {
            val result = toggleFocusModeUseCase(enabled)
            result.onSuccess {
                val status = if (enabled) "enabled" else "disabled"
                _uiState.update {
                    it.copy(
                        effect =
                            ShowSnackbar(
                                StringResource(
                                    ai_agent_snackbar_executed,
                                    listOf("DND $status"),
                                ),
                            ),
                    )
                }
            }.onFailure {
                _uiState.update {
                    it.copy(
                        effect =
                            AIToolError(StringResource(R.string.ai_agent_dnd_permission_required)),
                    )
                }
            }
            return result.isSuccess
        }

        private suspend fun handleRescheduleEvent(intent: RescheduleEvent): Map<String, Any?> {
            val eventId = intent.eventId.toLongOrNull()
            if (eventId == null) {
                _uiState.update {
                    it.copy(
                        effect =
                            AIToolError(
                                StringResource(R.string.ai_agent_invalid_args, listOf(RESCHEDULE_TOOL_NAME)),
                            ),
                    )
                }
                return mapOf("status" to "error", "message" to "Invalid eventId")
            }
            val result = rescheduleEventUseCase(eventId, intent.newStartTime, intent.newEndTime)
            val effect =
                when (result) {
                    RescheduleResult.Success ->
                        CalendarEventUpdated(StringResource(R.string.ai_agent_event_rescheduled))
                    RescheduleResult.RecurringNotSupported ->
                        AIToolError(StringResource(R.string.ai_agent_reschedule_recurring_unsupported))
                    RescheduleResult.InvalidTime ->
                        AIToolError(StringResource(R.string.ai_agent_invalid_args, listOf(RESCHEDULE_TOOL_NAME)))
                    RescheduleResult.Failed ->
                        AIToolError(StringResource(R.string.ai_agent_reschedule_error))
                }
            _uiState.update { it.copy(effect = effect) }
            return mapOf("status" to if (result == RescheduleResult.Success) "success" else "error")
        }

        private suspend fun handleCreateFocusBlock(intent: CreateFocusBlock): Map<String, Any?> {
            val calendars = getAvailableCalendarsUseCase()
            val calendarId = calendars.firstOrNull { it.isWritable }?.id
            if (calendarId == null) {
                onCalendarEventCreated(null)
                return mapOf("status" to "error", "message" to "No writable calendar available")
            }
            val eventId =
                createEventUseCase(
                    calendarId = calendarId,
                    title = intent.title.ifBlank { appContext.getString(R.string.ai_focus_block_title) },
                    description = appContext.getString(R.string.ai_focus_block_description),
                    location = null,
                    startTime = intent.startTime,
                    endTime = intent.endTime,
                    isAllDay = false,
                )
            onCalendarEventCreated(eventId)
            return if (eventId != null) {
                mapOf("status" to "success", "eventId" to eventId)
            } else {
                mapOf("status" to "error", "message" to "Failed to create focus block")
            }
        }

        private fun onCalendarEventCreated(eventId: Long?) {
            val effect =
                if (eventId != null) {
                    CalendarEventCreated(StringResource(R.string.ai_agent_event_created))
                } else {
                    AIToolError(StringResource(R.string.ai_agent_event_creation_error))
                }
            _uiState.update { it.copy(effect = effect) }
        }

        private suspend fun formatConfirmationMessage(
            tool: AITool,
            intent: BaseIntent,
        ): UiText =
            when (intent) {
                is EventIntent.CreateEvent -> {
                    val location = intent.location
                    if (location != null) {
                        StringResource(
                            ai_agent_create_event_with_location_confirmation,
                            listOf(intent.title, location),
                        )
                    } else {
                        StringResource(ai_agent_create_event_confirmation, listOf(intent.title))
                    }
                }
                is RescheduleEvent -> {
                    val title =
                        loadContextEvents().firstOrNull { it.id.toString() == intent.eventId }?.title
                            ?: intent.eventId
                    StringResource(
                        R.string.ai_agent_reschedule_confirmation,
                        listOf(
                            title,
                            formatInstant(intent.newStartTime, LocalizedDateTime.numericDateAndTime(appContext)),
                        ),
                    )
                }
                is CreateFocusBlock -> {
                    val timeFormat = LocalizedDateTime.time(appContext)
                    StringResource(
                        R.string.ai_agent_focus_block_confirmation,
                        listOf(formatInstant(intent.startTime, timeFormat), formatInstant(intent.endTime, timeFormat)),
                    )
                }
                else -> StringResource(R.string.ai_agent_generic_confirmation, listOf(tool.name))
            }

        private fun formatInstant(
            epochMillis: Long,
            formatter: java.time.format.DateTimeFormatter,
        ): String = Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()).format(formatter)

        /** Answers `analyze_schedule` with real numbers computed from the calendar. */
        private suspend fun handleAnalyzeSchedule(intent: AnalyzeSchedule): Map<String, Any?> {
            val categories = getEventCategoriesUseCase()
            val events =
                loadContextEvents().map {
                        event ->
                    categories[event.id]?.let { event.copy(category = it) } ?: event
                }
            val days = ScheduleAnalyzer.daysFor(intent.timeframe)
            val analysis = ScheduleAnalyzer.analyze(events, LocalDate.now(), days)
            return mapOf(
                "status" to "success",
                "timeframe" to intent.timeframe,
                "days" to days,
                "event_count" to analysis.eventCount,
                "all_day_events" to analysis.allDayCount,
                "busy_minutes" to analysis.busyMinutes,
                "conflicts" to
                    analysis.conflicts.take(MAX_ANALYSIS_ITEMS)
                        .joinToString("; ") { (a, b) -> "${a.id}:${a.title} overlaps ${b.id}:${b.title}" }
                        .ifEmpty { "none" },
                "free_windows" to
                    analysis.freeWindows.take(MAX_ANALYSIS_ITEMS)
                        .joinToString("; ") {
                            "${ScheduleAnalyzer.formatInstant(
                                it.first,
                            )} to ${ScheduleAnalyzer.formatInstant(it.last + 1)}"
                        }
                        .ifEmpty { "none" },
                "minutes_by_category" to
                    analysis.minutesByCategory.entries
                        .joinToString("; ") { (category, minutes) -> "$category: ${minutes}min" }
                        .ifEmpty { "none" },
            )
        }

        private suspend fun handleCategorizeEvent(intent: CategorizeEvent): Map<String, Any?> {
            val saved = setEventCategoryUseCase(intent.eventId, intent.category)
            return if (saved) {
                mapOf("status" to "success", "event_id" to intent.eventId, "category" to intent.category.trim())
            } else {
                mapOf("status" to "error", "message" to "Invalid event id or empty category")
            }
        }

        private suspend fun handlePauseAlarms(intent: PauseAlarms): Map<String, Any?> {
            val pauseUntil =
                if (intent.hours <= 0) {
                    null
                } else {
                    System.currentTimeMillis() + intent.hours * MILLIS_PER_HOUR
                }
            updateAppPreferenceUseCase.setPauseUntilEpochMillis(pauseUntil)
            enqueueAlarmReschedule()
            return mapOf("status" to "success", "hours" to intent.hours, "paused_until" to (pauseUntil ?: 0L))
        }

        private fun enqueueAlarmReschedule() {
            if (!WorkManager.isInitialized()) return
            val request = OneTimeWorkRequestBuilder<AlarmSchedulingWorker>().build()
            WorkManager.getInstance(appContext).enqueueUniqueWork(
                RESCHEDULE_ALARMS_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                request,
            )
        }

        private suspend fun handleAddChecklistItem(intent: AddChecklistItem): Map<String, Any?> {
            val eventId = intent.eventId.toLongOrNull()
            val itemId = if (eventId == null) -1L else addChecklistItemUseCase(eventId, intent.text)
            return if (itemId != -1L) {
                mapOf("status" to "success", "event_id" to intent.eventId, "item" to intent.text)
            } else {
                mapOf("status" to "error", "message" to "Could not add the checklist item")
            }
        }

        private data class PendingToolCall(
            val convId: Long,
            val toolName: String,
            val language: String,
            val depth: Int,
            val intent: BaseIntent,
        )

        private companion object {
            const val RESCHEDULE_TOOL_NAME = "reschedule_event"
            const val MAX_TOOL_CALL_DEPTH = 5
            const val MAX_TITLE_LENGTH = 60
            const val MAX_ANALYSIS_ITEMS = 5
            const val MILLIS_PER_HOUR = 3_600_000L
            const val RESCHEDULE_ALARMS_WORK_NAME = "reschedule-alarms-ai"
        }
    }
