package digital.tonima.core.viewmodel

import androidx.compose.runtime.Immutable
import digital.tonima.core.repository.AudioWarningState
import digital.tonima.kairos.core.model.AlarmChallengeType
import digital.tonima.kairos.core.model.AlarmRule
import digital.tonima.kairos.core.model.ChallengeDifficulty

@Immutable
data class SettingsUiState(
    val isGlobalAlarmEnabled: Boolean = true,
    val vibrateOnly: Boolean = false,
    val allDayAlarmsEnabled: Boolean = true,
    val allDayAlarmHour: Int = 9,
    val alarmOffsetMinutes: Long = 0L,
    val snoozeTimeMinutes: Int = 10,
    val skipWeekends: Boolean = false,
    val autoDismissMinutes: Int = 10,
    val isLocationAlarmEnabled: Boolean = false,
    val preferredTransportMode: String = "driving",
    val isTemperatureInCelsius: Boolean = true,
    val isAutoJoinEnabled: Boolean = false,
    val isAutoFocusModeEnabled: Boolean = false,
    val isEscalatingVolumeEnabled: Boolean = false,
    val isAnnounceEventEnabled: Boolean = false,
    val isNotificationDedupEnabled: Boolean = false,
    val isFocusDigestEnabled: Boolean = false,
    val isEventSuggestionsEnabled: Boolean = false,
    val hasNotificationListenerAccess: Boolean = false,
    val customRingtoneUri: String? = null,
    val showAutostartSuggestion: Boolean = false,
    val hasCalendarPermission: Boolean = false,
    val hasPostNotificationsPermission: Boolean = false,
    val hasExactAlarmPermission: Boolean = false,
    val hasFullScreenIntentPermission: Boolean = false,
    val hasLocationPermission: Boolean = false,
    val hasBackgroundLocationPermission: Boolean = false,
    val skippedExactAlarmPermission: Boolean = false,
    val skippedFullScreenIntentPermission: Boolean = false,
    val audioWarning: AudioWarningState = AudioWarningState.NORMAL,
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
    val effect: SettingsSideEffect? = null,
)
