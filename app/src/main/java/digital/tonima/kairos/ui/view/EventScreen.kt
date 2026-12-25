@file:Suppress("TooManyFunctions", "LongParameterList")

package digital.tonima.kairos.ui.view

import android.Manifest
import android.Manifest.permission.ACCESS_COARSE_LOCATION
import android.Manifest.permission.ACCESS_FINE_LOCATION
import android.Manifest.permission.READ_CALENDAR
import android.Manifest.permission.WRITE_CALENDAR
import android.app.Activity.RESULT_OK
import android.content.ActivityNotFoundException
import android.content.ContentUris
import android.content.Intent
import android.os.Build
import android.provider.CalendarContract.Events.CONTENT_URI
import android.speech.RecognizerIntent.EXTRA_RESULTS
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.windowsizeclass.WindowSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Devices
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.ui.NavDisplay
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.MultiplePermissionsState
import com.google.accompanist.permissions.rememberMultiplePermissionsState
import digital.tonima.core.viewmodel.AiIntent
import digital.tonima.core.viewmodel.AiIntent.AskAi
import digital.tonima.core.viewmodel.AiIntent.ClearAiResponse
import digital.tonima.core.viewmodel.AiIntent.CloseChatDetail
import digital.tonima.core.viewmodel.AiIntent.CloseChatHistoryScreen
import digital.tonima.core.viewmodel.AiIntent.CreateNewChat
import digital.tonima.core.viewmodel.AiIntent.DeleteChat
import digital.tonima.core.viewmodel.AiIntent.DismissAiSuggestionsDialog
import digital.tonima.core.viewmodel.AiIntent.GenerateDailyBriefing
import digital.tonima.core.viewmodel.AiIntent.OpenChatDetail
import digital.tonima.core.viewmodel.AiIntent.OpenChatHistoryScreen
import digital.tonima.core.viewmodel.AiIntent.ShowAiSuggestionsDialog
import digital.tonima.core.viewmodel.AiIntent.SpeakAiResponse
import digital.tonima.core.viewmodel.AiIntent.StopSpeaking
import digital.tonima.core.viewmodel.AiSideEffect
import digital.tonima.core.viewmodel.AiUiState
import digital.tonima.core.viewmodel.AiViewModel
import digital.tonima.core.viewmodel.EventIntent
import digital.tonima.core.viewmodel.EventIntent.ChangeBottomTab
import digital.tonima.core.viewmodel.EventIntent.ChangeInsightsPeriod
import digital.tonima.core.viewmodel.EventIntent.ChangeMonth
import digital.tonima.core.viewmodel.EventIntent.CloseImportCalendarScreen
import digital.tonima.core.viewmodel.EventIntent.CloseManageCalendarsScreen
import digital.tonima.core.viewmodel.EventIntent.CopyMeetingUrl
import digital.tonima.core.viewmodel.EventIntent.CreateEvent
import digital.tonima.core.viewmodel.EventIntent.DismissCreateEventDialog
import digital.tonima.core.viewmodel.EventIntent.FetchWeather
import digital.tonima.core.viewmodel.EventIntent.JoinMeeting
import digital.tonima.core.viewmodel.EventIntent.OpenImportCalendarScreen
import digital.tonima.core.viewmodel.EventIntent.OpenManageCalendarsScreen
import digital.tonima.core.viewmodel.EventIntent.RefreshEvents
import digital.tonima.core.viewmodel.EventIntent.ReturnToToday
import digital.tonima.core.viewmodel.EventIntent.SearchQueryChanged
import digital.tonima.core.viewmodel.EventIntent.SelectDate
import digital.tonima.core.viewmodel.EventIntent.ShowCreateEventDialog
import digital.tonima.core.viewmodel.EventIntent.ToggleCalendarFilter
import digital.tonima.core.viewmodel.EventIntent.ToggleEventAlarm
import digital.tonima.core.viewmodel.EventIntent.ToggleEventVibrate
import digital.tonima.core.viewmodel.EventIntent.UpgradeToProIARequest
import digital.tonima.core.viewmodel.EventIntent.UpgradeToProRequest
import digital.tonima.core.viewmodel.EventScreenUiState
import digital.tonima.core.viewmodel.EventViewModel
import digital.tonima.core.viewmodel.SettingsIntent
import digital.tonima.core.viewmodel.SettingsIntent.ChangeTransportMode
import digital.tonima.core.viewmodel.SettingsIntent.CheckPermissions
import digital.tonima.core.viewmodel.SettingsIntent.CloseSettings
import digital.tonima.core.viewmodel.SettingsIntent.DismissAutostartSuggestion
import digital.tonima.core.viewmodel.SettingsIntent.OpenSettings
import digital.tonima.core.viewmodel.SettingsIntent.SkipExactAlarmPermission
import digital.tonima.core.viewmodel.SettingsIntent.SkipFullScreenIntentPermission
import digital.tonima.core.viewmodel.SettingsIntent.ToggleAllDayAlarms
import digital.tonima.core.viewmodel.SettingsIntent.ToggleAnnounceEvent
import digital.tonima.core.viewmodel.SettingsIntent.ToggleEscalatingVolume
import digital.tonima.core.viewmodel.SettingsIntent.ToggleEventSuggestions
import digital.tonima.core.viewmodel.SettingsIntent.ToggleFocusDigest
import digital.tonima.core.viewmodel.SettingsIntent.ToggleGlobalAlarms
import digital.tonima.core.viewmodel.SettingsIntent.ToggleLocationAlarm
import digital.tonima.core.viewmodel.SettingsIntent.ToggleNotificationDedup
import digital.tonima.core.viewmodel.SettingsIntent.ToggleSkipWeekends
import digital.tonima.core.viewmodel.SettingsIntent.ToggleTemperatureUnit
import digital.tonima.core.viewmodel.SettingsIntent.ToggleVibrateOnly
import digital.tonima.core.viewmodel.SettingsIntent.UpdateAlarmOffset
import digital.tonima.core.viewmodel.SettingsIntent.UpdateAllDayAlarmHour
import digital.tonima.core.viewmodel.SettingsIntent.UpdateAutoDismissMinutes
import digital.tonima.core.viewmodel.SettingsIntent.UpdateCustomRingtoneUri
import digital.tonima.core.viewmodel.SettingsIntent.UpdateSnoozeTime
import digital.tonima.core.viewmodel.SettingsUiState
import digital.tonima.core.viewmodel.SettingsViewModel
import digital.tonima.core.viewmodel.uimodel.EventUiModel
import digital.tonima.feature.ai.bridge.AiNavKey
import digital.tonima.feature.calendar.bridge.CalendarNavKey
import digital.tonima.feature.settings.bridge.SettingsNavKey
import digital.tonima.kairos.BuildConfig.ADMOB_BANNER_AD_UNIT_HOME
import digital.tonima.kairos.core.R
import digital.tonima.kairos.core.ads.components.AdBannerView
import digital.tonima.kairos.navigation.AppNavHostViewModel
import digital.tonima.kairos.shortcuts.KairosShortcutsManager
import digital.tonima.kairos.ui.components.AiActions
import digital.tonima.kairos.ui.components.AiSuggestionsDialog
import digital.tonima.kairos.ui.components.CreateEventDialog
import digital.tonima.kairos.ui.components.EventActions
import digital.tonima.kairos.ui.components.EventChecklistDialog
import digital.tonima.kairos.ui.components.InsightsContent
import digital.tonima.kairos.ui.components.MainContent
import digital.tonima.kairos.ui.components.PermissionGate
import digital.tonima.kairos.ui.components.SettingsActions
import digital.tonima.kairos.ui.viewmodel.AgendaExtrasViewModel
import digital.tonima.kairos.ui.viewmodel.OfflineBriefingUiState
import logcat.LogPriority
import logcat.logcat

