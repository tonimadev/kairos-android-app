package digital.tonima.core.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import digital.tonima.core.ai.AITool
import digital.tonima.core.ai.AIToolResult.InvalidArguments
import digital.tonima.core.ai.AIToolResult.Success
import digital.tonima.core.ai.AIToolResult.ToolNotFound
import digital.tonima.core.ai.RiskLevel
import digital.tonima.core.ai.model.AIAgentResponse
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
import digital.tonima.core.data.usecases.RescheduleResult
import digital.tonima.core.data.usecases.ToggleFocusModeUseCase
import digital.tonima.core.data.usecases.UpdateAppPreferenceUseCase
import digital.tonima.core.delegates.ProUserProvider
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
import digital.tonima.core.viewmodel.AiIntent.RejectPendingAction
import digital.tonima.core.viewmodel.AiIntent.RescheduleEvent
import digital.tonima.core.viewmodel.AiIntent.ShowAiSuggestionsDialog
import digital.tonima.core.viewmodel.AiIntent.SpeakAiResponse
import digital.tonima.core.viewmodel.AiIntent.StopSpeaking
import digital.tonima.core.viewmodel.AiIntent.ToggleFocusMode
import digital.tonima.core.viewmodel.AiSideEffect.AIToolError
import digital.tonima.core.viewmodel.AiSideEffect.CalendarEventCreated
import digital.tonima.core.viewmodel.AiSideEffect.CalendarEventUpdated
import digital.tonima.core.viewmodel.AiSideEffect.RequireUserConfirmation
import digital.tonima.core.viewmodel.AiSideEffect.ShowSnackbar
import digital.tonima.core.viewmodel.SettingsIntent.ToggleGlobalAlarms
import digital.tonima.core.viewmodel.UiText.DynamicString
import digital.tonima.core.viewmodel.UiText.StringResource
import digital.tonima.feature.ai.bridge.AiNavKey
import digital.tonima.kairos.core.R
import digital.tonima.kairos.core.R.string.ai_agent_create_event_confirmation
import digital.tonima.kairos.core.R.string.ai_agent_create_event_with_location_confirmation
import digital.tonima.kairos.core.R.string.ai_agent_invalid_args
import digital.tonima.kairos.core.R.string.ai_agent_snackbar_executed
import digital.tonima.kairos.core.R.string.ai_agent_tool_not_found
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
        private val appNavigator: AppNavigator,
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
                    is AskAi -> askAi(intent.question, intent.language)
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
                        chatHistoryJob?.cancel()
                        appNavigator.popBackStack()
                    }
                    is OpenChatDetail -> {
                        _uiState.update { it.copy(selectedConversationId = intent.conversationId) }
                        observeChatHistory(intent.conversationId)
                        appNavigator.navigateTo(AiNavKey.ChatDetail(intent.conversationId))
                    }
                    CloseChatDetail -> {
                        _uiState.update { it.copy(selectedConversationId = null) }
                        chatHistoryJob?.cancel()
                        appNavigator.popBackStack()
                    }
                    is CreateNewChat -> {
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
                    is NotifyRunningLate -> handleNotifyRunningLate(intent)
                    is ToggleFocusMode -> handleToggleFocusMode(intent)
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
        ) {
            if (depth == 0 && askAiJob?.isActive == true) return
            askAiJob =
                viewModelScope.launch {
                    runAskAi(question, language, depth)
                    _uiState.update { it.copy(isAskingAi = false, streamingText = null) }
                }
        }

        private suspend fun runAskAi(
            question: String?,
            language: String,
            depth: Int,
        ) {
            var convId = _uiState.value.selectedConversationId
            if (convId == null) {
                convId = createConversationUseCase(question ?: "Nova Conversa")
                _uiState.update { it.copy(selectedConversationId = convId) }
                observeChatHistory(convId)
            }

            val currentHistory = getChatHistoryUseCase(convId)

            if (!question.isNullOrBlank()) {
                val questionMsg = Text(ChatMessage.Role.USER, question)
                insertChatMessageUseCase(convId, questionMsg)
            }

            _uiState.update {
                it.copy(
                    isAskingAi = true,
                    aiResponse = null,
                    lastAiQuestion = question ?: it.lastAiQuestion,
                )
            }
            val eventsRecent = getEventsForMonthUseCase(now().atDay(1).toEpochDay())

            var finalResponse: AIAgentResponse = AIAgentResponse.Empty
            var pendingFunctionCall: AIAgentResponse.FunctionCall? = null
            askAiAgentUseCase(
                eventsRecent,
                question,
                language,
                getRegisteredAiToolsUseCase(),
                currentHistory,
            ).collect { response ->
                finalResponse = response
                when (response) {
                    is AIAgentResponse.Text -> {
                        _uiState.update { it.copy(streamingText = response.content) }
                    }
                    is AIAgentResponse.FunctionCall -> {
                        if (pendingFunctionCall == null) {
                            pendingFunctionCall = response
                        }
                    }
                    else -> Unit
                }
            }

            val effectiveResponse = pendingFunctionCall ?: finalResponse
            when (effectiveResponse) {
                is AIAgentResponse.Text -> {
                    val answerMsg = Text(ChatMessage.Role.ASSISTANT, effectiveResponse.content)
                    insertChatMessageUseCase(convId, answerMsg)
                    processAiResponse(effectiveResponse.content)
                }
                is AIAgentResponse.FunctionCall -> {
                    val callMsg =
                        ChatMessage.FunctionCall(
                            effectiveResponse.name,
                            effectiveResponse.args.toMap(),
                        )
                    insertChatMessageUseCase(convId, callMsg)
                    onAIFunctionCalled(
                        convId = convId,
                        toolName = effectiveResponse.name,
                        args = effectiveResponse.args,
                        language = language,
                        depth = depth,
                    )
                }
                is AIAgentResponse.Error -> {
                    _uiState.update { it.copy(effect = AIToolError(effectiveResponse.message)) }
                }
                is AIAgentResponse.Empty -> Unit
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
                val eventsToday =
                    getEventsForMonthUseCase(
                        now().atDay(1).toEpochDay(),
                    ).filter {
                        val date = Instant.ofEpochMilli(it.startTime).atZone(ZoneId.systemDefault()).toLocalDate()
                        date == LocalDate.now()
                    }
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

        private suspend fun onAIFunctionCalled(
            convId: Long,
            toolName: String,
            args: Map<String, Any?>,
            language: String,
            depth: Int,
        ) {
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
                        _uiState.update {
                            it.copy(
                                pendingAIAction = result.intent,
                                effect =
                                    RequireUserConfirmation(
                                        title = StringResource(R.string.ai_agent_confirmation_title),
                                        message = formatConfirmationMessage(result.tool, result.intent),
                                    ),
                            )
                        }
                        return
                    }
                    val toolResponse = routeSafeOrModerate(result)
                    insertChatMessageUseCase(convId, FunctionResponse(toolName, toolResponse))
                    if (depth + 1 < MAX_TOOL_CALL_DEPTH) {
                        runAskAi(null, language, depth + 1)
                    }
                }
                is ToolNotFound -> {
                    val responseMsg = FunctionResponse(toolName, mapOf("error" to "Tool not found"))
                    insertChatMessageUseCase(convId, responseMsg)
                    _uiState.update {
                        it.copy(
                            effect =
                                AIToolError(
                                    StringResource(
                                        ai_agent_tool_not_found,
                                        listOf(result.toolName),
                                    ),
                                ),
                        )
                    }
                    if (depth + 1 < MAX_TOOL_CALL_DEPTH) {
                        runAskAi(null, language, depth + 1)
                    }
                }
                is InvalidArguments -> {
                    val responseMsg = FunctionResponse(toolName, mapOf("error" to "Invalid arguments"))
                    insertChatMessageUseCase(convId, responseMsg)
                    _uiState.update {
                        it.copy(
                            effect =
                                AIToolError(
                                    StringResource(
                                        ai_agent_invalid_args,
                                        listOf(result.toolName),
                                    ),
                                ),
                        )
                    }
                    if (depth + 1 < MAX_TOOL_CALL_DEPTH) {
                        runAskAi(null, language, depth + 1)
                    }
                }
            }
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
                    handleNotifyRunningLate(intent)
                    mapOf("status" to "success", "message" to intent.message)
                }
                is ToggleFocusMode -> {
                    val success = handleToggleFocusMode(intent)
                    mapOf("status" to if (success) "success" else "error")
                }
                is CreateFocusBlock -> handleCreateFocusBlock(intent)
                is AnalyzeSchedule -> {
                    _uiState.update {
                        it.copy(
                            effect =
                                ShowSnackbar(
                                    DynamicString(
                                        "Analysing schedule for ${intent.timeframe}...",
                                    ),
                                ),
                        )
                    }
                    mapOf("status" to "success", "timeframe" to intent.timeframe)
                }
                is CategorizeEvent -> {
                    _uiState.update {
                        it.copy(
                            effect =
                                ShowSnackbar(
                                    DynamicString(
                                        "Event categorized: ${intent.category}",
                                    ),
                                ),
                        )
                    }
                    mapOf("status" to "success", "category" to intent.category)
                }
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
                    val events = getEventsForMonthUseCase(now().atDay(1).toEpochDay())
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
                    _uiState.update {
                        it.copy(
                            effect =
                                ShowSnackbar(
                                    DynamicString(
                                        "Global alarms ${if (intent.enabled) "enabled" else "disabled"} " +
                                            "by AI",
                                    ),
                                ),
                        )
                    }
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
                }
            }
        }

        private fun handleNotifyRunningLate(intent: NotifyRunningLate) {
            _uiState.update {
                it.copy(
                    effect =
                        ShowSnackbar(
                            StringResource(
                                R.string.ai_suggested_late_notification,
                                listOf(intent.message),
                            ),
                        ),
                )
            }
        }

        private fun handleToggleFocusMode(intent: ToggleFocusMode): Boolean {
            val result = toggleFocusModeUseCase(intent.enabled)
            result.onSuccess {
                val status = if (intent.enabled) "enabled" else "disabled"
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
                            AIToolError(
                                DynamicString(
                                    "Permission for DND access required. " +
                                        "Please enable it in system settings.",
                                ),
                            ),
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
                    title = intent.title,
                    description = "Gerado por AI para Foco",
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

        private fun formatConfirmationMessage(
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
                else -> StringResource(R.string.ai_agent_generic_confirmation, listOf(tool.name))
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
        }
    }
