package digital.tonima.kairos.receivers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import dagger.hilt.android.AndroidEntryPoint
import digital.tonima.core.data.service.IcsSubscriptionSyncWorker
import digital.tonima.core.repository.AppPreferencesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import logcat.LogPriority
import logcat.logcat
import javax.inject.Inject

@AndroidEntryPoint
class AutomationReceiver : BroadcastReceiver() {
    @Inject
    lateinit var appPreferencesRepository: AppPreferencesRepository

    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        val action = intent.action ?: return
        if (action !in SUPPORTED_ACTIONS) return

        val pendingResult: PendingResult? = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                handleAutomationIntent(context, intent)
            } finally {
                pendingResult?.finish()
            }
        }
    }

    internal suspend fun handleAutomationIntent(
        context: Context,
        intent: Intent,
    ) {
        val action = intent.action ?: return
        if (action !in SUPPORTED_ACTIONS) return
        if (!appPreferencesRepository.isAutomationIntentsEnabled().first()) {
            logcat(LogPriority.INFO) { "AutomationReceiver: ignored $action (external automation disabled)" }
            return
        }
        when (action) {
            ACTION_SET_ALARMS -> {
                val enabled = intent.getBooleanExtra(EXTRA_ENABLED, true)
                appPreferencesRepository.setGlobalAlarmEnabled(enabled)
            }
            ACTION_PAUSE_ALARMS -> {
                val hours = intent.getIntExtra(EXTRA_HOURS, DEFAULT_PAUSE_HOURS)
                val pauseUntil =
                    if (hours <= 0) {
                        null
                    } else {
                        System.currentTimeMillis() + hours * MILLIS_PER_HOUR
                    }
                appPreferencesRepository.setPauseUntilEpochMillis(pauseUntil)
            }
            ACTION_SYNC_ICS -> {
                val request =
                    OneTimeWorkRequestBuilder<IcsSubscriptionSyncWorker>()
                        .setInputData(workDataOf(IcsSubscriptionSyncWorker.EXTRA_FORCE_SYNC to true))
                        .build()
                WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                    "automation_ics_sync",
                    ExistingWorkPolicy.REPLACE,
                    request,
                )
            }
        }
    }

    companion object {
        const val ACTION_SET_ALARMS = "digital.tonima.kairos.action.SET_ALARMS"
        const val ACTION_PAUSE_ALARMS = "digital.tonima.kairos.action.PAUSE_ALARMS"
        const val ACTION_SYNC_ICS = "digital.tonima.kairos.action.SYNC_ICS"
        const val EXTRA_ENABLED = "enabled"
        const val EXTRA_HOURS = "hours"
        private const val DEFAULT_PAUSE_HOURS = 24
        private const val MILLIS_PER_HOUR = 3_600_000L
        private val SUPPORTED_ACTIONS = setOf(ACTION_SET_ALARMS, ACTION_PAUSE_ALARMS, ACTION_SYNC_ICS)
    }
}
