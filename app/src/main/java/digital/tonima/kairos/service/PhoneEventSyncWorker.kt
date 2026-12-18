package digital.tonima.kairos.service

import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.hilt.work.HiltWorker
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy.KEEP
import androidx.work.ExistingWorkPolicy.REPLACE
import androidx.work.ForegroundInfo
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.wearable.DataClient
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import digital.tonima.core.analytics.CrashReporter
import digital.tonima.core.data.usecases.CalculateDepartureTimeUseCase
import digital.tonima.core.data.usecases.GetEventsForMonthUseCase
import digital.tonima.core.delegates.ProUserProvider
import digital.tonima.core.repository.AppPreferencesRepository
import digital.tonima.core.sync.WearSyncSchema.KEY_ALL_DAY
import digital.tonima.core.sync.WearSyncSchema.KEY_DEPARTURE_TIME
import digital.tonima.core.sync.WearSyncSchema.KEY_END
import digital.tonima.core.sync.WearSyncSchema.KEY_EVENTS
import digital.tonima.core.sync.WearSyncSchema.KEY_GENERATED_AT
import digital.tonima.core.sync.WearSyncSchema.KEY_ID
import digital.tonima.core.sync.WearSyncSchema.KEY_LOCATION
import digital.tonima.core.sync.WearSyncSchema.KEY_MEETING_URL
import digital.tonima.core.sync.WearSyncSchema.KEY_RECUR
import digital.tonima.core.sync.WearSyncSchema.KEY_START
import digital.tonima.core.sync.WearSyncSchema.KEY_TITLE
import digital.tonima.core.sync.WearSyncSchema.KEY_TRAVEL_TIME
import digital.tonima.core.sync.WearSyncSchema.PATH_EVENTS_24H
import digital.tonima.core.utils.NotificationHelper
import digital.tonima.core.utils.localDate
import digital.tonima.kairos.core.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.tasks.await
import logcat.LogPriority
import logcat.logcat
import java.time.LocalDate
import java.time.YearMonth.now
import java.util.concurrent.TimeUnit

