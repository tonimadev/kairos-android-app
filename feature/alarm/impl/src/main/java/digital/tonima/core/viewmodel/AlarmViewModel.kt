package digital.tonima.core.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import digital.tonima.core.analytics.Analytics
import digital.tonima.core.data.usecases.GetEventChecklistUseCase
import digital.tonima.core.data.usecases.ObserveAppPreferencesUseCase
import digital.tonima.core.data.usecases.ToggleChecklistItemUseCase
import digital.tonima.core.sync.WearMessagingHelper
import digital.tonima.kairos.core.model.AlarmChallengeType
import digital.tonima.kairos.core.model.ChallengeDifficulty
import digital.tonima.kairos.core.model.MathChallenge
import digital.tonima.kairos.core.model.MathChallengeGenerator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class AlarmViewModel
    @Inject
    constructor(
        private val analytics: Analytics,
        private val wearMessagingHelper: WearMessagingHelper,
        private val observeAppPreferencesUseCase: ObserveAppPreferencesUseCase,
        private val getEventChecklistUseCase: GetEventChecklistUseCase,
        private val toggleChecklistItemUseCase: ToggleChecklistItemUseCase,
    ) : ViewModel() {
        private val _uiState = MutableStateFlow(AlarmUiState())
        val uiState = _uiState.asStateFlow()

        private var userStoppedAlarm = false
        private var currentMathChallenge: MathChallenge? = null

        val didUserStopAlarm: Boolean get() = userStoppedAlarm

        fun onSideEffectConsumed(effect: AlarmSideEffect) {
            _uiState.update { it.copy(sideEffects = it.sideEffects - effect) }
        }

        fun handleIntent(intent: AlarmIntent) {
            when (intent) {
                is AlarmIntent.Init -> onInit(intent)
                AlarmIntent.Snooze -> onSnooze()
                AlarmIntent.Stop -> onStop()
                AlarmIntent.JoinMeeting -> onJoinMeeting()
                AlarmIntent.OpenMap -> onOpenMap()
                is AlarmIntent.UpdateMathInput ->
                    _uiState.update { it.copy(mathInput = intent.value, mathError = false) }
                AlarmIntent.SubmitMathAnswer -> onSubmitMathAnswer()
                AlarmIntent.ShakeDetected -> onShakeDetected()
                is AlarmIntent.UpdateCodeInput ->
                    _uiState.update { it.copy(codeInput = intent.value, codeError = false) }
                is AlarmIntent.SubmitTagOrCode -> onSubmitTagOrCode(intent.code)
                is AlarmIntent.ToggleChecklistItem -> onToggleChecklistItem(intent.itemId, intent.isChecked)
            }
        }

        private fun onInit(intent: AlarmIntent.Init) {
            _uiState.update {
                it.copy(
                    eventTitle = intent.eventTitle,
                    uniqueId = intent.uniqueId,
                    eventId = intent.eventId,
                    startTime = intent.startTime,
                    meetingUrl = intent.meetingUrl,
                    eventLocation = intent.eventLocation,
                    eventEndTime = intent.eventEndTime,
                )
            }
            viewModelScope.launch {
                val prefs = observeAppPreferencesUseCase().firstOrNull()
                val typeFromIntent =
                    intent.challengeTypeName?.let { AlarmChallengeType.fromNameOrNone(it) }
                val effectiveType =
                    typeFromIntent ?: prefs?.alarmChallengeType ?: AlarmChallengeType.NONE
                val difficulty = prefs?.challengeDifficulty ?: ChallengeDifficulty.EASY
                val expectedCode = prefs?.challengeTargetCode
                val checklist =
                    if (intent.eventId > 0L) {
                        getEventChecklistUseCase(intent.eventId)
                    } else {
                        emptyList()
                    }

                val mathChallenge =
                    if (effectiveType == AlarmChallengeType.MATH) {
                        MathChallengeGenerator.generate(difficulty)
                    } else {
                        null
                    }
                currentMathChallenge = mathChallenge
                _uiState.update {
                    it.copy(
                        challengeType = effectiveType,
                        challengeDifficulty = difficulty,
                        mathQuestion = mathChallenge?.question.orEmpty(),
                        mathInput = "",
                        mathError = false,
                        shakesCompleted = 0,
                        shakesRequired =
                            if (effectiveType == AlarmChallengeType.SHAKE) {
                                difficulty.shakesRequired
                            } else {
                                0
                            },
                        expectedTagCode = expectedCode,
                        codeInput = "",
                        codeError = false,
                        challengeSolved = effectiveType == AlarmChallengeType.NONE,
                        checklistItems = checklist,
                    )
                }
            }
        }

        private fun onToggleChecklistItem(
            itemId: Long,
            isChecked: Boolean,
        ) {
            _uiState.update { state ->
                state.copy(
                    checklistItems =
                        state.checklistItems.map { item ->
                            if (item.id == itemId) item.copy(isChecked = isChecked) else item
                        },
                )
            }
            viewModelScope.launch {
                toggleChecklistItemUseCase(itemId, isChecked)
            }
        }

        private fun onSnooze() {
            val state = _uiState.value

            analytics.logEvent(
                Analytics.EVENT_ALARM_SNOOZE,
                mapOf(Analytics.PARAM_SOURCE to Analytics.SOURCE_ACTIVITY),
            )

            viewModelScope.launch(NonCancellable + Dispatchers.IO) {
                wearMessagingHelper.sendSnoozeAlarm(
                    uniqueId = state.uniqueId,
                    eventId = state.eventId,
                    eventTitle = state.eventTitle,
                    startTime = state.startTime,
                )
            }

            _uiState.update {
                it.copy(
                    sideEffects =
                        it.sideEffects +
                            listOf(
                                AlarmSideEffect.SendSnoozeBroadcast(
                                    eventTitle = state.eventTitle,
                                    uniqueId = state.uniqueId,
                                    eventId = state.eventId,
                                    startTime = state.startTime,
                                    meetingUrl = state.meetingUrl,
                                    eventLocation = state.eventLocation,
                                    eventEndTime = state.eventEndTime,
                                ),
                                AlarmSideEffect.FinishScreen,
                            ),
                )
            }
        }

        private fun onStop() {
            val state = _uiState.value
            if (!state.challengeSolved) return
            userStoppedAlarm = true

            analytics.logEvent(
                Analytics.EVENT_ALARM_STOP,
                mapOf(Analytics.PARAM_SOURCE to Analytics.SOURCE_ACTIVITY),
            )

            viewModelScope.launch(NonCancellable + Dispatchers.IO) {
                wearMessagingHelper.sendDismissAlarm(state.uniqueId)
            }

            _uiState.update { it.copy(sideEffects = it.sideEffects + AlarmSideEffect.FinishScreen) }
        }

        private fun onSubmitMathAnswer() {
            val challenge = currentMathChallenge ?: return
            if (MathChallengeGenerator.isAnswerCorrect(challenge, _uiState.value.mathInput)) {
                _uiState.update { it.copy(challengeSolved = true, mathError = false) }
                onStop()
            } else {
                _uiState.update { it.copy(mathError = true) }
            }
        }

        private fun onShakeDetected() {
            val state = _uiState.value
            if (state.challengeType != AlarmChallengeType.SHAKE || state.challengeSolved) return
            val next = (state.shakesCompleted + 1).coerceAtMost(state.shakesRequired)
            val solved = next >= state.shakesRequired
            _uiState.update { it.copy(shakesCompleted = next, challengeSolved = solved) }
            if (solved) {
                onStop()
            }
        }

        private fun onSubmitTagOrCode(code: String) {
            val state = _uiState.value
            if (state.challengeType != AlarmChallengeType.QR_OR_NFC || state.challengeSolved) return
            val trimmed = code.trim()
            val expected = state.expectedTagCode?.trim()
            val matches =
                if (expected.isNullOrEmpty()) {
                    trimmed.isNotEmpty()
                } else {
                    trimmed.equals(expected, ignoreCase = true)
                }
            if (matches) {
                _uiState.update { it.copy(challengeSolved = true, codeError = false) }
                onStop()
            } else {
                _uiState.update { it.copy(codeError = true) }
            }
        }

        private fun onJoinMeeting() {
            val state = _uiState.value
            userStoppedAlarm = true

            analytics.logEvent(
                Analytics.EVENT_ALARM_STOP,
                mapOf(
                    Analytics.PARAM_SOURCE to Analytics.SOURCE_ACTIVITY,
                    "action" to "join_meeting",
                ),
            )
            analytics.logEvent(Analytics.EVENT_JOIN_MEETING)

            viewModelScope.launch(NonCancellable + Dispatchers.IO) {
                wearMessagingHelper.sendDismissAlarm(state.uniqueId)
            }

            state.meetingUrl?.let { url ->
                _uiState.update { it.copy(sideEffects = it.sideEffects + AlarmSideEffect.OpenMeetingUrl(url)) }
            }
            _uiState.update { it.copy(sideEffects = it.sideEffects + AlarmSideEffect.FinishScreen) }
        }

        private fun onOpenMap() {
            val state = _uiState.value
            userStoppedAlarm = true

            analytics.logEvent(
                Analytics.EVENT_ALARM_STOP,
                mapOf(
                    Analytics.PARAM_SOURCE to Analytics.SOURCE_ACTIVITY,
                    "action" to "open_map",
                ),
            )

            viewModelScope.launch(NonCancellable + Dispatchers.IO) {
                wearMessagingHelper.sendDismissAlarm(state.uniqueId)
            }

            state.eventLocation?.let { location ->
                _uiState.update { it.copy(sideEffects = it.sideEffects + AlarmSideEffect.OpenMapUrl(location)) }
            }
            _uiState.update { it.copy(sideEffects = it.sideEffects + AlarmSideEffect.FinishScreen) }
        }
    }
