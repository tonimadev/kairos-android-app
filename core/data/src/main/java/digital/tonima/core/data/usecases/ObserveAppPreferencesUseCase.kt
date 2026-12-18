package digital.tonima.core.data.usecases

import digital.tonima.core.repository.AppPreferencesRepository
import digital.tonima.kairos.core.model.AlarmChallengeType
import digital.tonima.kairos.core.model.AlarmRule
import digital.tonima.kairos.core.model.ChallengeDifficulty
import digital.tonima.kairos.core.model.IcsSubscription
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

data class AppPreferences(
    val isGlobalAlarmEnabled: Boolean,
    val vibrateOnly: Boolean,
    val allDayAlarmsEnabled: Boolean,
    val allDayAlarmHour: Int,
    val alarmOffsetMinutes: Long,
    val isLocationAlarmEnabled: Boolean,
    val preferredTransportMode: String,
    val enabledCalendarIds: Set<String>,
    val snoozeTimeMinutes: Int,
    val autostartSuggestionDismissed: Boolean,
    val disabledEventIds: Set<String>,
    val disabledSeriesIds: Set<String>,
    val vibrateOnlyEventIds: Set<String>,
    val exactAlarmPermissionSkipped: Boolean,
    val fullScreenIntentPermissionSkipped: Boolean,
    val skipWeekendsEnabled: Boolean,
    val autoDismissMinutes: Int,
    val isTemperatureInCelsius: Boolean,
    val isAutoJoinEnabled: Boolean,
    val isAutoFocusModeEnabled: Boolean,
    val isEscalatingVolumeEnabled: Boolean = false,
    val isAnnounceEventEnabled: Boolean = false,
    val isNotificationDedupEnabled: Boolean = false,
    val isFocusDigestEnabled: Boolean = false,
    val isEventSuggestionsEnabled: Boolean = false,
    val customRingtoneUri: String? = null,
    val icsSubscriptions: List<IcsSubscription> = emptyList(),
    val alarmRules: List<AlarmRule> = emptyList(),
    val cascadeOffsetsMinutes: List<Long> = emptyList(),
    val pauseUntilEpochMillis: Long? = null,
    val alarmChallengeType: AlarmChallengeType = AlarmChallengeType.NONE,
    val challengeDifficulty: ChallengeDifficulty = ChallengeDifficulty.EASY,
    val challengeTargetCode: String? = null,
    val isLiveCountdownEnabled: Boolean = false,
    val isMeetingEndGuardEnabled: Boolean = false,
    val meetingEndGuardMinutes: Int = 5,
    val isWearWristOnlyAlarmEnabled: Boolean = false,
    val isAutomationIntentsEnabled: Boolean = false,
)

@Singleton
class ObserveAppPreferencesUseCase
    @Inject
    constructor(
        private val repository: AppPreferencesRepository,
    ) {
        operator fun invoke(): Flow<AppPreferences> =
            repository
                .observeAllPreferences()
                .map { raw ->
                    AppPreferences(
                        isGlobalAlarmEnabled = raw.isGlobalAlarmEnabled,
                        vibrateOnly = raw.vibrateOnly,
                        allDayAlarmsEnabled = raw.allDayAlarmsEnabled,
                        allDayAlarmHour = raw.allDayAlarmHour,
                        alarmOffsetMinutes = raw.alarmOffsetMinutes,
                        isLocationAlarmEnabled = raw.isLocationAlarmEnabled,
                        preferredTransportMode = raw.preferredTransportMode,
                        enabledCalendarIds = raw.enabledCalendarIds,
                        snoozeTimeMinutes = raw.snoozeTimeMinutes,
                        autostartSuggestionDismissed = raw.autostartSuggestionDismissed,
                        disabledEventIds = raw.disabledEventIds,
                        disabledSeriesIds = raw.disabledSeriesIds,
                        vibrateOnlyEventIds = raw.vibrateOnlyEventIds,
                        exactAlarmPermissionSkipped = raw.exactAlarmPermissionSkipped,
                        fullScreenIntentPermissionSkipped = raw.fullScreenIntentPermissionSkipped,
                        skipWeekendsEnabled = raw.skipWeekendsEnabled,
                        autoDismissMinutes = raw.autoDismissMinutes,
                        isTemperatureInCelsius = raw.isTemperatureInCelsius,
                        isAutoJoinEnabled = raw.isAutoJoinEnabled,
                        isAutoFocusModeEnabled = raw.isAutoFocusModeEnabled,
                        isEscalatingVolumeEnabled = raw.isEscalatingVolumeEnabled,
                        isAnnounceEventEnabled = raw.isAnnounceEventEnabled,
                        isNotificationDedupEnabled = raw.isNotificationDedupEnabled,
                        isFocusDigestEnabled = raw.isFocusDigestEnabled,
                        isEventSuggestionsEnabled = raw.isEventSuggestionsEnabled,
                        customRingtoneUri = raw.customRingtoneUri,
                        icsSubscriptions = raw.icsSubscriptions,
                        alarmRules = raw.alarmRules,
                        cascadeOffsetsMinutes = raw.cascadeOffsetsMinutes,
                        pauseUntilEpochMillis = raw.pauseUntilEpochMillis,
                        alarmChallengeType = raw.alarmChallengeType,
                        challengeDifficulty = raw.challengeDifficulty,
                        challengeTargetCode = raw.challengeTargetCode,
                        isLiveCountdownEnabled = raw.isLiveCountdownEnabled,
                        isMeetingEndGuardEnabled = raw.isMeetingEndGuardEnabled,
                        meetingEndGuardMinutes = raw.meetingEndGuardMinutes,
                        isWearWristOnlyAlarmEnabled = raw.isWearWristOnlyAlarmEnabled,
                        isAutomationIntentsEnabled = raw.isAutomationIntentsEnabled,
                    )
                }.distinctUntilChanged()
    }
