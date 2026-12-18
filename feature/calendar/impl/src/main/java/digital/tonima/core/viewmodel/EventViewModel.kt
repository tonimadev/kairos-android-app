package digital.tonima.core.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.common.collect.ImmutableList
import com.google.common.collect.ImmutableSet
import dagger.hilt.android.lifecycle.HiltViewModel
import digital.tonima.core.data.usecases.CalculateDepartureTimeUseCase
import digital.tonima.core.data.usecases.CheckPermissionsUseCase
import digital.tonima.core.data.usecases.CreateEventUseCase
import digital.tonima.core.data.usecases.GetAvailableCalendarsUseCase
import digital.tonima.core.data.usecases.GetEventsForMonthUseCase
import digital.tonima.core.data.usecases.GetWeekendDaysUseCase
import digital.tonima.core.data.usecases.ObserveAppPreferencesUseCase
import digital.tonima.core.data.usecases.UpdateAppPreferenceUseCase
import digital.tonima.core.delegates.ProUserProvider
import digital.tonima.core.usecases.CancelEventAlarmUseCase
import digital.tonima.core.usecases.GetCurrentLocationUseCase
import digital.tonima.core.usecases.GetMeetingTimeStatsUseCase
import digital.tonima.core.usecases.GetWeatherUseCase
import digital.tonima.core.usecases.LogEventUseCase
import digital.tonima.core.usecases.ScheduleEventAlarmUseCase
import digital.tonima.core.usecases.ToggleEventAlarmUseCase
import digital.tonima.core.usecases.ToggleEventVibrateUseCase
import digital.tonima.core.util.toOpenWeatherLang
import digital.tonima.core.utils.eventLocalDate
import digital.tonima.core.viewmodel.EventIntent.ChangeBottomTab
import digital.tonima.core.viewmodel.EventIntent.ChangeInsightsPeriod
import digital.tonima.core.viewmodel.EventIntent.ChangeMonth
import digital.tonima.core.viewmodel.EventIntent.ClearCalendarFilter
import digital.tonima.core.viewmodel.EventIntent.CloseImportCalendarScreen
import digital.tonima.core.viewmodel.EventIntent.CloseManageCalendarsScreen
import digital.tonima.core.viewmodel.EventIntent.ConsumeEffect
import digital.tonima.core.viewmodel.EventIntent.CopyMeetingUrl
import digital.tonima.core.viewmodel.EventIntent.CreateEvent
import digital.tonima.core.viewmodel.EventIntent.DismissCreateEventDialog
import digital.tonima.core.viewmodel.EventIntent.FetchWeather
import digital.tonima.core.viewmodel.EventIntent.JoinMeeting
import digital.tonima.core.viewmodel.EventIntent.LoadCalendars
import digital.tonima.core.viewmodel.EventIntent.OpenImportCalendarScreen
import digital.tonima.core.viewmodel.EventIntent.OpenManageCalendarsScreen
import digital.tonima.core.viewmodel.EventIntent.RateLater
import digital.tonima.core.viewmodel.EventIntent.RateNever
import digital.tonima.core.viewmodel.EventIntent.RateNow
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
import digital.tonima.core.viewmodel.EventSideEffect.AIToolError
import digital.tonima.core.viewmodel.EventSideEffect.CopyToClipboard
import digital.tonima.core.viewmodel.EventSideEffect.OpenMeetingUrl
import digital.tonima.core.viewmodel.EventSideEffect.RequestPurchase
import digital.tonima.core.viewmodel.EventSideEffect.RequestSubscription
import digital.tonima.core.viewmodel.EventSideEffect.ShowSnackbar
import digital.tonima.core.viewmodel.UiText.StringResource
import digital.tonima.core.viewmodel.uimodel.EventUiModel
import digital.tonima.feature.calendar.bridge.CalendarNavKey
import digital.tonima.kairos.core.R
import digital.tonima.kairos.core.model.Event
import digital.tonima.kairos.core.navigation.AppNavigator
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import kotlin.time.Duration.Companion.milliseconds

