package digital.tonima.kairos.ui.viewmodel

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import digital.tonima.core.data.usecases.AddChecklistItemUseCase
import digital.tonima.core.data.usecases.DeleteChecklistItemUseCase
import digital.tonima.core.data.usecases.GenerateOfflineBriefingUseCase
import digital.tonima.core.data.usecases.ObserveEventChecklistUseCase
import digital.tonima.core.data.usecases.ToggleChecklistItemUseCase
import digital.tonima.kairos.core.model.ChecklistItem
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale
import javax.inject.Inject

data class OfflineBriefingUiState(
    val summaryText: String? = null,
    val isLoading: Boolean = false,
    val isSpeaking: Boolean = false,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class AgendaExtrasViewModel
    @Inject
    constructor(
        private val generateOfflineBriefingUseCase: GenerateOfflineBriefingUseCase,
        private val observeEventChecklistUseCase: ObserveEventChecklistUseCase,
        private val addChecklistItemUseCase: AddChecklistItemUseCase,
        private val toggleChecklistItemUseCase: ToggleChecklistItemUseCase,
        private val deleteChecklistItemUseCase: DeleteChecklistItemUseCase,
        @ApplicationContext private val context: Context,
    ) : ViewModel() {
        private val _briefingState = MutableStateFlow(OfflineBriefingUiState())
        val briefingState: StateFlow<OfflineBriefingUiState> = _briefingState.asStateFlow()

        private val _selectedChecklistEvent = MutableStateFlow<Pair<Long, String>?>(null)
        val selectedChecklistEvent: StateFlow<Pair<Long, String>?> = _selectedChecklistEvent.asStateFlow()

        val checklistItems: StateFlow<List<ChecklistItem>> =
            _selectedChecklistEvent
                .flatMapLatest { pair ->
                    if (pair == null) flowOf(emptyList()) else observeEventChecklistUseCase(pair.first)
                }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

        private var tts: TextToSpeech? = null

        fun generateOfflineBriefing(autoSpeak: Boolean = false) {
            if (_briefingState.value.isLoading) return
            _briefingState.update { it.copy(isLoading = true) }
            viewModelScope.launch {
                val summary = generateOfflineBriefingUseCase()
                _briefingState.update { it.copy(summaryText = summary, isLoading = false) }
                if (autoSpeak) {
                    speakText(summary)
                }
            }
        }

        fun toggleSpeakBriefing() {
            val current = _briefingState.value
            if (current.isSpeaking) {
                tts?.stop()
                _briefingState.update { it.copy(isSpeaking = false) }
                return
            }
            val text = current.summaryText
            if (text != null) {
                speakText(text)
            } else {
                generateOfflineBriefing(autoSpeak = true)
            }
        }

        fun openChecklist(
            eventId: Long,
            eventTitle: String,
        ) {
            _selectedChecklistEvent.value = eventId to eventTitle
        }

        fun closeChecklist() {
            _selectedChecklistEvent.value = null
        }

        fun addChecklistItem(text: String) {
            val eventId = _selectedChecklistEvent.value?.first ?: return
            viewModelScope.launch {
                addChecklistItemUseCase(eventId, text)
            }
        }

        fun toggleChecklistItem(
            itemId: Long,
            isChecked: Boolean,
        ) {
            viewModelScope.launch {
                toggleChecklistItemUseCase(itemId, isChecked)
            }
        }

        fun deleteChecklistItem(itemId: Long) {
            viewModelScope.launch {
                deleteChecklistItemUseCase(itemId)
            }
        }

        private fun speakText(text: String) {
            tts?.stop()
            tts?.shutdown()
            tts =
                TextToSpeech(context) { status ->
                    if (status == TextToSpeech.SUCCESS) {
                        val engine = tts ?: return@TextToSpeech
                        engine.language = Locale.getDefault()
                        engine.setOnUtteranceProgressListener(
                            object : UtteranceProgressListener() {
                                override fun onStart(utteranceId: String?) {
                                    _briefingState.update { it.copy(isSpeaking = true) }
                                }

                                override fun onDone(utteranceId: String?) {
                                    _briefingState.update { it.copy(isSpeaking = false) }
                                }

                                @Deprecated("Deprecated in Java")
                                override fun onError(utteranceId: String?) {
                                    _briefingState.update { it.copy(isSpeaking = false) }
                                }
                            },
                        )
                        engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "offline_briefing")
                    } else {
                        _briefingState.update { it.copy(isSpeaking = false) }
                    }
                }
        }

        override fun onCleared() {
            super.onCleared()
            tts?.stop()
            tts?.shutdown()
            tts = null
        }
    }
