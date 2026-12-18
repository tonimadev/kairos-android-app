package digital.tonima.core.data.service

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import digital.tonima.core.data.usecases.SyncIcsSubscriptionUseCase
import digital.tonima.core.repository.AppPreferencesRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import logcat.LogPriority
import logcat.logcat

@HiltWorker
class IcsSubscriptionSyncWorker
    @AssistedInject
    constructor(
        @Assisted appContext: Context,
        @Assisted workerParams: WorkerParameters,
        private val appPreferencesRepository: AppPreferencesRepository,
        private val syncIcsSubscriptionUseCase: SyncIcsSubscriptionUseCase,
    ) : CoroutineWorker(appContext, workerParams) {
        override suspend fun doWork(): Result {
            return try {
                val forceSync = inputData.getBoolean(EXTRA_FORCE_SYNC, false)
                val targetId = inputData.getString(EXTRA_SUBSCRIPTION_ID)
                val subscriptions = appPreferencesRepository.getIcsSubscriptions().first()
                if (subscriptions.isEmpty()) return Result.success()

                val now = System.currentTimeMillis()
                var anyTransientFailure = false
                for (sub in subscriptions) {
                    if (targetId != null && sub.id != targetId) continue
                    val intervalMs = sub.syncIntervalHours.coerceAtLeast(1) * MILLIS_PER_HOUR
                    if (!forceSync && now - sub.lastSyncedAt < intervalMs) continue
                    val result = syncIcsSubscriptionUseCase(sub)
                    if (result.isFailure) {
                        anyTransientFailure = true
                    }
                }
                if (anyTransientFailure && runAttemptCount < MAX_RETRIES) {
                    Result.retry()
                } else {
                    Result.success()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logcat(LogPriority.ERROR) { "IcsSubscriptionSyncWorker failed: ${e.message}" }
                Result.retry()
            }
        }

        companion object {
            const val WORK_NAME = "ics_subscription_sync_work"
            const val EXTRA_FORCE_SYNC = "extra_force_sync"
            const val EXTRA_SUBSCRIPTION_ID = "extra_subscription_id"
            private const val MILLIS_PER_HOUR = 3_600_000L
            private const val MAX_RETRIES = 3
        }
    }
