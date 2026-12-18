package digital.tonima.kairos.core.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class KairosBackupPayload(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val exportedAtEpochMillis: Long,
    val isGlobalAlarmEnabled: Boolean = true,
    val vibrateOnly: Boolean = false,
    val allDayAlarmsEnabled: Boolean = true,
    val allDayAlarmHour: Int = DEFAULT_ALL_DAY_HOUR,
    val alarmOffsetMinutes: Long = 0L,
    val snoozeTimeMinutes: Int = DEFAULT_SNOOZE_MINUTES,
    val skipWeekendsEnabled: Boolean = false,
    val autoDismissMinutes: Int = DEFAULT_AUTO_DISMISS_MINUTES,
    val isTemperatureInCelsius: Boolean = true,
    val isAutoJoinEnabled: Boolean = false,
    val isAutoFocusModeEnabled: Boolean = false,
    val isEscalatingVolumeEnabled: Boolean = false,
    val isAnnounceEventEnabled: Boolean = false,
    val customRingtoneUri: String? = null,
    val icsSubscriptions: List<IcsSubscription> = emptyList(),
    val alarmRules: List<AlarmRule> = emptyList(),
    val cascadeOffsetsMinutes: List<Long> = emptyList(),
    val alarmChallengeType: AlarmChallengeType = AlarmChallengeType.NONE,
    val challengeDifficulty: ChallengeDifficulty = ChallengeDifficulty.EASY,
    val challengeTargetCode: String? = null,
    val isLiveCountdownEnabled: Boolean = false,
    val isMeetingEndGuardEnabled: Boolean = false,
    val meetingEndGuardMinutes: Int = DEFAULT_END_GUARD_MINUTES,
    val isWearWristOnlyAlarmEnabled: Boolean = false,
    val isAutomationIntentsEnabled: Boolean = false,
    val checklists: List<ChecklistItem> = emptyList(),
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 1
        private const val DEFAULT_ALL_DAY_HOUR = 9
        private const val DEFAULT_SNOOZE_MINUTES = 10
        private const val DEFAULT_AUTO_DISMISS_MINUTES = 10
        private const val DEFAULT_END_GUARD_MINUTES = 5
    }
}

object KairosBackupCodec {
    private val json =
        Json {
            ignoreUnknownKeys = true
            prettyPrint = true
        }

    fun encode(payload: KairosBackupPayload): String = json.encodeToString(payload)

    fun decode(raw: String): Result<KairosBackupPayload> {
        if (raw.isBlank()) {
            return Result.failure(IllegalArgumentException("Backup content is empty"))
        }
        return try {
            val payload = json.decodeFromString<KairosBackupPayload>(raw)
            if (payload.schemaVersion !in 1..KairosBackupPayload.CURRENT_SCHEMA_VERSION) {
                Result.failure(IllegalArgumentException("Unsupported backup schema version: ${payload.schemaVersion}"))
            } else {
                Result.success(payload)
            }
        } catch (e: IllegalArgumentException) {
            Result.failure(e)
        }
    }
}