@HiltWorker
class PhoneEventSyncWorker
    @AssistedInject
    constructor(
        @Assisted appContext: Context,
        @Assisted workerParams: WorkerParameters,
        private val getEventsForMonthUseCase: GetEventsForMonthUseCase,
        private val proUserProvider: ProUserProvider,
        private val calculateDepartureTimeUseCase: CalculateDepartureTimeUseCase,
        private val crashReporter: CrashReporter,
        private val appPreferencesRepository: AppPreferencesRepository,
    ) : CoroutineWorker(appContext, workerParams) {
        override suspend fun getForegroundInfo(): ForegroundInfo {
            val notification =
                NotificationCompat.Builder(applicationContext, NotificationHelper.CHANNEL_DAILY_BRIEFING)
                    .setSmallIcon(applicationContext.applicationInfo.icon)
                    .setContentTitle(applicationContext.getString(R.string.app_name))
                    .setPriority(NotificationCompat.PRIORITY_LOW)
                    .setSilent(true)
                    .build()
            return ForegroundInfo(FOREGROUND_NOTIFICATION_ID, notification)
        }

        override suspend fun doWork(): Result =
            try {
                val isAiUser = proUserProvider.isAiUser.first()
                val prefs = appPreferencesRepository.observeAllPreferences().firstOrNull()
                val isGlobalAlarmEnabled = prefs?.isGlobalAlarmEnabled ?: true
                val disabledEventIds = prefs?.disabledEventIds.orEmpty()
                val disabledSeriesIds = prefs?.disabledSeriesIds.orEmpty()

                val now = System.currentTimeMillis()
                val end = now + TimeUnit.HOURS.toMillis(24)
                val travelWindowEnd = now + TimeUnit.HOURS.toMillis(DEPARTURE_LOOKAHEAD_HOURS)
                val today = LocalDate.now()
                val ymNow = now()
                val ymNext = ymNow.plusMonths(1)
                // Use the same use case as the phone's own AlarmSchedulingWorker so the
                // user's calendar filter (enabledCalendarIds) is respected on the Wear sync
                // path too — otherwise events from calendars disabled on the phone would
                // still be sent to, shown on, and alarmed by the watch.
                val monthEvents =
                    if (!isGlobalAlarmEnabled) {
                        emptyList()
                    } else {
                        (
                            getEventsForMonthUseCase(ymNow.atDay(1).toEpochDay()) +
                                getEventsForMonthUseCase(ymNext.atDay(1).toEpochDay())
                        ).distinctBy { it.uniqueIntentId }
                            .filter { event ->
                                val inWindow =
                                    if (event.isAllDay) {
                                        event.localDate() == today
                                    } else {
                                        event.startTime in now..end
                                    }
                                val isDisabled =
                                    disabledEventIds.contains(event.uniqueIntentId.toString()) ||
                                        disabledSeriesIds.contains(event.id.toString())
                                inWindow && !isDisabled
                            }
                            .sortedBy { it.startTime }
                    }
                logcat { "Phone→Wear sync: sending ${monthEvents.size} events (Pro: $isAiUser)." }

                val dataClient: DataClient = Wearable.getDataClient(applicationContext)
                val putReq = PutDataMapRequest.create(PATH_EVENTS_24H)
                val map = putReq.dataMap
                val list = ArrayList<com.google.android.gms.wearable.DataMap>()
                monthEvents.forEach { e ->
                    val dm =
                        com.google.android.gms.wearable
                            .DataMap()
                    dm.putLong(KEY_ID, e.id)
                    dm.putString(KEY_TITLE, e.title)
                    dm.putLong(KEY_START, e.startTime)
                    dm.putLong(KEY_END, e.endTime)
                    e.meetingUrl?.takeIf { it.isNotBlank() }?.let { dm.putString(KEY_MEETING_URL, it) }
                    dm.putBoolean(KEY_RECUR, e.isRecurring)
                    dm.putBoolean(KEY_ALL_DAY, e.isAllDay)

                    val loc = e.location
                    if (isAiUser && !loc.isNullOrBlank()) {
                        dm.putString(KEY_LOCATION, loc)
                        if (!e.isAllDay && e.startTime in now..travelWindowEnd) {
                            val departureInfo = calculateDepartureTimeUseCase.invoke(e)
                            if (departureInfo != null) {
                                dm.putLong(KEY_DEPARTURE_TIME, departureInfo.departureTime)
                                dm.putInt(KEY_TRAVEL_TIME, departureInfo.travelTimeMinutes)
                            }
                        }
                    }

                    list.add(dm)
                }
                map.putDataMapArrayList(KEY_EVENTS, list)
                map.putLong(KEY_GENERATED_AT, now)
                val request = putReq.asPutDataRequest().setUrgent()
                dataClient.putDataItem(request).await()
                Result.success()
            } catch (e: CancellationException) {
                throw e
            } catch (e: SecurityException) {
                // Expected while the calendar permission is not granted.
                logcat(LogPriority.WARN) { "PhoneEventSyncWorker: calendar not readable: ${e.message}" }
                Result.success()
            } catch (e: ApiException) {
                if (e.statusCode == CommonStatusCodes.API_NOT_CONNECTED) {
                    // Expected on phones without the Wear OS companion: there is no watch to sync
                    // to, and retrying would only repeat the same failure.
                    logcat(LogPriority.WARN) { "PhoneEventSyncWorker: Wearable API unavailable, skipping sync." }
                    Result.success()
                } else {
                    crashReporter.recordNonFatal(e, "PhoneEventSyncWorker: failed to sync events to the watch")
                    Result.retry()
                }
            } catch (e: Exception) {
                crashReporter.recordNonFatal(e, "PhoneEventSyncWorker: failed to sync events to the watch")
                Result.retry()
            }

        companion object {
            const val UNIQUE_WORK_NAME = "phone-event-sync"
            private const val FOREGROUND_NOTIFICATION_ID = 0xA1A5D
            private const val DEPARTURE_LOOKAHEAD_HOURS = 4L

            fun enqueuePeriodic(context: Context) {
                val constraints = Constraints.Builder().build()
                val periodic =
                    PeriodicWorkRequestBuilder<PhoneEventSyncWorker>(15, TimeUnit.MINUTES)
                        .setConstraints(constraints)
                        .build()
                WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                    UNIQUE_WORK_NAME,
                    KEEP,
                    periodic,
                )
                val rescheduleRequest =
                    OneTimeWorkRequestBuilder<PhoneEventSyncWorker>()
                        .setConstraints(constraints)
                        .setExpedited(RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                        .build()
                WorkManager.getInstance(context).enqueueUniqueWork(
                    "phone_event_sync_immediate",
                    REPLACE,
                    rescheduleRequest,
                )
            }
        }
    }
