package digital.tonima.core.data.usecases

import digital.tonima.core.repository.AppPreferencesRepository
import digital.tonima.kairos.core.model.AlarmChallengeType
import digital.tonima.kairos.core.model.AlarmRule
import digital.tonima.kairos.core.model.ChallengeDifficulty
import digital.tonima.kairos.core.model.IcsSubscription
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class UpdateAppPreferenceUseCase
    @Inject
    constructor(
        private val repository: AppPreferencesRepository,
    ) {
        suspend fun setGlobalAlarmEnabled(enabled: Boolean) = repository.setGlobalAlarmEnabled(enabled)

        suspend fun setVibrateOnly(enabled: Boolean) = repository.setVibrateOnly(enabled)

        suspend fun setAllDayAlarmsEnabled(enabled: Boolean) = repository.setAllDayAlarmsEnabled(enabled)

        suspend fun setAllDayAlarmHour(hour: Int) = repository.setAllDayAlarmHour(hour)

        suspend fun setAlarmOffsetMinutes(minutes: Long) = repository.setAlarmOffsetMinutes(minutes)

        suspend fun setSnoozeTimeMinutes(minutes: Int) = repository.setSnoozeTimeMinutes(minutes)

        suspend fun setSkipWeekendsEnabled(enabled: Boolean) = repository.setSkipWeekendsEnabled(enabled)

        suspend fun setAutoDismissMinutes(minutes: Int) = repository.setAutoDismissMinutes(minutes)

        suspend fun setAutostartSuggestionDismissed(dismissed: Boolean) =
            repository.setAutostartSuggestionDismissed(dismissed)

        suspend fun setLocationAlarmEnabled(enabled: Boolean) = repository.setLocationAlarmEnabled(enabled)

        suspend fun setPreferredTransportMode(mode: String) = repository.setPreferredTransportMode(mode)

        suspend fun setEnabledCalendarIds(ids: Set<String>) = repository.setEnabledCalendarIds(ids)

        suspend fun setDisabledEventIds(ids: Set<String>) = repository.setDisabledEventIds(ids)

        suspend fun setDisabledSeriesIds(ids: Set<String>) = repository.setDisabledSeriesIds(ids)

        suspend fun setVibrateOnlyEventIds(ids: Set<String>) = repository.setVibrateOnlyEventIds(ids)

        suspend fun setRatingPrompted(prompted: Boolean) = repository.setRatingPrompted(prompted)

        suspend fun setRatingCompleted(completed: Boolean) = repository.setRatingCompleted(completed)

        suspend fun setExactAlarmPermissionSkipped(skipped: Boolean) =
            repository.setExactAlarmPermissionSkipped(skipped)

        suspend fun setFullScreenIntentPermissionSkipped(skipped: Boolean) =
            repository.setFullScreenIntentPermissionSkipped(skipped)

        suspend fun setTemperatureInCelsius(isCelsius: Boolean) = repository.setTemperatureInCelsius(isCelsius)

        suspend fun setAutoJoinEnabled(enabled: Boolean) = repository.setAutoJoinEnabled(enabled)

        suspend fun setAutoFocusModeEnabled(enabled: Boolean) = repository.setAutoFocusModeEnabled(enabled)

        suspend fun setEscalatingVolumeEnabled(enabled: Boolean) = repository.setEscalatingVolumeEnabled(enabled)

        suspend fun setAnnounceEventEnabled(enabled: Boolean) = repository.setAnnounceEventEnabled(enabled)

        suspend fun setNotificationDedupEnabled(enabled: Boolean) = repository.setNotificationDedupEnabled(enabled)

        suspend fun setFocusDigestEnabled(enabled: Boolean) = repository.setFocusDigestEnabled(enabled)

        suspend fun setEventSuggestionsEnabled(enabled: Boolean) = repository.setEventSuggestionsEnabled(enabled)

        suspend fun setCustomRingtoneUri(uri: String?) = repository.setCustomRingtoneUri(uri)

        suspend fun setIcsSubscriptions(subscriptions: List<IcsSubscription>) =
            repository.setIcsSubscriptions(subscriptions)

        suspend fun setAlarmRules(rules: List<AlarmRule>) = repository.setAlarmRules(rules)

        suspend fun setCascadeOffsetsMinutes(offsets: List<Long>) = repository.setCascadeOffsetsMinutes(offsets)

        suspend fun setPauseUntilEpochMillis(epochMillis: Long?) = repository.setPauseUntilEpochMillis(epochMillis)

        suspend fun setAlarmChallengeType(type: AlarmChallengeType) = repository.setAlarmChallengeType(type)

        suspend fun setChallengeDifficulty(difficulty: ChallengeDifficulty) =
            repository.setChallengeDifficulty(difficulty)

        suspend fun setChallengeTargetCode(code: String?) = repository.setChallengeTargetCode(code)

        suspend fun setLiveCountdownEnabled(enabled: Boolean) = repository.setLiveCountdownEnabled(enabled)

        suspend fun setMeetingEndGuardEnabled(enabled: Boolean) = repository.setMeetingEndGuardEnabled(enabled)

        suspend fun setMeetingEndGuardMinutes(minutes: Int) = repository.setMeetingEndGuardMinutes(minutes)

        suspend fun setWearWristOnlyAlarmEnabled(enabled: Boolean) = repository.setWearWristOnlyAlarmEnabled(enabled)

        suspend fun setAutomationIntentsEnabled(enabled: Boolean) = repository.setAutomationIntentsEnabled(enabled)
    }
