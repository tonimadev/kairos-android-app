package digital.tonima.kairos.wear.sync

import android.content.ComponentName
import android.content.Context
import androidx.wear.tiles.TileService
import androidx.wear.watchface.complications.datasource.ComplicationDataSourceUpdateRequester
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.google.android.gms.tasks.Tasks
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.Wearable
import com.google.android.gms.wearable.WearableListenerService
import digital.tonima.core.service.AlarmSoundAndVibrateService
import digital.tonima.core.sync.WearSyncSchema.EXTRA_UNIQUE_ID
import digital.tonima.core.sync.WearSyncSchema.KEY_ALL_DAY
import digital.tonima.core.sync.WearSyncSchema.KEY_DEPARTURE_TIME
import digital.tonima.core.sync.WearSyncSchema.KEY_END
import digital.tonima.core.sync.WearSyncSchema.KEY_EVENTS
import digital.tonima.core.sync.WearSyncSchema.KEY_ID
import digital.tonima.core.sync.WearSyncSchema.KEY_LOCATION
import digital.tonima.core.sync.WearSyncSchema.KEY_MEETING_URL
import digital.tonima.core.sync.WearSyncSchema.KEY_RECUR
import digital.tonima.core.sync.WearSyncSchema.KEY_START
import digital.tonima.core.sync.WearSyncSchema.KEY_TITLE
import digital.tonima.core.sync.WearSyncSchema.KEY_TRAVEL_TIME
import digital.tonima.core.sync.WearSyncSchema.PATH_DISMISS_ALARM
import digital.tonima.core.sync.WearSyncSchema.PATH_EVENTS_24H
import digital.tonima.core.sync.WearSyncSchema.PATH_SNOOZE_ALARM
import digital.tonima.kairos.core.model.Event
import digital.tonima.kairos.wear.WorkNames
import digital.tonima.kairos.wear.data.KairosComplicationService
import digital.tonima.kairos.wear.service.NextEventTileService
import logcat.LogPriority
import logcat.logcat
import digital.tonima.kairos.core.R as coreR