@OptIn(ExperimentalPermissionsApi::class, ExperimentalMaterial3Api::class)
@Composable
fun EventScreen(
    eventViewModel: EventViewModel = hiltViewModel(),
    aiViewModel: AiViewModel = hiltViewModel(),
    settingsViewModel: SettingsViewModel = hiltViewModel(),
    agendaExtrasViewModel: AgendaExtrasViewModel = hiltViewModel(),
    snackbarHostState: SnackbarHostState,
    onPurchaseRequest: () -> Unit,
    onSubscriptionRequest: () -> Unit,
    windowSizeClass: WindowSizeClass? = null,
    shortcutAction: String? = null,
    onShortcutHandled: () -> Unit = {},
) {
    val uiState by eventViewModel.uiState.collectAsStateWithLifecycle()
    val aiUiState by aiViewModel.uiState.collectAsStateWithLifecycle()
    val settingsUiState by settingsViewModel.uiState.collectAsStateWithLifecycle()
    val offlineBriefingState by agendaExtrasViewModel.briefingState.collectAsStateWithLifecycle()
    val selectedChecklistEvent by agendaExtrasViewModel.selectedChecklistEvent.collectAsStateWithLifecycle()
    val checklistItems by agendaExtrasViewModel.checklistItems.collectAsStateWithLifecycle()

    val isProUser by eventViewModel.isProUser.collectAsStateWithLifecycle()
    val isAiUser by eventViewModel.isAiUser.collectAsStateWithLifecycle()

    var aiConfirmationData by remember { mutableStateOf<AiSideEffect.RequireUserConfirmation?>(null) }
    val context = LocalContext.current

    val standardPermissionsToRequest =
        remember {
            mutableListOf(READ_CALENDAR, WRITE_CALENDAR).apply {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    add(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
        }
    val standardPermissionState = rememberMultiplePermissionsState(permissions = standardPermissionsToRequest)

    val locationPermissionsToRequest =
        remember {
            mutableListOf(ACCESS_FINE_LOCATION, ACCESS_COARSE_LOCATION)
        }
    val locationPermissionState = rememberMultiplePermissionsState(permissions = locationPermissionsToRequest)

    val aiInstruction = stringResource(R.string.ai_briefing_instruction)
    val voiceCapturePrompt = stringResource(R.string.cd_voice_capture)
    val newConversationTitle = stringResource(R.string.new_conversation_title)

    val speechRecognizerLauncher =
        rememberLauncherForActivityResult(
            contract = StartActivityForResult(),
        ) { result ->
            if (result.resultCode == RESULT_OK) {
                val results = result.data?.getStringArrayListExtra(EXTRA_RESULTS)
                results?.firstOrNull()?.let { spokenText ->
                    aiViewModel.handleIntent(AskAi(spokenText, aiInstruction))
                }
            }
        }

    EventScreenInfrastructure(
        eventViewModel = eventViewModel,
        aiViewModel = aiViewModel,
        settingsViewModel = settingsViewModel,
        snackbarHostState = snackbarHostState,
        onSubscriptionRequest = onSubscriptionRequest,
        onPurchaseRequest = onPurchaseRequest,
        onSetAiConfirmationData = { aiConfirmationData = it },
    )

    LaunchedEffect(aiUiState.voiceEventData) {
        if (aiUiState.voiceEventData != null && !uiState.showCreateEventDialog) {
            eventViewModel.handleIntent(ShowCreateEventDialog())
        }
    }

    LaunchedEffect(shortcutAction) {
        when (shortcutAction) {
            KairosShortcutsManager.ACTION_SHORTCUT_CREATE_EVENT -> {
                eventViewModel.handleIntent(ShowCreateEventDialog())
                onShortcutHandled()
            }
            KairosShortcutsManager.ACTION_SHORTCUT_TOGGLE_ALARMS -> {
                settingsViewModel.handleIntent(ToggleGlobalAlarms(!settingsUiState.isGlobalAlarmEnabled))
                onShortcutHandled()
            }
            KairosShortcutsManager.ACTION_SHORTCUT_PAUSE_24H -> {
                settingsViewModel.handleIntent(
                    SettingsIntent.UpdatePauseUntil(System.currentTimeMillis() + 24 * 3_600_000L),
                )
                onShortcutHandled()
            }
            KairosShortcutsManager.ACTION_SHORTCUT_OFFLINE_BRIEFING -> {
                agendaExtrasViewModel.generateOfflineBriefing(autoSpeak = true)
                onShortcutHandled()
            }
        }
    }

    val settingsActions = rememberSettingsActions(eventViewModel, settingsViewModel)

    val cannotOpenEvent = stringResource(R.string.cannot_open_event)
    val eventActions =
        remember(eventViewModel, context, cannotOpenEvent) {
            EventActions(
                onRefresh = { eventViewModel.handleIntent(RefreshEvents) },
                onEventToggle = { event, enabled, all ->
                    eventViewModel.handleIntent(ToggleEventAlarm(event, enabled, all))
                },
                onEventVibrateToggle = { event, enabled ->
                    eventViewModel.handleIntent(ToggleEventVibrate(event, enabled))
                },
                onMonthChanged = { eventViewModel.handleIntent(ChangeMonth(it)) },
                onDateSelected = { eventViewModel.handleIntent(SelectDate(it)) },
                onEventClick = { event: EventUiModel ->
                    val uri = ContentUris.withAppendedId(CONTENT_URI, event.id)
                    val intent =
                        Intent(Intent.ACTION_VIEW, uri).apply {
                            putExtra("beginTime", event.startTime)
                        }
                    try {
                        context.startActivity(intent)
                    } catch (e: ActivityNotFoundException) {
                        logcat("EventScreen", LogPriority.WARN) { "No app can open event ${event.id}: ${e.message}" }
                        Toast.makeText(context, cannotOpenEvent, Toast.LENGTH_SHORT).show()
                    }
                },
                onReturnToToday = { eventViewModel.handleIntent(ReturnToToday) },
                onSearchQueryChanged = { eventViewModel.handleIntent(SearchQueryChanged(it)) },
                onJoinMeeting = { url -> eventViewModel.handleIntent(JoinMeeting(url)) },
                onCopyMeetingUrl = { url -> eventViewModel.handleIntent(CopyMeetingUrl(url)) },
                onFetchWeather = { eventViewModel.handleIntent(FetchWeather) },
                onCreateEvent = { calendarId, title, desc, loc, start, end, allDay ->
                    eventViewModel.handleIntent(
                        CreateEvent(
                            calendarId,
                            title,
                            desc,
                            loc,
                            start,
                            end,
                            allDay,
                        ),
                    )
                    aiViewModel.handleIntent(AiIntent.ClearVoiceEventData)
                },
                onDismissCreateEvent = {
                    eventViewModel.handleIntent(DismissCreateEventDialog)
                    aiViewModel.handleIntent(AiIntent.ClearVoiceEventData)
                },
                onInsightsPeriodChange = { eventViewModel.handleIntent(ChangeInsightsPeriod(it)) },
                onChecklistClick = { event -> agendaExtrasViewModel.openChecklist(event.id, event.title) },
            )
        }

    val aiActions =
        remember(
            aiViewModel,
            eventViewModel,
            onSubscriptionRequest,
            aiInstruction,
            voiceCapturePrompt,
            newConversationTitle,
            context,
        ) {
            AiActions(
                onGenerateBriefing = { aiViewModel.handleIntent(GenerateDailyBriefing(aiInstruction)) },
                onUpgradeToPro = { eventViewModel.handleIntent(UpgradeToProIARequest) },
                onSubscriptionRequest = onSubscriptionRequest,
                onVoiceCaptureClick = { aiViewModel.handleIntent(ShowAiSuggestionsDialog) },
                onClearAiResponse = { aiViewModel.handleIntent(ClearAiResponse) },
                onSpeakAiResponse = { aiViewModel.handleIntent(SpeakAiResponse) },
                onStopSpeaking = { aiViewModel.handleIntent(StopSpeaking) },
                onReply = {
                    launchVoiceCapture(
                        context,
                        voiceCapturePrompt,
                        speechRecognizerLauncher,
                    )
                },
                onOpenChat = { aiViewModel.handleIntent(CreateNewChat(newConversationTitle)) },
                onDismissSuggestions = { aiViewModel.handleIntent(DismissAiSuggestionsDialog) },
                onSuggestionClick = { suggestion ->
                    aiViewModel.handleIntent(
                        CreateNewChat(
                            title = suggestion,
                            initialQuestion = suggestion,
                            language = aiInstruction,
                        ),
                    )
                },
            )
        }

    val navHostViewModel: AppNavHostViewModel = hiltViewModel()

    NavDisplay(
        backStack = navHostViewModel.backStack,
        onBack = {
            if (aiUiState.isSpeaking) {
                aiViewModel.handleIntent(StopSpeaking)
            }
            if (navHostViewModel.backStack.lastOrNull() is AiNavKey.ChatDetail) {
                aiViewModel.handleIntent(CloseChatDetail)
            } else {
                navHostViewModel.backStack.removeLastOrNull()
            }
        },
        entryProvider =
            entryProvider {
                entry<CalendarNavKey.Main> {
                    EventScreenShell(
                        uiState = uiState,
                        isProUser = isProUser,
                        isAiUser = isAiUser,
                        snackbarHostState = snackbarHostState,
                        windowSizeClass = windowSizeClass,
                        onUpgradeToPro = { eventViewModel.handleIntent(UpgradeToProRequest) },
                        onSettingsClick = { settingsViewModel.handleIntent(OpenSettings) },
                        onChatHistoryClick = { aiViewModel.handleIntent(OpenChatHistoryScreen) },
                        onImportCalendarClick = { eventViewModel.handleIntent(OpenImportCalendarScreen) },
                        onManageCalendarsClick = { eventViewModel.handleIntent(OpenManageCalendarsScreen) },
                        onCreateEventClick = { eventViewModel.handleIntent(ShowCreateEventDialog()) },
                        onShowAiSuggestions = { aiViewModel.handleIntent(ShowAiSuggestionsDialog) },
                        onBottomTabChange = { eventViewModel.handleIntent(ChangeBottomTab(it)) },
                    ) { paddingValues ->
                        EventScreenContent(
                            paddingValues = paddingValues,
                            uiState = uiState,
                            aiUiState = aiUiState,
                            settingsUiState = settingsUiState,
                            isProUser = isProUser,
                            standardPermissionState = standardPermissionState,
                            locationPermissionState = locationPermissionState,
                            windowSizeClass = windowSizeClass,
                            settingsActions = settingsActions,
                            eventActions = eventActions,
                            aiActions = aiActions,
                            launchVoiceCapture = {
                                launchVoiceCapture(
                                    context,
                                    voiceCapturePrompt,
                                    speechRecognizerLauncher,
                                )
                            },
                            offlineBriefingState = offlineBriefingState,
                            onGenerateOfflineBriefing = { agendaExtrasViewModel.generateOfflineBriefing() },
                            onSpeakOfflineBriefing = { agendaExtrasViewModel.toggleSpeakBriefing() },
                        )
                    }
                }
                entry<SettingsNavKey.Root> {
                    SettingsScreen(
                        uiState = uiState,
                        settingsUiState = settingsUiState,
                        settingsActions = settingsActions,
                    )
                }
                entry<AiNavKey.ChatHistory> {
                    ChatHistoryScreen(
                        conversations = aiUiState.conversations,
                        onBack = { aiViewModel.handleIntent(CloseChatHistoryScreen) },
                        onConversationClick = { aiViewModel.handleIntent(OpenChatDetail(it)) },
                        onCreateNewChat = { aiViewModel.handleIntent(CreateNewChat(it)) },
                        onDeleteConversation = { aiViewModel.handleIntent(DeleteChat(it)) },
                    )
                }
                entry<AiNavKey.ChatDetail> {
                    ChatDetailScreen(
                        messages = aiUiState.chatHistory,
                        isAsking = aiUiState.isAskingAi,
                        isSpeaking = aiUiState.isSpeaking,
                        streamingText = aiUiState.streamingText,
                        onBack = { aiViewModel.handleIntent(CloseChatDetail) },
                        onSendMessage = { aiViewModel.handleIntent(AskAi(it, aiInstruction)) },
                        onSendMessageWithImage = { text, image ->
                            aiViewModel.handleIntent(AskAi(text, aiInstruction, image))
                        },
                        onStopGeneration = { aiViewModel.handleIntent(AiIntent.StopGeneration) },
                        onStopSpeaking = { aiViewModel.handleIntent(StopSpeaking) },
                        onSpeakToggle = {
                            if (aiUiState.isSpeaking) aiViewModel.handleIntent(StopSpeaking)
                            launchVoiceCapture(
                                context,
                                voiceCapturePrompt,
                                speechRecognizerLauncher,
                            )
                        },
                    )
                }
                entry<CalendarNavKey.ImportCalendar> {
                    ImportCalendarScreen(
                        onNavigateBack = { eventViewModel.handleIntent(CloseImportCalendarScreen) },
                    )
                }
                entry<CalendarNavKey.ManageCalendars> {
                    ManageCalendarsScreen(
                        onNavigateBack = { eventViewModel.handleIntent(CloseManageCalendarsScreen) },
                    )
                }
            },
    )

    EventScreenDialogs(
        uiState = uiState,
        aiConfirmationData = aiConfirmationData,
        onClearAiConfirmation = { aiConfirmationData = null },
        onRateNow = { eventViewModel.handleIntent(EventIntent.RateNow) },
        onRateLater = { eventViewModel.handleIntent(EventIntent.RateLater) },
        onRateNeverShow = { eventViewModel.handleIntent(EventIntent.RateNever) },
        onApproveAiAction = { aiViewModel.handleIntent(AiIntent.ApprovePendingAction) },
        onRejectAiAction = { aiViewModel.handleIntent(AiIntent.RejectPendingAction) },
    )

    selectedChecklistEvent?.let { (_, title) ->
        EventChecklistDialog(
            eventTitle = title,
            items = checklistItems,
            onAddItem = agendaExtrasViewModel::addChecklistItem,
            onToggleItem = agendaExtrasViewModel::toggleChecklistItem,
            onDeleteItem = agendaExtrasViewModel::deleteChecklistItem,
            onDismiss = agendaExtrasViewModel::closeChecklist,
        )
    }
}

@Composable
private fun rememberSettingsActions(
    eventViewModel: EventViewModel,
    settingsViewModel: SettingsViewModel,
): SettingsActions =
    remember(eventViewModel, settingsViewModel) {
        SettingsActions(
            onToggle = { settingsViewModel.handleIntent(ToggleGlobalAlarms(it)) },
            onDismissAutostart = { settingsViewModel.handleIntent(DismissAutostartSuggestion) },
            onVibrateToggle = { settingsViewModel.handleIntent(ToggleVibrateOnly(it)) },
            onAllDayAlarmsToggle = { settingsViewModel.handleIntent(ToggleAllDayAlarms(it)) },
            onAllDayAlarmHourChanged = { settingsViewModel.handleIntent(UpdateAllDayAlarmHour(it)) },
            onAlarmOffsetChanged = { settingsViewModel.handleIntent(UpdateAlarmOffset(it)) },
            onSnoozeTimeChanged = { settingsViewModel.handleIntent(UpdateSnoozeTime(it)) },
            onSkipWeekendsToggle = { settingsViewModel.handleIntent(ToggleSkipWeekends(it)) },
            onAutoDismissMinutesChanged = { settingsViewModel.handleIntent(UpdateAutoDismissMinutes(it)) },
            onCalendarFilterToggle = { id, enabled ->
                eventViewModel.handleIntent(ToggleCalendarFilter(id, enabled))
            },
            onLocationAlarmToggle = { settingsViewModel.handleIntent(ToggleLocationAlarm(it)) },
            onTransportModeChanged = { settingsViewModel.handleIntent(ChangeTransportMode(it)) },
            onTemperatureUnitToggle = { settingsViewModel.handleIntent(ToggleTemperatureUnit(it)) },
            onEscalatingVolumeToggle = { settingsViewModel.handleIntent(ToggleEscalatingVolume(it)) },
            onAnnounceEventToggle = { settingsViewModel.handleIntent(ToggleAnnounceEvent(it)) },
            onNotificationDedupToggle = { settingsViewModel.handleIntent(ToggleNotificationDedup(it)) },
            onFocusDigestToggle = { settingsViewModel.handleIntent(ToggleFocusDigest(it)) },
            onEventSuggestionsToggle = { settingsViewModel.handleIntent(ToggleEventSuggestions(it)) },
            onCloseSettings = { settingsViewModel.handleIntent(CloseSettings) },
            onCustomRingtoneSelected = { settingsViewModel.handleIntent(UpdateCustomRingtoneUri(it)) },
            onCheckPermissions = { settingsViewModel.handleIntent(CheckPermissions) },
            onSkipExactAlarmPermission = { settingsViewModel.handleIntent(SkipExactAlarmPermission) },
            onSkipFullScreenIntentPermission = { settingsViewModel.handleIntent(SkipFullScreenIntentPermission) },
            onCascadeOffsetsChanged = { settingsViewModel.handleIntent(SettingsIntent.UpdateCascadeOffsets(it)) },
            onPauseUntilChanged = { settingsViewModel.handleIntent(SettingsIntent.UpdatePauseUntil(it)) },
            onAddAlarmRule = { settingsViewModel.handleIntent(SettingsIntent.AddAlarmRule(it)) },
            onToggleAlarmRule = { id, enabled ->
                settingsViewModel.handleIntent(SettingsIntent.ToggleAlarmRule(id, enabled))
            },
            onDeleteAlarmRule = { settingsViewModel.handleIntent(SettingsIntent.DeleteAlarmRule(it)) },
            onChallengeTypeChanged = {
                settingsViewModel.handleIntent(SettingsIntent.UpdateAlarmChallengeType(it))
            },
            onChallengeDifficultyChanged = {
                settingsViewModel.handleIntent(SettingsIntent.UpdateChallengeDifficulty(it))
            },
            onChallengeTargetCodeChanged = {
                settingsViewModel.handleIntent(SettingsIntent.UpdateChallengeTargetCode(it))
            },
            onLiveCountdownToggle = {
                settingsViewModel.handleIntent(SettingsIntent.ToggleLiveCountdown(it))
            },
            onMeetingEndGuardToggle = {
                settingsViewModel.handleIntent(SettingsIntent.ToggleMeetingEndGuard(it))
            },
            onWearWristOnlyToggle = {
                settingsViewModel.handleIntent(SettingsIntent.ToggleWearWristOnlyAlarm(it))
            },
            onAutomationIntentsToggle = {
                settingsViewModel.handleIntent(SettingsIntent.ToggleAutomationIntents(it))
            },
            onExportBackup = {
                settingsViewModel.handleIntent(SettingsIntent.ExportBackupToUri(it))
            },
            onImportBackup = {
                settingsViewModel.handleIntent(SettingsIntent.ImportBackupFromUri(it))
            },
        )
    }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalPermissionsApi::class)
@Composable
private fun EventScreenContent(
    paddingValues: PaddingValues,
    uiState: EventScreenUiState,
    aiUiState: AiUiState,
    settingsUiState: SettingsUiState,
    isProUser: Boolean,
    standardPermissionState: MultiplePermissionsState?,
    locationPermissionState: MultiplePermissionsState?,
    windowSizeClass: WindowSizeClass?,
    settingsActions: SettingsActions,
    eventActions: EventActions,
    aiActions: AiActions,
    launchVoiceCapture: () -> Unit,
    offlineBriefingState: OfflineBriefingUiState? = null,
    onGenerateOfflineBriefing: () -> Unit = {},
    onSpeakOfflineBriefing: () -> Unit = {},
) {
    val context = LocalContext.current

    if (uiState.showCreateEventDialog) {
        CreateEventDialog(
            onDismiss = eventActions.onDismissCreateEvent,
            onCreate = eventActions.onCreateEvent,
            availableCalendars = uiState.availableCalendars,
            initialDateEpochDays = uiState.selectedDate,
            voiceEventData = aiUiState.voiceEventData,
        )
    }

    if (aiUiState.showAiSuggestionsDialog) {
        AiSuggestionsDialog(
            onDismiss = aiActions.onDismissSuggestions,
            onSuggestionClick = aiActions.onSuggestionClick,
            onVoiceClick = {
                aiActions.onDismissSuggestions()
                launchVoiceCapture()
            },
            onOpenChat = aiActions.onOpenChat,
            onGenerateBriefing = aiActions.onGenerateBriefing,
        )
    }

    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .padding(paddingValues),
    ) {
        AdBannerView(adId = ADMOB_BANNER_AD_UNIT_HOME, isProUser = isProUser)

        Box(modifier = Modifier.weight(1f)) {
            if (standardPermissionState != null && locationPermissionState != null) {
                PermissionGate(
                    settingsUiState = settingsUiState,
                    onCheckPermissions = settingsActions.onCheckPermissions,
                    onSkipExactAlarmPermission = settingsActions.onSkipExactAlarmPermission,
                    onSkipFullScreenIntentPermission = settingsActions.onSkipFullScreenIntentPermission,
                    standardPermissionState = standardPermissionState,
                    locationPermissionState = locationPermissionState,
                    openAppSettings = { openAppSettings(context) },
                    openExactAlarmSettings = { openExactAlarmSettings(context) },
                    openFullScreenIntentSettings = { openFullScreenIntentSettings(context) },
                ) {
                    EventScreenTabContent(
                        uiState,
                        settingsUiState,
                        aiUiState,
                        windowSizeClass,
                        eventActions,
                        settingsActions,
                        aiActions,
                        isProUser,
                        offlineBriefingState,
                        onGenerateOfflineBriefing,
                        onSpeakOfflineBriefing,
                    )
                }
            } else {
                // Modo Preview: exibe o conteúdo direto, ignorando a verificação de permissões
                EventScreenTabContent(
                    uiState,
                    settingsUiState,
                    aiUiState,
                    windowSizeClass,
                    eventActions,
                    settingsActions,
                    aiActions,
                    isProUser,
                    offlineBriefingState,
                    onGenerateOfflineBriefing,
                    onSpeakOfflineBriefing,
                )
            }
        }
    }
}

