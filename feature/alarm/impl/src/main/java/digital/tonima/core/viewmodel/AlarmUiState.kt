package digital.tonima.core.viewmodel

import digital.tonima.kairos.core.model.AlarmChallengeType
import digital.tonima.kairos.core.model.ChallengeDifficulty
import digital.tonima.kairos.core.model.ChecklistItem

data class AlarmUiState(
    val eventTitle: String = "",
    val uniqueId: Int = -1,
    val eventId: Long = -1L,
    val startTime: Long = -1L,
    val meetingUrl: String? = null,
    val eventLocation: String? = null,
    val eventEndTime: Long = -1L,
    val challengeType: AlarmChallengeType = AlarmChallengeType.NONE,
    val challengeDifficulty: ChallengeDifficulty = ChallengeDifficulty.EASY,
    val mathQuestion: String = "",
    val mathInput: String = "",
    val mathError: Boolean = false,
    val shakesCompleted: Int = 0,
    val shakesRequired: Int = 0,
    val expectedTagCode: String? = null,
    val codeInput: String = "",
    val codeError: Boolean = false,
    val challengeSolved: Boolean = true,
    val checklistItems: List<ChecklistItem> = emptyList(),
    val sideEffects: List<AlarmSideEffect> = emptyList(),
) {
    val hasMeetingUrl: Boolean get() = !meetingUrl.isNullOrEmpty()
    val hasLocation: Boolean get() = !eventLocation.isNullOrBlank()
}
