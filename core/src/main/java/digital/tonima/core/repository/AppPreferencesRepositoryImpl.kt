package digital.tonima.core.repository

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.paulrybitskyi.hiltbinder.BindType
import dagger.hilt.android.qualifiers.ApplicationContext
import digital.tonima.kairos.core.model.AlarmChallengeType
import digital.tonima.kairos.core.model.AlarmRule
import digital.tonima.kairos.core.model.AlarmRuleCodec
import digital.tonima.kairos.core.model.ChallengeDifficulty
import digital.tonima.kairos.core.model.IcsSubscription
import digital.tonima.kairos.core.model.IcsSubscriptionCodec
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
@BindType(installIn = BindType.Component.SINGLETON, to = AppPreferencesRepository::class)
@Suppress("TooManyFunctions")
class AppPreferencesRepositoryImpl
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) : AppPreferencesRepository {
        private object PreferencesKeys {
            val GLOBAL_ALARM_ENABLED = booleanPreferencesKey("global_alarm_enabled")
            val DISABLED_EVENT_IDS = stringSetPreferencesKey("disabled_event_ids")
            val DISABLED_SERIES_IDS = stringSetPreferencesKey("disabled_series_ids")
            val VIBRATE_ONLY_EVENT_IDS = stringSetPreferencesKey("vibrate_only_event_ids")
            val VIBRATE_ONLY = booleanPreferencesKey("vibrate_only")
            val AUTOSTART_SUGGESTION_DISMISSED = booleanPreferencesKey("autostart_suggestion_dismissed")
            val INSTALLATION_DATE = longPreferencesKey("installation_date")
            val RATING_PROMPTED = booleanPreferencesKey("rating_prompted")
            val RATING_COMPLETED = booleanPreferencesKey("rating_completed")
            val ALL_DAY_ALARMS_ENABLED = booleanPreferencesKey("all_day_alarms_enabled")
            val ALL_DAY_ALARM_HOUR = intPreferencesKey("all_day_alarm_hour")
            val ALARM_OFFSET_MINUTES = longPreferencesKey("alarm_offset_minutes")
            val ENABLED_CALENDAR_IDS = stringSetPreferencesKey("enabled_calendar_ids")
            val SNOOZE_TIME_MINUTES = intPreferencesKey("snooze_time_minutes")
            val SKIP_WEEKENDS_ENABLED = booleanPreferencesKey("skip_weekends_enabled")
            val AUTO_DISMISS_MINUTES = intPreferencesKey("auto_dismiss_minutes")
            val WAKE_UP_HISTORY = stringSetPreferencesKey("wake_up_history")
            val PREFERRED_CITY = stringPreferencesKey("preferred_city")
            val LOCATION_ALARM_ENABLED = booleanPreferencesKey("location_alarm_enabled")
            val PREFERRED_TRANSPORT_MODE = stringPreferencesKey("preferred_transport_mode")
            val EXACT_ALARM_PERMISSION_SKIPPED = booleanPreferencesKey("exact_alarm_permission_skipped")
            val FULL_SCREEN_INTENT_PERMISSION_SKIPPED = booleanPreferencesKey("full_screen_intent_permission_skipped")
            val TEMPERATURE_IN_CELSIUS = booleanPreferencesKey("temperature_in_celsius")
            val AUTO_JOIN_ENABLED = booleanPreferencesKey("auto_join_enabled")
            val AUTO_FOCUS_MODE_ENABLED = booleanPreferencesKey("auto_focus_mode_enabled")
            val ESCALATING_VOLUME_ENABLED = booleanPreferencesKey("escalating_volume_enabled")
            val ANNOUNCE_EVENT_ENABLED = booleanPreferencesKey("announce_event_enabled")
            val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
            val SNOOZE_COUNT = intPreferencesKey("snooze_count")
            val AI_USAGE_COUNT = intPreferencesKey("ai_usage_count")
            val CUSTOM_RINGTONE_URI = stringPreferencesKey("custom_ringtone_uri")
            val IS_PRO_USER = booleanPreferencesKey("is_pro_user")
            val IS_AI_USER = booleanPreferencesKey("is_ai_user")
            val NOTIFICATION_DEDUP_ENABLED = booleanPreferencesKey("notification_dedup_enabled")
            val FOCUS_DIGEST_ENABLED = booleanPreferencesKey("focus_digest_enabled")
            val EVENT_SUGGESTIONS_ENABLED = booleanPreferencesKey("event_suggestions_enabled")
            val ICS_SUBSCRIPTIONS = stringPreferencesKey("ics_subscriptions")
            val ALARM_RULES = stringPreferencesKey("alarm_rules")
            val CASCADE_OFFSETS_MINUTES = stringPreferencesKey("cascade_offsets_minutes")
            val PAUSE_UNTIL_EPOCH_MILLIS = longPreferencesKey("pause_until_epoch_millis")
            val ALARM_CHALLENGE_TYPE = stringPreferencesKey("alarm_challenge_type")
            val CHALLENGE_DIFFICULTY = stringPreferencesKey("challenge_difficulty")
            val CHALLENGE_TARGET_CODE = stringPreferencesKey("challenge_target_code")
            val LIVE_COUNTDOWN_ENABLED = booleanPreferencesKey("live_countdown_enabled")
            val MEETING_END_GUARD_ENABLED = booleanPreferencesKey("meeting_end_guard_enabled")
            val MEETING_END_GUARD_MINUTES = intPreferencesKey("meeting_end_guard_minutes")
            val WEAR_WRIST_ONLY_ALARM_ENABLED = booleanPreferencesKey("wear_wrist_only_alarm_enabled")
            val AUTOMATION_INTENTS_ENABLED = booleanPreferencesKey("automation_intents_enabled")
        }

        private val safeData: Flow<Preferences> =
            context.dataStore.data.catch { exception ->
                if (exception is IOException) {
                    emit(emptyPreferences())
                } else {
                    throw exception
                }
            }

        override fun observeAllPreferences(): Flow<RawAppPreferences> =
            safeData.map(::toRawAppPreferences).distinctUntilChanged()

        private fun Preferences.flag(
            key: Preferences.Key<Boolean>,
            default: Boolean = false,
        ): Boolean = this[key] ?: default

        private fun toRawAppPreferences(preferences: Preferences): RawAppPreferences =
            RawAppPreferences(
                isGlobalAlarmEnabled = preferences.flag(PreferencesKeys.GLOBAL_ALARM_ENABLED, true),
                vibrateOnly = preferences.flag(PreferencesKeys.VIBRATE_ONLY),
                allDayAlarmsEnabled = preferences.flag(PreferencesKeys.ALL_DAY_ALARMS_ENABLED),
                allDayAlarmHour = preferences[PreferencesKeys.ALL_DAY_ALARM_HOUR] ?: 9,
                alarmOffsetMinutes = preferences[PreferencesKeys.ALARM_OFFSET_MINUTES] ?: 0L,
                isLocationAlarmEnabled = preferences.flag(PreferencesKeys.LOCATION_ALARM_ENABLED),
                preferredTransportMode =
                    preferences[PreferencesKeys.PREFERRED_TRANSPORT_MODE] ?: "driving",
                enabledCalendarIds = preferences[PreferencesKeys.ENABLED_CALENDAR_IDS] ?: emptySet(),
                snoozeTimeMinutes = preferences[PreferencesKeys.SNOOZE_TIME_MINUTES] ?: 10,
                autostartSuggestionDismissed =
                    preferences.flag(PreferencesKeys.AUTOSTART_SUGGESTION_DISMISSED),
                disabledEventIds = preferences[PreferencesKeys.DISABLED_EVENT_IDS] ?: emptySet(),
                disabledSeriesIds = preferences[PreferencesKeys.DISABLED_SERIES_IDS] ?: emptySet(),
                vibrateOnlyEventIds = preferences[PreferencesKeys.VIBRATE_ONLY_EVENT_IDS] ?: emptySet(),
                exactAlarmPermissionSkipped =
                    preferences.flag(PreferencesKeys.EXACT_ALARM_PERMISSION_SKIPPED),
                fullScreenIntentPermissionSkipped =
                    preferences.flag(PreferencesKeys.FULL_SCREEN_INTENT_PERMISSION_SKIPPED),
                skipWeekendsEnabled = preferences.flag(PreferencesKeys.SKIP_WEEKENDS_ENABLED),
                autoDismissMinutes = preferences[PreferencesKeys.AUTO_DISMISS_MINUTES] ?: 10,
                isTemperatureInCelsius = preferences.flag(PreferencesKeys.TEMPERATURE_IN_CELSIUS, true),
                isAutoJoinEnabled = preferences.flag(PreferencesKeys.AUTO_JOIN_ENABLED),
                isAutoFocusModeEnabled = preferences.flag(PreferencesKeys.AUTO_FOCUS_MODE_ENABLED),
                isEscalatingVolumeEnabled = preferences.flag(PreferencesKeys.ESCALATING_VOLUME_ENABLED),
                isAnnounceEventEnabled = preferences.flag(PreferencesKeys.ANNOUNCE_EVENT_ENABLED),
                isNotificationDedupEnabled = preferences.flag(PreferencesKeys.NOTIFICATION_DEDUP_ENABLED),
                isFocusDigestEnabled = preferences.flag(PreferencesKeys.FOCUS_DIGEST_ENABLED),
                isEventSuggestionsEnabled = preferences.flag(PreferencesKeys.EVENT_SUGGESTIONS_ENABLED),
                customRingtoneUri = preferences[PreferencesKeys.CUSTOM_RINGTONE_URI],
                icsSubscriptions =
                    IcsSubscriptionCodec.decodeList(preferences[PreferencesKeys.ICS_SUBSCRIPTIONS]),
                alarmRules = AlarmRuleCodec.decodeList(preferences[PreferencesKeys.ALARM_RULES]),
                cascadeOffsetsMinutes =
                    AlarmRuleCodec.decodeLongList(preferences[PreferencesKeys.CASCADE_OFFSETS_MINUTES]),
                pauseUntilEpochMillis = preferences[PreferencesKeys.PAUSE_UNTIL_EPOCH_MILLIS],
                alarmChallengeType =
                    AlarmChallengeType.fromNameOrNone(preferences[PreferencesKeys.ALARM_CHALLENGE_TYPE]),
                challengeDifficulty =
                    ChallengeDifficulty.fromNameOrEasy(preferences[PreferencesKeys.CHALLENGE_DIFFICULTY]),
                challengeTargetCode = preferences[PreferencesKeys.CHALLENGE_TARGET_CODE],
                isLiveCountdownEnabled = preferences.flag(PreferencesKeys.LIVE_COUNTDOWN_ENABLED),
                isMeetingEndGuardEnabled = preferences.flag(PreferencesKeys.MEETING_END_GUARD_ENABLED),
                meetingEndGuardMinutes = preferences[PreferencesKeys.MEETING_END_GUARD_MINUTES] ?: 5,
                isWearWristOnlyAlarmEnabled = preferences.flag(PreferencesKeys.WEAR_WRIST_ONLY_ALARM_ENABLED),
                isAutomationIntentsEnabled = preferences.flag(PreferencesKeys.AUTOMATION_INTENTS_ENABLED),
            )

        override fun isGlobalAlarmEnabled(): Flow<Boolean> {
            return context.dataStore.data
                .map { preferences ->
                    preferences[PreferencesKeys.GLOBAL_ALARM_ENABLED] ?: true
                }
        }

        override suspend fun setGlobalAlarmEnabled(enabled: Boolean) {
            context.dataStore.edit { preferences ->
                preferences[PreferencesKeys.GLOBAL_ALARM_ENABLED] = enabled
            }
        }

        override fun getDisabledEventIds(): Flow<Set<String>> {
            return context.dataStore.data
                .map { preferences ->
                    preferences[PreferencesKeys.DISABLED_EVENT_IDS] ?: emptySet()
                }
        }

        override suspend fun setDisabledEventIds(ids: Set<String>) {
            context.dataStore.edit { preferences ->
                preferences[PreferencesKeys.DISABLED_EVENT_IDS] = ids
            }
        }

        override fun getDisabledSeriesIds(): Flow<Set<String>> {
            return context.dataStore.data
                .map { preferences ->
                    preferences[PreferencesKeys.DISABLED_SERIES_IDS] ?: emptySet()
                }
        }

        override suspend fun setDisabledSeriesIds(ids: Set<String>) {
            context.dataStore.edit { preferences ->
                preferences[PreferencesKeys.DISABLED_SERIES_IDS] = ids
            }
        }

        override fun getVibrateOnlyEventIds(): Flow<Set<String>> {
            return context.dataStore.data
                .map { preferences ->
                    preferences[PreferencesKeys.VIBRATE_ONLY_EVENT_IDS] ?: emptySet()
                }
        }

        override suspend fun setVibrateOnlyEventIds(ids: Set<String>) {
            context.dataStore.edit { preferences ->
                preferences[PreferencesKeys.VIBRATE_ONLY_EVENT_IDS] = ids
            }
        }

        override fun getVibrateOnly(): Flow<Boolean> {
            return context.dataStore.data
                .map { preferences ->
                    preferences[PreferencesKeys.VIBRATE_ONLY] ?: false
                }
        }

        override suspend fun setVibrateOnly(enabled: Boolean) {
            context.dataStore.edit { preferences ->
                preferences[PreferencesKeys.VIBRATE_ONLY] = enabled
            }
        }

        override fun getAutostartSuggestionDismissed(): Flow<Boolean> {
            return context.dataStore.data
                .map { preferences ->
                    preferences[PreferencesKeys.AUTOSTART_SUGGESTION_DISMISSED] ?: false
                }
        }

        override suspend fun setAutostartSuggestionDismissed(dismissed: Boolean) {
            context.dataStore.edit { preferences ->
                preferences[PreferencesKeys.AUTOSTART_SUGGESTION_DISMISSED] = dismissed
            }
        }

        override fun getInstallationDate(): Flow<Long> {
            return context.dataStore.data
                .map { preferences ->
                    preferences[PreferencesKeys.INSTALLATION_DATE] ?: 0L
                }
        }

        override suspend fun setInstallationDate(date: Long) {
            context.dataStore.edit { preferences ->
                preferences[PreferencesKeys.INSTALLATION_DATE] = date
            }
        }

        override fun isRatingPrompted(): Flow<Boolean> {
            return context.dataStore.data
                .map { preferences ->
                    preferences[PreferencesKeys.RATING_PROMPTED] ?: false
                }
        }

        override suspend fun setRatingPrompted(prompted: Boolean) {
            context.dataStore.edit { preferences ->
                preferences[PreferencesKeys.RATING_PROMPTED] = prompted
            }
        }

        override fun isRatingCompleted(): Flow<Boolean> {
            return context.dataStore.data
                .map { preferences ->
                    preferences[PreferencesKeys.RATING_COMPLETED] ?: false
                }
        }

        override suspend fun setRatingCompleted(completed: Boolean) {
            context.dataStore.edit { preferences ->
                preferences[PreferencesKeys.RATING_COMPLETED] = completed
            }
        }

        override suspend fun setOnboardingCompleted(completed: Boolean) {
            context.dataStore.edit { preferences ->
                preferences[PreferencesKeys.ONBOARDING_COMPLETED] = completed
            }
        }

        override fun isOnboardingCompleted(): Flow<Boolean> {
            return context.dataStore.data
                .map { preferences ->
                    preferences[PreferencesKeys.ONBOARDING_COMPLETED] ?: false
                }
        }

        override fun getSnoozeCount(): Flow<Int> {
            return context.dataStore.data
                .map { preferences ->
                    preferences[PreferencesKeys.SNOOZE_COUNT] ?: 0
                }
        }

        override suspend fun incrementSnoozeCount() {
            context.dataStore.edit { preferences ->
                val current = preferences[PreferencesKeys.SNOOZE_COUNT] ?: 0
                preferences[PreferencesKeys.SNOOZE_COUNT] = current + 1
            }
        }

        override fun getAiUsageCount(): Flow<Int> {
            return context.dataStore.data
                .map { preferences ->
                    preferences[PreferencesKeys.AI_USAGE_COUNT] ?: 0
                }
        }

        override suspend fun incrementAiUsageCount() {
            context.dataStore.edit { preferences ->
                val current = preferences[PreferencesKeys.AI_USAGE_COUNT] ?: 0
                preferences[PreferencesKeys.AI_USAGE_COUNT] = current + 1
            }
        }

        override fun isAllDayAlarmsEnabled(): Flow<Boolean> {
            return context.dataStore.data
                .map { preferences ->
                    preferences[PreferencesKeys.ALL_DAY_ALARMS_ENABLED] ?: true
                }
        }

        override suspend fun setAllDayAlarmsEnabled(enabled: Boolean) {
            context.dataStore.edit { preferences ->
                preferences[PreferencesKeys.ALL_DAY_ALARMS_ENABLED] = enabled
            }
        }

        override fun getAllDayAlarmHour(): Flow<Int> {
            return context.dataStore.data
                .map { preferences ->
                    preferences[PreferencesKeys.ALL_DAY_ALARM_HOUR] ?: 9
                }
        }

        override suspend fun setAllDayAlarmHour(hour: Int) {
            context.dataStore.edit { preferences ->
                preferences[PreferencesKeys.ALL_DAY_ALARM_HOUR] = hour
            }
        }

        override fun getAlarmOffsetMinutes(): Flow<Long> {
            return context.dataStore.data
                .map { preferences ->
                    preferences[PreferencesKeys.ALARM_OFFSET_MINUTES] ?: 0L
                }
        }

        override suspend fun setAlarmOffsetMinutes(minutes: Long) {
            context.dataStore.edit { preferences ->
                preferences[PreferencesKeys.ALARM_OFFSET_MINUTES] = minutes
            }
        }

        override fun getEnabledCalendarIds(): Flow<Set<String>> {
            return context.dataStore.data
                .map { preferences ->
                    preferences[PreferencesKeys.ENABLED_CALENDAR_IDS] ?: emptySet()
                }
        }

        override suspend fun setEnabledCalendarIds(ids: Set<String>) {
            context.dataStore.edit { preferences ->
                preferences[PreferencesKeys.ENABLED_CALENDAR_IDS] = ids
            }
        }

        override fun getSnoozeTimeMinutes(): Flow<Int> {
            return context.dataStore.data
                .map { preferences ->
                    preferences[PreferencesKeys.SNOOZE_TIME_MINUTES] ?: 10
                }
        }

        override suspend fun setSnoozeTimeMinutes(minutes: Int) {
            context.dataStore.edit { preferences ->
                preferences[PreferencesKeys.SNOOZE_TIME_MINUTES] = minutes
            }
        }

        override fun isSkipWeekendsEnabled(): Flow<Boolean> {
            return context.dataStore.data
                .map { preferences ->
                    preferences[PreferencesKeys.SKIP_WEEKENDS_ENABLED] ?: false
                }
        }

        override suspend fun setSkipWeekendsEnabled(enabled: Boolean) {
            context.dataStore.edit { preferences ->
                preferences[PreferencesKeys.SKIP_WEEKENDS_ENABLED] = enabled
            }
        }

        override fun getAutoDismissMinutes(): Flow<Int> {
            return context.dataStore.data
                .map { preferences ->
                    preferences[PreferencesKeys.AUTO_DISMISS_MINUTES] ?: 10
                }
        }

        override suspend fun setAutoDismissMinutes(minutes: Int) {
            context.dataStore.edit { preferences ->
                preferences[PreferencesKeys.AUTO_DISMISS_MINUTES] = minutes
            }
        }

        override fun getWakeUpHistory(): Flow<List<Long>> {
            return context.dataStore.data
                .map { preferences ->
                    preferences[PreferencesKeys.WAKE_UP_HISTORY]
                        ?.mapNotNull { it.toLongOrNull() }
                        ?.sorted()
                        ?: emptyList()
                }
        }

        override suspend fun addWakeUpTimestamp(timestamp: Long) {
            context.dataStore.edit { preferences ->
                val currentHistory =
                    preferences[PreferencesKeys.WAKE_UP_HISTORY]
                        ?.mapNotNull { it.toLongOrNull() }
                        ?.toMutableList() ?: mutableListOf()

                currentHistory.add(timestamp)

                // Manter apenas os últimos 14 dias de histórico para análise
                val limitedHistory =
                    currentHistory
                        .sortedDescending()
                        .take(14)
                        .map { it.toString() }
                        .toSet()

                preferences[PreferencesKeys.WAKE_UP_HISTORY] = limitedHistory
            }
        }

        override fun getPreferredCity(): Flow<String?> {
            return context.dataStore.data
                .map { preferences ->
                    preferences[PreferencesKeys.PREFERRED_CITY]
                }
        }

        override suspend fun setPreferredCity(city: String) {
            context.dataStore.edit { preferences ->
                preferences[PreferencesKeys.PREFERRED_CITY] = city
            }
        }

        override fun isLocationAlarmEnabled(): Flow<Boolean> {
            return context.dataStore.data
                .map { preferences ->
                    preferences[PreferencesKeys.LOCATION_ALARM_ENABLED] ?: false
                }
        }

        override suspend fun setLocationAlarmEnabled(enabled: Boolean) {
            context.dataStore.edit { preferences ->
                preferences[PreferencesKeys.LOCATION_ALARM_ENABLED] = enabled
            }
        }

        override fun getPreferredTransportMode(): Flow<String> {
            return context.dataStore.data
                .map { preferences ->
                    preferences[PreferencesKeys.PREFERRED_TRANSPORT_MODE] ?: "driving"
                }
        }

        override suspend fun setPreferredTransportMode(mode: String) {
            context.dataStore.edit { preferences ->
                preferences[PreferencesKeys.PREFERRED_TRANSPORT_MODE] = mode
            }
        }

        override fun isExactAlarmPermissionSkipped(): Flow<Boolean> {
            return context.dataStore.data
                .map { preferences ->
                    preferences[PreferencesKeys.EXACT_ALARM_PERMISSION_SKIPPED] ?: false
                }
        }

        override suspend fun setExactAlarmPermissionSkipped(skipped: Boolean) {
            context.dataStore.edit { preferences ->
                preferences[PreferencesKeys.EXACT_ALARM_PERMISSION_SKIPPED] = skipped
            }
        }

        override fun isFullScreenIntentPermissionSkipped(): Flow<Boolean> {
            return context.dataStore.data
                .map { preferences ->
                    preferences[PreferencesKeys.FULL_SCREEN_INTENT_PERMISSION_SKIPPED] ?: false
                }
        }

        override suspend fun setFullScreenIntentPermissionSkipped(skipped: Boolean) {
            context.dataStore.edit { preferences ->
                preferences[PreferencesKeys.FULL_SCREEN_INTENT_PERMISSION_SKIPPED] = skipped
            }
        }

        override fun isTemperatureInCelsius(): Flow<Boolean> {
            return context.dataStore.data
                .map { preferences ->
                    preferences[PreferencesKeys.TEMPERATURE_IN_CELSIUS] ?: true
                }
        }

        override suspend fun setTemperatureInCelsius(isCelsius: Boolean) {
            context.dataStore.edit { preferences ->
                preferences[PreferencesKeys.TEMPERATURE_IN_CELSIUS] = isCelsius
            }
        }

        override fun isAutoJoinEnabled(): Flow<Boolean> {
            return context.dataStore.data
                .map { preferences ->
                    preferences[PreferencesKeys.AUTO_JOIN_ENABLED] ?: false
                }
        }

        override suspend fun setAutoJoinEnabled(enabled: Boolean) {
            context.dataStore.edit { preferences ->
                preferences[PreferencesKeys.AUTO_JOIN_ENABLED] = enabled
            }
        }

        override fun isEscalatingVolumeEnabled(): Flow<Boolean> {
            return context.dataStore.data
                .map { preferences ->
                    preferences[PreferencesKeys.ESCALATING_VOLUME_ENABLED] ?: false
                }
        }

        override suspend fun setEscalatingVolumeEnabled(enabled: Boolean) {
            context.dataStore.edit { preferences ->
                preferences[PreferencesKeys.ESCALATING_VOLUME_ENABLED] = enabled
            }
        }

        override fun isAnnounceEventEnabled(): Flow<Boolean> {
            return context.dataStore.data
                .map { preferences ->
                    preferences[PreferencesKeys.ANNOUNCE_EVENT_ENABLED] ?: false
                }
        }

        override suspend fun setAnnounceEventEnabled(enabled: Boolean) {
            context.dataStore.edit { preferences ->
                preferences[PreferencesKeys.ANNOUNCE_EVENT_ENABLED] = enabled
            }
        }

        override fun isAutoFocusModeEnabled(): Flow<Boolean> {
            return context.dataStore.data
                .map { preferences ->
                    preferences[PreferencesKeys.AUTO_FOCUS_MODE_ENABLED] ?: false
                }
        }

        override suspend fun setAutoFocusModeEnabled(enabled: Boolean) {
            context.dataStore.edit { preferences ->
                preferences[PreferencesKeys.AUTO_FOCUS_MODE_ENABLED] = enabled
            }
        }

        override fun isNotificationDedupEnabled(): Flow<Boolean> {
            return context.dataStore.data
                .map { preferences ->
                    preferences[PreferencesKeys.NOTIFICATION_DEDUP_ENABLED] ?: false
                }
        }

        override suspend fun setNotificationDedupEnabled(enabled: Boolean) {
            context.dataStore.edit { preferences ->
                preferences[PreferencesKeys.NOTIFICATION_DEDUP_ENABLED] = enabled
            }
        }

        override fun isFocusDigestEnabled(): Flow<Boolean> {
            return context.dataStore.data
                .map { preferences ->
                    preferences[PreferencesKeys.FOCUS_DIGEST_ENABLED] ?: false
                }
        }

        override suspend fun setFocusDigestEnabled(enabled: Boolean) {
            context.dataStore.edit { preferences ->
                preferences[PreferencesKeys.FOCUS_DIGEST_ENABLED] = enabled
            }
        }

        override fun isEventSuggestionsEnabled(): Flow<Boolean> {
            return context.dataStore.data
                .map { preferences ->
                    preferences[PreferencesKeys.EVENT_SUGGESTIONS_ENABLED] ?: false
                }
        }

        override suspend fun setEventSuggestionsEnabled(enabled: Boolean) {
            context.dataStore.edit { preferences ->
                preferences[PreferencesKeys.EVENT_SUGGESTIONS_ENABLED] = enabled
            }
        }

        override fun getCustomRingtoneUri(): Flow<String?> {
            return context.dataStore.data.map { preferences ->
                preferences[PreferencesKeys.CUSTOM_RINGTONE_URI]
            }
        }

        override suspend fun setCustomRingtoneUri(uri: String?) {
            context.dataStore.edit { preferences ->
                if (uri == null) {
                    preferences.remove(PreferencesKeys.CUSTOM_RINGTONE_URI)
                } else {
                    preferences[PreferencesKeys.CUSTOM_RINGTONE_URI] = uri
                }
            }
        }

        override fun getIcsSubscriptions(): Flow<List<IcsSubscription>> =
            safeData.map { preferences ->
                IcsSubscriptionCodec.decodeList(preferences[PreferencesKeys.ICS_SUBSCRIPTIONS])
            }

        override suspend fun setIcsSubscriptions(subscriptions: List<IcsSubscription>) {
            context.dataStore.edit { preferences ->
                preferences[PreferencesKeys.ICS_SUBSCRIPTIONS] = IcsSubscriptionCodec.encodeList(subscriptions)
            }
        }

        override fun getAlarmRules(): Flow<List<AlarmRule>> =
            safeData.map { preferences ->
                AlarmRuleCodec.decodeList(preferences[PreferencesKeys.ALARM_RULES])
            }

        override suspend fun setAlarmRules(rules: List<AlarmRule>) {
            context.dataStore.edit { preferences ->
                preferences[PreferencesKeys.ALARM_RULES] = AlarmRuleCodec.encodeList(rules)
            }
        }

        override fun getCascadeOffsetsMinutes(): Flow<List<Long>> =
            safeData.map { preferences ->
                AlarmRuleCodec.decodeLongList(preferences[PreferencesKeys.CASCADE_OFFSETS_MINUTES])
            }

        override suspend fun setCascadeOffsetsMinutes(offsets: List<Long>) {
            context.dataStore.edit { preferences ->
                preferences[PreferencesKeys.CASCADE_OFFSETS_MINUTES] =
                    AlarmRuleCodec.encodeLongList(offsets.distinct().sortedDescending())
            }
        }

        override fun getPauseUntilEpochMillis(): Flow<Long?> =
            safeData.map { preferences ->
                preferences[PreferencesKeys.PAUSE_UNTIL_EPOCH_MILLIS]
            }

        override suspend fun setPauseUntilEpochMillis(epochMillis: Long?) {
            context.dataStore.edit { preferences ->
                if (epochMillis == null) {
                    preferences.remove(PreferencesKeys.PAUSE_UNTIL_EPOCH_MILLIS)
                } else {
                    preferences[PreferencesKeys.PAUSE_UNTIL_EPOCH_MILLIS] = epochMillis
                }
            }
        }

        override fun getAlarmChallengeType(): Flow<AlarmChallengeType> =
            safeData.map { preferences ->
                AlarmChallengeType.fromNameOrNone(preferences[PreferencesKeys.ALARM_CHALLENGE_TYPE])
            }

        override suspend fun setAlarmChallengeType(type: AlarmChallengeType) {
            context.dataStore.edit { preferences ->
                preferences[PreferencesKeys.ALARM_CHALLENGE_TYPE] = type.name
            }
        }

        override fun getChallengeDifficulty(): Flow<ChallengeDifficulty> =
            safeData.map { preferences ->
                ChallengeDifficulty.fromNameOrEasy(preferences[PreferencesKeys.CHALLENGE_DIFFICULTY])
            }

        override suspend fun setChallengeDifficulty(difficulty: ChallengeDifficulty) {
            context.dataStore.edit { preferences ->
                preferences[PreferencesKeys.CHALLENGE_DIFFICULTY] = difficulty.name
            }
        }

        override fun getChallengeTargetCode(): Flow<String?> =
            safeData.map { preferences ->
                preferences[PreferencesKeys.CHALLENGE_TARGET_CODE]
            }

        override suspend fun setChallengeTargetCode(code: String?) {
            context.dataStore.edit { preferences ->
                if (code.isNullOrBlank()) {
                    preferences.remove(PreferencesKeys.CHALLENGE_TARGET_CODE)
                } else {
                    preferences[PreferencesKeys.CHALLENGE_TARGET_CODE] = code.trim()
                }
            }
        }

        override fun isLiveCountdownEnabled(): Flow<Boolean> =
            safeData.map { preferences -> preferences[PreferencesKeys.LIVE_COUNTDOWN_ENABLED] ?: false }

        override suspend fun setLiveCountdownEnabled(enabled: Boolean) {
            context.dataStore.edit { preferences ->
                preferences[PreferencesKeys.LIVE_COUNTDOWN_ENABLED] = enabled
            }
        }

        override fun isMeetingEndGuardEnabled(): Flow<Boolean> =
            safeData.map { preferences -> preferences[PreferencesKeys.MEETING_END_GUARD_ENABLED] ?: false }

        override suspend fun setMeetingEndGuardEnabled(enabled: Boolean) {
            context.dataStore.edit { preferences ->
                preferences[PreferencesKeys.MEETING_END_GUARD_ENABLED] = enabled
            }
        }

        override fun getMeetingEndGuardMinutes(): Flow<Int> =
            safeData.map { preferences -> preferences[PreferencesKeys.MEETING_END_GUARD_MINUTES] ?: 5 }

        override suspend fun setMeetingEndGuardMinutes(minutes: Int) {
            context.dataStore.edit { preferences ->
                preferences[PreferencesKeys.MEETING_END_GUARD_MINUTES] = minutes.coerceIn(1, 30)
            }
        }

        override fun isWearWristOnlyAlarmEnabled(): Flow<Boolean> =
            safeData.map { preferences -> preferences[PreferencesKeys.WEAR_WRIST_ONLY_ALARM_ENABLED] ?: false }

        override suspend fun setWearWristOnlyAlarmEnabled(enabled: Boolean) {
            context.dataStore.edit { preferences ->
                preferences[PreferencesKeys.WEAR_WRIST_ONLY_ALARM_ENABLED] = enabled
            }
        }

        override fun isAutomationIntentsEnabled(): Flow<Boolean> =
            safeData.map { preferences -> preferences[PreferencesKeys.AUTOMATION_INTENTS_ENABLED] ?: false }

        override suspend fun setAutomationIntentsEnabled(enabled: Boolean) {
            context.dataStore.edit { preferences ->
                preferences[PreferencesKeys.AUTOMATION_INTENTS_ENABLED] = enabled
            }
        }

        override fun isProUser(): Flow<Boolean> {
            return context.dataStore.data.map { preferences ->
                preferences[PreferencesKeys.IS_PRO_USER] ?: false
            }
        }

        override suspend fun setProUser(isPro: Boolean) {
            context.dataStore.edit { preferences ->
                preferences[PreferencesKeys.IS_PRO_USER] = isPro
            }
        }

        override fun isAiUser(): Flow<Boolean> {
            return context.dataStore.data.map { preferences ->
                preferences[PreferencesKeys.IS_AI_USER] ?: false
            }
        }

        override suspend fun setAiUser(isAi: Boolean) {
            context.dataStore.edit { preferences ->
                preferences[PreferencesKeys.IS_AI_USER] = isAi
            }
        }
    }
