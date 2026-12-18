package digital.tonima.core.repository

import digital.tonima.kairos.core.model.AlarmChallengeType
import digital.tonima.kairos.core.model.AlarmRule
import digital.tonima.kairos.core.model.ChallengeDifficulty
import digital.tonima.kairos.core.model.IcsSubscription
import kotlinx.coroutines.flow.Flow

interface AlarmAutomationPreferencesRepository {
    fun getIcsSubscriptions(): Flow<List<IcsSubscription>>

    suspend fun setIcsSubscriptions(subscriptions: List<IcsSubscription>)

    fun getAlarmRules(): Flow<List<AlarmRule>>

    suspend fun setAlarmRules(rules: List<AlarmRule>)

    fun getCascadeOffsetsMinutes(): Flow<List<Long>>

    suspend fun setCascadeOffsetsMinutes(offsets: List<Long>)

    fun getPauseUntilEpochMillis(): Flow<Long?>

    suspend fun setPauseUntilEpochMillis(epochMillis: Long?)

    fun getAlarmChallengeType(): Flow<AlarmChallengeType>

    suspend fun setAlarmChallengeType(type: AlarmChallengeType)

    fun getChallengeDifficulty(): Flow<ChallengeDifficulty>

    suspend fun setChallengeDifficulty(difficulty: ChallengeDifficulty)

    fun getChallengeTargetCode(): Flow<String?>

    suspend fun setChallengeTargetCode(code: String?)

    fun isLiveCountdownEnabled(): Flow<Boolean>

    suspend fun setLiveCountdownEnabled(enabled: Boolean)

    fun isMeetingEndGuardEnabled(): Flow<Boolean>

    suspend fun setMeetingEndGuardEnabled(enabled: Boolean)

    fun getMeetingEndGuardMinutes(): Flow<Int>

    suspend fun setMeetingEndGuardMinutes(minutes: Int)

    fun isWearWristOnlyAlarmEnabled(): Flow<Boolean>

    suspend fun setWearWristOnlyAlarmEnabled(enabled: Boolean)

    fun isAutomationIntentsEnabled(): Flow<Boolean>

    suspend fun setAutomationIntentsEnabled(enabled: Boolean)
}