@HiltViewModel
@Suppress("LongParameterList")
class EventViewModel
    @Inject
    constructor(
        proUserProvider: ProUserProvider,
        private val getEventsForMonthUseCase: GetEventsForMonthUseCase,
        private val getAvailableCalendarsUseCase: GetAvailableCalendarsUseCase,
        private val createEventUseCase: CreateEventUseCase,
        private val observeAppPreferencesUseCase: ObserveAppPreferencesUseCase,
        private val updateAppPreferenceUseCase: UpdateAppPreferenceUseCase,
        private val toggleEventAlarmUseCase: ToggleEventAlarmUseCase,
        private val toggleEventVibrateUseCase: ToggleEventVibrateUseCase,
        private val scheduleEventAlarmUseCase: ScheduleEventAlarmUseCase,
        private val cancelEventAlarmUseCase: CancelEventAlarmUseCase,
        private val calculateDepartureTimeUseCase: CalculateDepartureTimeUseCase,
        private val logEventUseCase: LogEventUseCase,
        private val checkPermissionsUseCase: CheckPermissionsUseCase,
        private val getCurrentLocationUseCase: GetCurrentLocationUseCase,
        private val getWeatherUseCase: GetWeatherUseCase,
        private val getMeetingTimeStatsUseCase: GetMeetingTimeStatsUseCase,
        private val getWeekendDaysUseCase: GetWeekendDaysUseCase,
        private val appNavigator: AppNavigator,
    ) : ViewModel(), ProUserProvider by proUserProvider {
        private val _uiState = MutableStateFlow(EventScreenUiState())
        val uiState = _uiState.asStateFlow()

        val effect = uiState.map { it.effect }.distinctUntilChanged()

        private var isGlobalAlarmEnabled = true
        private var alarmOffsetMinutes = 0L
        private var allDayAlarmsEnabled = true
        private var allDayAlarmHour = 9
        private var refreshJob: Job? = null
        private var insightsJob: Job? = null
        private var scheduleImmediateJob: Job? = null

        init {
            _uiState.update { it.copy(weekendDays = ImmutableSet.copyOf(getWeekendDaysUseCase())) }
            observePreferences()
            handleIntent(LoadCalendars)

            viewModelScope.launch {
                val stats = getMeetingTimeStatsUseCase(_uiState.value.selectedInsightsPeriod)
                _uiState.update { it.copy(meetingStats = stats) }
            }

            viewModelScope.launch {
                isAiUser.collect { isAi -> _uiState.update { it.copy(isAiUser = isAi) } }
            }

            viewModelScope.launch {
                isProUser.collect { isPro -> _uiState.update { it.copy(isProUser = isPro) } }
            }
        }

        @Suppress("CyclomaticComplexMethod")
        fun handleIntent(intent: EventIntent) {
            logEventUseCase(intent)
            viewModelScope.launch {
                when (intent) {
                    is ConsumeEffect -> _uiState.update { it.copy(effect = null) }
                    is RefreshEvents -> refreshEvents()
                    is ChangeMonth -> onMonthChanged(intent.yearMonth)
                    is SelectDate -> _uiState.update { it.copy(selectedDate = intent.date) }
                    ReturnToToday -> returnToToday()
                    LoadCalendars -> loadAvailableCalendars()
                    is ToggleCalendarFilter -> onCalendarFilterToggle(intent.calendarId, intent.enabled)
                    ClearCalendarFilter -> updateAppPreferenceUseCase.setEnabledCalendarIds(emptySet())
                    is CreateEvent -> createEvent(intent)
                    is JoinMeeting ->
                        _uiState.update {
                            it.copy(effect = OpenMeetingUrl(intent.meetingUrl))
                        }
                    is CopyMeetingUrl ->
                        _uiState.update {
                            it.copy(
                                effect =
                                    CopyToClipboard(
                                        intent.meetingUrl,
                                        StringResource(R.string.link_copied),
                                    ),
                            )
                        }
                    is ToggleEventAlarm ->
                        toggleEventAlarmUseCase(
                            intent.event.toDomainModel(),
                            intent.enabled,
                            intent.allOccurrences,
                        )
                    is ToggleEventVibrate -> toggleEventVibrateUseCase(intent.event.toDomainModel(), intent.enabled)
                    FetchWeather -> fetchWeather()
                    UpgradeToProRequest ->
                        _uiState.update {
                            it.copy(effect = RequestPurchase)
                        }
                    UpgradeToProIARequest ->
                        _uiState.update {
                            it.copy(effect = RequestSubscription)
                        }
                    is ChangeBottomTab -> _uiState.update { it.copy(selectedBottomTab = intent.tabIndex) }
                    OpenImportCalendarScreen -> appNavigator.navigateTo(CalendarNavKey.ImportCalendar)
                    CloseImportCalendarScreen -> {
                        appNavigator.popBackStack()
                        loadAvailableCalendars()
                        refreshEvents()
                    }
                    OpenManageCalendarsScreen -> appNavigator.navigateTo(CalendarNavKey.ManageCalendars)
                    CloseManageCalendarsScreen -> {
                        appNavigator.popBackStack()
                        loadAvailableCalendars()
                        refreshEvents()
                    }
                    is ChangeInsightsPeriod -> {
                        _uiState.update { it.copy(selectedInsightsPeriod = intent.period) }
                        insightsJob?.cancel()
                        insightsJob =
                            viewModelScope.launch {
                                val stats = getMeetingTimeStatsUseCase(intent.period)
                                _uiState.update { it.copy(meetingStats = stats) }
                            }
                    }
                    is SearchQueryChanged -> _uiState.update { it.copy(searchQuery = intent.query) }
                    is ShowCreateEventDialog -> _uiState.update { it.copy(showCreateEventDialog = true) }
                    DismissCreateEventDialog -> _uiState.update { it.copy(showCreateEventDialog = false) }
                    is RateNow -> onRateNow()
                    RateLater -> _uiState.update { it.copy(showRatingBottomSheet = false) }
                    RateNever -> {
                        updateAppPreferenceUseCase.setRatingCompleted(true)
                        _uiState.update { it.copy(showRatingBottomSheet = false) }
                    }
                    else -> Unit
                }
            }
        }

        private fun observePreferences() {
            observeAppPreferencesUseCase()
                .map { prefs ->
                    RelevantEventPrefs(
                        isGlobalAlarmEnabled = prefs.isGlobalAlarmEnabled,
                        allDayAlarmsEnabled = prefs.allDayAlarmsEnabled,
                        allDayAlarmHour = prefs.allDayAlarmHour,
                        alarmOffsetMinutes = prefs.alarmOffsetMinutes,
                        isLocationAlarmEnabled = prefs.isLocationAlarmEnabled,
                        preferredTransportMode = prefs.preferredTransportMode,
                        enabledCalendarIds = prefs.enabledCalendarIds,
                        disabledEventIds = prefs.disabledEventIds,
                        disabledSeriesIds = prefs.disabledSeriesIds,
                        vibrateOnlyEventIds = prefs.vibrateOnlyEventIds,
                        skipWeekendsEnabled = prefs.skipWeekendsEnabled,
                    )
                }.distinctUntilChanged()
                .onEach { appPrefs ->
                    val prevGlobalEnabled = isGlobalAlarmEnabled
                    isGlobalAlarmEnabled = appPrefs.isGlobalAlarmEnabled
                    alarmOffsetMinutes = appPrefs.alarmOffsetMinutes
                    allDayAlarmsEnabled = appPrefs.allDayAlarmsEnabled
                    allDayAlarmHour = appPrefs.allDayAlarmHour

                    _uiState.update { state ->
                        state.copy(
                            enabledCalendarIds = appPrefs.enabledCalendarIds.mapNotNull { it.toLongOrNull() }.toSet(),
                        )
                    }

                    if (prevGlobalEnabled && !appPrefs.isGlobalAlarmEnabled) {
                        _uiState.value.events.forEach { cancelEventAlarmUseCase(it.toDomainModel()) }
                    }

                    refreshEvents()
                }.launchIn(viewModelScope)
        }

        private fun refreshEvents() {
            val permissions = checkPermissionsUseCase()
            if (!permissions.hasCalendarPermission) {
                _uiState.update { it.copy(isRefreshing = false) }
                return
            }

            if (_uiState.value.availableCalendars.isEmpty()) {
                loadAvailableCalendars()
                insightsJob?.cancel()
                insightsJob =
                    viewModelScope.launch {
                        val stats = getMeetingTimeStatsUseCase(_uiState.value.selectedInsightsPeriod)
                        _uiState.update { it.copy(meetingStats = stats) }
                    }
            }

            refreshJob?.cancel()
            refreshJob =
                viewModelScope.launch {
                    _uiState.update { it.copy(isRefreshing = true) }

                    val calendarEvents = getEventsForMonthUseCase(_uiState.value.currentMonth)

                    val appPrefs = observeAppPreferencesUseCase().first()
                    val now = System.currentTimeMillis()
                    val travelWindowEnd = now + TimeUnit.HOURS.toMillis(DEPARTURE_LOOKAHEAD_HOURS)

                    val updatedEvents =
                        calendarEvents.map { event ->
                            val isInstanceDisabled = appPrefs.disabledEventIds.contains(event.uniqueIntentId.toString())
                            val isSeriesDisabled = appPrefs.disabledSeriesIds.contains(event.id.toString())
                            val isVibrateOnly = appPrefs.vibrateOnlyEventIds.contains(event.uniqueIntentId.toString())
                            val isAlarmEnabled = !(isInstanceDisabled || isSeriesDisabled)

                            var departureTime: Long? = null
                            var travelTimeMinutes: Int? = null

                            if (isAlarmEnabled &&
                                _uiState.value.isAiUser &&
                                !event.isAllDay &&
                                !event.location.isNullOrBlank() &&
                                event.startTime in now..travelWindowEnd
                            ) {
                                val departureInfo = calculateDepartureTimeUseCase(event)
                                departureTime = departureInfo?.departureTime
                                travelTimeMinutes = departureInfo?.travelTimeMinutes
                            }

                            event.copy(
                                isAlarmEnabled = isAlarmEnabled,
                                vibrateOnly = isVibrateOnly,
                                departureTime = departureTime,
                                travelTimeMinutes = travelTimeMinutes,
                            )
                        }
                    val enrichedEvents = detectConflictsAndBuffers(updatedEvents)
                    _uiState.update { state ->
                        state.copy(
                            events = ImmutableList.copyOf(enrichedEvents.map { it.toUiModel() }),
                            isRefreshing = false,
                        )
                    }

                    if (isGlobalAlarmEnabled) {
                        scheduleImmediateEvents(enrichedEvents)
                    }
                }
        }

        private fun detectConflictsAndBuffers(events: List<Event>): List<Event> {
            if (events.size < 2) return events
            val nonAllDay = events.filter { !it.isAllDay && it.endTime > it.startTime }.sortedBy { it.startTime }
            val conflictKeys = mutableSetOf<Int>()
            val backToBackKeys = mutableSetOf<Int>()

            for (i in nonAllDay.indices) {
                val a = nonAllDay[i]
                for (j in i + 1 until nonAllDay.size) {
                    val b = nonAllDay[j]
                    if (b.startTime > a.endTime + BACK_TO_BACK_WINDOW_MS) {
                        break
                    }
                    if (a.startTime < b.endTime && b.startTime < a.endTime) {
                        conflictKeys.add(a.uniqueIntentId)
                        conflictKeys.add(b.uniqueIntentId)
                    }
                    val gap = b.startTime - a.endTime
                    if (gap in 0..BACK_TO_BACK_WINDOW_MS) {
                        backToBackKeys.add(a.uniqueIntentId)
                        backToBackKeys.add(b.uniqueIntentId)
                    }
                }
            }

            return events.map { event ->
                event.copy(
                    hasConflict = event.uniqueIntentId in conflictKeys,
                    isBackToBack = event.uniqueIntentId in backToBackKeys,
                )
            }
        }

        private fun scheduleImmediateEvents(events: List<Event>) {
            val now = System.currentTimeMillis()
            val windowEnd = now + TimeUnit.MINUTES.toMillis(75 + alarmOffsetMinutes)

            scheduleImmediateJob?.cancel()
            scheduleImmediateJob =
                viewModelScope.launch {
                    events.filter { it.isAlarmEnabled }.forEach { event ->
                        val alarmFireTime =
                            if (event.isAllDay) {
                                if (!allDayAlarmsEnabled) return@forEach
                                eventLocalDate(event.startTime, isAllDay = true)
                                    .atTime(allDayAlarmHour, 0)
                                    .atZone(ZoneId.systemDefault())
                                    .toInstant()
                                    .toEpochMilli()
                            } else {
                                event.departureTime ?: (
                                    event.startTime - TimeUnit.MINUTES.toMillis(alarmOffsetMinutes)
                                )
                            }
                        if (alarmFireTime in (now + 1)..windowEnd) {
                            scheduleEventAlarmUseCase(event, event.departureTime)
                        }
                    }
                }
        }

        private fun onMonthChanged(yearMonthEpoch: Long) {
            _uiState.update { it.copy(currentMonth = yearMonthEpoch, isRefreshing = true) }
            refreshEvents()
        }

        private fun returnToToday() {
            // CORREÇÃO: Usar Epoch Day correto para representar o currentMonth
            val today = LocalDate.now()
            val firstDayOfMonthEpoch = YearMonth.from(today).atDay(1).toEpochDay()
            val monthChanged = firstDayOfMonthEpoch != _uiState.value.currentMonth

            _uiState.update {
                it.copy(
                    selectedDate = today.toEpochDay(),
                    currentMonth = firstDayOfMonthEpoch,
                )
            }
            if (monthChanged) {
                refreshEvents()
            }
        }

        private fun loadAvailableCalendars() {
            viewModelScope.launch {
                val calendars = getAvailableCalendarsUseCase()
                _uiState.update { it.copy(availableCalendars = calendars) }
            }
        }

        private suspend fun onCalendarFilterToggle(
            calendarId: Long,
            enabled: Boolean,
        ) {
            val allIds = _uiState.value.availableCalendars.map { it.id }.toSet()
            val current = _uiState.value.enabledCalendarIds.toMutableSet()

            if (current.isEmpty()) current.addAll(allIds)
            if (enabled) {
                current.add(calendarId)
            } else {
                if (current.size <= 1 && calendarId in current) return
                current.remove(calendarId)
            }

            val newLongSet: Set<Long> = if (current.containsAll(allIds)) emptySet() else current
            _uiState.update { it.copy(enabledCalendarIds = newLongSet) }

            val newStringSet = newLongSet.map { it.toString() }.toSet()
            updateAppPreferenceUseCase.setEnabledCalendarIds(newStringSet)
            refreshEvents()
        }

        private fun createEvent(intent: CreateEvent) {
            viewModelScope.launch {
                val result =
                    createEventUseCase(
                        intent.calendarId,
                        intent.title,
                        intent.description,
                        intent.location,
                        intent.startTime,
                        intent.endTime,
                        intent.isAllDay,
                    )
                if (result != null) {
                    logEventUseCase.logEventCreated()
                    handleIntent(DismissCreateEventDialog)

                    val eventDate = eventLocalDate(intent.startTime, intent.isAllDay)

                    val eventMonthEpoch = YearMonth.from(eventDate).atDay(1).toEpochDay()

                    _uiState.update { it.copy(selectedDate = eventDate.toEpochDay()) }
                    if (eventMonthEpoch != _uiState.value.currentMonth) {
                        onMonthChanged(eventMonthEpoch)
                    }

                    val enabledIds = _uiState.value.enabledCalendarIds
                    if (enabledIds.isNotEmpty() && !enabledIds.contains(intent.calendarId)) {
                        onCalendarFilterToggle(intent.calendarId, true)
                    }

                    delay(500.milliseconds)
                    refreshEvents()
                    _uiState.update {
                        it.copy(effect = ShowSnackbar(StringResource(R.string.ai_agent_event_created)))
                    }
                } else {
                    _uiState.update {
                        it.copy(effect = AIToolError(StringResource(R.string.ai_agent_event_creation_error)))
                    }
                }
            }
        }

        private fun onRateNow() {
            viewModelScope.launch {
                updateAppPreferenceUseCase.setRatingCompleted(true)
                _uiState.update {
                    it.copy(
                        showRatingBottomSheet = false,
                        effect = EventSideEffect.RequestAppReview,
                    )
                }
            }
        }

        private fun fetchWeather() {
            viewModelScope.launch {
                if (_uiState.value.isWeatherLoading) return@launch
                val appPrefs = observeAppPreferencesUseCase().first()
                val isCelsius = appPrefs.isTemperatureInCelsius
                val lang = java.util.Locale.getDefault().toOpenWeatherLang()
                _uiState.update { it.copy(isWeatherLoading = true, weatherError = null) }
                val locationStr = getCurrentLocationUseCase()
                if (locationStr != null) {
                    val parts = locationStr.split(",")
                    if (parts.size == 2) {
                        val lat = parts[0].toDoubleOrNull()
                        val lon = parts[1].toDoubleOrNull()
                        if (lat != null && lon != null) {
                            val weatherData = getWeatherUseCase(lat, lon, isCelsius, lang)
                            if (weatherData != null) {
                                _uiState.update { it.copy(weather = weatherData, isWeatherLoading = false) }
                            } else {
                                _uiState.update {
                                    it.copy(
                                        isWeatherLoading = false,
                                        weatherError = "Failed to fetch weather",
                                    )
                                }
                            }
                        } else {
                            _uiState.update { it.copy(isWeatherLoading = false, weatherError = "Invalid location") }
                        }
                    } else {
                        _uiState.update { it.copy(isWeatherLoading = false, weatherError = "Invalid location format") }
                    }
                } else {
                    _uiState.update { it.copy(isWeatherLoading = false, weatherError = "Location unavailable") }
                }
            }
        }

        private data class RelevantEventPrefs(
            val isGlobalAlarmEnabled: Boolean,
            val allDayAlarmsEnabled: Boolean,
            val allDayAlarmHour: Int,
            val alarmOffsetMinutes: Long,
            val isLocationAlarmEnabled: Boolean,
            val preferredTransportMode: String,
            val enabledCalendarIds: Set<String>,
            val disabledEventIds: Set<String>,
            val disabledSeriesIds: Set<String>,
            val vibrateOnlyEventIds: Set<String>,
            val skipWeekendsEnabled: Boolean,
        )

        private companion object {
            const val DEPARTURE_LOOKAHEAD_HOURS = 4L
            const val BACK_TO_BACK_WINDOW_MS = 300_000L
        }
    }

private fun Event.toUiModel(): EventUiModel =
    EventUiModel(
        id = id,
        title = title,
        startTime = startTime,
        endTime = endTime,
        isAlarmEnabled = isAlarmEnabled,
        isRecurring = isRecurring,
        vibrateOnly = vibrateOnly,
        isAllDay = isAllDay,
        calendarColor = calendarColor,
        meetingUrl = meetingUrl,
        location = location,
        departureTime = departureTime,
        travelTimeMinutes = travelTimeMinutes,
        category = category,
        hasConflict = hasConflict,
        isBackToBack = isBackToBack,
    )

private fun EventUiModel.toDomainModel(): Event =
    Event(
        id = id,
        title = title,
        startTime = startTime,
        endTime = endTime,
        isAlarmEnabled = isAlarmEnabled,
        isRecurring = isRecurring,
        vibrateOnly = vibrateOnly,
        isAllDay = isAllDay,
        calendarColor = calendarColor,
        meetingUrl = meetingUrl,
        location = location,
        departureTime = departureTime,
        travelTimeMinutes = travelTimeMinutes,
        category = category,
        hasConflict = hasConflict,
        isBackToBack = isBackToBack,
    )
