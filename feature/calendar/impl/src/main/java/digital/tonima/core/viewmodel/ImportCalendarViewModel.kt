package digital.tonima.core.viewmodel

import android.content.Context
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import digital.tonima.core.data.usecases.ObserveAppPreferencesUseCase
import digital.tonima.core.data.usecases.SyncIcsSubscriptionUseCase
import digital.tonima.core.data.usecases.UpdateAppPreferenceUseCase
import digital.tonima.core.usecases.ImportIcsException
import digital.tonima.core.usecases.ImportIcsUseCase
import digital.tonima.kairos.core.R
import digital.tonima.kairos.core.model.IcsSubscription
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import logcat.logcat
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URI
import java.util.UUID
import javax.inject.Inject

@HiltViewModel
class ImportCalendarViewModel
    @Inject
    constructor(
        private val importIcsUseCase: ImportIcsUseCase,
        private val observeAppPreferencesUseCase: ObserveAppPreferencesUseCase,
        private val updateAppPreferenceUseCase: UpdateAppPreferenceUseCase,
        private val syncIcsSubscriptionUseCase: SyncIcsSubscriptionUseCase,
        @ApplicationContext private val context: Context,
    ) : ViewModel() {
        private val _uiState = MutableStateFlow(ImportCalendarUiState())
        val uiState = _uiState.asStateFlow()

        val effect = uiState.map { it.effect }.distinctUntilChanged()

        init {
            observeAppPreferencesUseCase()
                .map { it.icsSubscriptions }
                .distinctUntilChanged()
                .onEach { subs -> _uiState.update { it.copy(subscriptions = subs) } }
                .launchIn(viewModelScope)
        }

        fun handleIntent(intent: ImportCalendarIntent) {
            when (intent) {
                is ImportCalendarIntent.ConsumeEffect -> _uiState.update { it.copy(effect = null) }
                is ImportCalendarIntent.UpdateUrl -> {
                    _uiState.update { it.copy(url = intent.url, fileUri = null) }
                }
                is ImportCalendarIntent.FileSelected -> {
                    _uiState.update { it.copy(fileUri = intent.uri, url = "") }
                }
                is ImportCalendarIntent.UpdateName -> {
                    _uiState.update { it.copy(calendarName = intent.name) }
                }
                is ImportCalendarIntent.UpdateColor -> {
                    _uiState.update { it.copy(calendarColor = intent.color) }
                }
                is ImportCalendarIntent.ToggleAlarms -> {
                    _uiState.update { it.copy(alarmsEnabled = intent.enabled) }
                }
                is ImportCalendarIntent.UpdateSyncInterval -> {
                    _uiState.update { it.copy(syncIntervalHours = intent.hours) }
                }
                is ImportCalendarIntent.SubmitImport -> {
                    importCalendar()
                }
                ImportCalendarIntent.SubscribeUrl -> {
                    subscribeToUrl()
                }
                is ImportCalendarIntent.SyncSubscriptionNow -> {
                    syncSubscriptionNow(intent.subscriptionId)
                }
                is ImportCalendarIntent.RemoveSubscription -> {
                    removeSubscription(intent.subscriptionId)
                }
                ImportCalendarIntent.DismissError -> {
                    _uiState.update { it.copy(error = null) }
                }
                ImportCalendarIntent.ResetSuccess -> {
                    _uiState.update { it.copy(isSuccess = false) }
                }
            }
        }

        private fun importCalendar() {
            val state = _uiState.value
            if (state.isLoading) return

            if (state.calendarName.isBlank()) {
                _uiState.update { it.copy(error = UiText.StringResource(R.string.import_calendar_error_name_required)) }
                return
            }

            if (state.url.isBlank() && state.fileUri == null) {
                _uiState.update {
                    it.copy(error = UiText.StringResource(R.string.import_calendar_error_source_required))
                }
                return
            }

            _uiState.update { it.copy(isLoading = true, error = null) }

            viewModelScope.launch {
                try {
                    val content =
                        withContext(Dispatchers.IO) {
                            if (state.fileUri != null) {
                                val uri = state.fileUri.toUri()
                                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use {
                                    it.readText()
                                } ?: throw UnreadableFileException()
                            } else {
                                fetchIcsFromUrl(state.url)
                            }
                        }

                    val result =
                        importIcsUseCase(
                            content = content,
                            calendarName = state.calendarName,
                            color = state.calendarColor,
                            alarmsEnabled = state.alarmsEnabled,
                        )

                    if (result.isSuccess) {
                        _uiState.update { it.copy(isLoading = false, isSuccess = true) }
                    } else {
                        val error = result.exceptionOrNull()
                        logcat { "ICS import failed: ${error?.message}" }
                        _uiState.update { it.copy(isLoading = false, error = errorMessageFor(error)) }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    logcat { "ICS import failed: ${e.message}" }
                    _uiState.update { it.copy(isLoading = false, error = errorMessageFor(e)) }
                }
            }
        }

        private fun subscribeToUrl() {
            val state = _uiState.value
            if (state.isLoading) return
            if (state.calendarName.isBlank()) {
                _uiState.update { it.copy(error = UiText.StringResource(R.string.import_calendar_error_name_required)) }
                return
            }
            if (state.url.isBlank()) {
                _uiState.update {
                    it.copy(error = UiText.StringResource(R.string.import_calendar_error_source_required))
                }
                return
            }

            _uiState.update { it.copy(isLoading = true, error = null) }
            viewModelScope.launch {
                val subscription =
                    IcsSubscription(
                        id = UUID.randomUUID().toString(),
                        url = syncIcsSubscriptionUseCase.normalizeUrl(state.url),
                        calendarName = state.calendarName.trim(),
                        color = state.calendarColor,
                        alarmsEnabled = state.alarmsEnabled,
                        syncIntervalHours = state.syncIntervalHours,
                    )
                val result = syncIcsSubscriptionUseCase(subscription)
                if (result.isSuccess) {
                    _uiState.update {
                        it.copy(isLoading = false, isSuccess = true, url = "", calendarName = "")
                    }
                } else {
                    val err = result.exceptionOrNull()
                    _uiState.update { it.copy(isLoading = false, error = errorMessageFor(err)) }
                }
            }
        }

        private fun syncSubscriptionNow(subscriptionId: String) {
            val subscription = _uiState.value.subscriptions.firstOrNull { it.id == subscriptionId } ?: return
            if (_uiState.value.syncingSubscriptionId != null) return
            _uiState.update { it.copy(syncingSubscriptionId = subscriptionId) }
            viewModelScope.launch {
                syncIcsSubscriptionUseCase(subscription)
                _uiState.update { it.copy(syncingSubscriptionId = null) }
            }
        }

        private fun removeSubscription(subscriptionId: String) {
            viewModelScope.launch {
                val remaining = _uiState.value.subscriptions.filterNot { it.id == subscriptionId }
                updateAppPreferenceUseCase.setIcsSubscriptions(remaining)
            }
        }

        private fun fetchIcsFromUrl(rawUrl: String): String {
            val uri = URI(syncIcsSubscriptionUseCase.normalizeUrl(rawUrl))
            val scheme = uri.scheme?.lowercase()
            if (scheme != "http" && scheme != "https") {
                throw IllegalArgumentException("Unsupported URL scheme: $scheme")
            }
            val connection =
                (uri.toURL().openConnection() as HttpURLConnection).apply {
                    connectTimeout = HTTP_TIMEOUT_MS
                    readTimeout = HTTP_TIMEOUT_MS
                    instanceFollowRedirects = true
                }
            return try {
                val status = connection.responseCode
                if (status !in 200..299) {
                    throw IllegalStateException("HTTP $status while fetching ICS")
                }
                connection.inputStream.use { input ->
                    val buffer = ByteArray(8192)
                    val out = ByteArrayOutputStream()
                    var total = 0
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        total += read
                        if (total > MAX_ICS_BYTES) {
                            throw IllegalStateException("ICS payload exceeds maximum size")
                        }
                        out.write(buffer, 0, read)
                    }
                    out.toString(Charsets.UTF_8.name())
                }
            } finally {
                connection.disconnect()
            }
        }

        private companion object {
            const val HTTP_TIMEOUT_MS = 15_000
            const val MAX_ICS_BYTES = 5 * 1024 * 1024
        }

        private fun errorMessageFor(error: Throwable?): UiText =
            UiText.StringResource(
                when (error) {
                    is ImportIcsException.NoEvents -> R.string.import_calendar_error_no_events
                    is ImportIcsException.CalendarCreationFailed -> R.string.import_calendar_error_create_calendar
                    is UnreadableFileException -> R.string.import_calendar_error_read_file
                    else -> R.string.import_calendar_error_generic
                },
            )

        private class UnreadableFileException : Exception("Could not read the selected file")
    }
