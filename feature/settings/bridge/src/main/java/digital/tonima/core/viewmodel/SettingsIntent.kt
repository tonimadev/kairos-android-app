package digital.tonima.core.viewmodel

import digital.tonima.kairos.core.model.AlarmChallengeType
import digital.tonima.kairos.core.model.AlarmOffset
import digital.tonima.kairos.core.model.AlarmRule
import digital.tonima.kairos.core.model.ChallengeDifficulty
import digital.tonima.kairos.core.navigation.BaseIntent

sealed class SettingsIntent : BaseIntent {
    data object ConsumeEffect : SettingsIntent()

    data class ToggleGlobalAlarms(val enabled: Boolean) : SettingsIntent()

    data class ToggleVibrateOnly(val enabled: Boolean) : SettingsIntent()

    data class ToggleAllDayAlarms(val enabled: Boolean) : SettingsIntent()

    data class UpdateAllDayAlarmHour(val hour: Int) : SettingsIntent()

    data class UpdateAlarmOffset(val offset: AlarmOffset) : SettingsIntent()

    data class UpdateSnoozeTime(val minutes: Int) : SettingsIntent()

    data class ToggleSkipWeekends(val enabled: Boolean) : SettingsIntent()

    data class UpdateAutoDismissMinutes(val minutes: Int) : SettingsIntent()

    data class ToggleLocationAlarm(val enabled: Boolean) : SettingsIntent()

    data class ToggleAutoJoin(val enabled: Boolean) : SettingsIntent()

    data class ToggleAutoFocusMode(val enabled: Boolean) : SettingsIntent()

    data class ToggleEscalatingVolume(val enabled: Boolean) : SettingsIntent()

    data class ToggleAnnounceEvent(val enabled: Boolean) : SettingsIntent()

    data class ToggleNotificationDedup(val enabled: Boolean) : SettingsIntent()

    data class ToggleFocusDigest(val enabled: Boolean) : SettingsIntent()

    data class ToggleEventSuggestions(val enabled: Boolean) : SettingsIntent()

    data class ChangeTransportMode(val mode: String) : SettingsIntent()

    data class ToggleTemperatureUnit(val isCelsius: Boolean) : SettingsIntent()

    object DismissAutostartSuggestion : SettingsIntent()

    object CheckPermissions : SettingsIntent()

    object SkipExactAlarmPermission : SettingsIntent()

    object SkipFullScreenIntentPermission : SettingsIntent()

    object OpenSettings : SettingsIntent()

    object CloseSettings : SettingsIntent()

    data class UpdateCustomRingtoneUri(val uri: String?) : SettingsIntent()

    data class UpdateCascadeOffsets(val offsets: List<Long>) : SettingsIntent()

    data class UpdatePauseUntil(val epochMillis: Long?) : SettingsIntent()

    data class AddAlarmRule(val rule: AlarmRule) : SettingsIntent()

    data class ToggleAlarmRule(val ruleId: String, val enabled: Boolean) : SettingsIntent()

    data class DeleteAlarmRule(val ruleId: String) : SettingsIntent()

    data class UpdateAlarmChallengeType(val type: AlarmChallengeType) : SettingsIntent()

    data class UpdateChallengeDifficulty(val difficulty: ChallengeDifficulty) : SettingsIntent()

    data class UpdateChallengeTargetCode(val code: String?) : SettingsIntent()

    data class ToggleLiveCountdown(val enabled: Boolean) : SettingsIntent()

    data class ToggleMeetingEndGuard(val enabled: Boolean) : SettingsIntent()

    data class ToggleWearWristOnlyAlarm(val enabled: Boolean) : SettingsIntent()

    data class ToggleAutomationIntents(val enabled: Boolean) : SettingsIntent()

    data class ExportBackupToUri(val uriString: String) : SettingsIntent()

    data class ImportBackupFromUri(val uriString: String) : SettingsIntent()
}
