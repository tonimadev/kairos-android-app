package digital.tonima.core.viewmodel

sealed class AlarmIntent {
    data class Init(
        val eventTitle: String,
        val uniqueId: Int,
        val eventId: Long,
        val startTime: Long,
        val meetingUrl: String?,
        val eventLocation: String?,
        val eventEndTime: Long = -1L,
        val challengeTypeName: String? = null,
    ) : AlarmIntent()

    data object Snooze : AlarmIntent()

    data object Stop : AlarmIntent()

    data object JoinMeeting : AlarmIntent()

    data object OpenMap : AlarmIntent()

    data class UpdateMathInput(val value: String) : AlarmIntent()

    data object SubmitMathAnswer : AlarmIntent()

    data object ShakeDetected : AlarmIntent()

    data class UpdateCodeInput(val value: String) : AlarmIntent()

    data class SubmitTagOrCode(val code: String) : AlarmIntent()

    data class ToggleChecklistItem(val itemId: Long, val isChecked: Boolean) : AlarmIntent()
}