class WearEventListenerService : WearableListenerService() {
    override fun onCreate() {
        super.onCreate()
        logcat { "WearEventListenerService created" }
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
            logcat(LogPriority.WARN) { "Wear: Could not resolve local node id: ${t.localizedMessage}" }
            null
        }
    }

    override fun onDataChanged(dataEvents: DataEventBuffer) {
        super.onDataChanged(dataEvents)
        val localNodeId = resolveLocalNodeId()
        val events = mutableListOf<Event>()
        // An empty list from the phone is meaningful (every event was deleted or moved), so track
        // whether a payload arrived instead of only whether it had events.
        var receivedEvents = false
        dataEvents.use { buffer ->
            buffer.forEach { event ->
                val path = event.dataItem.uri.path ?: ""
                if (event.type == DataEvent.TYPE_CHANGED) {
                    when {
                        path == PATH_EVENTS_24H || path.startsWith(PATH_EVENTS_24H) -> {
                            try {
                                val dataMap = DataMapItem.fromDataItem(event.dataItem).dataMap
                                val list = dataMap.getDataMapArrayList(KEY_EVENTS)
                                val parsed = mutableListOf<Event>()
                                list?.forEach { dm ->
                                    val id = dm.getLong(KEY_ID)
                                    val title = dm.getString(KEY_TITLE) ?: getString(coreR.string.event_untitled)
                                    val start = dm.getLong(KEY_START)
                                    val end = dm.getLong(KEY_END, 0L)
                                    val meetingUrl = dm.getString(KEY_MEETING_URL)
                                    val rec = dm.getBoolean(KEY_RECUR)
                                    val allDay = dm.getBoolean(KEY_ALL_DAY)
                                    val location = dm.getString(KEY_LOCATION)
                                    val departureTime =
                                        if (dm.containsKey(
                                                KEY_DEPARTURE_TIME,
                                            )
                                        ) {
                                            dm.getLong(KEY_DEPARTURE_TIME)
                                        } else {
                                            null
                                        }
                                    val travelTime =
                                        if (dm.containsKey(KEY_TRAVEL_TIME)) dm.getInt(KEY_TRAVEL_TIME) else null

                                    parsed.add(
                                        Event(
                                            id = id,
                                            title = title,
                                            startTime = start,
                                            endTime = end,
                                            isRecurring = rec,
                                            isAllDay = allDay,
                                            meetingUrl = meetingUrl,
                                            location = location,
                                            departureTime = departureTime,
                                            travelTimeMinutes = travelTime,
                                        ),
                                    )
                                }
                                // Only replace the cache once the whole payload parsed.
                                events.clear()
                                events.addAll(parsed)
                                receivedEvents = true
                            } catch (e: Exception) {
                                // Keeps the previous cache instead of replacing it with a partial list.
                                logcat(LogPriority.ERROR) { "Wear listener parse error: ${e.localizedMessage}" }
                            }
                        }
                        path.startsWith(PATH_DISMISS_ALARM) -> {
                            val hostNodeId = event.dataItem.uri.host
                            if (localNodeId != null && hostNodeId == localNodeId) {
                                return@forEach
                            }
                            try {
                                val dataMap = DataMapItem.fromDataItem(event.dataItem).dataMap
                                val uniqueId = dataMap.getInt(EXTRA_UNIQUE_ID, -1)
                                logcat { "Wear: Received dismiss alarm sync for uniqueId: $uniqueId" }
                                AlarmSoundAndVibrateService.stopAlarm(
                                    context = applicationContext,
                                    source = "PHONE_SYNC",
                                    uniqueId = uniqueId,
                                )
                                deleteConsumedDataItem(event.dataItem.uri)
                            } catch (e: Exception) {
                                logcat(LogPriority.WARN) { "Wear: Failed to process dismiss: ${e.message}" }
                            }
                        }
                        path.startsWith(PATH_SNOOZE_ALARM) -> {
                            val hostNodeId = event.dataItem.uri.host
                            if (localNodeId != null && hostNodeId == localNodeId) {
                                return@forEach
                            }
                            try {
                                val dataMap = DataMapItem.fromDataItem(event.dataItem).dataMap
                                val uniqueId = dataMap.getInt(EXTRA_UNIQUE_ID, -1)
                                logcat {
                                    "Wear: Received snooze alarm sync for uniqueId: $uniqueId. Stopping local alarm."
                                }
                                AlarmSoundAndVibrateService.stopAlarm(
                                    context = applicationContext,
                                    source = "PHONE_SYNC",
                                    uniqueId = uniqueId,
                                )
                                deleteConsumedDataItem(event.dataItem.uri)
                            } catch (e: Exception) {
                                logcat(LogPriority.WARN) { "Wear: Failed to process snooze: ${e.message}" }
                            }
                        }
                    }
                }
            }
        }
        if (receivedEvents) {
            logcat { "Wear received ${events.size} events from phone." }
            WearEventCache.save(this, events)
            sendBroadcast(
                android.content.Intent(SyncActions.ACTION_EVENTS_UPDATED).setPackage(packageName),
            )
            try {
                ComplicationDataSourceUpdateRequester
                    .create(this, ComponentName(this, KairosComplicationService::class.java))
                    .requestUpdateAll()
                TileService.getUpdater(this).requestUpdate(NextEventTileService::class.java)
            } catch (e: Exception) {
                logcat(LogPriority.WARN) { "Wear: Failed to request complication/tile update: ${e.message}" }
            }
            triggerScheduling(this)
        } else {
            logcat { "Wear received data change but no events found." }
        }
    }

    private fun deleteConsumedDataItem(uri: android.net.Uri) {
        // Each dismiss/snooze now gets its own uniqueId-scoped path, so nothing else will ever
        // read this item again; clean it up to avoid piling up one DataItem per alarm forever.
        Wearable.getDataClient(applicationContext).deleteDataItems(uri).addOnFailureListener { t ->
            logcat { "Wear: Failed to delete consumed DataItem $uri: ${t.localizedMessage}" }
        }
    }

    private fun triggerScheduling(context: Context) {
        val work = OneTimeWorkRequestBuilder<CachedEventSchedulingWorker>().build()
        WorkManager
            .getInstance(context)
            .enqueueUniqueWork(
                WorkNames.UNIQUE_SCHEDULE_NOW,
                ExistingWorkPolicy.REPLACE,
                work,
            )
    }
}
