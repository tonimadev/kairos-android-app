package digital.tonima.core.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStore
import digital.tonima.kairos.core.model.AlarmChallengeType
import digital.tonima.kairos.core.model.AlarmRule
import digital.tonima.kairos.core.model.ChallengeDifficulty
import digital.tonima.kairos.core.model.IcsSubscription
import kotlinx.coroutines.flow.Flow

val Context.dataStore: DataStore<Preferences> by preferencesDataStore(
    name = "app_preferences",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

data class RawAppPreferences(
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

interface AppPreferencesRepository :
    AlarmPreferencesRepository,
    AlarmAutomationPreferencesRepository,
    EventPreferencesRepository,
    AppStatusRepository,
    NotificationPreferencesRepository {
    fun observeAllPreferences(): Flow<RawAppPreferences>
}
