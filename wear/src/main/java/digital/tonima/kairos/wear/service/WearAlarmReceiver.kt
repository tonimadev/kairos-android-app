package digital.tonima.kairos.wear.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import digital.tonima.core.receiver.AlarmReceiver
import digital.tonima.core.receiver.AlarmReceiver.Companion.ACTION_ALARM_TRIGGERED
import digital.tonima.core.receiver.AlarmReceiver.Companion.EXTRA_EVENT_ID
import digital.tonima.core.receiver.AlarmReceiver.Companion.EXTRA_EVENT_START_TIME
import digital.tonima.core.receiver.AlarmReceiver.Companion.EXTRA_EVENT_TITLE
import digital.tonima.core.receiver.AlarmReceiver.Companion.EXTRA_UNIQUE_ID
import digital.tonima.core.repository.AppPreferencesRepositoryImpl
import digital.tonima.core.service.AlarmSoundAndVibrateService
import digital.tonima.kairos.core.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch

class WearAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        if (intent.action != ACTION_ALARM_TRIGGERED) {
            return
        }
        val eventTitle = intent.getStringExtra(EXTRA_EVENT_TITLE) ?: context.getString(R.string.upcoming_event)
        val uniqueId = intent.getIntExtra(EXTRA_UNIQUE_ID, System.currentTimeMillis().toInt())
        val eventId = intent.getLongExtra(EXTRA_EVENT_ID, -1L)
        val startTime = intent.getLongExtra(EXTRA_EVENT_START_TIME, -1L)
        val meetingUrl = intent.getStringExtra(AlarmReceiver.EXTRA_MEETING_URL)
        val eventLocation = intent.getStringExtra(AlarmReceiver.EXTRA_EVENT_LOCATION)
        val eventEndTime = intent.getLongExtra(AlarmReceiver.EXTRA_EVENT_END_TIME, -1L)
        val challengeType = intent.getStringExtra(AlarmReceiver.EXTRA_CHALLENGE_TYPE)

        val pendingResult: PendingResult? = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val wristOnly =
                    AppPreferencesRepositoryImpl(context.applicationContext)
                        .isWearWristOnlyAlarmEnabled()
                        .firstOrNull() ?: false
                if (wristOnly && !WearOnBodyDetector.isWatchOnWrist(context)) {
                    return@launch
                }
                AlarmSoundAndVibrateService.startAlarm(
                    context = context,
                    eventTitle = eventTitle,
                    uniqueId = uniqueId,
                    eventId = eventId,
                    startTime = startTime,
                    meetingUrl = meetingUrl,
                    eventLocation = eventLocation,
                    eventEndTime = eventEndTime,
                    challengeType = challengeType,
                )
            } finally {
                pendingResult?.finish()
            }
        }
    }
}