@Composable
private fun EventScreenTabContent(
    uiState: EventScreenUiState,
    settingsUiState: SettingsUiState,
    aiUiState: AiUiState,
    windowSizeClass: WindowSizeClass?,
    eventActions: EventActions,
    settingsActions: SettingsActions,
    aiActions: AiActions,
    isProUser: Boolean,
    offlineBriefingState: OfflineBriefingUiState? = null,
    onGenerateOfflineBriefing: () -> Unit = {},
    onSpeakOfflineBriefing: () -> Unit = {},
) {
    if (uiState.selectedBottomTab == 1) {
        InsightsContent(
            uiState = uiState,
            onPeriodChange = eventActions.onInsightsPeriodChange,
        )
    } else {
        MainContent(
            uiState = uiState,
            settingsUiState = settingsUiState,
            eventActions = eventActions,
            settingsActions = settingsActions,
            aiActions = aiActions,
            windowSizeClass = windowSizeClass,
            aiUiState = aiUiState,
            isProUser = isProUser,
            offlineBriefingState = offlineBriefingState,
            onGenerateOfflineBriefing = onGenerateOfflineBriefing,
            onSpeakOfflineBriefing = onSpeakOfflineBriefing,
        )
    }
}

@Preview(name = "Phone", device = Devices.PHONE, showBackground = true)
@Preview(name = "Foldable", device = Devices.FOLDABLE, showBackground = true)
@Preview(name = "Tablet", device = Devices.TABLET, showBackground = true)
@Preview(name = "Desktop", device = Devices.DESKTOP, showBackground = true)
annotation class FormFactorPreviews

