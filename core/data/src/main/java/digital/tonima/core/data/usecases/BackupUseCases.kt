package digital.tonima.core.data.usecases

import digital.tonima.core.data.database.EventChecklistDao
import digital.tonima.core.data.database.EventChecklistItemEntity
import digital.tonima.core.repository.AppPreferencesRepository
import digital.tonima.kairos.core.model.KairosBackupCodec
import digital.tonima.kairos.core.model.KairosBackupPayload
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ExportBackupUseCase
    @Inject
    constructor(
        private val prefsRepository: AppPreferencesRepository,
        private val checklistDao: EventChecklistDao,
    ) {
        suspend operator fun invoke(): String =
            withContext(Dispatchers.IO) {
                val prefs = prefsRepository.observeAllPreferences().first()
                val checklists = checklistDao.getAllItems().map { it.toDomain() }
                val payload =
                    KairosBackupPayload(
                        exportedAtEpochMillis = System.currentTimeMillis(),
                        isGlobalAlarmEnabled = prefs.isGlobalAlarmEnabled,
                        vibrateOnly = prefs.vibrateOnly,
                        allDayAlarmsEnabled = prefs.allDayAlarmsEnabled,
                        allDayAlarmHour = prefs.allDayAlarmHour,
                        alarmOffsetMinutes = prefs.alarmOffsetMinutes,
                        snoozeTimeMinutes = prefs.snoozeTimeMinutes,
                        skipWeekendsEnabled = prefs.skipWeekendsEnabled,
                        autoDismissMinutes = prefs.autoDismissMinutes,
                        isTemperatureInCelsius = prefs.isTemperatureInCelsius,
                        isAutoJoinEnabled = prefs.isAutoJoinEnabled,
                        isAutoFocusModeEnabled = prefs.isAutoFocusModeEnabled,
                        isEscalatingVolumeEnabled = prefs.isEscalatingVolumeEnabled,
                        isAnnounceEventEnabled = prefs.isAnnounceEventEnabled,
                        customRingtoneUri = prefs.customRingtoneUri,
                        icsSubscriptions = prefs.icsSubscriptions,
                        alarmRules = prefs.alarmRules,
                        cascadeOffsetsMinutes = prefs.cascadeOffsetsMinutes,
                        alarmChallengeType = prefs.alarmChallengeType,
                        challengeDifficulty = prefs.challengeDifficulty,
                        challengeTargetCode = prefs.challengeTargetCode,
                        isLiveCountdownEnabled = prefs.isLiveCountdownEnabled,
                        isMeetingEndGuardEnabled = prefs.isMeetingEndGuardEnabled,
                        meetingEndGuardMinutes = prefs.meetingEndGuardMinutes,
                        isWearWristOnlyAlarmEnabled = prefs.isWearWristOnlyAlarmEnabled,
                        isAutomationIntentsEnabled = prefs.isAutomationIntentsEnabled,
                        checklists = checklists,
                    )
                KairosBackupCodec.encode(payload)
            }
    }

@Singleton
class ImportBackupUseCase
    @Inject
    constructor(
        private val prefsRepository: AppPreferencesRepository,
        private val checklistDao: EventChecklistDao,
    ) {
        suspend operator fun invoke(rawJson: String): Result<KairosBackupPayload> =
            withContext(Dispatchers.IO) {
                val decoded = KairosBackupCodec.decode(rawJson)
                val payload = decoded.getOrElse { return@withContext Result.failure(it) }

                prefsRepository.setGlobalAlarmEnabled(payload.isGlobalAlarmEnabled)
                prefsRepository.setVibrateOnly(payload.vibrateOnly)
                prefsRepository.setAllDayAlarmsEnabled(payload.allDayAlarmsEnabled)
                prefsRepository.setAllDayAlarmHour(payload.allDayAlarmHour)
                prefsRepository.setAlarmOffsetMinutes(payload.alarmOffsetMinutes)
                prefsRepository.setSnoozeTimeMinutes(payload.snoozeTimeMinutes)
                prefsRepository.setSkipWeekendsEnabled(payload.skipWeekendsEnabled)
                prefsRepository.setAutoDismissMinutes(payload.autoDismissMinutes)
                prefsRepository.setTemperatureInCelsius(payload.isTemperatureInCelsius)
                prefsRepository.setAutoJoinEnabled(payload.isAutoJoinEnabled)
                prefsRepository.setAutoFocusModeEnabled(payload.isAutoFocusModeEnabled)
                prefsRepository.setEscalatingVolumeEnabled(payload.isEscalatingVolumeEnabled)
                prefsRepository.setAnnounceEventEnabled(payload.isAnnounceEventEnabled)
                prefsRepository.setCustomRingtoneUri(payload.customRingtoneUri)
                prefsRepository.setIcsSubscriptions(payload.icsSubscriptions)
                prefsRepository.setAlarmRules(payload.alarmRules)
                prefsRepository.setCascadeOffsetsMinutes(payload.cascadeOffsetsMinutes)
                prefsRepository.setAlarmChallengeType(payload.alarmChallengeType)
                prefsRepository.setChallengeDifficulty(payload.challengeDifficulty)
                prefsRepository.setChallengeTargetCode(payload.challengeTargetCode)
                prefsRepository.setLiveCountdownEnabled(payload.isLiveCountdownEnabled)
                prefsRepository.setMeetingEndGuardEnabled(payload.isMeetingEndGuardEnabled)
                prefsRepository.setMeetingEndGuardMinutes(payload.meetingEndGuardMinutes)
                prefsRepository.setWearWristOnlyAlarmEnabled(payload.isWearWristOnlyAlarmEnabled)
                prefsRepository.setAutomationIntentsEnabled(payload.isAutomationIntentsEnabled)

                checklistDao.clearAll()
                if (payload.checklists.isNotEmpty()) {
                    checklistDao.insertAll(payload.checklists.map(EventChecklistItemEntity::fromDomain))
                }
                Result.success(payload)
            }
    }
