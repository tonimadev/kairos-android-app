package digital.tonima.kairos.service

import android.content.Context
import androidx.work.ExistingWorkPolicy.REPLACE
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST
import androidx.work.WorkManager
import com.google.android.gms.tasks.Tasks
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.Wearable
import com.google.android.gms.wearable.WearableListenerService
import digital.tonima.core.service.AlarmSoundAndVibrateService
import digital.tonima.core.sync.WearSyncSchema.EXTRA_UNIQUE_ID
import digital.tonima.core.sync.WearSyncSchema.PATH_DISMISS_ALARM
import digital.tonima.core.sync.WearSyncSchema.PATH_REQUEST_SYNC
import digital.tonima.core.sync.WearSyncSchema.PATH_SNOOZE_ALARM
import logcat.LogPriority
import logcat.logcat

class WearMessagesListenerService : WearableListenerService() {
    override fun onMessageReceived(messageEvent: MessageEvent) {
        super.onMessageReceived(messageEvent)
        when (messageEvent.path) {
            PATH_REQUEST_SYNC -> {
                logcat { "Phone: Received sync request from wear. Enqueuing PhoneEventSyncWorker." }
                enqueuePhoneSync(applicationContext)
            }
        }
    }

    @Volatile
    private var cachedLocalNodeId: String? = null

    private fun resolveLocalNodeId(): String? {
        cachedLocalNodeId?.let { return it }
        return try {
            Tasks.await(Wearable.getNodeClient(applicationContext).localNode).id.also {
                cachedLocalNodeId = it
            }
        } catch (t: Exception) {
            logcat(LogPriority.WARN) { "Phone: Could not resolve local node id: ${t.localizedMessage}" }
            null
        }
    }

    override fun onDataChanged(dataEvents: DataEventBuffer) {
        super.onDataChanged(dataEvents)
        val localNodeId = resolveLocalNodeId()
        dataEvents.use { buffer ->
            buffer.forEach { event ->
                if (event.type == DataEvent.TYPE_CHANGED) {
                    val path = event.dataItem.uri.path ?: ""
                    val hostNodeId = event.dataItem.uri.host
                    if (localNodeId != null && hostNodeId == localNodeId) {
                        return@forEach
                    }
                    when {
                        path.startsWith(PATH_DISMISS_ALARM) -> {
                            try {
                                val dataMap = DataMapItem.fromDataItem(event.dataItem).dataMap
                                val uniqueId = dataMap.getInt(EXTRA_UNIQUE_ID, -1)
                                logcat { "Phone: Received dismiss alarm sync for uniqueId: $uniqueId" }
                                AlarmSoundAndVibrateService.stopAlarm(
                                    context = applicationContext,
                                    source = "WEAR_SYNC",
                                    uniqueId = uniqueId,
                                )
                                deleteConsumedDataItem(event.dataItem.uri)
                            } catch (e: Exception) {
                                logcat(LogPriority.WARN) { "Phone: Failed to process dismiss: ${e.message}" }
                            }
                        }
                        path.startsWith(PATH_SNOOZE_ALARM) -> {
                            try {
                                val dataMap = DataMapItem.fromDataItem(event.dataItem).dataMap
                                val uniqueId = dataMap.getInt(EXTRA_UNIQUE_ID, -1)
                                logcat {
                                    "Phone: Received snooze alarm sync for uniqueId: " +
                                        "$uniqueId. Stopping local alarm."
                                }
                                AlarmSoundAndVibrateService.stopAlarm(
                                    context = applicationContext,
                                    source = "WEAR_SYNC",
                                    uniqueId = uniqueId,
                                )
                                deleteConsumedDataItem(event.dataItem.uri)
                            } catch (e: Exception) {
                                logcat(LogPriority.WARN) { "Phone: Failed to process snooze: ${e.message}" }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun deleteConsumedDataItem(uri: android.net.Uri) {
        // Each dismiss/snooze now gets its own uniqueId-scoped path, so nothing else will ever
        // read this item again; clean it up to avoid piling up one DataItem per alarm forever.
        Wearable.getDataClient(applicationContext).deleteDataItems(uri).addOnFailureListener { t ->
            logcat(LogPriority.WARN) { "Phone: Failed to delete consumed DataItem $uri: ${t.localizedMessage}" }
        }
    }

    private fun enqueuePhoneSync(context: Context) {
        try {
            val request =
                OneTimeWorkRequestBuilder<PhoneEventSyncWorker>()
                    .setExpedited(RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                    .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                "phone_sync_immediate",
                REPLACE,
                request,
            )
        } catch (t: Exception) {
            logcat(
                LogPriority.ERROR,
            ) { "Phone: Failed to enqueue PhoneEventSyncWorker on request: ${t.localizedMessage}" }
        }
    }
}