@OptIn(ExperimentalPermissionsApi::class)
@FormFactorPreviews
@Composable
fun EventScreenContentPreview() {
    EventScreenContent(
        paddingValues = PaddingValues(0.dp),
        uiState = EventScreenUiState(),
        aiUiState = AiUiState(),
        settingsUiState = SettingsUiState(),
        isProUser = true,
        standardPermissionState = null,
        locationPermissionState = null,
        windowSizeClass = null,
        settingsActions =
            SettingsActions(
                onToggle = {},
                onDismissAutostart = {},
                onVibrateToggle = {},
                onAllDayAlarmsToggle = {},
                onAllDayAlarmHourChanged = {},
                onAlarmOffsetChanged = {},
                onSnoozeTimeChanged = {},
                onSkipWeekendsToggle = {},
                onAutoDismissMinutesChanged = {},
                onCalendarFilterToggle = { _, _ -> },
                onLocationAlarmToggle = {},
                onTransportModeChanged = {},
                onTemperatureUnitToggle = {},
                onCloseSettings = {},
                onCustomRingtoneSelected = {},
                onCheckPermissions = {},
                onSkipExactAlarmPermission = {},
                onSkipFullScreenIntentPermission = {},
            ),
        eventActions =
            EventActions(
                onRefresh = {},
                onEventToggle = { _, _, _ -> },
                onEventVibrateToggle = { _, _ -> },
                onMonthChanged = {},
                onDateSelected = {},
                onEventClick = {},
                onReturnToToday = {},
                onSearchQueryChanged = {},
                onJoinMeeting = {},
                onCopyMeetingUrl = {},
                onFetchWeather = {},
                onCreateEvent = { _, _, _, _, _, _, _ -> },
                onDismissCreateEvent = {},
                onInsightsPeriodChange = {},
            ),
        aiActions =
            AiActions(
                onGenerateBriefing = {},
                onUpgradeToPro = {},
                onSubscriptionRequest = {},
                onVoiceCaptureClick = {},
                onClearAiResponse = {},
                onSpeakAiResponse = {},
                onStopSpeaking = {},
                onReply = {},
                onDismissSuggestions = {},
                onSuggestionClick = {},
            ),
        launchVoiceCapture = {},
    )
}
